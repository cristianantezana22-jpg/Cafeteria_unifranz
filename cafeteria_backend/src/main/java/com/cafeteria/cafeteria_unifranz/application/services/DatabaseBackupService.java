package com.cafeteria.cafeteria_unifranz.application.services;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class DatabaseBackupService {

    public record BackupFile(String archivo, String creado, long bytes) {
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(DatabaseBackupService.class);
    private static final DateTimeFormatter FILE_TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS");

    private final Path backupDirectory;
    private final String pgDumpCommand;
    private final String databaseUrl;
    private final String databaseUsername;
    private final String databasePassword;
    private final AuditLogService auditLog;

    public DatabaseBackupService(
            @Value("${app.backup.directory:backups}") String backupDirectory,
            @Value("${app.backup.pg-dump-command:pg_dump}") String pgDumpCommand,
            @Value("${spring.datasource.url}") String databaseUrl,
            @Value("${spring.datasource.username}") String databaseUsername,
            @Value("${spring.datasource.password:}") String databasePassword,
            AuditLogService auditLog) {
        this.backupDirectory = Path.of(backupDirectory).toAbsolutePath().normalize();
        this.pgDumpCommand = pgDumpCommand;
        this.databaseUrl = databaseUrl;
        this.databaseUsername = databaseUsername;
        this.databasePassword = databasePassword;
        this.auditLog = auditLog;
    }

    public synchronized Path createBackup(String actor) {
        Path backupFile = backupDirectory.resolve(
                "cafeteria-" + LocalDateTime.now().format(FILE_TIMESTAMP) + ".dump");
        boolean completed = false;
        try {
            Files.createDirectories(backupDirectory);
            ProcessBuilder processBuilder = new ProcessBuilder(
                    resolvePgDumpCommand(),
                    "--format=custom",
                    "--no-password",
                    "--host=" + databaseHost(),
                    "--port=" + databasePort(),
                    "--username=" + databaseUsername,
                    "--dbname=" + databaseName(),
                    "--file=" + backupFile);
            processBuilder.redirectErrorStream(true);
            processBuilder.redirectOutput(ProcessBuilder.Redirect.DISCARD);
            if (!databasePassword.isBlank()) {
                processBuilder.environment().put("PGPASSWORD", databasePassword);
            }
            Process process = processBuilder.start();
            if (!process.waitFor(10, TimeUnit.MINUTES)) {
                process.destroyForcibly();
                process.waitFor();
                throw new ResponseStatusException(
                        HttpStatus.GATEWAY_TIMEOUT,
                        "La copia de seguridad excedió el tiempo máximo.");
            }
            if (process.exitValue() != 0 || !Files.isRegularFile(backupFile) || Files.size(backupFile) == 0) {
                throw new ResponseStatusException(
                        HttpStatus.INTERNAL_SERVER_ERROR,
                        "No se pudo crear la copia de seguridad. Verifica que pg_dump esté instalado y la conexión configurada.");
            }
            auditLog.record(actor, "BACKUP_BASE_DATOS", "Copia creada: " + backupFile.getFileName());
            completed = true;
            return backupFile;
        } catch (IOException ex) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "No se pudo crear la copia de seguridad. Verifica que pg_dump esté instalado y la conexión configurada.",
                    ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "La creación de la copia de seguridad fue interrumpida.",
                    ex);
        } finally {
            if (!completed) {
                try {
                    Files.deleteIfExists(backupFile);
                } catch (IOException ex) {
                    LOGGER.error("No se pudo limpiar una copia de seguridad incompleta.", ex);
                }
            }
        }
    }

    public synchronized List<BackupFile> listBackups() {
        if (!Files.isDirectory(backupDirectory)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(backupDirectory)) {
            List<BackupFile> backups = new ArrayList<>();
            for (Path file : files
                    .filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".dump"))
                    .toList()) {
                FileTime modifiedAt = Files.getLastModifiedTime(file);
                backups.add(new BackupFile(
                        file.getFileName().toString(),
                        modifiedAt.toInstant().toString(),
                        Files.size(file)));
            }
            return backups.stream()
                    .sorted(Comparator.comparing(BackupFile::creado).reversed())
                    .toList();
        } catch (IOException ex) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "No se pudieron consultar las copias de seguridad.",
                    ex);
        }
    }

    @Scheduled(cron = "${app.backup.cron:0 0 2 * * *}")
    public void createScheduledBackup() {
        try {
            Path backup = createBackup("SISTEMA");
            LOGGER.info("Copia de seguridad programada creada: {}", backup.getFileName());
        } catch (ResponseStatusException ex) {
            auditLog.record("SISTEMA", "ERROR_BACKUP", ex.getReason());
            LOGGER.error("Falló la copia de seguridad programada.", ex);
        }
    }

    private String databaseHost() {
        URI uri = databaseUri();
        return uri.getHost() == null ? "localhost" : uri.getHost();
    }

    private String databasePort() {
        int port = databaseUri().getPort();
        return String.valueOf(port < 0 ? 5432 : port);
    }

    private String databaseName() {
        String path = databaseUri().getPath();
        if (path == null || path.length() < 2) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "La base de datos configurada no es válida.");
        }
        return path.substring(1);
    }

    private URI databaseUri() {
        if (!databaseUrl.startsWith("jdbc:postgresql://")) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "La copia de seguridad requiere una conexión PostgreSQL.");
        }
        return URI.create(databaseUrl.substring("jdbc:".length()));
    }

    private String resolvePgDumpCommand() {
        if (!"pg_dump".equals(pgDumpCommand)) {
            return pgDumpCommand;
        }
        List<String> installationRoots = Stream.of(
                        System.getenv("ProgramFiles"),
                        System.getenv("ProgramFiles(x86)"))
                .filter(root -> root != null && !root.isBlank())
                .toList();
        for (String root : installationRoots) {
            Path postgresDirectory = Path.of(root, "PostgreSQL");
            if (!Files.isDirectory(postgresDirectory)) {
                continue;
            }
            try (Stream<Path> installations = Files.list(postgresDirectory)) {
                Path executable = installations
                        .map(installation -> installation.resolve("bin").resolve("pg_dump.exe"))
                        .filter(Files::isRegularFile)
                        .max(Comparator.comparing(Path::toString))
                        .orElse(null);
                if (executable != null) {
                    return executable.toString();
                }
            } catch (IOException ex) {
                LOGGER.warn("No se pudo buscar pg_dump en la instalación local de PostgreSQL.", ex);
            }
        }
        return pgDumpCommand;
    }

}
