package com.cafeteria.cafeteria_unifranz.infrastructure.web.controllers;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.Transactional;

import jakarta.validation.Valid;

import com.cafeteria.cafeteria_unifranz.application.dto.MenuCategoryResponse;
import com.cafeteria.cafeteria_unifranz.application.dto.MenuProductRequest;
import com.cafeteria.cafeteria_unifranz.application.dto.MenuProductResponse;
import com.cafeteria.cafeteria_unifranz.application.dto.MenuProductPageResponse;
import com.cafeteria.cafeteria_unifranz.application.dto.ProductOptionResponse;
import com.cafeteria.cafeteria_unifranz.application.services.NotificadorTiempoReal;
import com.cafeteria.cafeteria_unifranz.application.services.AuditLogService;
import com.cafeteria.cafeteria_unifranz.application.services.ProductImageStorageService;
import com.cafeteria.cafeteria_unifranz.application.dto.AuthenticatedUser;
import org.springframework.security.core.annotation.AuthenticationPrincipal;

@RestController
@RequestMapping("/api/cajero/menu")
@PreAuthorize("hasAnyRole('CAJERO', 'ADMIN')")
public class CashierMenuController {

    private static final String SELECT_PRODUCTS = """
            SELECT p.id, p.nombre, COALESCE(p.descripcion, '') AS descripcion, p.precio, p.menu_del_dia,
                   COALESCE(p.disponible, TRUE) AND COALESCE(i.stock, 0) > 0 AS disponible,
                   COALESCE(i.stock, 0) AS stock, c.id AS categoria_id, c.nombre AS categoria,
                   COALESCE(p.imagen_url, '') AS imagen_url
            FROM productos p
            JOIN categorias c ON c.id = p.categoria_id
            LEFT JOIN inventario i ON i.producto_id = p.id
            """;

    private final JdbcClient jdbc;
    private final NotificadorTiempoReal notificador;
    private final ProductImageStorageService imageStorage;
    private final AuditLogService auditLog;
    private final int initialStock;

    public CashierMenuController(
            JdbcClient jdbc,
            NotificadorTiempoReal notificador,
            ProductImageStorageService imageStorage,
            AuditLogService auditLog,
            @Value("${app.menu.initial-stock:20}") int initialStock) {
        this.jdbc = jdbc;
        this.notificador = notificador;
        this.imageStorage = imageStorage;
        this.auditLog = auditLog;
        this.initialStock = initialStock;
    }

    @GetMapping("/products")
    public MenuProductPageResponse products(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "0") int categoryId) {
        if (page < 0 || categoryId < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El filtro del menú no es válido.");
        }
        String filters = """
                 WHERE (:search = '' OR p.nombre ILIKE :search
                        OR COALESCE(p.descripcion, '') ILIKE :search OR c.nombre ILIKE :search)
                   AND (:categoryId = 0 OR p.categoria_id = :categoryId)
                """;
        String normalizedSearch = search.trim();
        long totalElements = jdbc.sql("""
                        SELECT COUNT(*)
                        FROM productos p
                        JOIN categorias c ON c.id = p.categoria_id
                        """ + filters)
                .param("search", normalizedSearch.isEmpty() ? "" : "%" + normalizedSearch + "%")
                .param("categoryId", categoryId)
                .query(Long.class)
                .single();
        int totalPages = (int) ((totalElements + 4) / 5);
        List<MenuProductResponse> content = jdbc.sql(SELECT_PRODUCTS + filters
                        + " ORDER BY p.nombre ASC, p.id ASC LIMIT 5 OFFSET :offset")
                .param("search", normalizedSearch.isEmpty() ? "" : "%" + normalizedSearch + "%")
                .param("categoryId", categoryId)
                .param("offset", (long) page * 5)
                .query(this::mapProduct)
                .list();
        return new MenuProductPageResponse(content, page, 5, totalElements, totalPages);
    }

    @GetMapping("/categories")
    public List<MenuCategoryResponse> categories() {
        return jdbc.sql("""
                        SELECT c.id, c.nombre, COUNT(p.id) AS product_count
                        FROM categorias c
                        LEFT JOIN productos p ON p.categoria_id = c.id
                        WHERE EXISTS (
                            SELECT 1 FROM productos available_category_product
                            WHERE available_category_product.categoria_id = c.id
                        ) OR c.nombre IN ('GOLOSINAS', 'HELADOS')
                        GROUP BY c.id, c.nombre
                        ORDER BY c.nombre
                        """)
                .query((resultSet, rowNum) -> new MenuCategoryResponse(
                        resultSet.getInt("id"),
                        resultSet.getString("nombre"),
                        resultSet.getLong("product_count")))
                .list();
    }
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/products")
    @Transactional
    public MenuProductResponse create(
            @Valid @RequestPart("product") MenuProductRequest request,
            @RequestPart("image") MultipartFile image,
            @AuthenticationPrincipal AuthenticatedUser admin) {
        requireCategory(request.categoryId());
        String imageUrl = imageStorage.store(image);
        Integer id = jdbc.sql("""
                        INSERT INTO productos
                            (categoria_id, nombre, descripcion, precio, imagen_url, disponible, menu_del_dia)
                        VALUES (:categoryId, :name, :description, :price, :imageUrl, TRUE, :featured)
                        RETURNING id
                        """)
                .param("categoryId", request.categoryId())
                .param("name", request.name().trim())
                .param("description", request.description() == null ? "" : request.description().trim())
                .param("price", request.price())
                .param("imageUrl", imageUrl)
                .param("featured", request.featured())
                .query(Integer.class)
                .single();
        jdbc.sql("INSERT INTO inventario (producto_id, stock) VALUES (:id, :stock)")
                .param("id", id)
                .param("stock", initialStock)
                .update();
        if (initialStock > 0) {
            jdbc.sql("""
                            INSERT INTO movimientos_inventario
                                (producto_id, tipo, cantidad, stock_anterior, stock_nuevo, motivo)
                            VALUES (:id, 'REPOSICION', :quantity, 0, :stock, 'Stock inicial del producto')
                            """)
                    .param("id", id)
                    .param("quantity", initialStock)
                    .param("stock", initialStock)
                    .update();
        }
        notificador.productosActualizados(id);
        auditLog.record(admin.email(), "CREAR_PRODUCTO", "Producto " + id + " creado.");
        return product(id);
    }

    @PutMapping("/products/{id}")
    public MenuProductResponse update(
            @PathVariable Integer id,
            @Valid @RequestBody MenuProductRequest request,
            @AuthenticationPrincipal AuthenticatedUser admin) {
        requireCategory(request.categoryId());
        int updated = jdbc.sql("""
                        UPDATE productos
                        SET categoria_id = :categoryId, nombre = :name, descripcion = :description,
                            precio = :price, menu_del_dia = :featured
                        WHERE id = :id
                        """)
                .param("categoryId", request.categoryId())
                .param("name", request.name().trim())
                .param("description", request.description() == null ? "" : request.description().trim())
                .param("price", request.price())
                .param("featured", request.featured())
                .param("id", id)
                .update();
        if (updated == 0) throw notFound();
        notificador.productosActualizados(id);
        auditLog.record(admin.email(), "EDITAR_PRODUCTO", "Producto " + id + " actualizado.");
        return product(id);
    }
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/products/{id}")
    @Transactional
    public void delete(@PathVariable Integer id, @AuthenticationPrincipal AuthenticatedUser admin) {
        if (!productExists(id)) throw notFound();
        boolean usedByOrderOrMovement = jdbc.sql("""
                        SELECT EXISTS (
                            SELECT 1 FROM detalle_pedidos WHERE producto_id = :id
                        ) OR EXISTS (
                            SELECT 1 FROM movimientos_inventario WHERE producto_id = :id
                        )
                        """)
                .param("id", id)
                .query(Boolean.class)
                .single();
        if (usedByOrderOrMovement) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "No se puede eliminar un producto asociado a pedidos o movimientos de inventario.");
        }
        jdbc.sql("DELETE FROM opciones_producto WHERE producto_id = :id")
                .param("id", id)
                .update();
        jdbc.sql("DELETE FROM inventario WHERE producto_id = :id")
                .param("id", id)
                .update();
        jdbc.sql("DELETE FROM productos WHERE id = :id")
                .param("id", id)
                .update();
        auditLog.record(admin.email(), "ELIMINAR_PRODUCTO", "Producto " + id + " eliminado.");
    }

    private MenuProductResponse product(Integer id) {
        return jdbc.sql(SELECT_PRODUCTS + " WHERE p.id = :id")
                .param("id", id)
                .query(this::mapProduct)
                .optional()
                .orElseThrow(this::notFound);
    }

    private boolean productExists(Integer id) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM productos WHERE id = :id)")
                .param("id", id)
                .query(Boolean.class)
                .single();
    }

    private void requireCategory(Integer id) {
        boolean exists = jdbc.sql("SELECT EXISTS (SELECT 1 FROM categorias WHERE id = :id)")
                .param("id", id)
                .query(Boolean.class)
                .single();
        if (!exists) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "La categoría seleccionada no existe.");
        }
    }

    private MenuProductResponse mapProduct(ResultSet resultSet, int rowNum) throws SQLException {
        Integer id = resultSet.getInt("id");
        List<ProductOptionResponse> options = jdbc.sql("""
                        SELECT id, grupo, nombre, precio_adicional, requerido
                        FROM opciones_producto
                        WHERE producto_id = :product AND activo = TRUE
                        ORDER BY grupo, id
                        """)
                .param("product", id)
                .query((result, optionRow) -> new ProductOptionResponse(
                        result.getLong("id"),
                        result.getString("grupo"),
                        result.getString("nombre"),
                        result.getBigDecimal("precio_adicional"),
                        result.getBoolean("requerido")))
                .list();
        return new MenuProductResponse(
                id,
                resultSet.getString("nombre"),
                resultSet.getString("descripcion"),
                resultSet.getBigDecimal("precio"),
                resultSet.getString("categoria"),
                resultSet.getInt("categoria_id"),
                resultSet.getString("imagen_url"),
                resultSet.getBoolean("menu_del_dia"),
                resultSet.getBoolean("disponible"),
                resultSet.getInt("stock"),
                options);
    }

    private ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "No se encontró el producto.");
    }
}