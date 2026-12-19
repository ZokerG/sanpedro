package com.festival.application.dto.configuracion;

/** Marca pública (la usa el login antes de autenticar). Nunca agregar aquí datos de identificación. */
public record MarcaDTO(String nombreComercial, String colorPrimario, String colorBarra, Long logoVersion) {}
