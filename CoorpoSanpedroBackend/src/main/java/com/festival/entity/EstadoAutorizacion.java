package com.festival.entity;

public enum EstadoAutorizacion {
    /** El trabajador autorizó el tratamiento de sus datos biométricos. */
    AUTORIZADA,
    /** El trabajador no autorizó: su asistencia se registra sin verificación facial. */
    NO_AUTORIZADA,
    /** Autorizó y luego pidió eliminar sus datos (las fotos de referencia se borran). */
    REVOCADA
}
