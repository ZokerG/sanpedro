package com.festival.application.service.correo;

import com.festival.application.dto.contrato.ContratoDetalleDTO;
import com.festival.application.dto.contrato.ContratoRequestDTO;
import com.festival.application.service.contrato.ArchivoAdjunto;
import com.festival.application.usecase.contrato.ContratoUseCase;
import com.festival.entity.*;
import com.festival.infrastructure.persistence.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.*;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ConvertirAlertaTest {

    BuzonGmail buzon;
    AlertaCorreoRepository alertas;
    ContratoRepository contratos;
    ContratoUseCase contratoUseCase;
    CorreoService servicio;
    AlertaCorreo alerta;
    Usuario admin;
    ContratoRequestDTO dto = new ContratoRequestDTO(7L, "SCN 5667", "Corrección de fugas", null, null, null, null, null,
            null, null, null, null, null, null);

    @BeforeEach
    void setUp() {
        buzon = mock(BuzonGmail.class);
        alertas = mock(AlertaCorreoRepository.class);
        contratos = mock(ContratoRepository.class);
        contratoUseCase = mock(ContratoUseCase.class);
        Clock clock = Clock.fixed(Instant.parse("2026-12-16T15:00:00Z"), ZoneId.of("America/Bogota"));
        servicio = new CorreoService(buzon, new ReglasCorreo(), mock(ConexionCorreoRepository.class), alertas,
                mock(ClienteRepository.class), contratos, mock(EnriquecedorAlertas.class), contratoUseCase, clock, "Solicitudes");
        alerta = new AlertaCorreo();
        alerta.setId(5L);
        alerta.setGmailId("m1");
        alerta.setRemitente("cristo@italcol.com");
        alerta.setMotivo("DOMINIO");
        alerta.setFecha(Instant.parse("2026-12-15T20:20:00Z"));
        alerta.setAdjuntos("[]");
        when(alertas.findById(5L)).thenReturn(Optional.of(alerta));
        when(alertas.save(any())).thenAnswer(i -> i.getArgument(0));
        ContratoDetalleDTO creado = mock(ContratoDetalleDTO.class);
        when(creado.id()).thenReturn(33L);
        when(contratoUseCase.crearDesdeCorreo(any(), anyString(), anyList(), any(), any())).thenReturn(creado);
        Contrato c = new Contrato();
        c.setId(33L);
        when(contratos.findById(33L)).thenReturn(Optional.of(c));
        admin = new Usuario();
        admin.setEmail("admin@empresa.com");
    }

    @SuppressWarnings("unchecked")
    @Test
    void convertir_sinAdjuntos_noGuardaElCorreo() {
        var r = servicio.convertir(5L, dto, admin);
        ArgumentCaptor<List<ArchivoAdjunto>> adj = ArgumentCaptor.forClass(List.class);
        verify(contratoUseCase).crearDesdeCorreo(eq(dto), eq("m1"), adj.capture(), eq(LocalDate.of(2026, 12, 15)), eq(admin));
        assertThat(adj.getValue()).isEmpty();
        verify(buzon, never()).crudo(any());
        assertThat(alerta.getEstado()).isEqualTo(EstadoAlertaCorreo.CONVERTIDA);
        assertThat(alerta.getContrato().getId()).isEqualTo(33L);
        assertThat(alerta.getAtendidaPor()).isEqualTo("admin@empresa.com");
        assertThat(r.contratoId()).isEqualTo(33L);
    }

    @SuppressWarnings("unchecked")
    @Test
    void convertir_conPdf_loIncluye() {
        alerta.setAdjuntos("[{\"attachmentId\":\"a1\",\"nombre\":\"Cotizacion.pdf\",\"tipo\":\"application/pdf\",\"tamano\":10}]");
        when(buzon.adjunto("m1", "a1")).thenReturn(new byte[]{1, 2, 3});
        servicio.convertir(5L, dto, admin);
        ArgumentCaptor<List<ArchivoAdjunto>> adj = ArgumentCaptor.forClass(List.class);
        verify(contratoUseCase).crearDesdeCorreo(any(), any(), adj.capture(), any(), any());
        assertThat(adj.getValue()).singleElement().satisfies(a -> {
            assertThat(a.nombre()).isEqualTo("Cotizacion.pdf");
            assertThat(a.datos()).containsExactly(1, 2, 3);
        });
    }

    @Test
    void convertir_dosVeces_falla() {
        alerta.setEstado(EstadoAlertaCorreo.CONVERTIDA);
        assertThatThrownBy(() -> servicio.convertir(5L, dto, admin))
                .isInstanceOf(IllegalStateException.class).hasMessage("La alerta ya fue atendida.");
        verifyNoInteractions(contratoUseCase);
    }

    @SuppressWarnings("unchecked")
    @Test
    void convertir_noGuardaPng_porqueSonLogos() {
        alerta.setAdjuntos("[{\"attachmentId\":\"a1\",\"nombre\":\"image003.png\",\"tipo\":\"image/png\",\"tamano\":22000},"
                + "{\"attachmentId\":\"a2\",\"nombre\":\"image002.jpg\",\"tipo\":\"image/jpeg\",\"tamano\":29000}]");
        when(buzon.adjunto("m1", "a2")).thenReturn(new byte[]{9});
        servicio.convertir(5L, dto, admin);
        ArgumentCaptor<List<ArchivoAdjunto>> adj = ArgumentCaptor.forClass(List.class);
        verify(contratoUseCase).crearDesdeCorreo(any(), any(), adj.capture(), any(), any());
        assertThat(adj.getValue()).extracting(ArchivoAdjunto::nombre).containsExactly("image002.jpg");
        verify(buzon, never()).adjunto("m1", "a1");
    }
}
