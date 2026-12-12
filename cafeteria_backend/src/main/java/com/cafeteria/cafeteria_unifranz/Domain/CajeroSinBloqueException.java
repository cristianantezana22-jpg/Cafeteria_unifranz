package com.cafeteria.cafeteria_unifranz.domain;

public class CajeroSinBloqueException extends RuntimeException {

    public CajeroSinBloqueException() {
        super("Tu usuario de cajero no tiene un bloque asignado.");
    }
}
