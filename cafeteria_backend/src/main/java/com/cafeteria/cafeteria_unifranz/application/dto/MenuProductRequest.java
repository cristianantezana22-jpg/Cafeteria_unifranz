package com.cafeteria.cafeteria_unifranz.application.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record MenuProductRequest(
        @NotBlank(message = "El nombre del producto es obligatorio.")
        @Size(max = 120, message = "El nombre no puede superar los 120 caracteres.")
        @Pattern(regexp = "[\\p{L}\\p{M}\\s.,;:!?¡¿'’()-]+",
                message = "El nombre solo puede contener texto y puntuación básica.")
        String name,
        @NotNull @Positive Integer categoryId,
        @Size(max = 500, message = "La descripción no puede superar los 500 caracteres.")
        @Pattern(regexp = "[\\p{L}\\p{M}\\s.,;:!?¡¿'’()-]*",
                message = "La descripción solo puede contener texto y puntuación básica.")
        String description,
        @NotNull @DecimalMin("0.01") BigDecimal price,
        boolean featured) {
}
