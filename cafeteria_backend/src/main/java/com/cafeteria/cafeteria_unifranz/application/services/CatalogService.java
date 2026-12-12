package com.cafeteria.cafeteria_unifranz.application.services;

import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cafeteria.cafeteria_unifranz.infrastructure.persistence.CategoryEntity;
import com.cafeteria.cafeteria_unifranz.infrastructure.persistence.CategoryJpaRepository;
import com.cafeteria.cafeteria_unifranz.infrastructure.persistence.ProductEntity;
import com.cafeteria.cafeteria_unifranz.infrastructure.persistence.ProductJpaRepository;
import com.cafeteria.cafeteria_unifranz.application.dto.CategoryResponse;
import com.cafeteria.cafeteria_unifranz.application.dto.ProductResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import com.cafeteria.cafeteria_unifranz.application.dto.ProductAvailabilityResponse;
import com.cafeteria.cafeteria_unifranz.application.dto.ProductOptionResponse;

@Service
public class CatalogService {

    private final CategoryJpaRepository categories;
    private final ProductJpaRepository products;
    private final NotificadorTiempoReal notificador;

    public CatalogService(
        CategoryJpaRepository categories,
        ProductJpaRepository products,
        NotificadorTiempoReal notificador) {
    this.categories = categories;
    this.products = products;
    this.notificador = notificador;
}

    @Transactional(readOnly = true)
    public List<CategoryResponse> getCategories(String bloque) {
        boolean mostrarAlmuerzos = mostrarAlmuerzos(bloque);
        return categories.findAll(Sort.by(Sort.Direction.ASC, "name")).stream()
                .filter(category -> mostrarAlmuerzos || !esCategoriaAlmuerzo(category.getName()))
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> getProducts(String bloque) {
        boolean mostrarAlmuerzos = mostrarAlmuerzos(bloque);
        return products.findAll(Sort.by(Sort.Direction.ASC, "name")).stream()
                .filter(product -> mostrarAlmuerzos || !esAlmuerzo(product))
                .map(this::toResponse)
                .toList();
    }
    @Transactional
    public ProductAvailabilityResponse changeAvailability(Long id, boolean available, String modifiedBy) {
    ProductEntity product = products.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No se encontró el producto."));
    product.changeAvailability(available, modifiedBy);
    notificador.productosActualizados(id.intValue());
    return new ProductAvailabilityResponse(product.getId(), product.isAvailable());
    }

    private CategoryResponse toResponse(CategoryEntity category) {
        return new CategoryResponse(category.getId(), category.getName());
    }

    private ProductResponse toResponse(ProductEntity product) {
        return new ProductResponse(
                product.getId(),
                product.getName(),
                product.getDescription(),
                product.getPrice(),
                product.getImageUrl(),
                toResponse(product.getCategory()),
                product.isAvailable(),
                product.getStock(),
                product.getOptions().stream()
                        .filter(option -> option.isActive())
                        .map(option -> new ProductOptionResponse(
                                option.getId(),
                                option.getGroup(),
                                option.getName(),
                                option.getAdditionalPrice(),
                                option.isRequired()))
                        .toList());
    }

    private boolean mostrarAlmuerzos(String bloque) {
        if ("BLOQUE_A".equals(bloque)) return true;
        if ("BLOQUE_B".equals(bloque)) return false;
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selecciona un bloque válido.");
    }

    private boolean esAlmuerzo(ProductEntity product) {
        return product.isMenuDelDia() || esCategoriaAlmuerzo(product.getCategory().getName());
    }

    private boolean esCategoriaAlmuerzo(String nombre) {
        return nombre != null && nombre.toLowerCase(java.util.Locale.ROOT).startsWith("almuerzo");
    }
}