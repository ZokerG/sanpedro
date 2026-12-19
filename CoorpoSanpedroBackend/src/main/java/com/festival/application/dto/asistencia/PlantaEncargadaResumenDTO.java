package com.festival.application.dto.asistencia;

/** Planta a cargo de la encargada, para la pantalla "Mis plantas" de la app. */
public record PlantaEncargadaResumenDTO(
        Long id,
        String nombre,
        String direccion,
        Double latitud,
        Double longitud,
        Integer radioMetros,
        long trabajadores,
        long enTurno
) {}
