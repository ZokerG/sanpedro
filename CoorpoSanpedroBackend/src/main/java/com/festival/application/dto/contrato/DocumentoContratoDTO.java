package com.festival.application.dto.contrato;

import com.festival.entity.TipoDocumentoContrato;

import java.time.LocalDateTime;

public record DocumentoContratoDTO(
        Long id,
        TipoDocumentoContrato tipo,
        int version,
        String numero,
        String nombreArchivo,
        Long tamanoBytes,
        String nota,
        String subidoPor,
        LocalDateTime subidoEn,
        /** Enlace temporal (60 min) para ver o descargar el archivo. */
        String url
) {}
