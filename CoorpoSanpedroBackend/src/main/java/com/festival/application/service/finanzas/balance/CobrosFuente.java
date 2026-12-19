package com.festival.application.service.finanzas.balance;

import com.festival.entity.CobroContrato;
import com.festival.entity.Contrato;
import com.festival.infrastructure.persistence.repository.CobroContratoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/** Ingresos: cobros recibidos de clientes (no anulados). */
@Component
@RequiredArgsConstructor
public class CobrosFuente implements FuenteMovimientos {

    private final CobroContratoRepository cobros;

    @Override
    @Transactional(readOnly = true)
    public List<Movimiento> entre(LocalDate desde, LocalDate hasta) {
        return cobros.findByEliminadoFalse().stream()
                .filter(c -> (desde == null || !c.getFecha().isBefore(desde)) && !c.getFecha().isAfter(hasta))
                .map(CobrosFuente::movimiento).toList();
    }

    private static Movimiento movimiento(CobroContrato c) {
        Contrato k = c.getContrato();
        String ref = k.getNumeroOrdenCompra() != null ? k.getNumeroOrdenCompra() : "#" + k.getId();
        return new Movimiento(c.getFecha(), Movimiento.Tipo.INGRESO, "Cobro de contrato", ref + " · " + k.getTitulo(),
                k.getCliente() != null ? k.getCliente().getNombre() : null, null, c.getValor());
    }
}
