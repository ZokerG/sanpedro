package com.festival.application.dto.finanzas;

import com.festival.entity.FormaPago;
import com.festival.entity.TipoEventoCompra;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record CompraDetalleDTO(
        CompraDTO compra,
        List<Soporte> soportes,
        List<Pago> pagos,
        List<Evento> eventos
) {
    public record Soporte(Long id, String nombre, String tipoContenido, String url, LocalDateTime subidoEn) {}

    public record Pago(Long id, LocalDate fecha, BigDecimal valor, FormaPago formaPago, String referencia,
                       String comprobanteUrl, String registradoPor, LocalDateTime registradoEn, boolean eliminado) {}

    public record Evento(TipoEventoCompra tipo, String detalle, String usuario, LocalDateTime fecha) {}
}
