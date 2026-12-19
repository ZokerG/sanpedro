package com.festival.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.EnumSet;
import java.util.Set;

/** Perfil de acceso al panel: qué módulos ve quien lo tenga asignado (ej. "Gerente": Finanzas, Asistencia). */
@Entity
@Table(name = "perfiles_acceso")
@Getter
@Setter
@NoArgsConstructor
public class PerfilAcceso extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 100)
    private String nombre;

    @Column(length = 255)
    private String descripcion;

    @Column(nullable = false)
    private boolean activo = true;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "perfil_modulos", joinColumns = @JoinColumn(name = "perfil_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "modulo", nullable = false, length = 30)
    private Set<ModuloPanel> modulos = EnumSet.noneOf(ModuloPanel.class);
}
