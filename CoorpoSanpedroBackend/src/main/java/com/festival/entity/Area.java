package com.festival.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Área de trabajo dentro de una planta (Producción, Empaque, Mantenimiento...). */
@Entity
@Table(name = "areas", uniqueConstraints = @UniqueConstraint(columnNames = {"planta_id", "nombre"}))
@Getter
@Setter
@NoArgsConstructor
public class Area extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nombre;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "planta_id", nullable = false)
    private Planta planta;

    @Column(nullable = false)
    private boolean activa = true;

    public Area(String nombre, Planta planta) {
        this.nombre = nombre;
        this.planta = planta;
    }
}
