package com.festival.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/** Bonificación (no salarial) o descuento agregado a mano en una liquidación en borrador. */
@Entity
@Table(name = "novedades_nomina")
@Getter
@Setter
@NoArgsConstructor
public class NovedadNomina {

    public enum Tipo { BONIFICACION, DESCUENTO }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "liquidacion_id", nullable = false)
    private LiquidacionNomina liquidacion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private Tipo tipo;

    @Column(nullable = false, length = 150)
    private String concepto;

    @Column(nullable = false, precision = 15, scale = 0)
    private BigDecimal valor;
}
