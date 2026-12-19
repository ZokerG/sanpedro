package com.festival.application.service.nomina.calculo;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class FestivosColombiaTest {

    @Test
    void festivos2026_son18_yIncluyenTrasladados() {
        assertThat(FestivosColombia.delAnio(2026)).containsExactlyInAnyOrder(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 12), LocalDate.of(2026, 3, 23),
                LocalDate.of(2026, 4, 2), LocalDate.of(2026, 4, 3), LocalDate.of(2026, 5, 1),
                LocalDate.of(2026, 5, 18), LocalDate.of(2026, 6, 8), LocalDate.of(2026, 6, 15),
                LocalDate.of(2026, 6, 29), LocalDate.of(2026, 7, 20), LocalDate.of(2026, 8, 7),
                LocalDate.of(2026, 8, 17), LocalDate.of(2026, 10, 12), LocalDate.of(2026, 11, 2),
                LocalDate.of(2026, 11, 16), LocalDate.of(2026, 12, 8), LocalDate.of(2026, 12, 25));
    }

    @Test
    void domingoYFestivoSonDiasDeDescanso() {
        assertThat(FestivosColombia.esDescanso(LocalDate.of(2026, 12, 20))).isTrue();  // domingo
        assertThat(FestivosColombia.esDescanso(LocalDate.of(2026, 12, 8))).isTrue();   // festivo martes
        assertThat(FestivosColombia.esDescanso(LocalDate.of(2026, 12, 16))).isFalse();
    }
}
