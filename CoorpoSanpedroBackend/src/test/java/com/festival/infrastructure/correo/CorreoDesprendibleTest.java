package com.festival.infrastructure.correo;

import com.festival.application.dto.configuracion.EmpresaDTO;
import com.festival.infrastructure.pdf.DesprendibleNominaPdf;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class CorreoDesprendibleTest {

    static DesprendibleNominaPdf.Datos muestra() throws Exception {
        Class<?> c = Class.forName("com.festival.infrastructure.pdf.DesprendibleNominaPdfTest");
        Method m = c.getDeclaredMethod("muestra");
        m.setAccessible(true);
        return (DesprendibleNominaPdf.Datos) m.invoke(null);
    }

    static CorreoDesprendible.Datos datos(EmpresaDTO e, boolean logo, String estado) throws Exception {
        var p = muestra();
        return new CorreoDesprendible.Datos(e, logo, p.liquidacion(), "Ana María", p.desde(), p.hasta(), p.planta(),
                LocalDate.of(2026, 12, 16), estado);
    }

    @Test
    void plantillaCompleta_sinMarcadoresSueltos_yConDatosClave() throws Exception {
        var muestra = muestra();
        var msg = CorreoDesprendible.construir(datos(muestra.empresa(), true, "PAGADA"));
        assertThat(msg.asunto()).isEqualTo("Tu desprendible de pago · 1 de diciembre de 2026 al 15 de diciembre de 2026");
        assertThat(msg.html()).doesNotContain("{{").contains("cid:logo-empresa", "Hola, Ana María", "$ 1.112.098",
                "Pagado el 16 de diciembre de 2026", "Planta Funza", "#C0392B", "nomina@empresa.com");
        assertThat(msg.texto()).contains("NETO A PAGAR: $ 1.112.098", "Equipo de Alpha Digital");
        String salida = System.getProperty("correo.salida");
        if (salida != null) {
            String sinLogo = CorreoDesprendible.construir(datos(muestra.empresa(), false, "APROBADA")).html();
            // Para la vista previa local, el logo incrustado se reemplaza por uno de ejemplo
            Files.writeString(Path.of(salida), msg.html().replace("cid:logo-empresa", "logo-ejemplo.png"));
            Files.writeString(Path.of(salida.replace(".html", "-sin-logo.html")), sinLogo);
        }
    }

    @Test
    void escapaTextoDelUsuario_yUsaInicialesSinLogo() throws Exception {
        var e = new EmpresaDTO("Pérez & Hijos <SAS>", "900", null, null, null, null, null, null, null, null, null, null,
                "rojo", null, null);
        var msg = CorreoDesprendible.construir(datos(e, false, "APROBADA"));
        assertThat(msg.html()).contains("Pérez &amp; Hijos &lt;SAS&gt;").doesNotContain("<SAS>").doesNotContain("cid:")
                .contains(">PH<", "#C0392B", "Aprobado · pendiente de pago");
    }

    @Test
    void soloPngYJpgSeIncrustan() {
        assertThat(CorreoDesprendible.logoCompatible("image/png")).isTrue();
        assertThat(CorreoDesprendible.logoCompatible("image/jpeg")).isTrue();
        assertThat(CorreoDesprendible.logoCompatible("image/webp")).isFalse();
        assertThat(CorreoDesprendible.logoCompatible(null)).isFalse();
    }
}
