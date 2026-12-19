package com.festival.application.dto.contrato;

import com.festival.entity.EtapaContrato;

import java.util.List;
import java.util.Map;

public record ContratosTableroDTO(
        Map<EtapaContrato, Long> porEtapa,
        long finalizadosEsteMes,
        long conAlerta,
        List<ContratoResumenDTO> contratos
) {}
