package com.festival.application.dto.nomina;

import com.festival.entity.FormaPagoNomina;

import java.math.BigDecimal;

/** formaPago null = quitarle la forma de pago (deja de entrar a la nómina). */
public record PagoTrabajadorRequestDTO(FormaPagoNomina formaPago, BigDecimal valorPago, BigDecimal valorHoraExtra) {}
