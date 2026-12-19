package com.festival.application.service.nomina.calculo;

import com.festival.entity.FormaPagoNomina;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/** Cálculo de nómina a partir de las jornadas de asistencia. Sin estado ni base de datos: fácil de probar. */
public final class CalculadoraNomina {

    private static final BigDecimal CIEN = new BigDecimal("100");
    private static final BigDecimal SESENTA = new BigDecimal("60");
    private static final BigDecimal TREINTA = new BigDecimal("30");

    /** Una jornada de menos minutos que esto es un registro por error (entrada y salida casi juntas): no cuenta. */
    public static final int MINUTOS_MINIMOS_JORNADA = 15;

    private CalculadoraNomina() {}

    /**
     * Clasifica cada minuto trabajado (sin el descanso): nocturno entre inicioNoche y finNoche; dominical si el
     * minuto cae en domingo o festivo. Los últimos {@code minutosExtra} minutos de la jornada son extra.
     */
    public static Minutos clasificar(DiaTrabajado d, ParametrosNomina p) {
        if (d.entrada() == null || d.salida() == null || !d.salida().isAfter(d.entrada())) return Minutos.CERO;
        LocalDateTime finDescanso = d.inicioDescanso() != null ? d.inicioDescanso().plusMinutes(d.minutosDescanso()) : null;
        List<int[]> minutos = new ArrayList<>(); // [nocturno, dominical]
        for (LocalDateTime t = d.entrada(); t.isBefore(d.salida()); t = t.plusMinutes(1)) {
            if (finDescanso != null && !t.isBefore(d.inicioDescanso()) && t.isBefore(finDescanso)) continue;
            minutos.add(new int[]{esNoche(t.toLocalTime(), p) ? 1 : 0, FestivosColombia.esDescanso(t.toLocalDate()) ? 1 : 0});
        }
        int extra = Math.min(Math.max(d.minutosExtra(), 0), minutos.size());
        int inicioExtra = minutos.size() - extra;
        int[] c = new int[8];
        for (int i = 0; i < minutos.size(); i++) {
            int[] m = minutos.get(i);
            c[(i >= inicioExtra ? 4 : 0) + m[1] * 2 + m[0]]++;
        }
        return new Minutos(c[0], c[1], c[2], c[3], c[4], c[5], c[6], c[7]);
    }

    /** Días que se pagan con salario: la quincena cuenta 15 (mes comercial); un periodo libre, sus días (máx. 30). */
    public static int diasPeriodo(LocalDate desde, LocalDate hasta) {
        boolean primera = desde.getDayOfMonth() == 1 && hasta.equals(desde.withDayOfMonth(15));
        boolean segunda = desde.getDayOfMonth() == 16 && hasta.equals(desde.withDayOfMonth(desde.lengthOfMonth()));
        if (primera || segunda) return 15;
        return (int) Math.min(30, ChronoUnit.DAYS.between(desde, hasta) + 1);
    }

    public static ResultadoLiquidacion liquidar(EntradaLiquidacion e, ParametrosNomina p) {
        List<DetalleDia> detalle = new ArrayList<>();
        List<LocalDate> cortos = new ArrayList<>();
        Minutos total = Minutos.CERO;
        for (DiaTrabajado d : e.dias()) {
            Minutos m = clasificar(d, p);
            if (m.total() < MINUTOS_MINIMOS_JORNADA) {
                if (d.fecha() != null) cortos.add(d.fecha());
                continue;
            }
            detalle.add(new DetalleDia(d.fecha(), d.entrada(), d.salida(), m));
            total = total.mas(m);
        }
        int diasTrabajados = (int) detalle.stream().map(DetalleDia::fecha).distinct().count();

        BigDecimal valorHora = switch (e.forma()) {
            case SALARIO -> e.valorPago().divide(BigDecimal.valueOf(p.jornadaSemanal() * 5L), 2, RoundingMode.HALF_UP);
            case DIA -> e.valorPago().multiply(BigDecimal.valueOf(6)).divide(BigDecimal.valueOf(p.jornadaSemanal()), 2, RoundingMode.HALF_UP);
            case HORA -> e.valorPago();
        };

        // Salario: el periodo menos las faltas sin justificar (los descansos y festivos se pagan)
        int diasPagados = e.forma() == FormaPagoNomina.SALARIO ? Math.max(0, e.diasPeriodo() - Math.max(0, e.diasFalta())) : diasTrabajados;

        BigDecimal basico = switch (e.forma()) {
            case SALARIO -> e.valorPago().multiply(BigDecimal.valueOf(diasPagados)).divide(TREINTA, 0, RoundingMode.HALF_UP);
            case DIA -> e.valorPago().multiply(BigDecimal.valueOf(diasTrabajados));
            case HORA -> horas(total.ordinarios()).multiply(e.valorPago());
        };

        BigDecimal noc = pct(p.recargoNocturno()), dom = pct(p.recargoDominical());
        BigDecimal recargos = horas(total.ordNoc()).multiply(valorHora).multiply(noc)
                .add(horas(total.ordDomDiu()).multiply(valorHora).multiply(dom))
                .add(horas(total.ordDomNoc()).multiply(valorHora).multiply(dom.add(noc)));

        BigDecimal extras;
        if (e.forma() != FormaPagoNomina.SALARIO && e.valorHoraExtra() != null && e.valorHoraExtra().signum() > 0) {
            extras = horas(total.extra()).multiply(e.valorHoraExtra());
        } else {
            BigDecimal ed = BigDecimal.ONE.add(pct(p.extraDiurna())), en = BigDecimal.ONE.add(pct(p.extraNocturna()));
            extras = horas(total.extDiu()).multiply(valorHora).multiply(ed)
                    .add(horas(total.extNoc()).multiply(valorHora).multiply(en))
                    .add(horas(total.extDomDiu()).multiply(valorHora).multiply(ed.add(dom)))
                    .add(horas(total.extDomNoc()).multiply(valorHora).multiply(en.add(dom)));
        }

        boolean conLey = e.forma() == FormaPagoNomina.SALARIO;
        BigDecimal auxilio = conLey && e.valorPago().compareTo(p.salarioMinimo().multiply(BigDecimal.valueOf(2))) <= 0
                ? p.auxilioTransporte().multiply(BigDecimal.valueOf(diasPagados)).divide(TREINTA, 0, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        basico = r(basico);
        recargos = r(recargos);
        extras = r(extras);
        BigDecimal bonif = r(nz(e.bonificaciones())), desc = r(nz(e.descuentos()));
        BigDecimal ibc = basico.add(recargos).add(extras);
        BigDecimal salud = conLey ? r(ibc.multiply(pct(p.salud()))) : BigDecimal.ZERO;
        BigDecimal pension = conLey ? r(ibc.multiply(pct(p.pension()))) : BigDecimal.ZERO;
        BigDecimal devengado = ibc.add(auxilio).add(bonif);
        BigDecimal deducciones = salud.add(pension).add(desc);
        return new ResultadoLiquidacion(valorHora, diasTrabajados, total, detalle, basico, recargos, extras, auxilio,
                bonif, desc, salud, pension, devengado, deducciones, devengado.subtract(deducciones), diasPagados, cortos);
    }

    private static boolean esNoche(LocalTime t, ParametrosNomina p) {
        return p.inicioNoche().isAfter(p.finNoche())
                ? !t.isBefore(p.inicioNoche()) || t.isBefore(p.finNoche())
                : !t.isBefore(p.inicioNoche()) && t.isBefore(p.finNoche());
    }

    private static BigDecimal horas(int minutos) {
        return BigDecimal.valueOf(minutos).divide(SESENTA, 6, RoundingMode.HALF_UP);
    }

    private static BigDecimal pct(BigDecimal v) {
        return nz(v).divide(CIEN, 6, RoundingMode.HALF_UP);
    }

    private static BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private static BigDecimal r(BigDecimal v) {
        return v.setScale(0, RoundingMode.HALF_UP);
    }
}
