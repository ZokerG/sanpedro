package com.festival.application.dto.planta;

public record AreaDTO(
        Long id,
        String nombre,
        Long plantaId,
        String plantaNombre,
        boolean activa
) {}
