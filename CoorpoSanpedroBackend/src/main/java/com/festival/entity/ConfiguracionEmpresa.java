package com.festival.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Identificación y marca de la empresa que usa la plataforma: una sola fila (id 1). */
@Entity
@Table(name = "configuracion_empresa")
@Getter
@Setter
@NoArgsConstructor
public class ConfiguracionEmpresa extends BaseEntity {

    public static final long ID = 1L;
    public static final String NOMBRE_INICIAL = "Alpha Digital";
    public static final String COLOR_PRIMARIO_INICIAL = "#C0392B";
    public static final String COLOR_BARRA_INICIAL = "#2D1B0E";
    public static final String CARGO_REPRESENTANTE_INICIAL = "Representante legal";

    @Id
    private Long id = ID;

    // ─── Identificación ───
    @Column(name = "razon_social", nullable = false, length = 200)
    private String razonSocial = NOMBRE_INICIAL;

    @Column(length = 30)
    private String nit;

    /** Nombre que se muestra en el panel y en el login. */
    @Column(name = "nombre_comercial", nullable = false, length = 100)
    private String nombreComercial = NOMBRE_INICIAL;

    @Column(length = 200)
    private String direccion;

    @Column(length = 100)
    private String ciudad;

    @Column(length = 50)
    private String telefono;

    @Column(length = 150)
    private String correo;

    @Column(name = "sitio_web", length = 200)
    private String sitioWeb;

    // ─── Representante legal ───
    @Column(name = "representante_nombre", length = 150)
    private String representanteNombre;

    @Column(name = "representante_tipo_documento", length = 10)
    private String representanteTipoDocumento;

    @Column(name = "representante_documento", length = 30)
    private String representanteDocumento;

    @Column(name = "representante_cargo", length = 100)
    private String representanteCargo = CARGO_REPRESENTANTE_INICIAL;

    // ─── Marca ───
    @Column(name = "color_primario", nullable = false, length = 7)
    private String colorPrimario = COLOR_PRIMARIO_INICIAL;

    @Column(name = "color_barra", nullable = false, length = 7)
    private String colorBarra = COLOR_BARRA_INICIAL;

    /** Llave del logo en S3, o null. */
    @Column(name = "logo_ruta", length = 300)
    private String logoRuta;

    @Column(name = "logo_tipo", length = 50)
    private String logoTipo;

    /** Cambia con cada logo nuevo: la web lo usa para no mostrar uno viejo en caché. */
    @Column(name = "logo_version")
    private Long logoVersion;
}
