package com.cafeteria.cafeteria_unifranz.application.dto;

import java.math.BigDecimal;
import java.util.List;

public record OrderItemResponse(
        Long productId,
        String name,
        BigDecimal unitPrice,
        int quantity,
        BigDecimal subtotal,
        List<String> options) {
}
