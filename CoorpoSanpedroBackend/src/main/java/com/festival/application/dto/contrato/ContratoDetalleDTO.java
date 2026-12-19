package com.festival.application.dto.contrato;

import com.festival.entity.EtapaContrato;
import com.festival.entity.TipoDocumentoContrato;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record ContratoDetalleDTO(
        Long id,
        String identificador,
        ClienteDTO cliente,
        String referenciaCliente,
        String titulo,
        String descripcion,
        String responsable,
        EtapaContrato etapa,
        LocalDate fechaSolicitud,
        LocalDateTime fechaEtapaActual,
        LocalDate fechaFinEstimada,
        Long plantaId,
        String plantaNombre,
        // Orden de compra
        String numeroOrdenCompra,
        LocalDate fechaOrden,
        String sitioEntrega,
        String solicitadoPor,
        String comprador,
        String centroCosto,
        // Valor cotizado (null hasta pasar a cotización)
        BigDecimal valorSubtotal,
        BigDecimal ivaPorcentaje,
        BigDecimal valorIva,
        BigDecimal valorTotal,
        // Valor de la orden de compra (null hasta pasar a ejecución)
        BigDecimal ordenSubtotal,
        BigDecimal ordenIvaPorcentaje,
        BigDecimal ordenIva,
        BigDecimal ordenTotal,
        BigDecimal facturaSubtotal,
        BigDecimal facturaIvaPorcentaje,
        BigDecimal facturaIva,
        BigDecimal facturaTotal,
        java.time.LocalDate facturaVence,
        // Cierre
        String motivoCancelacion,
        String creadoPor,
        /** Enlace al correo de Gmail del que se creó (null si se registró a mano). */
        String enlaceCorreo,
        /** Siguiente etapa y documento que exige (null si ya es final). */
        EtapaContrato siguienteEtapa,
        TipoDocumentoContrato documentoParaAvanzar,
        List<DocumentoContratoDTO> documentos,
        List<EventoContratoDTO> eventos
) {}
