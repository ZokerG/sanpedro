package com.festival.application.dto.asistencia;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record LectorRequestDTO(
        @NotBlank @Size(max = 100) String nombre,
        /** IP (o nombre) con la que el backend escucha el lector en la red local. */
        @NotBlank @Size(max = 100) String host,
        @NotNull Long plantaId,
        boolean activo
) {}
