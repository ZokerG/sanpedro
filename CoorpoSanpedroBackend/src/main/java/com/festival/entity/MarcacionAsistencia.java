package com.festival.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** Registro de auditoría de cada marcación (entrada o salida) con la foto tomada por la encargada. */
@Entity
@Table(name = "marcaciones_asistencia")
@Getter
@Setter
@NoArgsConstructor
public class MarcacionAsistencia {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "asistencia_id", nullable = false)
    private Asistencia asistencia;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoMarcacion tipo;

    /** Momento en que se tomó la foto en el celular. */
    @Column(name = "fecha_hora", nullable = false)
    private LocalDateTime fechaHora;

    /** Momento en que llegó al servidor (puede ser después si no había señal). */
    @Column(name = "registrado_en")
    private LocalDateTime registradoEn;

    @Column(name = "foto_ruta", length = 500)
    private String fotoRuta;

    /** Cuándo se borró la foto del bucket (se guardan 3 días, salvo las pendientes de revisión). */
    @Column(name = "foto_eliminada_en")
    private LocalDateTime fotoEliminadaEn;

    /** Correo de la encargada que registró la marcación. */
    @Column(name = "registrado_por", length = 150)
    private String registradoPor;

    /** Id generado en el celular: si el envío se reintenta, no se duplica la marcación. */
    @Column(name = "clave_idempotencia", unique = true, length = 64)
    private String claveIdempotencia;

    // ─── Verificación facial ────────────────────────────────────────────────
    // Las marcaciones anteriores a la verificación quedan con estado null.

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_verificacion", length = 20)
    private EstadoVerificacion estadoVerificacion;

    /** Similitud (0-100) con la foto de referencia más parecida. */
    @Column(name = "similitud")
    private Double similitud;

    /** Por qué quedó en revisión o sin verificar. */
    @Column(name = "motivo_verificacion", length = 300)
    private String motivoVerificacion;

    /** Intentos fallidos por errores temporales del servicio. */
    @Column(name = "intentos_verificacion")
    private Integer intentosVerificacion;

    @Column(name = "verificado_en")
    private LocalDateTime verificadoEn;

    /** Correo del administrador que la aprobó o rechazó. */
    @Column(name = "revisado_por", length = 150)
    private String revisadoPor;

    @Column(name = "revisado_en")
    private LocalDateTime revisadoEn;

    @Column(name = "nota_revision", length = 500)
    private String notaRevision;

    /** Decisión del administrador en la revisión (rostro o ubicación). */
    @Column(name = "revision_aprobada")
    private Boolean revisionAprobada;

    // ─── Ubicación del celular de la encargada al tomar la foto ───

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_ubicacion", length = 20)
    private EstadoUbicacion estadoUbicacion;

    private Double latitud;

    private Double longitud;

    @Column(name = "precision_metros")
    private Double precisionMetros;

    /** Distancia a la planta, si se pudo medir. */
    @Column(name = "distancia_metros")
    private Integer distanciaMetros;

    /** Por qué la ubicación quedó sin verificar. */
    @Column(name = "motivo_ubicacion", length = 200)
    private String motivoUbicacion;
}
