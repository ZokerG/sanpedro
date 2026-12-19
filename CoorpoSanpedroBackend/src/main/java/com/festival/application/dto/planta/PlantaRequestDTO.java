package com.festival.application.dto.planta;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record PlantaRequestDTO(
        @NotBlank(message = "El nombre de la planta es obligatorio")
        String nombre,
        String direccion,
        Double latitud,
        Double longitud,
        @Min(value = 20, message = "El radio mínimo es 20 metros")
        @Max(value = 5000, message = "El radio máximo es 5000 metros")
        Integer radioMetros
) {}
