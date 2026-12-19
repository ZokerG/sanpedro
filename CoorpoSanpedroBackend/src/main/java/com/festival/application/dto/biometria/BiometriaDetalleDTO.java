package com.festival.application.dto.biometria;

import java.time.LocalDateTime;
import java.util.List;

/** Registro facial de un trabajador (panel de administración). */
public record BiometriaDetalleDTO(
        Long personalId,
        String nombrePersonal,
        /** SIN_REGISTRO, REGISTRADO, NO_AUTORIZA o REVOCADO. */
        String estado,
        LocalDateTime fechaAutorizacion,
        String registradaPor,
        String textoVersion,
        String firmaUrl,
        String observacion,
        String revocadaPor,
        LocalDateTime fechaRevocacion,
        List<FotoReferenciaDTO> fotos
) {}
