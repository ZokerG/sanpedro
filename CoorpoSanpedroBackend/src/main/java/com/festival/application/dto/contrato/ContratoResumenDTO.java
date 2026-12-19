package com.festival.application.dto.contrato;

import com.festival.entity.EtapaContrato;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Fila del tablero de contratos. */
public record ContratoResumenDTO(
        Long id,
        /** Orden de compra, o la solicitud del cliente si aún no hay orden. */
        String identificador,
        String numeroOrdenCompra,
        Long clienteId,
        String clienteNombre,
        String titulo,
        String referenciaCliente,
        String responsable,
        String plantaNombre,
        EtapaContrato etapa,
        LocalDate fechaSolicitud,
        LocalDateTime fechaEtapaActual,
        LocalDate fechaFinEstimada,
        long diasEnEtapa,
        /** Motivo de alerta (cotización sin respuesta, entrega vencida, sin facturar) o null. */
        String alerta,
        /** Último valor cotizado con IVA (null si aún no se cotiza). */
        java.math.BigDecimal valorTotal,
        /** Valor total de la orden de compra (null si aún no hay orden). */
        java.math.BigDecimal ordenTotal,
        java.math.BigDecimal facturaTotal
) {}
