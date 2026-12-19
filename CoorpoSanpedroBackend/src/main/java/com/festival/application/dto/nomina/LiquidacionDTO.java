package com.festival.application.dto.nomina;

import com.festival.application.service.nomina.calculo.Minutos;
import com.festival.entity.FormaPagoNomina;
import com.festival.entity.NovedadNomina;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record LiquidacionDTO(Long id, Long personalId, String nombre, String documento, String cargo, String correo,
                             FormaPagoNomina formaPago, BigDecimal valorPago, BigDecimal valorHoraExtra, BigDecimal valorHora,
                             int diasPeriodo, int diasTrabajados, int ausencias, Minutos minutos,
                             BigDecimal basico, BigDecimal recargos, BigDecimal extras, BigDecimal auxilio,
                             BigDecimal bonificaciones, BigDecimal descuentos, BigDecimal salud, BigDecimal pension,
                             BigDecimal devengado, BigDecimal deducciones, BigDecimal neto,
                             List<Novedad> novedades, List<Dia> dias, LocalDateTime enviadoEn,
                             int diasPagados, boolean sinTurno, List<Falta> faltas, List<LocalDate> registrosCortos,
                             LocalDate inicioLabores) {

    public record Falta(LocalDate fecha, boolean justificada) {}

    public record Novedad(Long id, NovedadNomina.Tipo tipo, String concepto, BigDecimal valor) {}

    public record Dia(LocalDate fecha, LocalDateTime entrada, LocalDateTime salida, Minutos minutos) {}
}
