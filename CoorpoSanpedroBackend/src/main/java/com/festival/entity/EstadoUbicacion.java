package com.festival.entity;

/** Resultado de validar la ubicación del celular de la encargada al marcar. */
public enum EstadoUbicacion {
    /** Estaba dentro del radio de la planta. */
    VERIFICADA,
    /** No se pudo comprobar (sin GPS, precisión mala o planta sin coordenadas): la revisa un administrativo. */
    NO_VERIFICADA
}
