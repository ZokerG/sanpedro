package com.festival.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** Bitácora inmutable del contrato: quién hizo qué y cuándo. */
@Entity
@Table(name = "eventos_contrato", indexes = @Index(name = "idx_evento_contrato", columnList = "contrato_id"))
@Getter
@Setter
@NoArgsConstructor
public class EventoContrato {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "contrato_id", nullable = false)
    private Contrato contrato;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoEventoContrato tipo;

    @Column(nullable = false, length = 1000)
    private String descripcion;

    @Enumerated(EnumType.STRING)
    @Column(name = "etapa_anterior", length = 20)
    private EtapaContrato etapaAnterior;

    @Enumerated(EnumType.STRING)
    @Column(name = "etapa_nueva", length = 20)
    private EtapaContrato etapaNueva;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "documento_id")
    private DocumentoContrato documento;

    @Column(name = "usuario_email", nullable = false, length = 150)
    private String usuarioEmail;

    @Column(name = "usuario_nombre", length = 200)
    private String usuarioNombre;

    @Column(nullable = false)
    private LocalDateTime fecha;
}
