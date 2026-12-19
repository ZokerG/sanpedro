package com.festival.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** Historial de una compra: quién hizo qué y cuándo. */
@Entity
@Table(name = "compras_eventos")
@Getter
@Setter
@NoArgsConstructor
public class EventoCompra {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "compra_id", nullable = false)
    private Compra compra;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoEventoCompra tipo;

    @Column(length = 300)
    private String detalle;

    @Column(length = 150)
    private String usuario;

    @Column(nullable = false)
    private LocalDateTime fecha;
}
