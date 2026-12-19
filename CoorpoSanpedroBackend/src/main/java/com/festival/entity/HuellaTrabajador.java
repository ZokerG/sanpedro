package com.festival.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Qué dedo de un trabajador está registrado en qué lector. La huella en sí (dato biométrico) queda solo en el
 * lector: aquí no se guarda.
 */
@Entity
@Table(name = "huellas_trabajador",
        uniqueConstraints = @UniqueConstraint(name = "uk_huella_dedo", columnNames = {"personal_id", "lector_id", "dedo"}))
@Getter
@Setter
@NoArgsConstructor
public class HuellaTrabajador extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "personal_id", nullable = false)
    private Personal personal;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lector_id", nullable = false)
    private LectorBiometrico lector;

    /** 1 = pulgar derecho … 5 = meñique derecho, 6 = pulgar izquierdo … 10 = meñique izquierdo. */
    @Column(nullable = false)
    private int dedo;

    /** Calidad de la lectura que dio el lector (1–100). */
    @Column(nullable = false)
    private int calidad;

    @Column(name = "registrada_por", length = 150)
    private String registradaPor;
}
