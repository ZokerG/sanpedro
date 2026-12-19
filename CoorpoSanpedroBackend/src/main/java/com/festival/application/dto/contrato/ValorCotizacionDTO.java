package com.festival.application.dto.contrato;

import java.math.BigDecimal;

/** Precio de la cotización: valor antes de IVA y % de IVA (19, 5 o 0). El IVA y el total los calcula el servidor. */
public record ValorCotizacionDTO(BigDecimal subtotal, BigDecimal ivaPorcentaje) {}
