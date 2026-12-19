package com.festival.application.dto.nomina;

import com.festival.entity.FormaPagoNomina;

import java.math.BigDecimal;

/** Forma de pago de un trabajador (Nómina → Salarios). */
public record PagoTrabajadorDTO(Long personalId, String nombre, String documento, String cargo, String planta,
                                String tipoPersonal, FormaPagoNomina formaPago, BigDecimal valorPago,
                                BigDecimal valorHoraExtra) {}
