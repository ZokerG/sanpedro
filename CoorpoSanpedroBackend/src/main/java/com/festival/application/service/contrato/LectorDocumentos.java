package com.festival.application.service.contrato;

import com.festival.application.dto.contrato.LecturaDocumentoDTO;
import com.festival.application.service.correo.PlantaRef;
import com.festival.entity.TipoDocumentoContrato;

import java.util.List;
import java.util.Optional;

/** Lee los datos de una cotización u orden de compra en PDF (con IA). */
public interface LectorDocumentos {
    boolean configurado();

    Optional<LecturaDocumentoDTO> leer(TipoDocumentoContrato tipo, ArchivoAdjunto pdf, List<PlantaRef> plantas);
}
