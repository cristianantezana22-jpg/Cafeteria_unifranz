package com.cafeteria.cafeteria_unifranz.application.dto;

import java.math.BigDecimal;

public record ProductOptionResponse(
        Long id,
        String group,
        String name,
        BigDecimal additionalPrice,
        boolean required) {
}
