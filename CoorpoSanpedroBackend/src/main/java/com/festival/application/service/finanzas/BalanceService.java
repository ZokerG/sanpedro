package com.festival.application.service.finanzas;

import com.festival.application.dto.finanzas.BalanceDTO;
import com.festival.application.dto.finanzas.PorCobrarDTO;
import com.festival.application.dto.finanzas.ResumenFinanzasDTO;
import com.festival.application.dto.finanzas.SaldoInicialDTO;
import com.festival.application.service.finanzas.balance.FuenteMovimientos;
import com.festival.application.service.finanzas.balance.Movimiento;
import com.festival.entity.ConfigFinanzas;
import com.festival.entity.Usuario;
import com.festival.infrastructure.persistence.repository.ConfigFinanzasRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Balance general: cobros (ingresos) contra pagos (gastos), caja y lo pendiente por cobrar y pagar. */
@Slf4j
@Service
public class BalanceService {

    private final List<FuenteMovimientos> fuentes;
    private final ConfigFinanzasRepository config;
    private final CobroService cobros;
    private final CompraService compras;
    private final Clock clock;

    public BalanceService(List<FuenteMovimientos> fuentes, ConfigFinanzasRepository config, CobroService cobros,
                          CompraService compras, Clock clock) {
        this.fuentes = fuentes;
        this.config = config;
        this.cobros = cobros;
        this.compras = compras;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public BalanceDTO balance(LocalDate desde, LocalDate hasta) {
        if (hasta.isBefore(desde)) throw new IllegalArgumentException("La fecha final no puede ser anterior a la inicial.");
        LocalDate hoy = LocalDate.now(clock);
        ConfigFinanzas cfg = config.findById(ConfigFinanzas.ID).orElseGet(ConfigFinanzas::new);

        List<Movimiento> rango = movimientos(desde, hasta);
        BigDecimal ingresos = suma(rango, Movimiento.Tipo.INGRESO);
        BigDecimal gastos = suma(rango, Movimiento.Tipo.GASTO);

        // Caja: desde la fecha del saldo inicial (o desde siempre) hasta hoy
        LocalDate desdeCaja = cfg.getFechaSaldoInicial();
        List<Movimiento> deCaja = movimientos(desdeCaja, hoy);
        BigDecimal inicial = cfg.getSaldoInicial() != null ? cfg.getSaldoInicial() : BigDecimal.ZERO;
        BigDecimal caja = inicial.add(suma(deCaja, Movimiento.Tipo.INGRESO)).subtract(suma(deCaja, Movimiento.Tipo.GASTO));

        List<PorCobrarDTO> pendientes = cobros.porCobrar();
        ResumenFinanzasDTO r = compras.resumen(desde, hasta, null);

        // Serie de 6 meses hasta el mes de "hasta"
        YearMonth fin = YearMonth.from(hasta);
        YearMonth inicio = fin.minusMonths(5);
        Map<YearMonth, List<Movimiento>> porMes = movimientos(inicio.atDay(1), fin.atEndOfMonth()).stream()
                .collect(Collectors.groupingBy(m -> YearMonth.from(m.fecha())));
        List<BalanceDTO.Mes> meses = new ArrayList<>();
        for (YearMonth m = inicio; !m.isAfter(fin); m = m.plusMonths(1)) {
            List<Movimiento> l = porMes.getOrDefault(m, List.of());
            meses.add(new BalanceDTO.Mes(m.toString(), suma(l, Movimiento.Tipo.INGRESO), suma(l, Movimiento.Tipo.GASTO)));
        }

        List<BalanceDTO.MovimientoDTO> lista = rango.stream()
                .sorted(Comparator.comparing(Movimiento::fecha).reversed())
                .map(m -> new BalanceDTO.MovimientoDTO(m.fecha(), m.tipo().name(), m.origen(), m.descripcion(), m.tercero(),
                        m.categoria(), m.valor()))
                .toList();

        return new BalanceDTO(desde, hasta, ingresos, gastos, ingresos.subtract(gastos),
                caja, cfg.getSaldoInicial(), cfg.getFechaSaldoInicial(),
                sumar(pendientes, PorCobrarDTO::saldo),
                sumar(pendientes.stream().filter(PorCobrarDTO::vencido).toList(), PorCobrarDTO::saldo),
                r.porPagar(), r.vencido(),
                meses,
                agrupar(rango, Movimiento.Tipo.INGRESO, m -> m.tercero() != null ? m.tercero() : "Sin cliente"),
                agrupar(rango, Movimiento.Tipo.GASTO, m -> m.categoria() != null ? m.categoria() : "Sin categoría"),
                lista);
    }

    /** Fija el dinero que había en caja en una fecha; la caja se calcula desde ahí. Solo super administrador. */
    @Transactional
    public BalanceDTO fijarSaldoInicial(SaldoInicialDTO dto, Usuario usuario) {
        if (!usuario.esSuperAdmin()) throw new AccessDeniedException("Solo el super administrador fija el saldo inicial.");
        if (dto.fecha().isAfter(LocalDate.now(clock))) throw new IllegalArgumentException("La fecha del saldo inicial no puede ser futura.");
        ConfigFinanzas cfg = config.findById(ConfigFinanzas.ID).orElseGet(ConfigFinanzas::new);
        cfg.setSaldoInicial(dto.saldo().setScale(0, RoundingMode.HALF_UP));
        cfg.setFechaSaldoInicial(dto.fecha());
        if (cfg.getTopeAprobacion() == null) cfg.setTopeAprobacion(CompraService.TOPE_POR_DEFECTO);
        config.save(cfg);
        log.info("Saldo inicial de caja fijado por usuario={} con fecha {}", usuario.getId(), dto.fecha());
        LocalDate hoy = LocalDate.now(clock);
        return balance(hoy.withDayOfMonth(1), hoy);
    }

    private List<Movimiento> movimientos(LocalDate desde, LocalDate hasta) {
        return fuentes.stream().flatMap(f -> f.entre(desde, hasta).stream()).toList();
    }

    private static BigDecimal suma(List<Movimiento> l, Movimiento.Tipo tipo) {
        return l.stream().filter(m -> m.tipo() == tipo).map(Movimiento::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static <T> BigDecimal sumar(List<T> l, Function<T, BigDecimal> valor) {
        return l.stream().map(valor).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static List<BalanceDTO.Grupo> agrupar(List<Movimiento> l, Movimiento.Tipo tipo, Function<Movimiento, String> clave) {
        return l.stream().filter(m -> m.tipo() == tipo)
                .collect(Collectors.groupingBy(clave, Collectors.reducing(BigDecimal.ZERO, Movimiento::valor, BigDecimal::add)))
                .entrySet().stream()
                .sorted(Map.Entry.<String, BigDecimal>comparingByValue().reversed())
                .map(e -> new BalanceDTO.Grupo(e.getKey(), e.getValue())).toList();
    }
}
