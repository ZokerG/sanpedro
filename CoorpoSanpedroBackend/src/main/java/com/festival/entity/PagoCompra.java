package com.festival.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Pago o abono a una compra. Al eliminarlo queda marcado (no se borra) para el historial. */
@Entity
@Table(name = "compras_pagos")
@Getter
@Setter
@NoArgsConstructor
public class PagoCompra {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "compra_id", nullable = false)
    private Compra compra;

    @Column(nullable = false)
    private LocalDate fecha;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal valor;

    @Enumerated(EnumType.STRING)
    @Column(name = "forma_pago", nullable = false, length = 20)
    private FormaPago formaPago;

    @Column(length = 80)
    private String referencia;

    @Column(name = "comprobante_ruta", length = 500)
    private String comprobanteRuta;

    @Column(name = "registrado_por", length = 150)
    private String registradoPor;

    @Column(name = "registrado_en", nullable = false)
    private LocalDateTime registradoEn;

    @Column(nullable = false)
    private boolean eliminado = false;
}
