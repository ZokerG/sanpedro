package com.festival.application.service.finanzas.balance;

import com.festival.entity.EstadoNomina;
import com.festival.entity.LiquidacionNomina;
import com.festival.entity.Nomina;
import com.festival.entity.Planta;
import com.festival.infrastructure.persistence.repository.LiquidacionNominaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;

/** Pagos de nómina ya hechos, uno por trabajador: lo que usan el balance y el resumen de gastos. */
@Component
@RequiredArgsConstructor
public class PagosNomina {

    private static final LocalDate SIN_LIMITE = LocalDate.of(1900, 1, 1);
    private static final Locale ES = Locale.forLanguageTag("es-CO");

    private final LiquidacionNominaRepository liquidaciones;

    /** planta: la de la nómina, o la del trabajador si la nómina es de todas las plantas (null = gastos generales). */
    public record Pago(LocalDate fecha, Long nominaId, String periodo, Long plantaId, String planta, String persona, BigDecimal valor) {}

    @Transactional(readOnly = true)
    public List<Pago> entre(LocalDate desde, LocalDate hasta) {
        return liquidaciones.pagadasEntre(EstadoNomina.PAGADA, desde != null ? desde : SIN_LIMITE, hasta).stream()
                .filter(l -> l.getNeto() != null && l.getNeto().signum() > 0)
                .map(PagosNomina::pago).toList();
    }

    private static Pago pago(LiquidacionNomina l) {
        Nomina n = l.getNomina();
        Planta planta = n.getPlanta() != null ? n.getPlanta() : l.getPersonal().getPlanta();
        return new Pago(n.getFechaPago(), n.getId(), periodo(n.getDesde(), n.getHasta()), planta != null ? planta.getId() : null,
                planta != null ? planta.getNombre() : null, l.getPersonal().getNombreCompleto(), l.getNeto());
    }

    /** "1 – 15 dic 2026". */
    static String periodo(LocalDate a, LocalDate b) {
        String mb = b.getMonth().getDisplayName(TextStyle.SHORT, ES).replace(".", "");
        if (a.getYear() == b.getYear() && a.getMonth() == b.getMonth()) return a.getDayOfMonth() + " – " + b.getDayOfMonth() + " " + mb + " " + b.getYear();
        return a.getDayOfMonth() + " " + a.getMonth().getDisplayName(TextStyle.SHORT, ES).replace(".", "") + " – "
                + b.getDayOfMonth() + " " + mb + " " + b.getYear();
    }
}
