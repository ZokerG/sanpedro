package com.festival.infrastructure.correo;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CorreoItinerarioTest {

    static final LocalDate LUNES = LocalDate.of(2026, 12, 21);

    static List<CorreoItinerario.Dia> semana() {
        List<CorreoItinerario.Dia> d = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            d.add(new CorreoItinerario.Dia(LUNES.plusDays(i), "Palermo", "Km 3", "Mañana", "06:00–14:00", null,
                    false, false, false, "Palermo"));
        }
        d.set(1, new CorreoItinerario.Dia(LUNES.plusDays(1), "Funza", "Cl 10 # 5", "Tarde", "14:00–22:00", "Llevar EPP",
                true, true, false, "Palermo"));
        d.set(3, new CorreoItinerario.Dia(LUNES.plusDays(3), "Funza", null, null, null, null, false, true, true, "Palermo"));
        return d;
    }

    @Test
    void listaLosSieteDiasConPlantaYHorario() {
        CorreoDesprendible.Mensaje m = CorreoItinerario.construir(new CorreoItinerario.Datos(CorreoBienvenidaTest.empresa(),
                false, "Ana", LUNES, semana()));
        assertThat(m.asunto()).isEqualTo("Tu itinerario de la semana del 21/12");
        assertThat(m.html()).contains("Funza", "14:00–22:00", "Tu planta de siempre: Palermo", "Llevar EPP", "Cl 10 # 5")
                .doesNotContain("{{").doesNotContain("null");
        assertThat(m.texto()).contains("Funza", "14:00–22:00", "Tu planta de siempre: Palermo");
    }

    @Test
    void marcaCambiosYQuitadas() {
        CorreoDesprendible.Mensaje m = CorreoItinerario.construir(new CorreoItinerario.Datos(CorreoBienvenidaTest.empresa(),
                false, "Ana", LUNES, semana()));
        assertThat(m.html()).contains("Cambió", "Ya no vas a Funza");
        assertThat(m.texto()).contains("Ya no vas a Funza");
    }
}
