package com.festival.application.dto.asistencia;

import java.time.LocalDate;
import java.util.List;

/** Lo que ve la encargada al abrir la app: su planta y su gente. */
public record PlantaEncargadaDTO(
        Long plantaId,
        String plantaNombre,
        LocalDate fecha,
        int total,
        int sinMarcar,
        int enTurno,
        int finalizados,
        int ausentes,
        List<TrabajadorPlantaDTO> trabajadores
) {}
