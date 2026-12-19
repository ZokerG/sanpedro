package com.festival.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.Set;

/**
 * Turno de trabajo de una planta. Si horaFin es anterior a horaInicio, el turno
 * termina al día siguiente (turno nocturno).
 */
@Entity
@Table(name = "turnos", uniqueConstraints = @UniqueConstraint(columnNames = {"planta_id", "nombre"}))
@Getter
@Setter
@NoArgsConstructor
public class Turno extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nombre;

    @Column(name = "hora_inicio", nullable = false)
    private LocalTime horaInicio;

    @Column(name = "hora_fin", nullable = false)
    private LocalTime horaFin;

    /** Minutos después de la hora de inicio antes de considerarse llegada tarde. */
    @Column(name = "tolerancia_minutos", nullable = false)
    private Integer toleranciaMinutos = 10;

    /** Días en que se trabaja este turno (día de inicio para los nocturnos). */
    @Convert(converter = DiasSemanaConverter.class)
    @Column(name = "dias_laborales", length = 80)
    private Set<DayOfWeek> diasLaborales = EnumSet.allOf(DayOfWeek.class);

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "planta_id", nullable = false)
    private Planta planta;

    @Column(nullable = false)
    private boolean activo = true;

    public boolean esNocturno() {
        return horaFin.isBefore(horaInicio);
    }

    public boolean seTrabaja(DayOfWeek dia) {
        return diasLaborales == null || diasLaborales.isEmpty() || diasLaborales.contains(dia);
    }
}
