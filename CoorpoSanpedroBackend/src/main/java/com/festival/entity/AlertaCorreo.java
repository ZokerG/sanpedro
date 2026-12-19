package com.festival.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDateTime;

/** Un correo de cliente que merece atención: se convierte en solicitud, se descarta o se atiende. */
@Entity
@Table(name = "alertas_correo", indexes = @Index(name = "idx_alerta_correo_estado", columnList = "estado"))
@Getter
@Setter
@NoArgsConstructor
public class AlertaCorreo extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "gmail_id", nullable = false, unique = true, length = 40)
    private String gmailId;

    @Column(name = "thread_id", length = 40)
    private String threadId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cliente_id")
    private Cliente cliente;

    @Column(nullable = false, length = 150)
    private String remitente;

    @Column(length = 500)
    private String asunto;

    @Column(nullable = false)
    private Instant fecha;

    @Column(length = 300)
    private String extracto;

    /** JSON: [{attachmentId, nombre, tipo, tamano}]. */
    @Column(columnDefinition = "TEXT")
    private String adjuntos;

    @Column(length = 100)
    private String referencia;

    /** DOMINIO o ETIQUETA. */
    @Column(nullable = false, length = 20)
    private String motivo;

    /** Contrato relacionado (seguimiento) o creado al convertir. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "contrato_id")
    private Contrato contrato;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoAlertaCorreo estado = EstadoAlertaCorreo.NUEVA;

    @Column(name = "motivo_descarte", length = 300)
    private String motivoDescarte;

    @Column(name = "atendida_por", length = 150)
    private String atendidaPor;

    @Column(name = "atendida_en")
    private LocalDateTime atendidaEn;

    // ─── Inteligencia artificial (opcional) ─────────────────────────────────

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private IntencionCorreo intencion;

    private Double confianza;

    /** 0 = baja, 1 = media, 2 = alta. */
    private Double urgencia;

    @Column(name = "es_trabajo")
    private Double esTrabajo;

    @Column(name = "requiere_revision", nullable = false)
    private boolean requiereRevision;

    @Column(name = "jev_crudo", columnDefinition = "TEXT")
    private String jevCrudo;

    /** JSON con los datos extraídos para prellenar la solicitud. */
    @Column(columnDefinition = "TEXT")
    private String prellenado;
}
