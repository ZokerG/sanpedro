package com.festival.application.dto.asistencia;

import java.time.LocalDateTime;
import java.time.LocalTime;

/** Trabajador de la planta de la encargada, con su estado de asistencia de hoy. */
public record TrabajadorPlantaDTO(
        Long personalId,
        String nombre,
        String documento,
        String areaNombre,
        String turnoNombre,
        LocalTime turnoHoraInicio,
        LocalTime turnoHoraFin,
        /** SIN_MARCAR, EN_TURNO, FINALIZADO o AUSENTE. */
        String estadoHoy,
        Long asistenciaId,
        LocalDateTime horaEntrada,
        LocalDateTime horaSalida,
        int minutosTarde,
        /** SIN_REGISTRO, REGISTRADO, NO_AUTORIZA o REVOCADO. */
        String biometria,
        int fotosReferencia,
        /** Si está AUSENTE: código del motivo y el detalle que escribió la encargada. */
        String motivoAusencia,
        String detalleAusencia
) {}
