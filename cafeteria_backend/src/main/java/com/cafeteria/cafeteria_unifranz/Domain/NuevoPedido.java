package com.cafeteria.cafeteria_unifranz.domain;

import java.math.BigDecimal;
import java.util.List;

public record NuevoPedido(
        Integer usuarioId,
        String usuarioEmail,
        String origen,
        String modalidadServicio,
        String bloque,
        String metodoPago,
        String referenciaPago,
        List<Linea> lineas) {

    public BigDecimal total() {
        return lineas.stream().map(Linea::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public record Linea(
            Integer productoId,
            String nombre,
            int cantidad,
            BigDecimal precioUnitario,
            List<Opcion> opciones) {
        public BigDecimal subtotal() {
            return precioUnitario.multiply(BigDecimal.valueOf(cantidad));
        }
    }

    public record Opcion(Long id, String nombre, BigDecimal precioAdicional) {
    }
}