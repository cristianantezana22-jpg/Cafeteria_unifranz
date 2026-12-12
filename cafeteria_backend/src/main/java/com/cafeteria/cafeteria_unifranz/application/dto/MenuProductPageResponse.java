package com.cafeteria.cafeteria_unifranz.application.dto;

import java.util.List;

public record MenuProductPageResponse(
        List<MenuProductResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages) {
}
