package com.festival.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** Documento de un contrato. Nunca se borra ni se reemplaza: cada carga es una versión nueva. */
@Entity
@Table(name = "documentos_contrato", indexes = @Index(name = "idx_doc_contrato", columnList = "contrato_id"))
@Getter
@Setter
@NoArgsConstructor
public class DocumentoContrato {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "contrato_id", nullable = false)
    private Contrato contrato;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TipoDocumentoContrato tipo;

    /** Versión dentro del mismo tipo (cotización v1, v2...). */
    @Column(nullable = false)
    private int version;

    /** Número del documento: número de factura, de cotización, etc. */
    @Column(length = 60)
    private String numero;

    @Column(name = "nombre_archivo", nullable = false, length = 255)
    private String nombreArchivo;

    @Column(name = "ruta_archivo", nullable = false, length = 500)
    private String rutaArchivo;

    @Column(name = "tamano_bytes")
    private Long tamanoBytes;

    @Column(length = 500)
    private String nota;

    @Column(name = "subido_por", nullable = false, length = 150)
    private String subidoPor;

    @Column(name = "subido_en", nullable = false)
    private LocalDateTime subidoEn;
}
