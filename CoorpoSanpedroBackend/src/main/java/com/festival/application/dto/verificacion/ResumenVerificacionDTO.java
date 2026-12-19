package com.festival.application.dto.verificacion;

public record ResumenVerificacionDTO(
        /** false mientras no se configure AWS Rekognition: las marcaciones se acumulan como pendientes. */
        boolean habilitada,
        double umbral,
        long pendientes,
        long enRevision,
        long sinBiometria,
        /** Marcaciones con la ubicación sin verificar, sin revisar todavía. */
        long ubicacionNoVerificada
) {}
