package com.festival.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Programación: a qué planta (y turno) va un trabajador una fecha. Los días sin asignación trabaja en su planta fija.
 * {@code quitada} conserva una asignación ya avisada al trabajador que luego se quitó, para avisarle "ya no vas".
 */
@Entity
@Table(name = "asignaciones",
        uniqueConstraints = @UniqueConstraint(name = "uk_asignacion_personal_fecha", columnNames = {"personal_id", "fecha"}),
        indexes = @Index(name = "idx_asignacion_fecha", columnList = "fecha"))
@Getter
@Setter
@NoArgsConstructor
public class Asignacion extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "personal_id", nullable = false)
    private Personal personal;

    @Column(nullable = false)
    private LocalDate fecha;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "planta_id", nullable = false)
    private Planta planta;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "turno_id")
    private Turno turno;

    @Column(length = 300)
    private String nota;

    @Column(nullable = false)
    private boolean quitada = false;

    @Column(name = "actualizada_por", length = 150)
    private String actualizadaPor;

    @Column(name = "actualizada_en", nullable = false)
    private LocalDateTime actualizadaEn;

    @Column(name = "notificada_en")
    private LocalDateTime notificadaEn;
}
