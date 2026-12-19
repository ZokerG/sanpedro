package com.festival.application.dto.ubicacion;

import com.festival.entity.EstadoUbicacion;

/** Resultado de validar la ubicación: estado, distancia a la planta (si se pudo medir) y motivo de la novedad. */
public record ResultadoUbicacion(EstadoUbicacion estado, Integer distanciaMetros, String motivo) {

    public static ResultadoUbicacion noVerificada(Integer distanciaMetros, String motivo) {
        return new ResultadoUbicacion(EstadoUbicacion.NO_VERIFICADA, distanciaMetros, motivo);
    }
}
