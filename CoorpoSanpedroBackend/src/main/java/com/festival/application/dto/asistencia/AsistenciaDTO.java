package com.festival.application.dto.asistencia;

import com.festival.entity.EstadoAsistencia;
import com.festival.entity.EstadoUbicacion;
import com.festival.entity.EstadoVerificacion;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record AsistenciaDTO(
        Long id,
        Long personalId,
        String nombrePersonal,
        String documento,
        String plantaNombre,
        String areaNombre,
        String turnoNombre,
        LocalDate fecha,
        EstadoAsistencia estado,
        LocalDateTime horaEntrada,
        LocalDateTime horaSalida,
        LocalDateTime inicioProgramado,
        LocalDateTime finProgramado,
        int minutosDescanso,
        int minutosTarde,
        int minutosTrabajados,
        int minutosExtra,
        /** Enlaces temporales (60 min) a las fotos de entrada y salida. */
        String fotoEntradaUrl,
        String fotoSalidaUrl,
        String entradaRegistradaPor,
        String salidaRegistradaPor,
        boolean cierreAutomatico,
        boolean corregida,
        String notaCorreccion,
        /** Verificación facial de cada foto; null si la marcación es anterior a la verificación. */
        EstadoVerificacion verificacionEntrada,
        EstadoVerificacion verificacionSalida,
        /** Validación de la ubicación de cada marcación; null si es anterior a la validación. */
        EstadoUbicacion ubicacionEntrada,
        EstadoUbicacion ubicacionSalida
) {}
