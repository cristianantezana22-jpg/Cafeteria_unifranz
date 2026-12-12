package com.cafeteria.cafeteria_unifranz.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record PedidoClienteDetalle(
        Integer id,
        String ticket,
        EstadoPedido estado,
        String bloque,
        LocalDateTime creadoEn,
        BigDecimal total,
        List<Producto> productos) {

    public record Producto(
            String nombre,
            int cantidad,
            BigDecimal precioUnitario,
            BigDecimal subtotal,
            List<String> opciones) {
    }
}
