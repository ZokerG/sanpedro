package com.festival.application.dto.contrato;

import com.festival.entity.EtapaContrato;
import com.festival.entity.TipoEventoContrato;

import java.time.LocalDateTime;

public record EventoContratoDTO(
        Long id,
        TipoEventoContrato tipo,
        String descripcion,
        EtapaContrato etapaAnterior,
        EtapaContrato etapaNueva,
        Long documentoId,
        String usuarioEmail,
        String usuarioNombre,
        LocalDateTime fecha
) {}
