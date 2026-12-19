package com.festival.application.service.asistencia;

import com.festival.application.dto.asistencia.AusenciaDTO;
import com.festival.application.dto.asistencia.AusenciaRequestDTO;
import com.festival.entity.*;
import com.festival.infrastructure.persistence.repository.AsistenciaRepository;
import com.festival.infrastructure.persistence.repository.AusenciaRepository;
import com.festival.infrastructure.security.AccesoEncargada;
import com.festival.infrastructure.web.exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.*;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AusenciaServiceImplTest {

    private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");
    private static final LocalDate HOY = LocalDate.of(2026, 12, 14);

    private AusenciaRepository ausencias;
    private AsistenciaRepository asistencias;
    private AusenciaServiceImpl servicio;
    private final Usuario encargada = new Usuario();
    private Personal ana;

    @BeforeEach
    void setUp() {
        ausencias = mock(AusenciaRepository.class);
        asistencias = mock(AsistenciaRepository.class);
        AccesoEncargada acceso = mock(AccesoEncargada.class);
        Clock clock = Clock.fixed(HOY.atTime(9, 0).atZone(BOGOTA).toInstant(), BOGOTA);
        servicio = new AusenciaServiceImpl(ausencias, asistencias, acceso, clock);

        encargada.setId(5L);
        encargada.setEmail("encargada@example.com");
        Planta norte = new Planta("Norte");
        norte.setId(10L);
        ana = new Personal();
        ana.setId(7L);
        ana.setPrimerNombre("Ana");
        ana.setPrimerApellido("Ruiz");
        ana.setPlanta(norte);
        when(acceso.trabajadorDeEncargada(encargada, 10L, 7L)).thenReturn(ana);
        when(asistencias.findFirstByPersonalIdAndFechaOrderByHoraEntradaDesc(7L, HOY)).thenReturn(Optional.empty());
        when(ausencias.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void registra_conMotivo() {
        AusenciaDTO dto = servicio.registrar(encargada, 7L, new AusenciaRequestDTO(10L, MotivoAusencia.INCAPACIDAD, " gripa "));
        ArgumentCaptor<Ausencia> guardada = ArgumentCaptor.forClass(Ausencia.class);
        verify(ausencias).save(guardada.capture());
        assertThat(guardada.getValue().getFecha()).isEqualTo(HOY);
        assertThat(guardada.getValue().getDetalle()).isEqualTo("gripa");
        assertThat(guardada.getValue().getRegistradaPor()).isEqualTo("encargada@example.com");
        assertThat(dto.motivoEtiqueta()).isEqualTo("Incapacidad médica");
    }

    @Test
    void otroSinDetalle_rechazado() {
        assertThatThrownBy(() -> servicio.registrar(encargada, 7L, new AusenciaRequestDTO(10L, MotivoAusencia.OTRO, "  ")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Escribe el motivo de la ausencia.");
    }

    @Test
    void detalleLargo_rechazado() {
        assertThatThrownBy(() -> servicio.registrar(encargada, 7L, new AusenciaRequestDTO(10L, MotivoAusencia.OTRO, "x".repeat(101))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("El motivo no puede tener más de 100 caracteres.");
    }

    @Test
    void conEntradaHoy_rechazado() {
        when(asistencias.findFirstByPersonalIdAndFechaOrderByHoraEntradaDesc(7L, HOY)).thenReturn(Optional.of(new Asistencia()));
        assertThatThrownBy(() -> servicio.registrar(encargada, 7L, new AusenciaRequestDTO(10L, MotivoAusencia.PERMISO, null)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Ana Ruiz ya tiene entrada hoy.");
        verify(ausencias, never()).save(any());
    }

    @Test
    void yaAusenteHoy_409() {
        when(ausencias.existsByPersonalIdAndFecha(7L, HOY)).thenReturn(true);
        assertThatThrownBy(() -> servicio.registrar(encargada, 7L, new AusenciaRequestDTO(10L, MotivoAusencia.PERMISO, null)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Ana Ruiz ya está registrado como ausente hoy.");
    }

    @Test
    void quitarHoy_borra() {
        Ausencia a = new Ausencia();
        when(ausencias.findByPersonalIdAndFecha(7L, HOY)).thenReturn(Optional.of(a));
        servicio.quitarHoy(encargada, 10L, 7L);
        verify(ausencias).delete(a);
    }

    @Test
    void quitarSinAusenciaDeHoy_404() {
        when(ausencias.findByPersonalIdAndFecha(7L, HOY)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> servicio.quitarHoy(encargada, 10L, 7L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("No hay ausencia registrada hoy.");
    }
}
