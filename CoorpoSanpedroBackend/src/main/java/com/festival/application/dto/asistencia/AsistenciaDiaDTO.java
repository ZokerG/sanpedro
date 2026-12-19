package com.festival.application.dto.asistencia;

import java.time.LocalDate;
import java.util.List;

/** Asistencia de un día (panel de administración). */
public record AsistenciaDiaDTO(
        LocalDate fecha,
        int presentes,
        int enDescanso,
        int finalizados,
        int llegaronTarde,
        int ausentes,
        int pendientesRevision,
        List<AsistenciaDTO> registros,
        /** Tenían turno y no marcaron (sin ausencia registrada). */
        List<AusenteDTO> listaAusentes,
        /** Ausencias registradas por la encargada, con su motivo. */
        List<AusenciaDTO> ausenciasRegistradas
) {}
