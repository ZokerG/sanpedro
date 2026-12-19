package com.festival.application.dto.planta;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record AreaRequestDTO(
        @NotBlank(message = "El nombre del área es obligatorio")
        String nombre,
        @NotNull(message = "La planta es obligatoria")
        Long plantaId
) {}
