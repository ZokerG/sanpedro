package com.festival.application.service.asistencia;

import com.festival.entity.Turno;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.assertj.core.api.Assertions.assertThat;

class HorarioTurnoTest {

    private static Turno turno(String inicio, String fin) {
        Turno t = new Turno();
        t.setHoraInicio(LocalTime.parse(inicio));
        t.setHoraFin(LocalTime.parse(fin));
        t.setToleranciaMinutos(10);
        return t;
    }

    private static LocalDateTime dt(String valor) {
        return LocalDateTime.parse(valor);
    }

    @Test
    void turnoDiurno_inicioEsElMismoDia() {
        Turno t = turno("06:00", "14:00");
        assertEquals(dt("2026-11-02T06:00"), HorarioTurno.inicioProgramado(t, dt("2026-11-02T05:50")));
        assertEquals(dt("2026-11-02T06:00"), HorarioTurno.inicioProgramado(t, dt("2026-11-02T07:30")));
        assertEquals(480, HorarioTurno.duracionMinutos(t));
    }

    @Test
    void turnoNocturno_entradaAntesDeMedianoche() {
        Turno t = turno("22:00", "06:00");
        LocalDateTime inicio = HorarioTurno.inicioProgramado(t, dt("2026-11-02T21:50"));
        assertEquals(dt("2026-11-02T22:00"), inicio);
        assertEquals(dt("2026-11-03T06:00"), HorarioTurno.finProgramado(t, inicio));
        assertEquals(480, HorarioTurno.duracionMinutos(t));
    }

    @Test
    void turnoNocturno_llegadaTardeDespuesDeMedianoche_perteneceAlTurnoDelDiaAnterior() {
        Turno t = turno("22:00", "06:00");
        LocalDateTime entrada = dt("2026-11-03T00:15");
        LocalDateTime inicio = HorarioTurno.inicioProgramado(t, entrada);
        assertEquals(dt("2026-11-02T22:00"), inicio);
        assertEquals(135, HorarioTurno.minutosTarde(inicio, 10, entrada));
    }

    @Test
    void entradaNocturnaFueraDeUnTurnoDiurno_quedaEnElMismoDia_noEnElTurnoDeManana() {
        // Turno 06:00–12:00, marca a las 21:26: no es una llegada temprana al turno de mañana
        LocalDateTime entrada = LocalDateTime.of(2026, 12, 18, 21, 26);
        assertThat(HorarioTurno.inicioProgramado(turno("06:00", "12:00"), entrada))
                .isEqualTo(LocalDateTime.of(2026, 12, 18, 6, 0));
    }

    @Test
    void llegadaTempranaCercaDelTurno_perteneceAlTurnoSiguiente() {
        // Turno 06:00–12:00, marca a las 03:00: dentro de las 4 h previas, es el turno de ese día
        LocalDateTime entrada = LocalDateTime.of(2026, 12, 18, 3, 0);
        assertThat(HorarioTurno.inicioProgramado(turno("06:00", "12:00"), entrada))
                .isEqualTo(LocalDateTime.of(2026, 12, 18, 6, 0));
        // Turno 06:00–12:00, marca a las 02:30 del 19: es el turno del 19
        assertThat(HorarioTurno.inicioProgramado(turno("06:00", "12:00"), LocalDateTime.of(2026, 12, 19, 2, 30)))
                .isEqualTo(LocalDateTime.of(2026, 12, 19, 6, 0));
    }

    @Test
    void minutosTarde_respetaLaTolerancia() {
        LocalDateTime inicio = dt("2026-11-02T06:00");
        assertEquals(0, HorarioTurno.minutosTarde(inicio, 10, dt("2026-11-02T05:45")));
        assertEquals(0, HorarioTurno.minutosTarde(inicio, 10, dt("2026-11-02T06:10")));
        assertEquals(11, HorarioTurno.minutosTarde(inicio, 10, dt("2026-11-02T06:11")));
    }

    @Test
    void distancia_aproximadaEnMetros() {
        // ~111 m por cada milésima de grado de latitud
        double d = HorarioTurno.distanciaMetros(2.9273, -75.2819, 2.9283, -75.2819);
        assertEquals(111, d, 2);
        assertEquals(0, HorarioTurno.distanciaMetros(2.9273, -75.2819, 2.9273, -75.2819), 0.001);
    }

    @Test
    void diasLaborales_porDefectoTodosYSeRespetaLaSeleccion() {
        Turno t = turno("06:00", "14:00");
        assertTrue(t.seTrabaja(java.time.DayOfWeek.SUNDAY));
        t.setDiasLaborales(java.util.EnumSet.range(java.time.DayOfWeek.MONDAY, java.time.DayOfWeek.SATURDAY));
        assertTrue(t.seTrabaja(java.time.DayOfWeek.SATURDAY));
        assertFalse(t.seTrabaja(java.time.DayOfWeek.SUNDAY));
    }

    @Test
    void converter_vacioEquivaleATodosLosDias() {
        var c = new com.festival.entity.DiasSemanaConverter();
        assertEquals(7, c.convertToEntityAttribute(null).size());
        var lunVie = java.util.EnumSet.range(java.time.DayOfWeek.MONDAY, java.time.DayOfWeek.FRIDAY);
        assertEquals(lunVie, c.convertToEntityAttribute(c.convertToDatabaseColumn(lunVie)));
    }
}
