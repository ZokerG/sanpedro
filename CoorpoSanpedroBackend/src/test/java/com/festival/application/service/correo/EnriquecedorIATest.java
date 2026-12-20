package com.festival.application.service.correo;

import com.festival.application.service.contrato.ArchivoAdjunto;
import com.festival.entity.AlertaCorreo;
import com.festival.entity.Cliente;
import com.festival.entity.IntencionCorreo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class EnriquecedorIATest {

    Clasificador clasificador;
    Extractor extractor;
    BuzonGmail buzon;
    com.festival.infrastructure.persistence.repository.PlantaRepository plantas;
    EnriquecedorIA enriquecedor;
    AlertaCorreo alerta;
    CorreoEntrante correo;
    Coincidencia coincidencia;

    @BeforeEach
    void setUp() {
        clasificador = mock(Clasificador.class);
        extractor = mock(Extractor.class);
        buzon = mock(BuzonGmail.class);
        when(clasificador.configurado()).thenReturn(true);
        when(extractor.configurado()).thenReturn(true);
        plantas = mock(com.festival.infrastructure.persistence.repository.PlantaRepository.class);
        com.festival.entity.Planta ibague = new com.festival.entity.Planta();
        ibague.setId(4L);
        ibague.setNombre("Italcol Ibagué");
        ibague.setDireccion("Km 3 vía Picaleña");
        when(plantas.findByActivaTrueOrderByNombreAsc()).thenReturn(List.of(ibague));
        enriquecedor = new EnriquecedorIA(clasificador, extractor, buzon, plantas, 0.80);
        alerta = new AlertaCorreo();
        alerta.setGmailId("m1");
        correo = new CorreoEntrante("m1", "t1", "contacto.empresa@gmail.com", "SCN 5667", "texto",
                Instant.parse("2026-12-15T20:20:00Z"), List.of(),
                List.of(new AdjuntoInfo("a1", "SCN.pdf", "application/pdf", 100), new AdjuntoInfo("a2", "foto.jpg", "image/jpeg", 50)));
        coincidencia = new Coincidencia(new Cliente(), "cristo@italcol.com", "SCN 5667", "DOMINIO");
    }

    ClasificacionCorreo clasif(IntencionCorreo i, double conf) {
        return new ClasificacionCorreo(i, conf, 0.95, 1.0, "{\"crudo\":true}");
    }

    @Test
    void solicitudConfiable_guardaClasificacion_yPrellenado() {
        when(clasificador.clasificar(any(), any())).thenReturn(Optional.of(clasif(IntencionCorreo.SOLICITUD_NUEVA, 0.93)));
        when(buzon.adjunto("m1", "a1")).thenReturn(new byte[]{1});
        when(extractor.extraer(any(), anyList(), anyList())).thenReturn(Optional.of(new Prellenado("Corrección de fugas", null, null,
                LocalDate.of(2026, 12, 16), null, null, null, null, null, null, null)));
        enriquecedor.enriquecer(alerta, correo, coincidencia);
        assertThat(alerta.getIntencion()).isEqualTo(IntencionCorreo.SOLICITUD_NUEVA);
        assertThat(alerta.getConfianza()).isEqualTo(0.93);
        assertThat(alerta.getEsTrabajo()).isEqualTo(0.95);
        assertThat(alerta.getUrgencia()).isEqualTo(1.0);
        assertThat(alerta.getJevCrudo()).isEqualTo("{\"crudo\":true}");
        assertThat(alerta.isRequiereRevision()).isFalse();
        assertThat(alerta.getPrellenado()).contains("\"titulo\":\"Corrección de fugas\"").contains("\"fechaRequerida\":\"2026-12-16\"");
        // Solo los PDF van a Gemini
        verify(buzon).adjunto("m1", "a1");
        verify(buzon, never()).adjunto("m1", "a2");
    }

    @Test
    void confianzaBaja_marcaRevisar_yNoLlamaGemini() {
        when(clasificador.clasificar(any(), any())).thenReturn(Optional.of(clasif(IntencionCorreo.SOLICITUD_NUEVA, 0.55)));
        enriquecedor.enriquecer(alerta, correo, coincidencia);
        assertThat(alerta.isRequiereRevision()).isTrue();
        verify(extractor, never()).extraer(any(), any(), any());
    }

    @Test
    void clasificadorFalla_alertaIgualSeGuarda_yQuedaPorRevisar() {
        when(clasificador.clasificar(any(), any())).thenThrow(new RuntimeException("caído"));
        assertThatCode(() -> enriquecedor.enriquecer(alerta, correo, coincidencia)).doesNotThrowAnyException();
        assertThat(alerta.getIntencion()).isNull();
        assertThat(alerta.isRequiereRevision()).isTrue();
    }

    @Test
    void seguimientoPorReglas_noLoSobrescribeJev() {
        alerta.setIntencion(IntencionCorreo.SEGUIMIENTO);
        when(clasificador.clasificar(any(), any())).thenReturn(Optional.of(clasif(IntencionCorreo.SOLICITUD_NUEVA, 0.9)));
        enriquecedor.enriquecer(alerta, correo, coincidencia);
        assertThat(alerta.getIntencion()).isEqualTo(IntencionCorreo.SEGUIMIENTO);
        assertThat(alerta.getConfianza()).isEqualTo(0.9);
        verify(extractor, never()).extraer(any(), any(), any());
    }

    @Test
    void intencionNinguna_noLlamaGemini() {
        when(clasificador.clasificar(any(), any())).thenReturn(Optional.of(clasif(IntencionCorreo.NINGUNA, 0.95)));
        enriquecedor.enriquecer(alerta, correo, coincidencia);
        verify(extractor, never()).extraer(any(), any(), any());
        assertThat(alerta.getPrellenado()).isNull();
    }

    @Test
    void geminiFalla_alertaSinPrellenado() {
        when(clasificador.clasificar(any(), any())).thenReturn(Optional.of(clasif(IntencionCorreo.ORDEN_COMPRA, 0.9)));
        when(extractor.extraer(any(), anyList(), anyList())).thenThrow(new RuntimeException("429"));
        assertThatCode(() -> enriquecedor.enriquecer(alerta, correo, coincidencia)).doesNotThrowAnyException();
        assertThat(alerta.getIntencion()).isEqualTo(IntencionCorreo.ORDEN_COMPRA);
        assertThat(alerta.getPrellenado()).isNull();
    }

    @Test
    void sinJevConfigurado_porDominio_igualPrellena_ySinMarcarRevisar() {
        when(clasificador.configurado()).thenReturn(false);
        when(extractor.extraer(any(), anyList(), anyList())).thenReturn(Optional.of(new Prellenado("x", null, null, null, null, null, null, null, null, null, null)));
        enriquecedor.enriquecer(alerta, correo, coincidencia);
        verify(clasificador, never()).clasificar(any(), any());
        assertThat(alerta.isRequiereRevision()).isFalse();
        assertThat(alerta.getPrellenado()).contains("\"titulo\":\"x\"");
    }

    @SuppressWarnings("unchecked")
    @Test
    void pdfsMaximoDos_yMaximo5MB() {
        when(clasificador.configurado()).thenReturn(false);
        correo = new CorreoEntrante("m1", "t1", "x@gmail.com", "s", "t", Instant.now(), List.of(), List.of(
                new AdjuntoInfo("a1", "1.pdf", "application/pdf", 100),
                new AdjuntoInfo("a2", "grande.pdf", "application/pdf", 6_000_000),
                new AdjuntoInfo("a3", "3.PDF", "application/octet-stream", 100),
                new AdjuntoInfo("a4", "4.pdf", "application/pdf", 100)));
        when(buzon.adjunto(eq("m1"), anyString())).thenReturn(new byte[]{1});
        when(extractor.extraer(any(), anyList(), anyList())).thenReturn(Optional.empty());
        enriquecedor.enriquecer(alerta, correo, coincidencia);
        var captor = org.mockito.ArgumentCaptor.forClass(List.class);
        verify(extractor).extraer(any(), captor.capture(), anyList());
        assertThat(((List<ArchivoAdjunto>) captor.getValue())).extracting(ArchivoAdjunto::nombre).containsExactly("1.pdf", "3.PDF");
        verify(buzon, never()).adjunto("m1", "a2");
    }

    @SuppressWarnings("unchecked")
    @Test
    void imagenes_seEnvian_sinPng_niPequenas_niGigantes() {
        when(clasificador.configurado()).thenReturn(false);
        correo = new CorreoEntrante("m1", "t1", "x@gmail.com", "s", "t", Instant.now(), List.of(), List.of(
                new AdjuntoInfo("i0", "logo.png", "image/png", 4_000),
                new AdjuntoInfo("i1", "captura.png", "image/png", 200_000),
                new AdjuntoInfo("i2", "foto.JPG", "application/octet-stream", 900_000),
                new AdjuntoInfo("i3", "enorme.jpg", "image/jpeg", 9_000_000),
                new AdjuntoInfo("i4", "b.webp", "image/webp", 50_000),
                new AdjuntoInfo("i5", "c.jpeg", "image/jpeg", 50_000),
                new AdjuntoInfo("i6", "d.png", "image/png", 50_000),
                new AdjuntoInfo("p1", "orden.pdf", "application/pdf", 100_000)));
        when(buzon.adjunto(eq("m1"), anyString())).thenReturn(new byte[]{1});
        when(extractor.extraer(any(), anyList(), anyList())).thenReturn(Optional.empty());
        enriquecedor.enriquecer(alerta, correo, coincidencia);
        var captor = org.mockito.ArgumentCaptor.forClass(List.class);
        verify(extractor).extraer(any(), captor.capture(), anyList());
        var archivos = (List<ArchivoAdjunto>) captor.getValue();
        assertThat(archivos).extracting(ArchivoAdjunto::nombre)
                .containsExactly("orden.pdf", "foto.JPG", "b.webp", "c.jpeg");
        assertThat(archivos).extracting(ArchivoAdjunto::tipo)
                .containsExactly("application/pdf", "image/jpeg", "image/webp", "image/jpeg");
        // Los PNG suelen ser logos de firma: no van al modelo
        verify(buzon, never()).adjunto("m1", "i1");
        verify(buzon, never()).adjunto("m1", "i6");
        verify(buzon, never()).adjunto("m1", "i0");
        verify(buzon, never()).adjunto("m1", "i3");
    }

    @SuppressWarnings("unchecked")
    @Test
    void plantasActivas_seLePasanAlExtractor_yElIdQuedaEnElPrellenado() {
        when(clasificador.configurado()).thenReturn(false);
        when(extractor.extraer(any(), anyList(), anyList())).thenReturn(Optional.of(
                new Prellenado("x", null, null, null, null, null, null, null, null, "Italcol Ibagué", 4L)));
        enriquecedor.enriquecer(alerta, correo, coincidencia);
        var captor = org.mockito.ArgumentCaptor.forClass(List.class);
        verify(extractor).extraer(any(), anyList(), captor.capture());
        assertThat((List<PlantaRef>) captor.getValue()).containsExactly(new PlantaRef(4L, "Italcol Ibagué", "Km 3 vía Picaleña"));
        assertThat(alerta.getPrellenado()).contains("\"plantaId\":4").contains("\"planta\":\"Italcol Ibagué\"");
    }

    @Test
    void prellenarAhora_ignoraLaClasificacion_yGuardaElPrellenado() {
        alerta.setIntencion(IntencionCorreo.SEGUIMIENTO);
        alerta.setRequiereRevision(true);
        when(buzon.adjunto("m1", "a1")).thenReturn(new byte[]{1});
        when(extractor.extraer(any(), anyList(), anyList())).thenReturn(Optional.of(new Prellenado("Carros para micros", null, null,
                null, null, null, "SCN 2090", null, null, null, null)));
        assertThat(enriquecedor.prellenarAhora(alerta, correo)).isTrue();
        assertThat(alerta.getPrellenado()).contains("\"titulo\":\"Carros para micros\"").contains("\"referencia\":\"SCN 2090\"");
        verify(clasificador, never()).clasificar(any(), any());
    }

    @Test
    void prellenarAhora_sinExtractorConfigurado_noHaceNada() {
        when(extractor.configurado()).thenReturn(false);
        assertThat(enriquecedor.prellenarAhora(alerta, correo)).isFalse();
        verify(extractor, never()).extraer(any(), anyList(), anyList());
        assertThat(alerta.getPrellenado()).isNull();
    }
}
