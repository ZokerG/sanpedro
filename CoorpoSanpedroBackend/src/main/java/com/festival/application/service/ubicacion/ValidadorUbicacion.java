package com.festival.application.service.ubicacion;

import com.festival.application.dto.ubicacion.ResultadoUbicacion;
import com.festival.application.dto.ubicacion.UbicacionCelular;
import com.festival.entity.EstadoUbicacion;
import com.festival.entity.Planta;

/**
 * Decide si una marcación se hizo en la planta.
 * <ul>
 *   <li>Fuera del radio (con GPS confiable) o ubicación simulada: se rechaza.</li>
 *   <li>Sin ubicación, precisión mala o planta sin coordenadas: se acepta con novedad para revisión.</li>
 * </ul>
 * La precisión del GPS se suma al radio como tolerancia, para no rechazar a quien está en el borde.
 */
public final class ValidadorUbicacion {

    /** Por encima de este error (en metros) la ubicación no se considera confiable. */
    public static final double PRECISION_MAXIMA_METROS = 100;
    public static final int RADIO_POR_DEFECTO = 150;
    private static final double RADIO_TIERRA_METROS = 6_371_000;

    private ValidadorUbicacion() {
    }

    public static ResultadoUbicacion validar(Planta planta, UbicacionCelular u) {
        if (u != null && u.esSimulada()) {
            throw new IllegalArgumentException(
                    "La ubicación del celular parece simulada. Desactiva las apps de ubicación falsa e intenta de nuevo.");
        }
        if (planta.getLatitud() == null || planta.getLongitud() == null) {
            return ResultadoUbicacion.noVerificada(null, "Planta sin ubicación configurada");
        }
        if (u == null || !u.tieneCoordenadas()) {
            return ResultadoUbicacion.noVerificada(null, "Sin ubicación del celular");
        }
        double distancia = distancia(planta.getLatitud(), planta.getLongitud(), u.latitud(), u.longitud());
        int distanciaRedondeada = (int) Math.round(distancia);
        double precision = u.precisionMetros() != null ? Math.max(0, u.precisionMetros()) : Double.MAX_VALUE;
        if (precision > PRECISION_MAXIMA_METROS) {
            String p = u.precisionMetros() != null ? Math.round(precision) + " m" : "desconocida";
            return ResultadoUbicacion.noVerificada(distanciaRedondeada, "Precisión del GPS insuficiente (" + p + ")");
        }
        int radio = planta.getRadioMetros() != null ? planta.getRadioMetros() : RADIO_POR_DEFECTO;
        if (distancia > radio + precision) {
            throw new IllegalArgumentException("Estás a " + distanciaRedondeada
                    + " m de la planta. Debes estar en la planta para marcar.");
        }
        return new ResultadoUbicacion(EstadoUbicacion.VERIFICADA, distanciaRedondeada, null);
    }

    /** Distancia en metros entre dos puntos (fórmula de haversine), redondeada. */
    public static int distanciaMetros(double lat1, double lon1, double lat2, double lon2) {
        return (int) Math.round(distancia(lat1, lon1, lat2, lon2));
    }

    private static double distancia(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * RADIO_TIERRA_METROS * Math.asin(Math.min(1, Math.sqrt(a)));
    }
}
