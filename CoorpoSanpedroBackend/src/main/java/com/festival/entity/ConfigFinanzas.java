package com.festival.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/** Configuración de finanzas: una sola fila (id 1). */
@Entity
@Table(name = "config_finanzas")
@Getter
@Setter
@NoArgsConstructor
public class ConfigFinanzas extends BaseEntity {

    public static final long ID = 1L;

    @Id
    private Long id = ID;

    /** Desde este total (con IVA) la compra la aprueba el super administrador. */
    @Column(name = "tope_aprobacion", nullable = false, precision = 15, scale = 2)
    private BigDecimal topeAprobacion;

    /** Dinero en caja/bancos en {@link #fechaSaldoInicial}; desde ahí se suman cobros y se restan pagos. */
    @Column(name = "saldo_inicial", precision = 15, scale = 0)
    private BigDecimal saldoInicial;

    @Column(name = "fecha_saldo_inicial")
    private java.time.LocalDate fechaSaldoInicial;
}
