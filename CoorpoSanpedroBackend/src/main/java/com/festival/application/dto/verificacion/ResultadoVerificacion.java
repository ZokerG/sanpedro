package com.festival.application.dto.verificacion;

import com.festival.entity.EstadoVerificacion;

/** Resultado de verificar la foto en el momento de marcar. */
public record ResultadoVerificacion(EstadoVerificacion estado, Double similitud, String motivo) {
    public static ResultadoVerificacion pendiente() {
        return new ResultadoVerificacion(EstadoVerificacion.PENDIENTE, null, null);
    }
}
