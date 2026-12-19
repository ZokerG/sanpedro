package com.festival.application.service.finanzas.balance;

import java.time.LocalDate;
import java.util.List;

/**
 * Origen de movimientos de dinero para el balance. Para sumar otra fuente (p. ej. nómina) basta con
 * registrar otro bean que implemente esta interfaz.
 */
@FunctionalInterface
public interface FuenteMovimientos {
    /** Movimientos con fecha entre {@code desde} (null = desde siempre) y {@code hasta}, ambos incluidos. */
    List<Movimiento> entre(LocalDate desde, LocalDate hasta);
}
