package com.cafeteria.cafeteria_unifranz.domain;

public class PedidoNoEncontradoException extends RuntimeException {

    public PedidoNoEncontradoException() {
        super("El pedido no existe.");
    }
}
