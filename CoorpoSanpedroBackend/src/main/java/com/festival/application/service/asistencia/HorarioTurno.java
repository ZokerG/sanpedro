package com.festival.application.service.asistencia;

import com.festival.entity.Turno;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.stream.Stream;

/** Cálculos de horario de un turno, incluidos los nocturnos que cruzan la medianoche. */
final class HorarioTurno {

    private HorarioTurno() {}

    /**
     * Inicio programado del turno más cercano a la hora de entrada: considera el turno del día
     * anterior, del mismo día y del siguiente. Así, entrar a las 21:50 o a las 00:10 en un turno
     * de 22:00 se asocia al turno de las 22:00 correcto.
     */
    static LocalDateTime inicioProgramado(Turno turno, LocalDateTime entrada) {
        LocalDateTime base = entrada.toLocalDate().atTime(turno.getHoraInicio());
        long duracion = duracionMinutos(turno);
        // Solo se asocia a otro día si la entrada cae en la ventana real de ese turno (desde 4 h antes hasta su fin);
        // una marca fuera de todo turno (p. ej. 21:26 con turno 06:00–12:00) se queda en el día en que se hizo.
        return Stream.of(base.minusDays(1), base, base.plusDays(1))
                .filter(inicio -> !entrada.isBefore(inicio.minusHours(HORAS_ANTES_DEL_TURNO))
                        && !entrada.isAfter(inicio.plusMinutes(duracion)))
                .min(Comparator.comparingLong(inicio -> Math.abs(Duration.between(inicio, entrada).toMinutes())))
                .orElse(base);
    }

    /** Cuánto antes del inicio de un turno se considera que una entrada ya pertenece a ese turno. */
    static final int HORAS_ANTES_DEL_TURNO = 4;

    static long duracionMinutos(Turno turno) {
        long minutos = Duration.between(turno.getHoraInicio(), turno.getHoraFin()).toMinutes();
        return minutos > 0 ? minutos : minutos + 24 * 60;
    }

    static LocalDateTime finProgramado(Turno turno, LocalDateTime inicioProgramado) {
        return inicioProgramado.plusMinutes(duracionMinutos(turno));
    }

    /** Minutos tarde: 0 si llegó dentro de la tolerancia; si no, desde la hora de inicio. */
    static int minutosTarde(LocalDateTime inicioProgramado, int toleranciaMinutos, LocalDateTime entrada) {
        if (!entrada.isAfter(inicioProgramado.plusMinutes(toleranciaMinutos))) return 0;
        return (int) Duration.between(inicioProgramado, entrada).toMinutes();
    }

    /** Distancia en metros entre dos coordenadas (fórmula de Haversine). */
    static double distanciaMetros(double lat1, double lon1, double lat2, double lon2) {
        double radioTierra = 6_371_000;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return radioTierra * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
