package com.festival.application.service.finanzas.balance;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

/** Gastos: cada pago de nómina a cada trabajador (el neto), en la fecha en que se pagó la nómina. */
@Component
@RequiredArgsConstructor
public class NominaFuente implements FuenteMovimientos {

    private final PagosNomina pagos;

    @Override
    public List<Movimiento> entre(LocalDate desde, LocalDate hasta) {
        return pagos.entre(desde, hasta).stream()
                .map(p -> new Movimiento(p.fecha(), Movimiento.Tipo.GASTO, "Pago de nómina",
                        "Nómina " + p.periodo() + (p.planta() != null ? " · " + p.planta() : ""), p.persona(), "Nómina", p.valor()))
                .toList();
    }
}
