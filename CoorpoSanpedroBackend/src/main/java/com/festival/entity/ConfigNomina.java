package com.festival.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalTime;

/**
 * Valores de ley para la nómina (una sola fila, id 1). Los valores iniciales son los vigentes en dic. 2026:
 * jornada 42 h (Ley 2101), noche desde las 19:00 y dominical 90 % (Ley 2466), SMMLV y auxilio 2026.
 */
@Entity
@Table(name = "config_nomina")
@Getter
@Setter
@NoArgsConstructor
public class ConfigNomina extends BaseEntity {

    public static final long ID = 1L;

    @Id
    private Long id = ID;

    @Column(name = "jornada_semanal", nullable = false)
    private Integer jornadaSemanal = 42;

    @Column(name = "salario_minimo", nullable = false, precision = 15, scale = 0)
    private BigDecimal salarioMinimo = new BigDecimal("1750905");

    @Column(name = "auxilio_transporte", nullable = false, precision = 15, scale = 0)
    private BigDecimal auxilioTransporte = new BigDecimal("249095");

    @Column(name = "recargo_nocturno", nullable = false, precision = 5, scale = 2)
    private BigDecimal recargoNocturno = new BigDecimal("35");

    @Column(name = "extra_diurna", nullable = false, precision = 5, scale = 2)
    private BigDecimal extraDiurna = new BigDecimal("25");

    @Column(name = "extra_nocturna", nullable = false, precision = 5, scale = 2)
    private BigDecimal extraNocturna = new BigDecimal("75");

    @Column(name = "recargo_dominical", nullable = false, precision = 5, scale = 2)
    private BigDecimal recargoDominical = new BigDecimal("90");

    @Column(name = "salud_empleado", nullable = false, precision = 5, scale = 2)
    private BigDecimal salud = new BigDecimal("4");

    @Column(name = "pension_empleado", nullable = false, precision = 5, scale = 2)
    private BigDecimal pension = new BigDecimal("4");

    @Column(name = "inicio_noche", nullable = false)
    private LocalTime inicioNoche = LocalTime.of(19, 0);

    @Column(name = "fin_noche", nullable = false)
    private LocalTime finNoche = LocalTime.of(6, 0);
}
