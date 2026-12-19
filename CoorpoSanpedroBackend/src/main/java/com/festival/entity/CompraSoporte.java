package com.festival.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** Factura, cotización u otro archivo que respalda la compra. */
@Entity
@Table(name = "compras_soportes")
@Getter
@Setter
@NoArgsConstructor
public class CompraSoporte {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "compra_id", nullable = false)
    private Compra compra;

    @Column(nullable = false, length = 500)
    private String ruta;

    @Column(name = "nombre_original", length = 200)
    private String nombreOriginal;

    @Column(name = "tipo_contenido", length = 100)
    private String tipoContenido;

    @Column(name = "subido_en", nullable = false)
    private LocalDateTime subidoEn;
}
