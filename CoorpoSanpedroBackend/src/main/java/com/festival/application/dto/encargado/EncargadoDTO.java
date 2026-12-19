package com.festival.application.dto.encargado;

import java.util.List;

public record EncargadoDTO(
        Long id,
        String nombre,
        String apellido,
        String email,
        List<PlantaResumenDTO> plantas,
        boolean activo
) {}
