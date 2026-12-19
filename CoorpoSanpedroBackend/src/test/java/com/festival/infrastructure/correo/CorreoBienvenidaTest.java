package com.festival.infrastructure.correo;

import com.festival.application.dto.configuracion.EmpresaDTO;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class CorreoBienvenidaTest {

    public static EmpresaDTO empresa() {
        return new EmpresaDTO("Alpha Digital S.A.S.", "901.234.567-8", "Alpha Digital", "Cra 45 # 12-30", "Bogotá",
                "3001234567", "rrhh@alpha.co", null, null, null, null, null, "#1F6FEB", null, null);
    }

    @Test
    void incluyeNombreCargoPlantaYTurno() {
        CorreoDesprendible.Mensaje m = CorreoBienvenida.construir(new CorreoBienvenida.Datos(empresa(), false, "Ana",
                "Operaria", "Palermo", "Km 3 vía Funza", "Mañana · 06:00–14:00"));
        assertThat(m.asunto()).isEqualTo("Bienvenido(a) a Alpha Digital");
        assertThat(m.html()).contains("Ana", "Operaria", "Palermo", "Km 3 vía Funza", "06:00–14:00", "#1F6FEB");
        assertThat(m.texto()).contains("Ana", "Operaria", "Palermo", "06:00–14:00");
    }

    @Test
    void omiteDatosNulos() {
        CorreoDesprendible.Mensaje m = CorreoBienvenida.construir(new CorreoBienvenida.Datos(empresa(), false, "Ana",
                null, "Palermo", null, null));
        assertThat(m.html()).doesNotContain("null").doesNotContain("{{");
        assertThat(m.texto()).doesNotContain("null");
    }

    @Test
    void escapaHtml() {
        CorreoDesprendible.Mensaje m = CorreoBienvenida.construir(new CorreoBienvenida.Datos(empresa(), false, "<b>x</b>",
                null, "Palermo", null, null));
        assertThat(m.html()).contains("&lt;b&gt;x&lt;/b&gt;").doesNotContain("<b>x</b>");
    }
}
