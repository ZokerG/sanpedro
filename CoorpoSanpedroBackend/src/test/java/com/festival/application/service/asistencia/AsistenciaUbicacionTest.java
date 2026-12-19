package com.festival.application.service.asistencia;

import com.festival.application.dto.biometria.EstadoBiometria;
import com.festival.application.dto.ubicacion.UbicacionCelular;
import com.festival.application.dto.verificacion.ResultadoVerificacion;
import com.festival.application.usecase.biometria.BiometriaUseCase;
import com.festival.application.usecase.verificacion.VerificacionUseCase;
import com.festival.entity.*;
import com.festival.infrastructure.persistence.repository.AsistenciaRepository;
import com.festival.infrastructure.persistence.repository.AusenciaRepository;
import com.festival.infrastructure.persistence.repository.MarcacionAsistenciaRepository;
import com.festival.infrastructure.persistence.repository.PersonalRepository;
import com.festival.infrastructure.s3.S3StorageService;
import com.festival.infrastructure.security.AccesoEncargada;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AsistenciaUbicacionTest {

    private static final double LAT = 4.0, LON = -75.0;

    private AccesoEncargada acceso;
    private VerificacionUseCase verificacion;
    private MarcacionAsistenciaRepository marcaciones;
    private AsistenciaRepository asistencias;
    private AusenciaRepository ausencias;
    private AsistenciaServiceImpl servicio;
    private Usuario encargada;
    private Personal personal;
    private final MockMultipartFile foto = new MockMultipartFile("foto", "f.jpg", "image/jpeg", new byte[]{1, 2, 3});

    @BeforeEach
    void setUp() throws Exception {
        acceso = mock(AccesoEncargada.class);
        verificacion = mock(VerificacionUseCase.class);
        marcaciones = mock(MarcacionAsistenciaRepository.class);
        asistencias = mock(AsistenciaRepository.class);
        ausencias = mock(AusenciaRepository.class);
        BiometriaUseCase biometria = mock(BiometriaUseCase.class);
        S3StorageService s3 = mock(S3StorageService.class);
        Clock clock = Clock.fixed(Instant.parse("2026-12-14T13:00:00Z"), ZoneId.of("America/Bogota"));
        servicio = new AsistenciaServiceImpl(asistencias, marcaciones, mock(PersonalRepository.class), acceso,
                biometria, verificacion, s3, ausencias, clock, ServiciosDePrueba.programacion(clock));

        Planta planta = new Planta("Norte");
        planta.setId(10L);
        planta.setLatitud(LAT);
        planta.setLongitud(LON);
        planta.setRadioMetros(150);

        personal = new Personal();
        personal.setId(7L);
        personal.setPrimerNombre("Ana");
        personal.setPrimerApellido("Ruiz");
        personal.setPlanta(planta);

        encargada = new Usuario();
        encargada.setId(5L);
        encargada.setEmail("encargada@example.com");

        when(acceso.trabajadorDeEncargada(eq(encargada), eq(10L), eq(7L), any())).thenReturn(personal);
        when(biometria.estados(any())).thenReturn(Map.of(7L, new EstadoBiometria("REGISTRADO", 3)));
        when(verificacion.verificarAlMarcar(any(), any()))
                .thenReturn(new ResultadoVerificacion(EstadoVerificacion.VERIFICADA, 99.0, null));
        when(s3.uploadFile(anyString(), any())).thenReturn("ruta.jpg");
        when(asistencias.save(any())).thenAnswer(i -> {
            Asistencia a = i.getArgument(0);
            if (a.getId() == null) a.setId(100L);
            return a;
        });
        when(marcaciones.save(any())).thenAnswer(i -> i.getArgument(0));
        when(marcaciones.findByAsistenciaIdIn(any())).thenReturn(List.of());
    }

    @Test
    void fueraDelRadio_noLlamaAVerificacionFacial_niGuarda() {
        UbicacionCelular lejos = new UbicacionCelular(LAT + 0.01, LON, 10.0, false); // ~1,1 km

        assertThatThrownBy(() -> servicio.marcarEntrada(encargada, 10L, lejos, 7L, foto, "clave-1", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("Estás a ");

        verifyNoInteractions(verificacion);
        verify(marcaciones, never()).save(any());
        verify(asistencias, never()).save(any());
    }

    @Test
    void ubicacionDudosa_guardaConNovedad() {
        servicio.marcarEntrada(encargada, 10L, null, 7L, foto, "clave-2", null);

        ArgumentCaptor<MarcacionAsistencia> guardada = ArgumentCaptor.forClass(MarcacionAsistencia.class);
        verify(marcaciones).save(guardada.capture());
        assertThat(guardada.getValue().getEstadoUbicacion()).isEqualTo(EstadoUbicacion.NO_VERIFICADA);
        assertThat(guardada.getValue().getMotivoUbicacion()).isEqualTo("Sin ubicación del celular");
    }

    @Test
    void dentroDelRadio_guardaUbicacionVerificada() {
        UbicacionCelular cerca = new UbicacionCelular(LAT + 0.0005, LON, 15.0, false); // ~55 m

        servicio.marcarEntrada(encargada, 10L, cerca, 7L, foto, "clave-3", null);

        ArgumentCaptor<MarcacionAsistencia> guardada = ArgumentCaptor.forClass(MarcacionAsistencia.class);
        verify(marcaciones).save(guardada.capture());
        MarcacionAsistencia m = guardada.getValue();
        assertThat(m.getEstadoUbicacion()).isEqualTo(EstadoUbicacion.VERIFICADA);
        assertThat(m.getDistanciaMetros()).isBetween(50, 60);
        assertThat(m.getPrecisionMetros()).isEqualTo(15.0);
        assertThat(m.getLatitud()).isEqualTo(LAT + 0.0005);
    }

    @Test
    void entradaConAusencia_rechazada() {
        when(ausencias.existsByPersonalIdAndFecha(7L, java.time.LocalDate.of(2026, 12, 14))).thenReturn(true);
        assertThatThrownBy(() -> servicio.marcarEntrada(encargada, 10L, null, 7L, foto, "clave-4", null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Ana Ruiz está registrado como ausente hoy. Quita la ausencia si llegó.");
        verifyNoInteractions(verificacion);
    }
}
