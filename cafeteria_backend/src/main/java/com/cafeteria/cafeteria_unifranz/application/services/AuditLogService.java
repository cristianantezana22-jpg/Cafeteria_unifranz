package com.cafeteria.cafeteria_unifranz.application.services;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.OffsetDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.Deque;
import java.util.List;

import com.cafeteria.cafeteria_unifranz.application.dto.AuditLogEntry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuditLogService {

    private static final Logger LOGGER = LoggerFactory.getLogger(AuditLogService.class);
    private static final int MAX_ENTRIES = 500;

    private final Path logFile;

    public AuditLogService(
            @Value("${app.audit.file:logs/audit.log}") String logFile) {
        this.logFile = Path.of(logFile).toAbsolutePath().normalize();
    }

    public synchronized void record(String user, String action, String detail) {
        AuditLogEntry entry = new AuditLogEntry(
                OffsetDateTime.now().toString(),
                user == null || user.isBlank() ? "ANÓNIMO" : user,
                action,
                detail);
        try {
            Files.createDirectories(logFile.getParent());
            Files.writeString(
                    logFile,
                    String.join("\t",
                            entry.fecha(),
                            encode(entry.usuario()),
                            encode(entry.accion()),
                            encode(entry.detalle())) + System.lineSeparator(),
                    StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND);
        } catch (IOException ex) {
            LOGGER.error("No se pudo persistir el registro de auditoría.", ex);
        }
    }

    public synchronized List<AuditLogEntry> listRecent() {
        if (!Files.exists(logFile)) {
            return List.of();
        }
        Deque<AuditLogEntry> recent = new ArrayDeque<>();
        try (BufferedReader reader = Files.newBufferedReader(logFile, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                recent.addLast(parseEntry(line));
                if (recent.size() > MAX_ENTRIES) {
                    recent.removeFirst();
                }
            }
            List<AuditLogEntry> entries = new ArrayList<>(recent);
            Collections.reverse(entries);
            return entries;
        } catch (IOException ex) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "No se pudieron consultar los registros de auditoría.",
                    ex);
        }
    }

    private AuditLogEntry parseEntry(String line) {
        String[] parts = line.split("\t", -1);
        if (parts.length != 4) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "El archivo de auditoría contiene una entrada inválida.",
                    new IllegalArgumentException("Invalid audit log entry"));
        }
        try {
            return new AuditLogEntry(parts[0], decode(parts[1]), decode(parts[2]), decode(parts[3]));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "El archivo de auditoría contiene una entrada inválida.",
                    ex);
        }
    }

    private String encode(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private String decode(String value) {
        return new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8);
    }
}
