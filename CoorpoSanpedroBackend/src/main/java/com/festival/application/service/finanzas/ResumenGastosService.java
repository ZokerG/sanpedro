package com.festival.application.service.finanzas;

import com.festival.application.dto.finanzas.ResumenFinanzasDTO;
import com.festival.application.dto.finanzas.ResumenFinanzasDTO.Grupo;
import com.festival.application.service.finanzas.balance.PagosNomina;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Resumen de gastos de Finanzas: compras aprobadas más la nómina pagada, por mes, planta y categoría. */
@Service
@RequiredArgsConstructor
public class ResumenGastosService {

    static final String CATEGORIA_NOMINA = "Nómina";

    private final CompraService compras;
    private final PagosNomina pagosNomina;

    public ResumenFinanzasDTO resumen(LocalDate desde, LocalDate hasta, Long plantaId) {
        ResumenFinanzasDTO c = compras.resumen(desde, hasta, plantaId);
        List<Grupo> meses = c.ultimosMeses();
        LocalDate inicioSerie = meses.isEmpty() ? desde : YearMonth.parse(meses.get(0).nombre()).atDay(1);
        LocalDate desdeConsulta = inicioSerie.isBefore(desde) ? inicioSerie : desde;
        // Hasta fin del mes de "hasta", igual que la serie de compras
        List<PagosNomina.Pago> todos = pagosNomina.entre(desdeConsulta, YearMonth.from(hasta).atEndOfMonth()).stream()
                .filter(p -> plantaId == null || plantaId.equals(p.plantaId())).toList();
        List<PagosNomina.Pago> enRango = todos.stream().filter(p -> !p.fecha().isBefore(desde) && !p.fecha().isAfter(hasta)).toList();

        BigDecimal nomina = suma(enRango);
        Map<String, List<PagosNomina.Pago>> nominaPorMes = todos.stream().collect(Collectors.groupingBy(p -> YearMonth.from(p.fecha()).toString()));
        List<Grupo> mesesTotales = meses.stream().map(m -> {
            List<PagosNomina.Pago> l = nominaPorMes.getOrDefault(m.nombre(), List.of());
            return new Grupo(m.nombre(), m.total().add(suma(l)), m.compras() + l.size());
        }).toList();
        BigDecimal promedio = mesesTotales.isEmpty() ? BigDecimal.ZERO
                : mesesTotales.stream().map(Grupo::total).reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(mesesTotales.size()), 0, RoundingMode.HALF_UP);

        return new ResumenFinanzasDTO(c.desde(), c.hasta(), c.gastado().add(nomina), c.comprasAprobadas(), c.porAprobar(),
                c.montoPorAprobar(), c.porPagar(), c.vencido(), c.venceEstaSemana(), mesesTotales,
                mezclar(c.porPlanta(), enRango, p -> p.planta() != null ? p.planta() : "Gastos generales"),
                mezclar(c.porCategoria(), enRango, p -> CATEGORIA_NOMINA),
                c.porProveedor(), c.gastado(), nomina, enRango.size(), promedio);
    }

    private static List<Grupo> mezclar(List<Grupo> base, List<PagosNomina.Pago> pagos, Function<PagosNomina.Pago, String> clave) {
        Map<String, Grupo> m = new LinkedHashMap<>();
        for (Grupo g : base) m.put(g.nombre(), g);
        pagos.stream().collect(Collectors.groupingBy(clave)).forEach((k, l) ->
                m.merge(k, new Grupo(k, suma(l), l.size()), (a, b) -> new Grupo(k, a.total().add(b.total()), a.compras() + b.compras())));
        return m.values().stream().sorted(Comparator.comparing(Grupo::total).reversed()).toList();
    }

    private static BigDecimal suma(List<PagosNomina.Pago> l) {
        return l.stream().map(PagosNomina.Pago::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
