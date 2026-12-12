package com.cafeteria.cafeteria_unifranz.application.dto;

import java.math.BigDecimal;
import java.util.List;

public record MenuProductResponse(
        Integer id,
        String name,
        String description,
        BigDecimal price,
        String category,
        Integer categoryId,
        String imageUrl,
        boolean featured,
        boolean available,
        int stock,
        List<ProductOptionResponse> options) {
}
