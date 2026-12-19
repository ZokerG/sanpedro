package com.festival.application.service.correo;

/** El historyId guardado es demasiado viejo para Gmail (responde 404). */
public class HistorialVencidoException extends RuntimeException {
    public HistorialVencidoException() {
        super("El historial de Gmail ya no está disponible desde ese punto.");
    }
}
