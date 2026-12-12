package com.cafeteria.cafeteria_unifranz.application.dto;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Pattern;

public record CreateOrderRequest(
        @NotEmpty(message = "El pedido debe incluir al menos un producto.")
        List<@Valid CreateOrderItemRequest> items,
        String serviceMode,
        String paymentMethod,
        @Pattern(regexp = "BLOQUE_A|BLOQUE_B", message = "Selecciona un bloque válido.")
        String bloque,
        @PositiveOrZero(message = "El total no puede ser negativo.")
        BigDecimal totalAmount) {
}
