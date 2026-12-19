package com.festival.application.dto.asistencia;

/** Totales por trabajador en un rango de fechas (base para nómina). */
public record ReporteAsistenciaDTO(
        Long personalId,
        String nombrePersonal,
        String documento,
        String plantaNombre,
        String areaNombre,
        int dias,
        int minutosTrabajados,
        int minutosExtra,
        int retardos,
        int minutosTarde,
        int pendientesRevision,
        int ausencias,
        java.util.Map<com.festival.entity.MotivoAusencia, Integer> ausenciasPorMotivo
) {}
