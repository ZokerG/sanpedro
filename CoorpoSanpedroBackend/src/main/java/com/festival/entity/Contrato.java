package com.festival.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Servicio solicitado por un cliente, con su trazabilidad de etapas.
 * Se identifica primero por el número de solicitud del cliente y, desde que llega la
 * orden de compra, por el número de esa orden (debe figurar en remisiones y facturas).
 */
@Entity
@Table(name = "contratos", indexes = {
        @Index(name = "idx_contrato_etapa", columnList = "etapa"),
        @Index(name = "idx_contrato_cliente", columnList = "cliente_id")
})
@Getter
@Setter
@NoArgsConstructor
public class Contrato extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cliente_id", nullable = false)
    private Cliente cliente;

    // ─── Valor cotizado (para la contabilidad de lo que trabaja la empresa) ───
    /** Valor antes de IVA, en pesos. */
    @Column(name = "valor_subtotal", precision = 15, scale = 0)
    private java.math.BigDecimal valorSubtotal;

    @Column(name = "iva_porcentaje", precision = 5, scale = 2)
    private java.math.BigDecimal ivaPorcentaje;

    @Column(name = "valor_iva", precision = 15, scale = 0)
    private java.math.BigDecimal valorIva;

    /** Subtotal + IVA: el último valor cotizado. */
    @Column(name = "valor_total", precision = 15, scale = 0)
    private java.math.BigDecimal valorTotal;

    // ─── Valor de la orden de compra (lo que el cliente aprobó) ───
    @Column(name = "orden_subtotal", precision = 15, scale = 0)
    private java.math.BigDecimal ordenSubtotal;

    @Column(name = "orden_iva_porcentaje", precision = 5, scale = 2)
    private java.math.BigDecimal ordenIvaPorcentaje;

    @Column(name = "orden_iva", precision = 15, scale = 0)
    private java.math.BigDecimal ordenIva;

    @Column(name = "orden_total", precision = 15, scale = 0)
    private java.math.BigDecimal ordenTotal;

    // Valor de la factura (al pasar a Facturado): es lo que queda por cobrar al cliente
    @Column(name = "factura_subtotal", precision = 15, scale = 0)
    private java.math.BigDecimal facturaSubtotal;

    @Column(name = "factura_iva_porcentaje", precision = 5, scale = 2)
    private java.math.BigDecimal facturaIvaPorcentaje;

    @Column(name = "factura_iva", precision = 15, scale = 0)
    private java.math.BigDecimal facturaIva;

    @Column(name = "factura_total", precision = 15, scale = 0)
    private java.math.BigDecimal facturaTotal;

    /** Fecha en que vence el pago de la factura (opcional). */
    @Column(name = "factura_vence")
    private java.time.LocalDate facturaVence;

    /** Mensaje de Gmail del que se creó la solicitud (para abrirlo desde el contrato). */
    @Column(name = "correo_gmail_id", length = 100)
    private String correoGmailId;

    /** Número de solicitud del cliente (p. ej. SCN 5540). */
    @Column(name = "referencia_cliente", length = 100)
    private String referenciaCliente;

    @Column(nullable = false, length = 200)
    private String titulo;

    @Column(columnDefinition = "TEXT")
    private String descripcion;

    @Column(length = 150)
    private String responsable;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EtapaContrato etapa;

    @Column(name = "fecha_solicitud", nullable = false)
    private LocalDate fechaSolicitud;

    /** Momento en que entró a la etapa actual (para alertas de tiempo en etapa). */
    @Column(name = "fecha_etapa_actual", nullable = false)
    private LocalDateTime fechaEtapaActual;

    /** Fecha de entrega pactada (de la orden de compra); activa la alerta de vencimiento. */
    @Column(name = "fecha_fin_estimada")
    private LocalDate fechaFinEstimada;

    /** Planta donde se ejecuta el servicio (opcional, del catálogo de plantas). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "planta_id")
    private Planta planta;

    // ─── Orden de compra del cliente ──────────────────────
    @Column(name = "numero_orden_compra", unique = true, length = 50)
    private String numeroOrdenCompra;

    @Column(name = "fecha_orden")
    private LocalDate fechaOrden;

    @Column(name = "sitio_entrega", length = 200)
    private String sitioEntrega;

    @Column(name = "solicitado_por", length = 150)
    private String solicitadoPor;

    @Column(length = 150)
    private String comprador;

    @Column(name = "centro_costo", length = 100)
    private String centroCosto;

    // ─── Cierre ───────────────────────────────────────────
    @Column(name = "motivo_cancelacion", length = 500)
    private String motivoCancelacion;

    @Column(name = "creado_por", length = 150)
    private String creadoPor;

    /** Cómo se muestra el contrato: orden de compra, si no la solicitud del cliente, si no el id. */
    public String getIdentificador() {
        if (numeroOrdenCompra != null) return numeroOrdenCompra;
        if (referenciaCliente != null) return "Solicitud " + referenciaCliente;
        return "Servicio #" + id;
    }
}
