package com.festival.application.dto.planta;

public record PlantaDTO(
        Long id,
        String nombre,
        String direccion,
        Double latitud,
        Double longitud,
        Integer radioMetros,
        boolean activa
) {}
