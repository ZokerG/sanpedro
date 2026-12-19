package com.festival.application.service.contrato;

import com.festival.application.dto.contrato.LecturaDocumentoDTO;
import com.festival.application.service.correo.PlantaRef;
import com.festival.entity.TipoDocumentoContrato;
import com.festival.infrastructure.persistence.repository.PlantaRepository;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Locale;

/** Prellenado del formulario al anexar la cotización o la orden de compra. No modifica el contrato. */
@Service
public class LecturaDocumentoService {

    static final long MAX_BYTES = 10L * 1024 * 1024;

    private final LectorDocumentos lector;
    private final PlantaRepository plantas;

    public LecturaDocumentoService(LectorDocumentos lector, PlantaRepository plantas) {
        this.lector = lector;
        this.plantas = plantas;
    }

    public LecturaDocumentoDTO leer(TipoDocumentoContrato tipo, MultipartFile archivo) {
        if (tipo != TipoDocumentoContrato.COTIZACION && tipo != TipoDocumentoContrato.ORDEN_COMPRA) {
            throw new IllegalArgumentException("Solo se leen cotizaciones y órdenes de compra.");
        }
        String nombre = archivo == null || archivo.getOriginalFilename() == null ? "" : archivo.getOriginalFilename();
        if (archivo == null || archivo.isEmpty() || archivo.getSize() > MAX_BYTES
                || !nombre.toLowerCase(Locale.ROOT).endsWith(".pdf") || !lector.configurado()) {
            return LecturaDocumentoDTO.sinLectura();
        }
        try {
            ArchivoAdjunto pdf = new ArchivoAdjunto(nombre, "application/pdf", archivo.getBytes());
            return lector.leer(tipo, pdf, plantas.findByActivaTrueOrderByNombreAsc().stream()
                            .map(p -> new PlantaRef(p.getId(), p.getNombre(), p.getDireccion())).toList())
                    .orElse(LecturaDocumentoDTO.sinLectura());
        } catch (IOException e) {
            return LecturaDocumentoDTO.sinLectura();
        }
    }
}
