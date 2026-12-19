package com.festival.application.dto.contrato;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Datos leídos de una cotización u orden de compra en PDF, para prellenar el formulario.
 * No se guarda nada: la persona revisa y confirma. leido=false si no se pudo leer (sin IA, PDF escaneado, error).
 */
public record LecturaDocumentoDTO(
        boolean leido,
        String numero,
        LocalDate fecha,
        LocalDate fechaEntrega,
        String sitioEntrega,
        Long plantaId,
        String plantaNombre,
        String solicitadoPor,
        String comprador,
        String centroCosto,
        String referenciaCliente,
        BigDecimal subtotal,
        BigDecimal ivaPorcentaje,
        BigDecimal total
) {
    public static LecturaDocumentoDTO sinLectura() {
        return new LecturaDocumentoDTO(false, null, null, null, null, null, null, null, null, null, null, null, null, null);
    }
}
