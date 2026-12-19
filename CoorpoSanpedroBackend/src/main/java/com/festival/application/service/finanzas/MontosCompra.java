package com.festival.application.service.finanzas;

import com.festival.application.dto.finanzas.TramoIvaDTO;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Montos de una compra a partir de porcentajes. Todo se redondea al peso (mitad hacia arriba).
 * <ul>
 *   <li>Tarifa única: el valor es la base, o el total si {@code ivaIncluido}; con IVA incluido el total
 *       queda exactamente igual al valor de la factura.</li>
 *   <li>Varias tarifas: si hay tramos, se ignoran valor e ivaIncluido y el IVA es la suma por tramo.</li>
 *   <li>Retención: sobre la base sin IVA; se descuenta del neto a pagar, no del total.</li>
 * </ul>
 */
public record MontosCompra(
        BigDecimal subtotal,
        BigDecimal iva,
        BigDecimal total,
        /** null con varias tarifas. */
        BigDecimal ivaPorcentaje,
        List<TramoIvaDTO> tramos,
        BigDecimal retencionPorcentaje,
        BigDecimal retencion,
        BigDecimal totalAPagar
) {
    private static final BigDecimal CIEN = BigDecimal.valueOf(100);

    public static MontosCompra calcular(BigDecimal valor, boolean ivaIncluido, BigDecimal ivaPorcentaje,
                                        List<TramoIvaDTO> tramos, BigDecimal retencionPorcentaje) {
        BigDecimal ret = porcentaje(retencionPorcentaje, "La retención debe estar entre 0 % y 100 %.");
        BigDecimal subtotal;
        BigDecimal iva;
        BigDecimal pctIva;
        List<TramoIvaDTO> lista = List.of();

        if (tramos != null && !tramos.isEmpty()) {
            subtotal = BigDecimal.ZERO;
            iva = BigDecimal.ZERO;
            for (TramoIvaDTO t : tramos) {
                if (t.base() == null || t.base().signum() < 0) throw new IllegalArgumentException("La base no puede ser negativa.");
                BigDecimal p = porcentaje(t.porcentaje(), "El IVA debe estar entre 0 % y 100 %.");
                BigDecimal base = peso(t.base());
                subtotal = subtotal.add(base);
                iva = iva.add(peso(base.multiply(p).divide(CIEN)));
            }
            pctIva = null;
            lista = tramos.stream().map(t -> new TramoIvaDTO(peso(t.base()), t.porcentaje())).toList();
        } else {
            if (valor == null) throw new IllegalArgumentException("Escribe el valor de la compra.");
            if (valor.signum() < 0) throw new IllegalArgumentException("El valor no puede ser negativo.");
            pctIva = porcentaje(ivaPorcentaje, "El IVA debe estar entre 0 % y 100 %.");
            BigDecimal v = peso(valor);
            if (ivaIncluido) {
                subtotal = v.multiply(CIEN).divide(CIEN.add(pctIva), 0, RoundingMode.HALF_UP);
                iva = v.subtract(subtotal);
            } else {
                subtotal = v;
                iva = peso(v.multiply(pctIva).divide(CIEN));
            }
        }

        BigDecimal total = subtotal.add(iva);
        if (total.signum() <= 0) throw new IllegalArgumentException("El total debe ser mayor que cero.");
        BigDecimal retencion = peso(subtotal.multiply(ret).divide(CIEN));
        return new MontosCompra(subtotal, iva, total, pctIva, lista, ret, retencion, total.subtract(retencion));
    }

    private static BigDecimal porcentaje(BigDecimal p, String mensaje) {
        if (p == null) return BigDecimal.ZERO;
        if (p.signum() < 0 || p.compareTo(CIEN) > 0) throw new IllegalArgumentException(mensaje);
        return p;
    }

    private static BigDecimal peso(BigDecimal v) {
        return v.setScale(0, RoundingMode.HALF_UP);
    }
}
