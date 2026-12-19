package com.festival.application.service.correo;

/** Google ya no acepta el permiso (revocado, contraseña cambiada o token vencido). */
public class PermisoRevocadoException extends RuntimeException {
    public PermisoRevocadoException() {
        super("Google revocó el permiso de lectura del correo.");
    }
}
