package com.cafeteria.cafeteria_unifranz.application.services;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.cafeteria.cafeteria_unifranz.application.dto.InventoryProductResponse;

@Service
public class InventoryService {

    private final JdbcClient jdbc;
    private final NotificadorTiempoReal notifier;

    public InventoryService(JdbcClient jdbc, NotificadorTiempoReal notifier) {
        this.jdbc = jdbc;
        this.notifier = notifier;
    }

    @Transactional
    public void decreaseForOrder(Integer orderId, Integer userId, Map<Long, Integer> quantities) {
        for (Map.Entry<Long, Integer> item : quantities.entrySet()) {
            StockChange change = jdbc.sql("""
                            UPDATE inventario
                            SET stock = stock - :quantity, actualizado_cuando = CURRENT_TIMESTAMP
                            WHERE producto_id = :product AND stock >= :quantity
                            RETURNING stock + :quantity AS previous_stock, stock AS new_stock
                            """)
                    .param("quantity", item.getValue())
                    .param("product", item.getKey())
                    .query((result, row) -> new StockChange(
                            result.getInt("previous_stock"),
                            result.getInt("new_stock")))
                    .optional()
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.CONFLICT,
                            "Stock insuficiente para el producto " + item.getKey() + "."));

            jdbc.sql("""
                            INSERT INTO movimientos_inventario
                                (producto_id, pedido_id, usuario_id, tipo, cantidad,
                                 stock_anterior, stock_nuevo, motivo)
                            VALUES (:product, :order, :user, 'VENTA', :quantity,
                                    :previous, :current, 'Pedido confirmado por QR')
                            """)
                    .param("product", item.getKey())
                    .param("order", orderId)
                    .param("user", userId)
                    .param("quantity", item.getValue())
                    .param("previous", change.previous())
                    .param("current", change.current())
                    .update();
            notifier.productosActualizados(item.getKey().intValue());
        }
    }

    @Transactional
    public InventoryProductResponse adjustStock(
            Long productId,
            int newStock,
            Integer userId,
            String reason) {
        int previousStock = jdbc.sql("""
                        SELECT stock FROM inventario
                        WHERE producto_id = :product
                        FOR UPDATE
                        """)
                .param("product", productId)
                .query(Integer.class)
                .optional()
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "No se encontró el inventario del producto."));

        jdbc.sql("""
                        UPDATE inventario
                        SET stock = :stock, actualizado_cuando = CURRENT_TIMESTAMP
                        WHERE producto_id = :product
                        """)
                .param("stock", newStock)
                .param("product", productId)
                .update();

        if (previousStock != newStock) {
            String type = newStock > previousStock ? "REPOSICION" : "AJUSTE";
            jdbc.sql("""
                            INSERT INTO movimientos_inventario
                                (producto_id, usuario_id, tipo, cantidad, stock_anterior, stock_nuevo, motivo)
                            VALUES (:product, :user, :type, :quantity, :previous, :current, :reason)
                            """)
                    .param("product", productId)
                    .param("user", userId)
                    .param("type", type)
                    .param("quantity", Math.abs(newStock - previousStock))
                    .param("previous", previousStock)
                    .param("current", newStock)
                    .param("reason", reason)
                    .update();
        }

        notifier.productosActualizados(productId.intValue());
        ProductState product = jdbc.sql("""
                        SELECT nombre, COALESCE(disponible, TRUE) AS enabled
                        FROM productos
                        WHERE id = :id
                        """)
                .param("id", productId)
                .query((result, row) -> new ProductState(
                        result.getString("nombre"),
                        result.getBoolean("enabled")))
                .single();
        return new InventoryProductResponse(
                productId, product.name(), newStock, product.enabled() && newStock > 0);
    }

    private record StockChange(int previous, int current) {
    }

    private record ProductState(String name, boolean enabled) {
    }
}
