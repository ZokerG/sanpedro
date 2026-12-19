package com.festival.application.dto.ubicacion;

/** Ubicación del celular de la encargada al tomar la foto. Todos los campos son opcionales. */
public record UbicacionCelular(Double latitud, Double longitud, Double precisionMetros, Boolean simulada) {

    public boolean tieneCoordenadas() {
        return latitud != null && longitud != null;
    }

    public boolean esSimulada() {
        return Boolean.TRUE.equals(simulada);
    }
}
