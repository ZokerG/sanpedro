package com.festival.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Dinero recibido de un cliente por la factura de un contrato (admite abonos). Es un ingreso del balance. */
@Entity
@Table(name = "cobros_contrato")
@Getter
@Setter
@NoArgsConstructor
public class CobroContrato {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "contrato_id", nullable = false)
    private Contrato contrato;

    @Column(nullable = false)
    private LocalDate fecha;

    @Column(nullable = false, precision = 15, scale = 0)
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

    /** Anulado: deja de contar en ingresos, caja y saldo del contrato. */
    @Column(nullable = false)
    private boolean eliminado = false;
}
