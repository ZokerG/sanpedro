package com.festival.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Un turno trabajado por una persona: la encargada de planta registra su entrada y su salida con foto.
 * Los minutos se calculan al cerrar el turno (salida, cierre automático o corrección).
 */
@Entity
@Table(name = "asistencias", indexes = {
        @Index(name = "idx_asistencia_personal_fecha", columnList = "personal_id, fecha"),
        @Index(name = "idx_asistencia_fecha", columnList = "fecha")
})
@Getter
@Setter
@NoArgsConstructor
public class Asistencia extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "personal_id", nullable = false)
    private Personal personal;

    /** Planta y turno al momento de marcar (se conservan aunque luego se reasigne a la persona). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "planta_id", nullable = false)
    private Planta planta;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "turno_id")
    private Turno turno;

    /** Día al que pertenece el turno (el de inicio, aunque un turno nocturno termine al día siguiente). */
    @Column(nullable = false)
    private LocalDate fecha;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoAsistencia estado;

    @Column(name = "hora_entrada", nullable = false)
    private LocalDateTime horaEntrada;

    @Column(name = "hora_salida")
    private LocalDateTime horaSalida;

    @Column(name = "inicio_programado")
    private LocalDateTime inicioProgramado;

    @Column(name = "fin_programado")
    private LocalDateTime finProgramado;

    /** Inicio del descanso en curso (null si no está en descanso). */
    @Column(name = "inicio_descanso")
    private LocalDateTime inicioDescanso;

    @Column(name = "minutos_descanso", nullable = false)
    private int minutosDescanso;

    @Column(name = "minutos_tarde", nullable = false)
    private int minutosTarde;

    @Column(name = "minutos_trabajados", nullable = false)
    private int minutosTrabajados;

    @Column(name = "minutos_extra", nullable = false)
    private int minutosExtra;

    // ─── Evidencia (fotos tomadas por la encargada) ───────
    @Column(name = "foto_entrada_ruta", length = 500)
    private String fotoEntradaRuta;

    @Column(name = "foto_salida_ruta", length = 500)
    private String fotoSalidaRuta;

    @Column(name = "entrada_registrada_por", length = 150)
    private String entradaRegistradaPor;

    @Column(name = "salida_registrada_por", length = 150)
    private String salidaRegistradaPor;

    /** Cerrado por el sistema porque la persona no marcó salida. Requiere revisión. */
    @Column(name = "cierre_automatico", nullable = false)
    private boolean cierreAutomatico;

    @Column(nullable = false)
    private boolean corregida;

    @Column(name = "nota_correccion", length = 500)
    private String notaCorreccion;

    @Column(name = "corregido_por", length = 150)
    private String corregidoPor;
}
