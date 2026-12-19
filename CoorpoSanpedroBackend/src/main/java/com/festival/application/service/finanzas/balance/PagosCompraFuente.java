package com.festival.application.service.finanzas.balance;

import com.festival.entity.Compra;
import com.festival.entity.PagoCompra;
import com.festival.infrastructure.persistence.repository.PagoCompraRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/** Gastos: pagos hechos a proveedores por compras (no eliminados). */
@Component
@RequiredArgsConstructor
public class PagosCompraFuente implements FuenteMovimientos {

    private final PagoCompraRepository pagos;

    @Override
    @Transactional(readOnly = true)
    public List<Movimiento> entre(LocalDate desde, LocalDate hasta) {
        return pagos.findByEliminadoFalse().stream()
                .filter(p -> (desde == null || !p.getFecha().isBefore(desde)) && !p.getFecha().isAfter(hasta))
                .map(PagosCompraFuente::movimiento).toList();
    }

    private static Movimiento movimiento(PagoCompra p) {
        Compra c = p.getCompra();
        return new Movimiento(p.getFecha(), Movimiento.Tipo.GASTO, "Pago de compra", c.getDescripcion(),
                c.getProveedor() != null ? c.getProveedor().getNombre() : null,
                c.getCategoria() != null ? c.getCategoria().getNombre() : "Sin categoría", p.getValor());
    }
}
