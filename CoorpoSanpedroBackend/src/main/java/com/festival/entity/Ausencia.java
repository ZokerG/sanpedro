package com.festival.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Día en que un trabajador no vino, registrado por la encargada con su motivo.
 * Va aparte de la asistencia para no contar como un turno de 0 horas. El detalle puede ser un dato de salud.
 */
@Entity
@Table(name = "ausencias", uniqueConstraints = @UniqueConstraint(columnNames = {"personal_id", "fecha"}))
@Getter
@Setter
@NoArgsConstructor
public class Ausencia extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "personal_id", nullable = false)
    private Personal personal;

    /** Planta donde se registró (no cambia si luego mueven al trabajador). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "planta_id", nullable = false)
    private Planta planta;

    @Column(nullable = false)
    private LocalDate fecha;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MotivoAusencia motivo;

    @Column(length = 100)
    private String detalle;

    @Column(name = "registrada_por", length = 150)
    private String registradaPor;

    @Column(name = "registrada_en", nullable = false)
    private LocalDateTime registradaEn;
}
