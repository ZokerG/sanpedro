package com.festival.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Tipo de personal (Operario, Administrativo...). Catálogo configurable en Configuración → Tipos de personal. */
@Entity
@Table(name = "tipos_personal")
@Getter
@Setter
@NoArgsConstructor
public class TipoPersonal extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 100)
    private String nombre;

    @Column(length = 255)
    private String descripcion;

    @Column(nullable = false)
    private boolean activo = true;

    public TipoPersonal(String nombre) {
        this.nombre = nombre;
    }
}
