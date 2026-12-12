package com.cafeteria.cafeteria_unifranz.infrastructure.web.controllers;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;

import com.cafeteria.cafeteria_unifranz.application.dto.ProductResponse;
import com.cafeteria.cafeteria_unifranz.application.services.CatalogService;

@RestController
@CrossOrigin(origins = "*")
@RequestMapping("/api/products")
public class ProductController {

    private final CatalogService catalogService;

    public ProductController(CatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping
    public List<ProductResponse> getProducts(
            @RequestParam(name = "bloque", defaultValue = "BLOQUE_A") String bloque) {
        return catalogService.getProducts(bloque);
    }

    @GetMapping("/featured")
    public List<ProductResponse> getFeaturedProducts(
            @RequestParam(name = "bloque", defaultValue = "BLOQUE_A") String bloque) {
        return catalogService.getProducts(bloque);
    }
}
