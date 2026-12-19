package com.festival.entity;

/** Resultado de comparar la foto de una marcación con el registro facial del trabajador. */
public enum EstadoVerificacion {
    /** Aún no se ha comparado (o la verificación automática está apagada). */
    PENDIENTE,
    /** La similitud superó el umbral: es la misma persona. */
    VERIFICADA,
    /** No coincidió o no se pudo comparar: un administrador debe revisarla. */
    REVISION,
    /** El trabajador no tiene registro facial vigente (no autorizó o se eliminó): no se compara. */
    SIN_BIOMETRIA,
    /** Revisada por un administrador y aceptada. */
    APROBADA,
    /** Revisada por un administrador y rechazada (la foto no corresponde al trabajador). */
    RECHAZADA
}
