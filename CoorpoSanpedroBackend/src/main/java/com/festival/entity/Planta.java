package com.festival.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Planta (sede de operación). Catálogo dinámico: puede haber N plantas.
 * La ubicación y el radio se usan para validar que el trabajador esté en la planta al marcar asistencia.
 */
@Entity
@Table(name = "plantas")
@Getter
@Setter
@NoArgsConstructor
public class Planta extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 100)
    private String nombre;

    @Column(length = 255)
    private String direccion;

    private Double latitud;

    private Double longitud;

    /** Distancia máxima (en metros) desde la planta para poder marcar asistencia. */
    @Column(name = "radio_metros", nullable = false)
    private Integer radioMetros = 150;

    @Column(nullable = false)
    private boolean activa = true;

    public Planta(String nombre) {
        this.nombre = nombre;
    }
}
