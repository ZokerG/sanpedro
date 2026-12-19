package com.festival.application.dto.asistencia;

import java.time.LocalTime;

public record AusenteDTO(
        Long personalId,
        String nombrePersonal,
        String documento,
        String plantaNombre,
        String areaNombre,
        String turnoNombre,
        LocalTime turnoHoraInicio
) {}
