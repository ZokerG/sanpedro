package com.festival.entity;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class EtapaContratoTest {

    @Test
    void flujoCompleto_enOrdenYConSuDocumento() {
        List<EtapaContrato> recorrido = new ArrayList<>();
        Optional<EtapaContrato> e = Optional.of(EtapaContrato.SOLICITUD);
        while (e.isPresent()) {
            recorrido.add(e.get());
            e = e.get().siguiente();
        }
        assertEquals(List.of(EtapaContrato.SOLICITUD, EtapaContrato.COTIZACION, EtapaContrato.EN_EJECUCION,
                EtapaContrato.FINALIZADO, EtapaContrato.FACTURADO), recorrido);

        assertEquals(TipoDocumentoContrato.COTIZACION, EtapaContrato.COTIZACION.getDocumentoRequerido());
        assertEquals(TipoDocumentoContrato.ORDEN_COMPRA, EtapaContrato.EN_EJECUCION.getDocumentoRequerido());
        assertEquals(TipoDocumentoContrato.ACTA_FINALIZACION, EtapaContrato.FINALIZADO.getDocumentoRequerido());
        assertEquals(TipoDocumentoContrato.FACTURA, EtapaContrato.FACTURADO.getDocumentoRequerido());
    }

    @Test
    void etapasFinales_noAvanzan() {
        assertTrue(EtapaContrato.FACTURADO.esFinal());
        assertTrue(EtapaContrato.CANCELADO.esFinal());
        assertTrue(EtapaContrato.CANCELADO.siguiente().isEmpty());
        assertFalse(EtapaContrato.EN_EJECUCION.esFinal());
    }
}
