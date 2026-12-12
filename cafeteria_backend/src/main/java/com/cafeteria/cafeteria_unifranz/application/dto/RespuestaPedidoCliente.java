package com.cafeteria.cafeteria_unifranz.application.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record RespuestaPedidoCliente(
        Integer id,
        String ticket,
        String estado,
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
