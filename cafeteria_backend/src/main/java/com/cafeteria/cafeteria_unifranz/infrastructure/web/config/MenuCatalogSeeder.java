package com.cafeteria.cafeteria_unifranz.infrastructure.web.config;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
@Order(4)
public class MenuCatalogSeeder implements ApplicationRunner {

    private final JdbcClient jdbc;
    private final int initialStock;

    public MenuCatalogSeeder(
            JdbcClient jdbc,
            @Value("${app.menu.initial-stock:20}") int initialStock) {
        this.jdbc = jdbc;
        this.initialStock = initialStock;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (initialStock < 0) {
            throw new IllegalStateException("El stock inicial del menú no puede ser negativo.");
        }

        for (String category : List.of(
                "SÁNDWICHES", "HAMBURGUESAS", "OTROS", "PLATOS EXTRA",
                "DESAYUNOS", "BEBIDAS CALIENTES", "JUGOS", "GOLOSINAS", "HELADOS")) {
            jdbc.sql("INSERT INTO categorias (nombre) VALUES (:name) ON CONFLICT (nombre) DO NOTHING")
                    .param("name", category)
                    .update();
        }

        for (SeedProduct seed : products()) {
            Long categoryId = jdbc.sql("SELECT id FROM categorias WHERE nombre = :name")
                    .param("name", seed.category())
                    .query(Long.class)
                    .single();
            Long productId = jdbc.sql("""
                            INSERT INTO productos
                                (categoria_id, nombre, descripcion, precio, imagen_url, disponible, menu_del_dia)
                            VALUES (:category, :name, :description, :price, '', TRUE, FALSE)
                            ON CONFLICT (categoria_id, nombre) DO NOTHING
                            RETURNING id
                            """)
                    .param("category", categoryId)
                    .param("name", seed.name())
                    .param("description", seed.description())
                    .param("price", seed.price())
                    .query(Long.class)
                    .optional()
                    .orElseGet(() -> jdbc.sql("""
                                    SELECT id FROM productos
                                    WHERE categoria_id = :category AND nombre = :name
                                    """)
                            .param("category", categoryId)
                            .param("name", seed.name())
                            .query(Long.class)
                            .single());

            jdbc.sql("""
                            INSERT INTO inventario (producto_id, stock)
                            VALUES (:product, :stock)
                            ON CONFLICT (producto_id) DO NOTHING
                            RETURNING producto_id
                            """)
                    .param("product", productId)
                    .param("stock", initialStock)
                    .query(Long.class)
                    .optional()
                    .filter(ignored -> initialStock > 0)
                    .ifPresent(addedProductId -> jdbc.sql("""
                                INSERT INTO movimientos_inventario
                                    (producto_id, tipo, cantidad, stock_anterior, stock_nuevo, motivo)
                                VALUES (:product, 'REPOSICION', :quantity, 0, :stock, 'Stock inicial del catálogo')
                                """)
                            .param("product", addedProductId)
                            .param("quantity", initialStock)
                            .param("stock", initialStock)
                            .update());

            for (SeedOption option : seed.options()) {
                jdbc.sql("""
                                INSERT INTO opciones_producto
                                    (producto_id, grupo, nombre, precio_adicional, requerido, activo)
                                VALUES (:product, :group, :name, :price, :required, TRUE)
                                ON CONFLICT (producto_id, grupo, nombre) DO NOTHING
                                """)
                        .param("product", productId)
                        .param("group", option.group())
                        .param("name", option.name())
                        .param("price", option.price())
                        .param("required", option.required())
                        .update();
            }
        }
    }

    private List<SeedProduct> products() {
        return List.of(
                product("SÁNDWICHES", "Huevo", "", "5.50"),
                product("SÁNDWICHES", "Carnes frías", "", "6.00"),
                product("SÁNDWICHES", "Silpancho", "", "8.00"),
                product("SÁNDWICHES", "Palta", "", "7.50"),
                product("SÁNDWICHES", "Palta c/carnes frías", "", "10.00"),
                product("SÁNDWICHES", "Jamón y queso", "", "10.50"),
                product("SÁNDWICHES", "Pollo", "", "9.50"),
                product("SÁNDWICHES", "Choripán", "", "10.00"),
                product("SÁNDWICHES", "Choripán con papas", "", "16.00"),
                product("SÁNDWICHES", "Milanesa de pollo", "", "11.00"),
                product("SÁNDWICHES", "Milanesa de pollo con papas", "", "16.50"),
                product("SÁNDWICHES", "Lomito", "", "13.00"),
                product("SÁNDWICHES", "Lomito c/papas", "", "18.00"),
                product("HAMBURGUESAS", "Simple", "", "11.00"),
                product("HAMBURGUESAS", "Con papas fritas", "", "16.50"),
                product("HAMBURGUESAS", "Doble carne", "", "16.50"),
                product("HAMBURGUESAS", "Jamón y queso", "", "17.00"),
                product("HAMBURGUESAS", "Jamón, queso y papas", "", "23.00"),
                product("HAMBURGUESAS", "Criolla con papas", "", "20.00"),
                product("OTROS", "Mini pizza", "", "8.50"),
                product("OTROS", "Salchipapa", "", "17.00"),
                product("OTROS", "Salchiburguer", "", "24.00"),
                product("OTROS", "Salchimila", "", "24.00"),
                product("OTROS", "Salchiarroz", "", "22.00"),
                product("OTROS", "Salchipocas", "", "21.00"),
                product("OTROS", "Pipocas de pollo", "", "22.00"),
                product("OTROS", "Huevos revueltos", "", "9.50"),
                product("OTROS", "Omelete c/jamón, queso y papas", "", "16.00"),
                product("OTROS", "Omelete c/salchicha y papas", "", "16.50"),
                product("OTROS", "Omelete c/verduras y papas", "", "16.00"),
                product("PLATOS EXTRA", "Silpancho", "", "20.00"),
                product("PLATOS EXTRA", "Filete de pollo", "", "23.00"),
                product("PLATOS EXTRA", "Milanesa de pollo", "", "23.00"),
                product("PLATOS EXTRA", "Chuleta de res", "", "23.00"),
                product("PLATOS EXTRA", "Medio lomo", "", "24.00"),
                product("PLATOS EXTRA", "Chorizo", "", "25.00"),
                product("PLATOS EXTRA", "Hamburguesa", "", "26.00"),
                product("PLATOS EXTRA", "Milanesa napolitana", "", "28.00"),
                product("DESAYUNOS", "Paceño", "Café, pan y queso", "7.80"),
                product("DESAYUNOS", "Tradicional", "Café, pan, mantequilla y mermelada", "8.50"),
                product("DESAYUNOS", "Dulce", "Café, pan y dulce de leche", "8.50"),
                product("DESAYUNOS", "Cereal con leche", "", "10.00"),
                product("BEBIDAS CALIENTES", "Té", "", "3.50"),
                product("BEBIDAS CALIENTES", "Té con limón", "", "4.00"),
                productWithOptions("BEBIDAS CALIENTES", "Mates", "Coca, manzanilla, anís y trimate", "4.00",
                        requiredOptions("variedad", "Coca", "Manzanilla", "Anís", "Trimate")),
                productWithOptions("BEBIDAS CALIENTES", "Té de frutas", "Durazno, piña o manzana", "4.50",
                        requiredOptions("variedad", "Durazno", "Piña", "Manzana")),
                product("BEBIDAS CALIENTES", "Té de jengibre", "", "4.50"),
                product("BEBIDAS CALIENTES", "Café destilado", "", "4.00"),
                product("BEBIDAS CALIENTES", "Café destilado doble", "", "7.00"),
                product("BEBIDAS CALIENTES", "Café con leche", "", "6.50"),
                product("BEBIDAS CALIENTES", "Chocolate", "", "5.00"),
                product("BEBIDAS CALIENTES", "Chocolate con leche", "", "7.00"),
                product("BEBIDAS CALIENTES", "Sachet de azúcar", "", "1.00"),
                product("JUGOS", "Jugo del día", "", "5.00"),
                product("JUGOS", "Limonada", "", "5.50"),
                productWithOptions("JUGOS", "Limón con leche", "", "9.00", lactoseExtra()),
                product("JUGOS", "Zumo de naranja", "", "6.50"),
                product("JUGOS", "Papaya con agua", "", "7.00"),
                productWithOptions("JUGOS", "Papaya con leche", "", "9.00", lactoseExtra()),
                product("JUGOS", "Piña con agua", "", "8.00"),
                productWithOptions("JUGOS", "Plátano con leche", "", "8.00", lactoseExtra()),
                product("JUGOS", "Frutilla con agua", "", "9.00"),
                productWithOptions("JUGOS", "Frutilla con leche", "", "11.00", lactoseExtra()),
                product("JUGOS", "Durazno con agua", "", "9.00"),
                productWithOptions("JUGOS", "Durazno con leche", "", "11.00", lactoseExtra()),
                product("JUGOS", "Adelgazante", "Piña, limón y apio", "11.00"),
                productWithOptions("JUGOS", "Energético", "Plátano, avena, ajonjolí, chía y leche",
                        "11.50", lactoseExtra()),
                productWithOptions("JUGOS", "Proteico", "Plátano, huevo, avena, ajonjolí y leche",
                        "13.00", lactoseExtra()));
    }

    private SeedProduct product(String category, String name, String description, String price) {
        return productWithOptions(category, name, description, price, List.of());
    }

    private SeedProduct productWithOptions(
            String category,
            String name,
            String description,
            String price,
            List<SeedOption> options) {
        return new SeedProduct(category, name, description, new BigDecimal(price), options);
    }

    private List<SeedOption> requiredOptions(String group, String... names) {
        return java.util.Arrays.stream(names)
                .map(name -> new SeedOption(group, name, BigDecimal.ZERO, true))
                .toList();
    }

    private List<SeedOption> lactoseExtra() {
        return List.of(new SeedOption(
                "extras", "Con leche deslactosada", new BigDecimal("1.00"), false));
    }

    private record SeedProduct(
            String category,
            String name,
            String description,
            BigDecimal price,
            List<SeedOption> options) {
    }

    private record SeedOption(
            String group,
            String name,
            BigDecimal price,
            boolean required) {
    }
}
