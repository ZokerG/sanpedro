package com.festival.entity;

import java.util.Optional;

/**
 * Etapas de un contrato/servicio, en orden. Cada avance exige el documento que lo respalda.
 */
public enum EtapaContrato {
    SOLICITUD(null),
    COTIZACION(TipoDocumentoContrato.COTIZACION),
    EN_EJECUCION(TipoDocumentoContrato.ORDEN_COMPRA),
    FINALIZADO(TipoDocumentoContrato.ACTA_FINALIZACION),
    FACTURADO(TipoDocumentoContrato.FACTURA),
    CANCELADO(null);

    /** Documento que se debe subir para llegar a esta etapa. */
    private final TipoDocumentoContrato documentoRequerido;

    EtapaContrato(TipoDocumentoContrato documentoRequerido) {
        this.documentoRequerido = documentoRequerido;
    }

    public TipoDocumentoContrato getDocumentoRequerido() {
        return documentoRequerido;
    }

    public boolean esFinal() {
        return this == FACTURADO || this == CANCELADO;
    }

    /** Siguiente etapa del flujo normal (vacío si es final). */
    public Optional<EtapaContrato> siguiente() {
        return switch (this) {
            case SOLICITUD -> Optional.of(COTIZACION);
            case COTIZACION -> Optional.of(EN_EJECUCION);
            case EN_EJECUCION -> Optional.of(FINALIZADO);
            case FINALIZADO -> Optional.of(FACTURADO);
            case FACTURADO, CANCELADO -> Optional.empty();
        };
    }
}
