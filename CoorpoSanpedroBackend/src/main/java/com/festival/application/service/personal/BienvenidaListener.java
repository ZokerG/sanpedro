package com.festival.application.service.personal;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Envía la bienvenida solo si el alta quedó guardada. Va en una clase aparte para que la llamada pase por el proxy de
 * {@link BienvenidaService} y abra su propia transacción (lee planta, turno y cargo).
 */
@Component
public class BienvenidaListener {

    private final BienvenidaService bienvenida;

    public BienvenidaListener(BienvenidaService bienvenida) {
        this.bienvenida = bienvenida;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void alCrear(TrabajadorCreado evento) {
        bienvenida.enviarA(evento.personalId());
    }
}
