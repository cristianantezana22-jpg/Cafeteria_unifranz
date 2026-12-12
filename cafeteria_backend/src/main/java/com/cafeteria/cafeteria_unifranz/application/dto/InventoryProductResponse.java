package com.cafeteria.cafeteria_unifranz.application.dto;

public record InventoryProductResponse(
        Long productId,
        String productName,
        int stock,
        boolean available) {
}
