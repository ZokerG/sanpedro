package com.festival.application.dto.asistencia;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;

/** Corrección manual de un turno por parte de un administrador. */
public record CorreccionAsistenciaDTO(
        @NotNull(message = "La hora de entrada es obligatoria")
        LocalDateTime horaEntrada,
        @NotNull(message = "La hora de salida es obligatoria")
        LocalDateTime horaSalida,
        @Min(value = 0, message = "Los minutos de descanso no pueden ser negativos")
        Integer minutosDescanso,
        @NotBlank(message = "Indica el motivo de la corrección")
        String nota
) {}
