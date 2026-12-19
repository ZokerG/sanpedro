package com.festival.application.dto.planta;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Set;

public record TurnoRequestDTO(
        @NotBlank(message = "El nombre del turno es obligatorio")
        String nombre,
        @NotNull(message = "La hora de inicio es obligatoria")
        LocalTime horaInicio,
        @NotNull(message = "La hora de fin es obligatoria")
        LocalTime horaFin,
        @Min(value = 0, message = "La tolerancia no puede ser negativa")
        @Max(value = 120, message = "La tolerancia máxima es 120 minutos")
        Integer toleranciaMinutos,
        @NotNull(message = "La planta es obligatoria")
        Long plantaId,
        @NotEmpty(message = "Selecciona al menos un día laboral")
        Set<DayOfWeek> diasLaborales
) {}
