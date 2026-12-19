package com.festival.application.service.nomina.calculo;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/** Festivos de Colombia (Ley 51 de 1983, "Ley Emiliani": varios se trasladan al lunes siguiente). */
public final class FestivosColombia {

    private static final Map<Integer, Set<LocalDate>> CACHE = new ConcurrentHashMap<>();

    private FestivosColombia() {}

    public static boolean esFestivo(LocalDate d) {
        return delAnio(d.getYear()).contains(d);
    }

    /** Domingo o festivo: aplica el recargo dominical. */
    public static boolean esDescanso(LocalDate d) {
        return d.getDayOfWeek() == DayOfWeek.SUNDAY || esFestivo(d);
    }

    public static Set<LocalDate> delAnio(int anio) {
        return CACHE.computeIfAbsent(anio, FestivosColombia::calcular);
    }

    private static Set<LocalDate> calcular(int a) {
        Set<LocalDate> f = new TreeSet<>();
        // Fijos
        f.add(LocalDate.of(a, 1, 1));
        f.add(LocalDate.of(a, 5, 1));
        f.add(LocalDate.of(a, 7, 20));
        f.add(LocalDate.of(a, 8, 7));
        f.add(LocalDate.of(a, 12, 8));
        f.add(LocalDate.of(a, 12, 25));
        // Trasladables al lunes
        for (int[] md : new int[][]{{1, 6}, {3, 19}, {6, 29}, {8, 15}, {10, 12}, {11, 1}, {11, 11}}) {
            f.add(lunes(LocalDate.of(a, md[0], md[1])));
        }
        // Dependientes de la Pascua
        LocalDate pascua = pascua(a);
        f.add(pascua.minusDays(3));               // Jueves Santo
        f.add(pascua.minusDays(2));               // Viernes Santo
        f.add(lunes(pascua.plusDays(39)));        // Ascensión
        f.add(lunes(pascua.plusDays(60)));        // Corpus Christi
        f.add(lunes(pascua.plusDays(68)));        // Sagrado Corazón
        return Set.copyOf(f);
    }

    private static LocalDate lunes(LocalDate d) {
        return d.with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));
    }

    /** Domingo de Pascua (algoritmo anónimo gregoriano). */
    static LocalDate pascua(int y) {
        int a = y % 19, b = y / 100, c = y % 100, d = b / 4, e = b % 4, f = (b + 8) / 25, g = (b - f + 1) / 3;
        int h = (19 * a + b - d - g + 15) % 30, i = c / 4, k = c % 4, l = (32 + 2 * e + 2 * i - h - k) % 7;
        int m = (a + 11 * h + 22 * l) / 451;
        int mes = (h + l - 7 * m + 114) / 31, dia = ((h + l - 7 * m + 114) % 31) + 1;
        return LocalDate.of(y, mes, dia);
    }
}
