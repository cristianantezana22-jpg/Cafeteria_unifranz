package com.cafeteria.cafeteria_unifranz.infrastructure.web.controllers;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import com.cafeteria.cafeteria_unifranz.application.dto.AuthenticatedUser;
import com.cafeteria.cafeteria_unifranz.application.dto.AuditLogEntry;
import com.cafeteria.cafeteria_unifranz.application.services.AuditLogService;
import com.cafeteria.cafeteria_unifranz.application.services.DatabaseBackupService;

/**
 * Panel de administración: usuarios y personal.
 *
 * ELIMINACIÓN
 *  - Lógica  (Personal → DELETE /empleados/{id}): el empleado desaparece de Personal y su cuenta
 *    queda marcada como eliminada (usuarios.eliminado_cuando). Se puede rehabilitar.
 *  - Permanente (Gestionar Usuarios → DELETE /usuarios/{id}): borra la cuenta de la base de datos.
 *    Falla con 409 si el usuario tiene pedidos u otros registros asociados.
 *  - Rehabilitar (POST /usuarios/{id}/rehabilitar): quita la marca de eliminado.
 *
 * ACCESO DE EMPLEADOS
 *  Al crear un empleado se crea su cuenta: correo generado a partir del nombre y contraseña aleatoria
 *  guardada cifrada (BCrypt). La contraseña se devuelve UNA sola vez.
 */
@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    /* ───────────────────────────── DTOs ───────────────────────────── */

    public record UsuarioAdminDto(Integer id, String nombreCompleto, String email, String rol, boolean eliminado) {
    }

    /** email y password solo se llenan en la respuesta; password únicamente al crear al empleado. */
    public record EmpleadoDto(
            Integer id,
            @NotBlank(message = "El nombre del empleado es obligatorio.")
            @Size(max = 120, message = "El nombre no puede superar los 120 caracteres.")
            String nombre,
            @NotBlank(message = "El cargo es obligatorio.")
            @Size(max = 50, message = "El cargo no puede superar los 50 caracteres.")
            String cargo,
            @Pattern(regexp = "BLOQUE_A|BLOQUE_B|AMBOS", message = "El bloque no es válido.")
            String bloque,
            Boolean activo,
            String email,
            String password) {
    }

    public record CredencialesDto(String email, String password) {
    }

    public record VentaAdminDto(
            Integer id,
            String fecha,
            String cliente,
            String metodoPago,
            String bloque,
            BigDecimal total) {
    }

    public record ProductoVendidoDto(Integer id, String nombre, long cantidadVendida) {
    }

    public record ReporteProductos(List<ProductoVendidoDto> masVendidos, List<ProductoVendidoDto> menosVendidos) {
    }

    public record BackupDto(String archivo, String creado) {
    }

    private record CuentaNueva(Integer usuarioId, String email, String password) {
    }

    private record FilaEmpleado(String nombre, String cargo, Integer usuarioId) {
    }

    /* ───────────────────────────── SQL ───────────────────────────── */

    private static final String SELECT_EMPLEADOS = """
            SELECT e.id, e.nombre, e.cargo,
                   COALESCE(REPLACE(UPPER(b.nombre), ' ', '_'), 'AMBOS') AS bloque,
                   e.activo, u.email
            FROM empleados e
            LEFT JOIN bloques b ON b.id = e.bloque_id
            LEFT JOIN usuarios u ON u.id = e.usuario_id
            """;

    // Sin caracteres ambiguos (0/O, 1/l/I) para que sea fácil de dictar o copiar.
    private static final String ALFABETO_PASSWORD = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
    private static final int LARGO_PASSWORD = 10;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final JdbcClient jdbc;
    private final PasswordEncoder passwordEncoder;
    private final String dominioCorreo;
    private final AuditLogService auditLog;
    private final DatabaseBackupService backupService;

    public AdminController(JdbcClient jdbc,
                           PasswordEncoder passwordEncoder,
                           AuditLogService auditLog,
                           DatabaseBackupService backupService,
                           @Value("${app.empleados.email-domain:unifranz.edu.bo}") String dominioCorreo) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.auditLog = auditLog;
        this.backupService = backupService;
        this.dominioCorreo = dominioCorreo;
    }

    /* ───────────────────────────── USUARIOS ───────────────────────────── */

    /** Lista todas las cuentas, incluidas las eliminadas lógicamente (campo "eliminado"). */
    @GetMapping("/usuarios")
    public List<UsuarioAdminDto> listarUsuarios() {
        return jdbc.sql("""
                        SELECT id, nombre_completo, email, rol, (eliminado_cuando IS NOT NULL) AS eliminado
                        FROM usuarios
                        ORDER BY id
                        """)
                .query((rs, rowNum) -> new UsuarioAdminDto(
                        rs.getInt("id"),
                        rs.getString("nombre_completo"),
                        rs.getString("email"),
                        rs.getString("rol"),
                        rs.getBoolean("eliminado")))
                .list();
    }

    @GetMapping("/ventas")
    public List<VentaAdminDto> listarVentas() {
        return jdbc.sql("""
                        SELECT p.id,
                               TO_CHAR(p.creado_cuando, 'YYYY-MM-DD HH24:MI') AS fecha,
                               COALESCE(u.nombre_completo, 'Cliente') AS cliente,
                               COALESCE(pg.metodo_pago, 'QR') AS metodo_pago,
                               COALESCE(REPLACE(UPPER(b.nombre), ' ', '_'), 'AMBOS') AS bloque,
                               p.monto_total AS total
                        FROM pedidos p
                        LEFT JOIN usuarios u ON u.id = p.usuario_id
                        LEFT JOIN pagos pg ON pg.pedido_id = p.id
                        LEFT JOIN bloques b ON b.id = p.bloque_id
                        WHERE p.eliminado_cuando IS NULL
                          AND pg.estado_pago = 'COMPLETADO'
                        ORDER BY p.creado_cuando DESC
                        """)
                .query((rs, rowNum) -> new VentaAdminDto(
                        rs.getInt("id"),
                        rs.getString("fecha"),
                        rs.getString("cliente"),
                        rs.getString("metodo_pago"),
                        rs.getString("bloque"),
                        rs.getBigDecimal("total")))
                .list();
    }

    @GetMapping("/reportes/productos")
    public ReporteProductos reporteProductos() {
        String baseQuery = """
                SELECT producto.id, producto.nombre, COALESCE(ventas.cantidad, 0) AS cantidad
                FROM productos producto
                LEFT JOIN (
                    SELECT detalle.producto_id, SUM(detalle.cantidad) AS cantidad
                    FROM detalle_pedidos detalle
                    JOIN pedidos pedido ON pedido.id = detalle.pedido_id
                    JOIN pagos pago ON pago.pedido_id = pedido.id
                    WHERE pedido.eliminado_cuando IS NULL
                      AND pago.estado_pago = 'COMPLETADO'
                    GROUP BY detalle.producto_id
                ) ventas ON ventas.producto_id = producto.id
                """;
        List<ProductoVendidoDto> masVendidos = jdbc.sql(baseQuery
                        + " ORDER BY cantidad DESC, producto.nombre ASC, producto.id ASC LIMIT 5")
                .query((rs, rowNum) -> new ProductoVendidoDto(
                        rs.getInt("id"),
                        rs.getString("nombre"),
                        rs.getLong("cantidad")))
                .list();
        List<ProductoVendidoDto> menosVendidos = jdbc.sql(baseQuery
                        + " ORDER BY cantidad ASC, producto.nombre ASC, producto.id ASC LIMIT 5")
                .query((rs, rowNum) -> new ProductoVendidoDto(
                        rs.getInt("id"),
                        rs.getString("nombre"),
                        rs.getLong("cantidad")))
                .list();
        return new ReporteProductos(masVendidos, menosVendidos);
    }

    @GetMapping("/logs")
    public List<AuditLogEntry> listarLogs() {
        return auditLog.listRecent();
    }

    @PostMapping("/backups")
    public BackupDto crearBackup(@AuthenticationPrincipal AuthenticatedUser admin) {
        var backup = backupService.createBackup(admin.email());
        return new BackupDto(backup.getFileName().toString(), java.time.Instant.now().toString());
    }

    @GetMapping("/backups")
    public List<DatabaseBackupService.BackupFile> listarBackups() {
        return backupService.listBackups();
    }

    /** Quita la marca de eliminado de la cuenta y de su empleado (queda "fuera de turno"). */
    @PostMapping("/usuarios/{id}/rehabilitar")
    @Transactional
    public ResponseEntity<Void> rehabilitarUsuario(@PathVariable Integer id,
                                                   @AuthenticationPrincipal AuthenticatedUser admin) {
        String actor = actor(admin);
        int actualizados = jdbc.sql("""
                        UPDATE usuarios
                        SET eliminado_por = NULL, eliminado_cuando = NULL,
                            modificado_por = :actor, modificado_cuando = CURRENT_TIMESTAMP
                        WHERE id = :id
                        """)
                .param("actor", actor)
                .param("id", id)
                .update();
        if (actualizados == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No se encontró el usuario.");
        }
        jdbc.sql("""
                        UPDATE empleados
                        SET eliminado_por = NULL, eliminado_cuando = NULL, activo = FALSE,
                            modificado_por = :actor, modificado_cuando = CURRENT_TIMESTAMP
                        WHERE usuario_id = :id
                        """)
                .param("actor", actor)
                .param("id", id)
                .update();
        auditLog.record(actor, "REHABILITAR_USUARIO", "Usuario " + id + " rehabilitado.");
        return ResponseEntity.noContent().build();
    }

    /** Eliminación PERMANENTE: borra la cuenta (y el empleado enlazado) de la base de datos. */
    @DeleteMapping("/usuarios/{id}")
    @Transactional
    public ResponseEntity<Void> eliminarUsuario(@PathVariable Integer id,
                                                @AuthenticationPrincipal AuthenticatedUser admin) {
        boolean existe = jdbc.sql("SELECT EXISTS (SELECT 1 FROM usuarios WHERE id = :id)")
                .param("id", id)
                .query(Boolean.class)
                .single();
        if (!existe) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No se encontró el usuario.");
        }
        validarPuedeQuitarCuenta(id, admin);

        try {
            jdbc.sql("DELETE FROM empleados WHERE usuario_id = :id").param("id", id).update();
            jdbc.sql("DELETE FROM usuarios WHERE id = :id").param("id", id).update();
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "No se puede eliminar permanentemente: el usuario tiene pedidos o registros asociados. "
                            + "Déjalo como eliminado (deshabilitado).");
        }
        auditLog.record(actor(admin), "ELIMINAR_USUARIO", "Usuario " + id + " eliminado permanentemente.");
        return ResponseEntity.noContent().build();
    }

    /* ───────────────────────────── EMPLEADOS ───────────────────────────── */

    @GetMapping("/empleados")
    public List<EmpleadoDto> listarEmpleados() {
        return jdbc.sql(SELECT_EMPLEADOS + " WHERE e.eliminado_cuando IS NULL ORDER BY e.id")
                .query(this::mapEmpleado)
                .list();
    }

    @PostMapping("/empleados")
    @Transactional
    public EmpleadoDto guardarEmpleado(@Valid @RequestBody EmpleadoDto request,
                                       @AuthenticationPrincipal AuthenticatedUser admin) {
        String actor = actor(admin);
        String nombre = request.nombre().trim();
        String cargo = request.cargo().trim();
        String bloque = request.bloque() == null ? "BLOQUE_A" : request.bloque();
        boolean activo = request.activo() == null || request.activo();
        Integer bloqueId = resolverBloqueId(bloque);

        Integer id = request.id();
        String password = null;

        if (id == null) {
            // Alta: primero la cuenta de acceso y luego el empleado enlazado a ella.
            CuentaNueva cuenta = crearCuenta(nombre, cargo, actor);
            password = cuenta.password();
            id = jdbc.sql("""
                            INSERT INTO empleados (nombre, cargo, bloque_id, activo, usuario_id, creado_por)
                            VALUES (:nombre, :cargo, :bloqueId, :activo, :usuarioId, :actor)
                            RETURNING id
                            """)
                    .param("nombre", nombre)
                    .param("bloqueId", bloqueId)
                    .param("cargo", cargo)
                    .param("activo", activo)
                    .param("usuarioId", cuenta.usuarioId())
                    .param("actor", actor)
                    .query(Integer.class)
                    .single();
        } else {
            int actualizados = jdbc.sql("""
                            UPDATE empleados
                            SET nombre = :nombre, cargo = :cargo, bloque_id = :bloqueId, activo = :activo,
                                modificado_por = :actor, modificado_cuando = CURRENT_TIMESTAMP
                            WHERE id = :id AND eliminado_cuando IS NULL
                            """)
                    .param("nombre", nombre)
                    .param("cargo", cargo)
                    .param("bloqueId", bloqueId)
                    .param("activo", activo)
                    .param("actor", actor)
                    .param("id", id)
                    .update();
            if (actualizados == 0) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No se encontró al empleado.");
            }
        }

        EmpleadoDto guardado = jdbc.sql(SELECT_EMPLEADOS + " WHERE e.id = :id")
                .param("id", id)
                .query(this::mapEmpleado)
                .single();
        auditLog.record(actor, request.id() == null ? "CREAR_EMPLEADO" : "EDITAR_EMPLEADO",
                "Empleado " + id + " guardado.");
        return new EmpleadoDto(guardado.id(), guardado.nombre(), guardado.cargo(), guardado.bloque(),
                guardado.activo(), guardado.email(), password);
    }

    /**
     * Crea el acceso de un empleado que todavía no lo tiene, o genera una contraseña nueva si ya tiene
     * cuenta. Devuelve correo y contraseña (se muestra una sola vez).
     */
    @PostMapping("/empleados/{id}/credenciales")
    @Transactional
    public CredencialesDto generarCredenciales(@PathVariable Integer id,
                                               @AuthenticationPrincipal AuthenticatedUser admin) {
        String actor = actor(admin);
        FilaEmpleado fila = buscarEmpleado(id);

        if (fila.usuarioId() == null) {
            CuentaNueva cuenta = crearCuenta(fila.nombre(), fila.cargo(), actor);
            jdbc.sql("""
                            UPDATE empleados
                            SET usuario_id = :usuarioId, modificado_por = :actor, modificado_cuando = CURRENT_TIMESTAMP
                            WHERE id = :id
                            """)
                    .param("usuarioId", cuenta.usuarioId())
                    .param("actor", actor)
                    .param("id", id)
                    .update();
            auditLog.record(actor, "CREAR_CREDENCIALES_EMPLEADO", "Se creó acceso para empleado " + id + ".");
            return new CredencialesDto(cuenta.email(), cuenta.password());
        }

        String password = generarPassword();
        int actualizados = jdbc.sql("""
                        UPDATE usuarios
                        SET password_hash = :hash, modificado_por = :actor, modificado_cuando = CURRENT_TIMESTAMP
                        WHERE id = :id
                        """)
                .param("hash", passwordEncoder.encode(password))
                .param("actor", actor)
                .param("id", fila.usuarioId())
                .update();
        if (actualizados == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No se encontró la cuenta del empleado.");
        }
        String email = jdbc.sql("SELECT email FROM usuarios WHERE id = :id")
                .param("id", fila.usuarioId())
                .query(String.class)
                .single();
        auditLog.record(actor, "RESTABLECER_CREDENCIALES_EMPLEADO", "Se restableció el acceso del empleado " + id + ".");
        return new CredencialesDto(email, password);
    }

    /** Eliminación LÓGICA: oculta al empleado de Personal y deshabilita su cuenta. Se puede rehabilitar. */
    @DeleteMapping("/empleados/{id}")
    @Transactional
    public ResponseEntity<Void> eliminarEmpleado(@PathVariable Integer id,
                                                 @AuthenticationPrincipal AuthenticatedUser admin) {
        String actor = actor(admin);
        FilaEmpleado fila = buscarEmpleado(id);

        if (fila.usuarioId() != null) {
            validarPuedeQuitarCuenta(fila.usuarioId(), admin);
            jdbc.sql("""
                            UPDATE usuarios
                            SET eliminado_por = :actor, eliminado_cuando = CURRENT_TIMESTAMP
                            WHERE id = :id AND eliminado_cuando IS NULL
                            """)
                    .param("actor", actor)
                    .param("id", fila.usuarioId())
                    .update();
        }
        jdbc.sql("""
                        UPDATE empleados
                        SET activo = FALSE, eliminado_por = :actor, eliminado_cuando = CURRENT_TIMESTAMP
                        WHERE id = :id
                        """)
                .param("actor", actor)
                .param("id", id)
                .update();
        auditLog.record(actor, "ELIMINAR_EMPLEADO", "Empleado " + id + " eliminado.");
        return ResponseEntity.noContent().build();
    }

    /* ───────────────────────────── Reglas de seguridad ───────────────────────────── */

    /** Impide quitar la cuenta propia o la del último administrador activo. */
    private void validarPuedeQuitarCuenta(Integer usuarioId, AuthenticatedUser admin) {
        if (admin != null && Objects.equals(admin.id(), usuarioId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No puedes eliminar tu propia cuenta.");
        }
        boolean esAdminActivo = jdbc.sql("""
                        SELECT EXISTS (
                            SELECT 1 FROM usuarios
                            WHERE id = :id AND rol = 'ADMIN' AND eliminado_cuando IS NULL
                        )
                        """)
                .param("id", usuarioId)
                .query(Boolean.class)
                .single();
        if (!esAdminActivo) {
            return;
        }
        Integer otrosAdmins = jdbc.sql("""
                        SELECT COUNT(*) FROM usuarios
                        WHERE rol = 'ADMIN' AND eliminado_cuando IS NULL AND id <> :id
                        """)
                .param("id", usuarioId)
                .query(Integer.class)
                .single();
        if (otrosAdmins == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No se puede eliminar al último administrador activo.");
        }
    }

    /* ───────────────────────────── Cuentas de acceso ───────────────────────────── */

    private FilaEmpleado buscarEmpleado(Integer id) {
        return jdbc.sql("""
                        SELECT nombre, cargo, usuario_id
                        FROM empleados
                        WHERE id = :id AND eliminado_cuando IS NULL
                        """)
                .param("id", id)
                .query((rs, rowNum) -> new FilaEmpleado(
                        rs.getString("nombre"),
                        rs.getString("cargo"),
                        rs.getObject("usuario_id", Integer.class)))
                .optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No se encontró al empleado."));
    }

    private CuentaNueva crearCuenta(String nombre, String cargo, String actor) {
        String email = generarCorreoUnico(nombre);
        String password = generarPassword();
        Integer usuarioId = jdbc.sql("""
                        INSERT INTO usuarios (nombre_completo, email, password_hash, rol, creado_por)
                        VALUES (:nombre, :email, :hash, :rol, :actor)
                        RETURNING id
                        """)
                .param("nombre", nombre)
                .param("email", email)
                .param("hash", passwordEncoder.encode(password))
                .param("rol", rolPorCargo(cargo))
                .param("actor", actor)
                .query(Integer.class)
                .single();
        return new CuentaNueva(usuarioId, email, password);
    }

    /** Cajero → CAJERO, Cocinero → COCINA, Administrador → ADMIN (roles permitidos por la tabla usuarios). */
    private String rolPorCargo(String cargo) {
        String c = cargo.trim().toLowerCase(Locale.ROOT);
        if (c.startsWith("cocin")) {
            return "COCINA";
        }
        if (c.startsWith("admin")) {
            return "ADMIN";
        }
        return "CAJERO";
    }

    private String generarCorreoUnico(String nombre) {
        String base = baseCorreo(nombre);
        String candidato = base + "@" + dominioCorreo;
        int numero = 2;
        while (existeCorreo(candidato)) {
            candidato = base + numero + "@" + dominioCorreo;
            numero++;
        }
        return candidato;
    }

    /** "Miguel Ángel Hurtado" → "miguel.hurtado" (sin tildes ni símbolos). */
    private String baseCorreo(String nombre) {
        String limpio = Normalizer.normalize(nombre, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .trim();
        String[] partes = limpio.split("\\s+");
        String primero = soloAlfanumerico(partes[0]);
        String ultimo = partes.length > 1 ? soloAlfanumerico(partes[partes.length - 1]) : "";
        String base = (ultimo.isEmpty() || ultimo.equals(primero)) ? primero : primero + "." + ultimo;
        return base.isEmpty() ? "empleado" : base;
    }

    private String soloAlfanumerico(String texto) {
        return texto.replaceAll("[^a-z0-9]", "");
    }

    private boolean existeCorreo(String email) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM usuarios WHERE LOWER(email) = LOWER(:email))")
                .param("email", email)
                .query(Boolean.class)
                .single();
    }

    private String generarPassword() {
        StringBuilder sb = new StringBuilder(LARGO_PASSWORD);
        for (int i = 0; i < LARGO_PASSWORD; i++) {
            sb.append(ALFABETO_PASSWORD.charAt(RANDOM.nextInt(ALFABETO_PASSWORD.length())));
        }
        return sb.toString();
    }

    /* ───────────────────────────── Utilidades ───────────────────────────── */

    private String actor(AuthenticatedUser admin) {
        return admin == null ? "admin" : admin.email();
    }

    private Integer resolverBloqueId(String bloque) {
        if ("AMBOS".equals(bloque)) {
            return null;
        }
        String nombreBloque = switch (bloque) {
            case "BLOQUE_A" -> "Bloque A";
            case "BLOQUE_B" -> "Bloque B";
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El bloque no es válido.");
        };
        return jdbc.sql("SELECT id FROM bloques WHERE nombre = :nombre")
                .param("nombre", nombreBloque)
                .query(Integer.class)
                .optional()
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "El bloque seleccionado no existe."));
    }

    private EmpleadoDto mapEmpleado(ResultSet rs, int rowNum) throws SQLException {
        return new EmpleadoDto(
                rs.getInt("id"),
                rs.getString("nombre"),
                rs.getString("cargo"),
                rs.getString("bloque"),
                rs.getBoolean("activo"),
                rs.getString("email"),
                null);
    }
}
