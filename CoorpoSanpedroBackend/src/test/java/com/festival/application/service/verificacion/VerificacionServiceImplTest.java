package com.festival.application.service.verificacion;

import com.festival.application.dto.biometria.EstadoBiometria;
import com.festival.application.usecase.biometria.BiometriaUseCase;
import com.festival.entity.*;
import com.festival.infrastructure.persistence.repository.FotoReferenciaRepository;
import com.festival.infrastructure.persistence.repository.MarcacionAsistenciaRepository;
import com.festival.infrastructure.rekognition.ComparadorRostros;
import com.festival.infrastructure.s3.S3StorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class VerificacionServiceImplTest {

    private MarcacionAsistenciaRepository marcaciones;
    private FotoReferenciaRepository fotos;
    private BiometriaUseCase biometria;
    private ComparadorRostros comparador;
    private VerificacionServiceImpl servicio;
    private MarcacionAsistencia marcacion;

    @BeforeEach
    void preparar() {
        marcaciones = mock(MarcacionAsistenciaRepository.class);
        fotos = mock(FotoReferenciaRepository.class);
        biometria = mock(BiometriaUseCase.class);
        comparador = mock(ComparadorRostros.class);
        S3StorageService s3 = mock(S3StorageService.class);
        when(s3.downloadFile(anyString())).thenReturn(new byte[]{1});
        when(comparador.habilitado()).thenReturn(true);
        when(comparador.umbral()).thenReturn(90.0);

        servicio = new VerificacionServiceImpl(marcaciones, fotos, biometria, comparador, s3,
                mock(PlatformTransactionManager.class),
                Clock.fixed(Instant.parse("2026-12-13T12:00:00Z"), ZoneId.of("America/Bogota")));

        Personal p = new Personal();
        p.setId(7L);
        Asistencia a = new Asistencia();
        a.setPersonal(p);
        marcacion = new MarcacionAsistencia();
        marcacion.setId(1L);
        marcacion.setAsistencia(a);
        marcacion.setFotoRuta("asistencia/x.jpg");
        marcacion.setEstadoVerificacion(EstadoVerificacion.PENDIENTE);

        when(marcaciones.idsPorEstado(eq(EstadoVerificacion.PENDIENTE), any())).thenReturn(List.of(1L));
        when(marcaciones.findById(1L)).thenReturn(Optional.of(marcacion));
        FotoReferencia ref = new FotoReferencia();
        ref.setFotoRuta("biometria/7/ref.jpg");
        when(fotos.findByPersonalIdOrderByFechaAsc(7L)).thenReturn(List.of(ref));
        when(biometria.estados(any())).thenReturn(Map.of(7L, new EstadoBiometria("REGISTRADO", 1)));
    }

    @Test
    void similitudAltaQuedaVerificada() {
        when(comparador.similitudMaxima(any(), any())).thenReturn(98.76);
        assertEquals(1, servicio.procesarPendientes());
        assertEquals(EstadoVerificacion.VERIFICADA, marcacion.getEstadoVerificacion());
        assertEquals(98.8, marcacion.getSimilitud());
    }

    @Test
    void similitudBajaVaARevision() {
        when(comparador.similitudMaxima(any(), any())).thenReturn(42.0);
        servicio.procesarPendientes();
        assertEquals(EstadoVerificacion.REVISION, marcacion.getEstadoVerificacion());
        assertTrue(marcacion.getMotivoVerificacion().contains("42"));
    }

    @Test
    void sinAutorizacionVigenteNoSeEnviaAAws() {
        when(biometria.estados(any())).thenReturn(Map.of(7L, new EstadoBiometria("REVOCADO", 0)));
        servicio.procesarPendientes();
        assertEquals(EstadoVerificacion.SIN_BIOMETRIA, marcacion.getEstadoVerificacion());
        verify(comparador, never()).similitudMaxima(any(), any());
    }

    @Test
    void fotoSinRostroVaARevision() {
        when(comparador.similitudMaxima(any(), any()))
                .thenThrow(new ComparadorRostros.FotoNoComparable("No se encontró un rostro claro."));
        servicio.procesarPendientes();
        assertEquals(EstadoVerificacion.REVISION, marcacion.getEstadoVerificacion());
    }

    @Test
    void configuracionInvalidaDejaLaMarcacionPendiente() {
        when(comparador.similitudMaxima(any(), any()))
                .thenThrow(new ComparadorRostros.ConfiguracionInvalida("llaves", null));
        assertEquals(0, servicio.procesarPendientes());
        assertEquals(EstadoVerificacion.PENDIENTE, marcacion.getEstadoVerificacion());
        assertNull(marcacion.getIntentosVerificacion());
    }

    @Test
    void errorTemporalSumaIntentoYSiguePendiente() {
        when(comparador.similitudMaxima(any(), any())).thenThrow(new RuntimeException("timeout"));
        servicio.procesarPendientes();
        assertEquals(EstadoVerificacion.PENDIENTE, marcacion.getEstadoVerificacion());
        assertEquals(1, marcacion.getIntentosVerificacion());
    }

    // ─── Verificación al marcar ─────────────────────────────────────────────

    private Personal trabajador() {
        Personal p = new Personal();
        p.setId(7L);
        p.setPrimerNombre("Ana");
        p.setPrimerApellido("Pérez");
        return p;
    }

    @Test
    void alMarcarRostroQueCoincideQuedaVerificado() {
        when(comparador.similitudMaxima(any(), any())).thenReturn(97.0);
        var r = servicio.verificarAlMarcar(trabajador(), new byte[]{1});
        assertEquals(EstadoVerificacion.VERIFICADA, r.estado());
        assertEquals(97.0, r.similitud());
    }

    @Test
    void alMarcarRostroDistintoSeRechaza() {
        when(comparador.similitudMaxima(any(), any())).thenReturn(12.0);
        var e = assertThrows(IllegalArgumentException.class, () -> servicio.verificarAlMarcar(trabajador(), new byte[]{1}));
        assertTrue(e.getMessage().contains("no coincide"));
    }

    @Test
    void alMarcarSinRostroClaroSeRechaza() {
        when(comparador.similitudMaxima(any(), any()))
                .thenThrow(new ComparadorRostros.FotoNoComparable("No se encontró un rostro claro."));
        assertThrows(IllegalArgumentException.class, () -> servicio.verificarAlMarcar(trabajador(), new byte[]{1}));
    }

    @Test
    void alMarcarConAwsMalConfiguradoQuedaPendiente() {
        when(comparador.similitudMaxima(any(), any()))
                .thenThrow(new ComparadorRostros.ConfiguracionInvalida("permisos", null));
        assertEquals(EstadoVerificacion.PENDIENTE, servicio.verificarAlMarcar(trabajador(), new byte[]{1}).estado());
    }

    @Test
    void alMarcarConAwsCaidoQuedaPendiente() {
        when(comparador.similitudMaxima(any(), any())).thenThrow(new RuntimeException("timeout"));
        assertEquals(EstadoVerificacion.PENDIENTE, servicio.verificarAlMarcar(trabajador(), new byte[]{1}).estado());
    }

    @Test
    void alMarcarConVerificacionApagadaQuedaPendiente() {
        when(comparador.habilitado()).thenReturn(false);
        assertEquals(EstadoVerificacion.PENDIENTE, servicio.verificarAlMarcar(trabajador(), new byte[]{1}).estado());
        verify(comparador, never()).similitudMaxima(any(), any());
    }

    @Test
    void apagadaNoProcesaNada() {
        when(comparador.habilitado()).thenReturn(false);
        assertEquals(0, servicio.procesarPendientes());
        verify(marcaciones, never()).idsPorEstado(any(), any());
    }

    // ─── Revisión de novedades de ubicación ───

    private Usuario admin() {
        Usuario u = new Usuario();
        u.setId(1L);
        u.setEmail("admin@example.com");
        return u;
    }

    @Test
    void revisarSoloUbicacion_noCambiaEstadoFacial() {
        Planta planta = new Planta("Norte");
        marcacion.getAsistencia().setPlanta(planta);
        marcacion.setEstadoVerificacion(EstadoVerificacion.VERIFICADA);
        marcacion.setEstadoUbicacion(EstadoUbicacion.NO_VERIFICADA);

        servicio.revisar(1L, new com.festival.application.dto.verificacion.RevisionRequestDTO(true, null), admin());

        assertEquals(EstadoVerificacion.VERIFICADA, marcacion.getEstadoVerificacion());
        assertEquals(Boolean.TRUE, marcacion.getRevisionAprobada());
        assertEquals("admin@example.com", marcacion.getRevisadoPor());
        assertNotNull(marcacion.getRevisadoEn());
    }

    @Test
    void revisarSinNovedades_409() {
        marcacion.setEstadoVerificacion(EstadoVerificacion.VERIFICADA);
        marcacion.setEstadoUbicacion(EstadoUbicacion.VERIFICADA);
        assertThrows(IllegalStateException.class, () -> servicio.revisar(1L,
                new com.festival.application.dto.verificacion.RevisionRequestDTO(true, null), admin()));
    }

    @Test
    void resumen_cuentaUbicacionNoVerificada() {
        when(marcaciones.countByEstadoUbicacionAndRevisadoEnIsNull(EstadoUbicacion.NO_VERIFICADA)).thenReturn(4L);
        assertEquals(4L, servicio.resumen().ubicacionNoVerificada());
    }

    @Test
    void revisarSinBiometria_sigueSiendoPosible() {
        marcacion.getAsistencia().setPlanta(new Planta("Norte"));
        marcacion.setEstadoVerificacion(EstadoVerificacion.SIN_BIOMETRIA);
        servicio.revisar(1L, new com.festival.application.dto.verificacion.RevisionRequestDTO(true, null), admin());
        assertEquals(EstadoVerificacion.APROBADA, marcacion.getEstadoVerificacion());
    }
}
