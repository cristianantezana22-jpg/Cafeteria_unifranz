package com.cafeteria.cafeteria_unifranz.application.dto;

public record AuditLogEntry(String fecha, String usuario, String accion, String detalle) {
}
