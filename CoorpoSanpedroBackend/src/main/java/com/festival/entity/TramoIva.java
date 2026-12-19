package com.festival.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/** Una tarifa de IVA dentro de una compra con varias tarifas. */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class TramoIva {

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal base;

    @Column(nullable = false, precision = 5, scale = 2)
    private BigDecimal porcentaje;
}
