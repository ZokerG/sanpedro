package com.festival.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Nómina de un periodo (quincena o libre), de una planta o de toda la empresa. */
@Entity
@Table(name = "nominas")
@Getter
@Setter
@NoArgsConstructor
public class Nomina {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private LocalDate desde;

    @Column(nullable = false)
    private LocalDate hasta;

    /** Null = todas las plantas. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "planta_id")
    private Planta planta;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoNomina estado = EstadoNomina.BORRADOR;

    @Column(name = "total_devengado", nullable = false, precision = 15, scale = 0)
    private BigDecimal totalDevengado = BigDecimal.ZERO;

    @Column(name = "total_deducciones", nullable = false, precision = 15, scale = 0)
    private BigDecimal totalDeducciones = BigDecimal.ZERO;

    @Column(name = "total_neto", nullable = false, precision = 15, scale = 0)
    private BigDecimal totalNeto = BigDecimal.ZERO;

    /** Trabajadores que quedaron fuera por no tener forma de pago (nombres separados por "|"). */
    @Column(columnDefinition = "TEXT")
    private String omitidos;

    @Column(name = "creada_por", length = 150)
    private String creadaPor;

    @Column(name = "creada_en", nullable = false)
    private LocalDateTime creadaEn;

    @Column(name = "aprobada_por", length = 150)
    private String aprobadaPor;

    @Column(name = "aprobada_en")
    private LocalDateTime aprobadaEn;

    @Column(name = "fecha_pago")
    private LocalDate fechaPago;

    @Column(name = "pagada_por", length = 150)
    private String pagadaPor;

    @OneToMany(mappedBy = "nomina", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<LiquidacionNomina> liquidaciones = new ArrayList<>();
}
