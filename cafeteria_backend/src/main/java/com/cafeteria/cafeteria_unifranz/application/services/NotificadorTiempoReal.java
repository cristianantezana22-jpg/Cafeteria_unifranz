package com.cafeteria.cafeteria_unifranz.application.services;

public interface NotificadorTiempoReal {

    void pedidosActualizados(Integer pedidoId);

    void productosActualizados(Integer productoId);
}