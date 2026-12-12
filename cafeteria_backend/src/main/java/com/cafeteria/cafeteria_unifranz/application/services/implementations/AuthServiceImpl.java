package com.cafeteria.cafeteria_unifranz.application.services.implementations;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.server.ResponseStatusException;

import com.cafeteria.cafeteria_unifranz.domain.EmailAlreadyRegisteredException;
import com.cafeteria.cafeteria_unifranz.domain.InvalidCredentialsException;
import com.cafeteria.cafeteria_unifranz.domain.RoleNotAllowedException;
import com.cafeteria.cafeteria_unifranz.domain.UserRole;
import com.cafeteria.cafeteria_unifranz.domain.Usuario;
import com.cafeteria.cafeteria_unifranz.domain.UsuarioRepository;
import com.cafeteria.cafeteria_unifranz.application.dto.AuthenticatedUser;
import com.cafeteria.cafeteria_unifranz.application.dto.CustomerRegistrationRequest;
import com.cafeteria.cafeteria_unifranz.application.dto.GoogleLoginRequest;
import com.cafeteria.cafeteria_unifranz.application.dto.LoginRequest;
import com.cafeteria.cafeteria_unifranz.application.dto.LoginResponse;
import com.cafeteria.cafeteria_unifranz.application.services.AuthService;
import com.cafeteria.cafeteria_unifranz.application.services.AuditLogService;
import com.cafeteria.cafeteria_unifranz.application.services.TokenService;

@Service
public class AuthServiceImpl implements AuthService {

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final AuditLogService auditLogService;
    private final GoogleIdTokenVerifier googleIdTokenVerifier;
    private final SecureRandom secureRandom = new SecureRandom();

    public AuthServiceImpl(UsuarioRepository usuarioRepository,
                           PasswordEncoder passwordEncoder,
                           TokenService tokenService,
                           AuditLogService auditLogService,
                           @Value("${app.google.client-id}") String googleClientId) {
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.auditLogService = auditLogService;
        this.googleIdTokenVerifier = new GoogleIdTokenVerifier.Builder(
                new NetHttpTransport(), GsonFactory.getDefaultInstance())
                .setAudience(List.of(googleClientId))
                .build();
    }

    @Override
    public LoginResponse login(LoginRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        Optional<Usuario> usuarioEncontrado = usuarioRepository.findActiveByEmail(email);
        if (usuarioEncontrado.isEmpty()) {
            auditLogService.record(email, "LOGIN_FALLIDO", "Credenciales no válidas.");
            throw new InvalidCredentialsException();
        }
        Usuario usuario = usuarioEncontrado.get();

        if (!passwordEncoder.matches(request.password(), usuario.passwordHash())) {
            auditLogService.record(email, "LOGIN_FALLIDO", "Credenciales no válidas.");
            throw new InvalidCredentialsException();
        }

        UserRole role = UserRole.fromDatabaseValue(usuario.rol())
                .orElseThrow(() -> new RoleNotAllowedException(usuario.rol()));

        auditLogService.record(email, "LOGIN", "Inicio de sesión correcto.");
        return createLoginResponse(usuario, role);
    }

    @Override
    @Transactional
    public LoginResponse loginWithGoogle(GoogleLoginRequest request) {
        GoogleIdToken googleIdToken;
        try {
            googleIdToken = googleIdTokenVerifier.verify(request.credential());
        } catch (GeneralSecurityException | IOException ex) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "No se pudo validar la cuenta de Google. Inténtalo nuevamente.",
                    ex);
        }

        if (googleIdToken == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Google rechazó la credencial. Comprueba que el Client ID del frontend y del backend coincidan.");
        }
        if (!Boolean.TRUE.equals(googleIdToken.getPayload().getEmailVerified())) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "La cuenta de Google debe tener el correo verificado.");
        }

        GoogleIdToken.Payload payload = googleIdToken.getPayload();
        String claimedEmail = payload.getEmail();
        if (claimedEmail == null
                || claimedEmail.isBlank()
                || claimedEmail.length() > 150
                || !claimedEmail.contains("@")) {
            throw new InvalidCredentialsException();
        }
        String email = claimedEmail.trim().toLowerCase(Locale.ROOT);

        Usuario usuario = usuarioRepository.findActiveByEmail(email).orElseGet(() -> {
            if (usuarioRepository.existsByEmail(email)) {
                throw new InvalidCredentialsException();
            }

            String name = payload.get("name") instanceof String googleName
                    ? googleName.trim()
                    : "";
            if (name.isBlank()) {
                name = email.substring(0, email.indexOf('@'));
            }
            if (name.length() > 120) {
                name = name.substring(0, 120);
            }

            byte[] randomPassword = new byte[32];
            secureRandom.nextBytes(randomPassword);
            String passwordHash = passwordEncoder.encode(
                    Base64.getUrlEncoder().withoutPadding().encodeToString(randomPassword));
            return usuarioRepository.save(new Usuario(
                    null, name, email, passwordHash, UserRole.CLIENTE.name()));
        });

        UserRole role = UserRole.fromDatabaseValue(usuario.rol())
                .orElseThrow(() -> new RoleNotAllowedException(usuario.rol()));
        if (role != UserRole.CLIENTE) {
            throw new RoleNotAllowedException(usuario.rol());
        }

        auditLogService.record(email, "LOGIN_GOOGLE", "Inicio de sesión con Google correcto.");
        return createLoginResponse(usuario, role);
    }

    @Override
    @Transactional
    public LoginResponse register(CustomerRegistrationRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (usuarioRepository.existsByEmail(email)) {
            throw new EmailAlreadyRegisteredException();
        }

        Usuario usuario;
        try {
            usuario = usuarioRepository.save(new Usuario(
                    null,
                    request.nombreCompleto().trim(),
                    email,
                    passwordEncoder.encode(request.password()),
                    UserRole.CLIENTE.name()));
        } catch (DataIntegrityViolationException ex) {
            throw new EmailAlreadyRegisteredException();
        }
        auditLogService.record(email, "REGISTRO_USUARIO", "Cuenta de cliente creada.");
        return createLoginResponse(usuario, UserRole.CLIENTE);
    }

    private LoginResponse createLoginResponse(Usuario usuario, UserRole role) {
        String token = tokenService.generate(
                new AuthenticatedUser(usuario.id(), usuario.email(), role));
        return new LoginResponse(
                token,
                new LoginResponse.User(
                        String.valueOf(usuario.id()),
                        usuario.nombreCompleto(),
                        usuario.email()),
                role.name());
    }
}