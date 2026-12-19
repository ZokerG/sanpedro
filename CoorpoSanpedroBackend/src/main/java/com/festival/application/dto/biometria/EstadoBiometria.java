package com.festival.application.dto.biometria;

/** Resumen del registro facial de un trabajador (para listas). */
public record EstadoBiometria(
        /** SIN_REGISTRO, REGISTRADO, NO_AUTORIZA o REVOCADO. */
        String estado,
        int fotosReferencia
) {
    public static final EstadoBiometria SIN_REGISTRO = new EstadoBiometria("SIN_REGISTRO", 0);
}
