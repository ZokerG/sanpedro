package com.festival.application.service.correo;

import com.festival.application.usecase.contrato.ContratoUseCase;
import com.festival.entity.AlertaCorreo;
import com.festival.entity.EstadoAlertaCorreo;
import com.festival.infrastructure.persistence.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.*;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Prellenado bajo demanda al abrir «Crear solicitud» en una alerta que la IA no prellenó al llegar. */
class PrellenarAlertaTest {

    BuzonGmail buzon = mock(BuzonGmail.class);
    AlertaCorreoRepository alertas = mock(AlertaCorreoRepository.class);
    EnriquecedorAlertas enriquecedor = mock(EnriquecedorAlertas.class);
    CorreoService servicio;
    AlertaCorreo alerta;
    CorreoEntrante correo = new CorreoEntrante("m1", "t1", "cristo@italcol.com", "SCN 2090", "texto",
            Instant.parse("2026-12-19T18:33:00Z"), List.of(), List.of());

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-19T19:00:00Z"), ZoneId.of("America/Bogota"));
        servicio = new CorreoService(buzon, new ReglasCorreo(), mock(ConexionCorreoRepository.class), alertas,
                mock(ClienteRepository.class), mock(ContratoRepository.class), enriquecedor, mock(ContratoUseCase.class), clock, "Solicitudes");
        alerta = new AlertaCorreo();
        alerta.setId(1L);
        alerta.setGmailId("m1");
        alerta.setRemitente("cristo@italcol.com");
        alerta.setMotivo("DOMINIO");
        alerta.setFecha(Instant.parse("2026-12-19T18:33:00Z"));
        alerta.setAdjuntos("[]");
        when(alertas.findById(1L)).thenReturn(Optional.of(alerta));
        when(alertas.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void sinPrellenado_leeElCorreoDeGmail_yLoPrellena() {
        when(buzon.mensaje("m1")).thenReturn(correo);
        when(enriquecedor.prellenarAhora(alerta, correo)).thenAnswer(i -> { alerta.setPrellenado("{\"titulo\":\"Carros\"}"); return true; });
        var dto = servicio.prellenar(1L);
        assertThat(dto.prellenado()).isNotNull();
        verify(alertas).save(alerta);
    }

    @Test
    void yaPrellenada_noVuelveAConsultarNiGmailNiLaIa() {
        alerta.setPrellenado("{\"titulo\":\"Carros\"}");
        servicio.prellenar(1L);
        verifyNoInteractions(buzon);
        verify(enriquecedor, never()).prellenarAhora(any(), any());
    }

    @Test
    void siGmailFalla_devuelveLaAlertaSinPrellenado() {
        when(buzon.mensaje("m1")).thenThrow(new IllegalStateException("sin permiso"));
        var dto = servicio.prellenar(1L);
        assertThat(dto.prellenado()).isNull();
        verify(enriquecedor, never()).prellenarAhora(any(), any());
    }

    @Test
    void alertaYaAtendida_noSePrellena() {
        alerta.setEstado(EstadoAlertaCorreo.DESCARTADA);
        assertThatThrownBy(() -> servicio.prellenar(1L)).isInstanceOf(IllegalStateException.class);
    }
}
