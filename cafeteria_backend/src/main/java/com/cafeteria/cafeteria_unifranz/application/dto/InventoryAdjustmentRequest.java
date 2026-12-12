package com.cafeteria.cafeteria_unifranz.application.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record InventoryAdjustmentRequest(
        @NotNull @PositiveOrZero Integer stock,
        @Size(max = 255) String reason) {
}
