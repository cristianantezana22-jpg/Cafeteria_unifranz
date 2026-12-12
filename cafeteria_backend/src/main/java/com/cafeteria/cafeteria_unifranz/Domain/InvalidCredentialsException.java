package com.cafeteria.cafeteria_unifranz.domain;

public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        super("Correo o contraseña incorrectos.");
    }
}
