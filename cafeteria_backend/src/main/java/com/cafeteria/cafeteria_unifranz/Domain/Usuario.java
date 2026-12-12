package com.cafeteria.cafeteria_unifranz.domain;

public record Usuario(
        Integer id,
        String nombreCompleto,
        String email,
        String passwordHash,
        String rol) {
}
