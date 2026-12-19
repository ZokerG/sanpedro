package com.festival.application.dto.finanzas;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Contrato facturado con saldo pendiente de cobro. */
public record PorCobrarDTO(Long contratoId, String numeroOrden, String titulo, String cliente, BigDecimal facturado,
                           BigDecimal cobrado, BigDecimal saldo, LocalDate vence, boolean vencido) {}
