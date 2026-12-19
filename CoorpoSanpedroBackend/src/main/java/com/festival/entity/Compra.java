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

/** Compra de la empresa, registrada desde la web. */
@Entity
@Table(name = "compras", indexes = {
        @Index(name = "idx_compra_fecha", columnList = "fecha_compra"),
        @Index(name = "idx_compra_estado", columnList = "estado")
})
@Getter
@Setter
@NoArgsConstructor
public class Compra extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "fecha_compra", nullable = false)
    private LocalDate fechaCompra;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "proveedor_id", nullable = false)
    private Proveedor proveedor;

    /** Opcional: hay gastos generales que no son de una planta. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "planta_id")
    private Planta planta;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "categoria_id", nullable = false)
    private CategoriaGasto categoria;

    @Column(nullable = false, length = 300)
    private String descripcion;

    @Column(name = "numero_factura", length = 60)
    private String numeroFactura;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal subtotal;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal iva;

    /** Total de la factura: subtotal + IVA. */
    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal total;

    /** Tarifa única de IVA; null si la compra tiene varias tarifas (ver tramosIva) o es anterior a este campo. */
    @Column(name = "iva_porcentaje", precision = 5, scale = 2)
    private BigDecimal ivaPorcentaje;

    @ElementCollection
    @CollectionTable(name = "compra_tramos_iva", joinColumns = @JoinColumn(name = "compra_id"))
    @OrderColumn(name = "orden")
    private List<TramoIva> tramosIva = new ArrayList<>();

    /** Columnas nuevas: en compras anteriores quedan null y cuentan como 0. */
    @Column(name = "retencion_porcentaje", precision = 5, scale = 2)
    private BigDecimal retencionPorcentaje;

    @Column(precision = 15, scale = 2)
    private BigDecimal retencion;

    @Column(name = "fecha_vencimiento")
    private LocalDate fechaVencimiento;

    @Enumerated(EnumType.STRING)
    @Column(name = "forma_pago", nullable = false, length = 20)
    private FormaPago formaPago;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoCompra estado;

    @Column(name = "motivo_rechazo", length = 300)
    private String motivoRechazo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "registrada_por_id", nullable = false)
    private Usuario registradaPor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "aprobada_por_id")
    private Usuario aprobadaPor;

    @Column(name = "aprobada_en")
    private LocalDateTime aprobadaEn;

    /** Suma de los pagos vigentes (se mantiene al registrar o eliminar pagos). */
    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal pagado = BigDecimal.ZERO;

    public BigDecimal retencionOCero() {
        return retencion != null ? retencion : BigDecimal.ZERO;
    }

    /** Lo que se le paga al proveedor: total menos la retención. */
    public BigDecimal totalAPagar() {
        return total.subtract(retencionOCero());
    }
}
