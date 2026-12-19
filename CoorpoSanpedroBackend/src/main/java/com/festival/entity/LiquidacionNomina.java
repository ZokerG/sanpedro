package com.festival.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Lo que se le paga a una persona en una nómina, con el detalle de horas y valores. */
@Entity
@Table(name = "liquidaciones_nomina")
@Getter
@Setter
@NoArgsConstructor
public class LiquidacionNomina {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "nomina_id", nullable = false)
    private Nomina nomina;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "personal_id", nullable = false)
    private Personal personal;

    @Enumerated(EnumType.STRING)
    @Column(name = "forma_pago", nullable = false, length = 10)
    private FormaPagoNomina formaPago;

    @Column(name = "valor_pago", nullable = false, precision = 15, scale = 0)
    private BigDecimal valorPago;

    @Column(name = "valor_hora_extra", precision = 15, scale = 0)
    private BigDecimal valorHoraExtra;

    @Column(name = "valor_hora", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorHora;

    @Column(name = "dias_periodo", nullable = false)
    private int diasPeriodo;

    @Column(name = "dias_trabajados", nullable = false)
    private int diasTrabajados;

    @Column(nullable = false)
    private int ausencias;

    /** Días que se pagan: con salario, el periodo menos las faltas sin justificar; por día u hora, los trabajados. */
    @Column(name = "dias_pagados")
    private Integer diasPagados;

    /** Sin turno asignado: se asumió lunes a sábado y la jornada diaria de ley para las extras. */
    @Column(name = "sin_turno")
    private Boolean sinTurno;

    /** Primera jornada de la persona si empezó a trabajar dentro del periodo (se cuenta desde ahí). */
    @Column(name = "inicio_labores")
    private java.time.LocalDate inicioLabores;

    /** Fechas de falta (separadas por coma) y cuáles están justificadas (se pagan). */
    @Column(columnDefinition = "TEXT")
    private String faltas;

    @Column(name = "faltas_justificadas", columnDefinition = "TEXT")
    private String faltasJustificadas;

    /** Fechas con registros de menos de 15 minutos (no cuentan como jornada). */
    @Column(name = "registros_cortos", columnDefinition = "TEXT")
    private String registrosCortos;

    // Minutos por tipo
    @Column(name = "min_ord_diu", nullable = false) private int minOrdDiu;
    @Column(name = "min_ord_noc", nullable = false) private int minOrdNoc;
    @Column(name = "min_ord_dom_diu", nullable = false) private int minOrdDomDiu;
    @Column(name = "min_ord_dom_noc", nullable = false) private int minOrdDomNoc;
    @Column(name = "min_ext_diu", nullable = false) private int minExtDiu;
    @Column(name = "min_ext_noc", nullable = false) private int minExtNoc;
    @Column(name = "min_ext_dom_diu", nullable = false) private int minExtDomDiu;
    @Column(name = "min_ext_dom_noc", nullable = false) private int minExtDomNoc;

    @Column(nullable = false, precision = 15, scale = 0) private BigDecimal basico;
    @Column(nullable = false, precision = 15, scale = 0) private BigDecimal recargos;
    @Column(nullable = false, precision = 15, scale = 0) private BigDecimal extras;
    @Column(nullable = false, precision = 15, scale = 0) private BigDecimal auxilio;
    @Column(nullable = false, precision = 15, scale = 0) private BigDecimal bonificaciones;
    @Column(nullable = false, precision = 15, scale = 0) private BigDecimal descuentos;
    @Column(nullable = false, precision = 15, scale = 0) private BigDecimal salud;
    @Column(nullable = false, precision = 15, scale = 0) private BigDecimal pension;
    @Column(nullable = false, precision = 15, scale = 0) private BigDecimal devengado;
    @Column(nullable = false, precision = 15, scale = 0) private BigDecimal deducciones;
    @Column(nullable = false, precision = 15, scale = 0) private BigDecimal neto;

    /** Jornadas del periodo, una por línea: fecha|entrada|salida|8 minutos separados por coma. */
    @Column(name = "detalle_dias", columnDefinition = "TEXT")
    private String detalleDias;

    @Column(name = "enviado_en")
    private LocalDateTime enviadoEn;

    @OneToMany(mappedBy = "liquidacion", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<NovedadNomina> novedades = new ArrayList<>();
}
