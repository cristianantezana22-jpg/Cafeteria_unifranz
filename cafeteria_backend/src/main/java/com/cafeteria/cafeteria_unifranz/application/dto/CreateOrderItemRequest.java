package com.cafeteria.cafeteria_unifranz.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import java.util.List;

public record CreateOrderItemRequest(
        @NotBlank(message = "El identificador del producto es obligatorio.")
        String productId,
        @Positive(message = "La cantidad debe ser mayor que cero.")
        int quantity,
        List<@Positive(message = "La opción seleccionada no es válida.") Long> optionIds) {

    public CreateOrderItemRequest(String productId, int quantity) {
        this(productId, quantity, List.of());
    }
}
