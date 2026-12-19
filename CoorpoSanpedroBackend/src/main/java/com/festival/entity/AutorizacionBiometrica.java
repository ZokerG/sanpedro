package com.festival.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Autorización (o negativa) del trabajador para el tratamiento de sus datos biométricos
 * (Ley 1581 de 2012: dato sensible). Se conserva como prueba aunque luego se revoque.
 */
@Entity
@Table(name = "autorizaciones_biometricas", indexes = @Index(name = "idx_autorizacion_personal", columnList = "personal_id"))
@Getter
@Setter
@NoArgsConstructor
public class AutorizacionBiometrica {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "personal_id", nullable = false)
    private Personal personal;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoAutorizacion estado;

    /** Versión del texto de autorización que se mostró al trabajador. */
    @Column(name = "texto_version", nullable = false, length = 20)
    private String textoVersion;

    /** Firma del trabajador (imagen), solo cuando autoriza. */
    @Column(name = "firma_ruta", length = 500)
    private String firmaRuta;

    @Column(length = 500)
    private String observacion;

    @Column(name = "registrada_por", nullable = false, length = 150)
    private String registradaPor;

    @Column(nullable = false)
    private LocalDateTime fecha;

    @Column(name = "revocada_por", length = 150)
    private String revocadaPor;

    @Column(name = "fecha_revocacion")
    private LocalDateTime fechaRevocacion;
}
