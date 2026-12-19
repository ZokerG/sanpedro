package com.festival.application.dto.finanzas;

import com.festival.entity.EstadoCompra;
import com.festival.entity.FormaPago;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record CompraDTO(
        Long id,
        LocalDate fechaCompra,
        Long proveedorId,
        String proveedorNombre,
        Long plantaId,
        String plantaNombre,
        Long categoriaId,
        String categoriaNombre,
        String descripcion,
        String numeroFactura,
        BigDecimal subtotal,
        BigDecimal iva,
        BigDecimal total,
        /** null con varias tarifas o en compras anteriores. */
        BigDecimal ivaPorcentaje,
        List<TramoIvaDTO> tramosIva,
        BigDecimal retencionPorcentaje,
        BigDecimal retencion,
        /** Total menos retención: lo que se le paga al proveedor. */
        BigDecimal totalAPagar,
        BigDecimal pagado,
        BigDecimal saldo,
        LocalDate fechaVencimiento,
        FormaPago formaPago,
        EstadoCompra estado,
        /** PENDIENTE, ABONADA o PAGADA. */
        String estadoPago,
        boolean vencida,
        String motivoRechazo,
        String registradaPor,
        String aprobadaPor,
        LocalDateTime aprobadaEn,
        LocalDateTime creadaEn
) {}
