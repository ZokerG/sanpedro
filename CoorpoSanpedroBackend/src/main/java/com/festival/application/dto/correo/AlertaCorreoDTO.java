package com.festival.application.dto.correo;

import com.festival.application.service.correo.AdjuntoInfo;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record AlertaCorreoDTO(
        Long id,
        Long clienteId,
        String clienteNombre,
        String remitente,
        String asunto,
        Instant fecha,
        String extracto,
        List<AdjuntoInfo> adjuntos,
        String referencia,
        String motivo,
        Long contratoId,
        String contratoIdentificador,
        String estado,
        String intencion,
        Double confianza,
        Double urgencia,
        boolean requiereRevision,
        Map<String, Object> prellenado,
        String enlaceGmail
) {}
