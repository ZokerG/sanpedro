package com.festival.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** Huella tal como llegó del lector y lo que se hizo con ella. El par (host, serial) evita duplicados. */
@Entity
@Table(name = "marcaciones_lector",
        uniqueConstraints = @UniqueConstraint(name = "uk_marcacion_lector_evento", columnNames = {"host", "serial_evento"}),
        indexes = @Index(name = "idx_marcacion_lector_fecha", columnList = "fecha_hora"))
@Getter
@Setter
@NoArgsConstructor
public class MarcacionLector extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String host;

    @Column(name = "serial_evento")
    private Long serialEvento;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lector_id")
    private LectorBiometrico lector;

    @Column(nullable = false, length = 50)
    private String cedula;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "personal_id")
    private Personal personal;

    /** Hora local de Bogotá. */
    @Column(name = "fecha_hora", nullable = false)
    private LocalDateTime fechaHora;

    @Column(nullable = false, length = 20)
    private String metodo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ResultadoMarcacionLector resultado;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "asistencia_id")
    private Asistencia asistencia;

    @Column(length = 300)
    private String nota;
}
