package com.festival.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** Foto de referencia del rostro de un trabajador, contra la que se comparan sus marcaciones. */
@Entity
@Table(name = "fotos_referencia", indexes = @Index(name = "idx_foto_ref_personal", columnList = "personal_id"))
@Getter
@Setter
@NoArgsConstructor
public class FotoReferencia {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "personal_id", nullable = false)
    private Personal personal;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "autorizacion_id", nullable = false)
    private AutorizacionBiometrica autorizacion;

    @Column(name = "foto_ruta", nullable = false, length = 500)
    private String fotoRuta;

    @Column(name = "registrada_por", nullable = false, length = 150)
    private String registradaPor;

    @Column(nullable = false)
    private LocalDateTime fecha;
}
