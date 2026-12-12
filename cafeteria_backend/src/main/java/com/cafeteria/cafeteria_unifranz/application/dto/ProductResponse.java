package com.cafeteria.cafeteria_unifranz.application.dto;

import java.math.BigDecimal;
import java.util.List;

public record ProductResponse(
        Long id,
        String name,
        String description,
        BigDecimal price,
        String imageUrl,
        CategoryResponse category,
        boolean available,
        int stock,
        List<ProductOptionResponse> options) {
}
