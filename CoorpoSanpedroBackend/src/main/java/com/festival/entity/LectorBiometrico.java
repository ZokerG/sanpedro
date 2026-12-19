package com.festival.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** Lector de huella instalado en una sede. Se identifica por la IP con la que el backend lo escucha. */
@Entity
@Table(name = "lectores_biometricos")
@Getter
@Setter
@NoArgsConstructor
public class LectorBiometrico extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nombre;

    @Column(nullable = false, unique = true, length = 100)
    private String host;

    /** Sede donde queda: las asistencias que genera se registran aquí. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "planta_id", nullable = false)
    private Planta planta;

    @Column(nullable = false)
    private boolean activo = true;

    /** Hora (del lector) del último evento de huella recibido. */
    @Column(name = "ultimo_evento")
    private LocalDateTime ultimoEvento;

    @Column(name = "ultimo_serial")
    private Long ultimoSerial;
}
