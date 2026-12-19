package com.festival.application.dto.contrato;

import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

/** Datos de la orden de compra del cliente (al pasar a ejecución o al editar). */
public record DatosOrdenCompraDTO(
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaOrden,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaEntrega,
        String sitioEntrega,
        Long plantaId,
        String solicitadoPor,
        String comprador,
        String centroCosto
) {}
