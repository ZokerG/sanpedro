package com.festival.entity;

/** Qué se hizo con una huella recibida del lector biométrico. */
public enum ResultadoMarcacionLector {
    ENTRADA,
    SALIDA,
    /** Segunda huella en menos de 5 minutos: no cambia la asistencia. */
    REPETIDA,
    /** Hora anterior a la última marcación del trabajador (llegó tarde): para revisión. */
    FUERA_DE_ORDEN,
    /** La cédula no corresponde a ningún trabajador. */
    NO_RECONOCIDA,
    /** El lector no está registrado o está inactivo. */
    LECTOR_NO_REGISTRADO
}
