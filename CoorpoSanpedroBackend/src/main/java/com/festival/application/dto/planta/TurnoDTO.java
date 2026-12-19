package com.festival.application.dto.planta;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

public record TurnoDTO(
        Long id,
        String nombre,
        LocalTime horaInicio,
        LocalTime horaFin,
        Integer toleranciaMinutos,
        boolean nocturno,
        List<DayOfWeek> diasLaborales,
        Long plantaId,
        String plantaNombre,
        boolean activo
) {}
