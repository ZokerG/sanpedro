package com.festival.infrastructure.security;

/** Demasiados intentos fallidos de inicio de sesión: se responde 429. */
public class DemasiadosIntentosException extends RuntimeException {
    public DemasiadosIntentosException() {
        super("Demasiados intentos fallidos. Espera unos minutos e inténtalo de nuevo.");
    }
}
