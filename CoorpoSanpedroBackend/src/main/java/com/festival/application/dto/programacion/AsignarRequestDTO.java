package com.festival.application.dto.programacion;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/** Asignar un trabajador a una planta (y turno) en una o varias fechas. Sin turno se usa el sugerido. */
public record AsignarRequestDTO(
        @NotNull Long personalId,
        @NotEmpty List<LocalDate> fechas,
        @NotNull Long plantaId,
        Long turnoId,
        @Size(max = 300) String nota) {}
