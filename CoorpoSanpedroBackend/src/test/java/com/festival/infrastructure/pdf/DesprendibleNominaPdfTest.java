package com.festival.infrastructure.pdf;

import com.festival.application.dto.configuracion.EmpresaDTO;
import com.festival.application.dto.nomina.LiquidacionDTO;
import com.festival.application.service.nomina.calculo.Minutos;
import com.festival.entity.FormaPagoNomina;
import com.festival.entity.NovedadNomina;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DesprendibleNominaPdfTest {

    @Test
    void numerosEnLetras() {
        assertThat(NumeroEnLetras.pesos(1_090_548)).isEqualTo("Un millón noventa mil quinientos cuarenta y ocho pesos M/CTE");
        assertThat(NumeroEnLetras.pesos(2_000_000)).isEqualTo("Dos millones de pesos M/CTE");
        assertThat(NumeroEnLetras.pesos(21_100)).isEqualTo("Veintiún mil cien pesos M/CTE");
        assertThat(NumeroEnLetras.pesos(101_000)).isEqualTo("Ciento un mil pesos M/CTE");
    }

    @Test
    void generaElDesprendibleConLosDatosClave() throws Exception {
        byte[] pdf = DesprendibleNominaPdf.generar(muestra());
        assertThat(new String(pdf, 0, 5)).isEqualTo("%PDF-");
        try (var doc = Loader.loadPDF(pdf)) {
            String texto = new PDFTextStripper().getText(doc);
            assertThat(texto).contains("COMPROBANTE DE PAGO DE NÓMINA", "Ana María Pérez Gómez", "NETO A PAGAR",
                    "$ 1.112.098", "Detalle de jornadas", "Recibí conforme");
        }
        String salida = System.getProperty("desprendible.salida");
        if (salida != null) Files.write(Path.of(salida), pdf);
    }

    static DesprendibleNominaPdf.Datos muestra() {
        EmpresaDTO e = new EmpresaDTO("Alpha Digital S.A.S.", "901.234.567-8", "Alpha Digital", "Cra 45 # 12-30",
                "Bogotá", "601 555 0101", "nomina@empresa.com", null, "Laura Gómez", "CC", "52.111.222",
                "Gerente general", "#C0392B", null, null);
        List<LiquidacionDTO.Dia> dias = new ArrayList<>();
        for (LocalDate d = LocalDate.of(2026, 12, 1); !d.isAfter(LocalDate.of(2026, 12, 15)); d = d.plusDays(1)) {
            if (d.getDayOfMonth() == 6) continue;   // domingo de descanso
            boolean noche = d.getDayOfMonth() % 5 == 0, fest = d.getDayOfMonth() == 8 || d.getDayOfMonth() == 13;
            boolean extra = d.getDayOfMonth() % 3 == 1;
            LocalDateTime in = d.atTime(noche ? 14 : 6, 0), out = in.plusHours(8).plusMinutes(extra ? 90 : 0);
            Minutos m = fest ? new Minutos(0, 0, 420, 0, 0, 0, 0, 0)
                    : noche ? new Minutos(300, 120, 0, 0, 0, extra ? 90 : 0, 0, 0)
                    : new Minutos(420, 0, 0, 0, extra ? 90 : 0, 0, 0, 0);
            dias.add(new LiquidacionDTO.Dia(d, in, out, m));
        }
        LiquidacionDTO l = new LiquidacionDTO(101L, 10L, "Ana María Pérez Gómez", "1.020.304.050", "Operaria de planta",
                null, FormaPagoNomina.SALARIO, new BigDecimal("2100000"), null, new BigDecimal("10000"), 15, dias.size(), 1,
                new Minutos(4500, 240, 420, 0, 450, 120, 0, 0), new BigDecimal("1050000"), new BigDecimal("71700"),
                new BigDecimal("114750"), new BigDecimal("124548"), new BigDecimal("50000"), new BigDecimal("200000"),
                new BigDecimal("49450"), new BigDecimal("49450"), new BigDecimal("1410998"), new BigDecimal("298900"),
                new BigDecimal("1112098"),
                List.of(new LiquidacionDTO.Novedad(1L, NovedadNomina.Tipo.BONIFICACION, "Bono por cumplimiento", new BigDecimal("50000")),
                        new LiquidacionDTO.Novedad(2L, NovedadNomina.Tipo.DESCUENTO, "Anticipo 5 de diciembre", new BigDecimal("200000"))),
                dias, null, 14, false,
                List.of(new LiquidacionDTO.Falta(LocalDate.of(2026, 12, 9), true)), List.of(), null);
        return new DesprendibleNominaPdf.Datos(e, null, l, 7L, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 15),
                "Planta Funza", LocalDate.of(2026, 12, 16), "PAGADA", LocalDateTime.of(2026, 12, 16, 10, 30));
    }
}
