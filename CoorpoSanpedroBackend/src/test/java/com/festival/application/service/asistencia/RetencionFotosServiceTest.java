package com.festival.application.service.asistencia;

import com.festival.entity.*;
import com.festival.infrastructure.persistence.repository.MarcacionAsistenciaRepository;
import com.festival.infrastructure.s3.S3StorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;

import java.time.*;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RetencionFotosServiceTest {

    private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");
    private static final LocalDateTime AHORA = LocalDateTime.of(2026, 12, 14, 3, 0);

    private MarcacionAsistenciaRepository marcaciones;
    private S3StorageService s3;
    private RetencionFotosService servicio;

    @BeforeEach
    void setUp() {
        marcaciones = mock(MarcacionAsistenciaRepository.class);
        s3 = mock(S3StorageService.class);
        Clock clock = Clock.fixed(AHORA.atZone(BOGOTA).toInstant(), BOGOTA);
        servicio = new RetencionFotosService(marcaciones, s3, clock);
    }

    private static MarcacionAsistencia marcacion(long id, TipoMarcacion tipo, String ruta) {
        Asistencia a = new Asistencia();
        a.setId(100 + id);
        a.setFotoEntradaRuta(tipo == TipoMarcacion.ENTRADA ? ruta : "otra.jpg");
        a.setFotoSalidaRuta(tipo == TipoMarcacion.SALIDA ? ruta : null);
        MarcacionAsistencia m = new MarcacionAsistencia();
        m.setId(id);
        m.setAsistencia(a);
        m.setTipo(tipo);
        m.setFotoRuta(ruta);
        return m;
    }

    @Test
    void buscaConLimiteDeTresDias_yPendientesExcluidas() {
        when(marcaciones.fotosVencidas(any(), any(), any(), any(Pageable.class))).thenReturn(List.of());
        servicio.eliminarFotosVencidas();
        verify(marcaciones).fotosVencidas(eq(AHORA.minusDays(3)),
                eq(RetencionFotosService.PENDIENTES_REVISION), eq(EstadoUbicacion.NO_VERIFICADA), any(Pageable.class));
    }

    @Test
    void borraDelBucket_yLimpiaLasRutas() {
        MarcacionAsistencia entrada = marcacion(1, TipoMarcacion.ENTRADA, "asistencia/a.jpg");
        MarcacionAsistencia salida = marcacion(2, TipoMarcacion.SALIDA, "asistencia/b.jpg");
        when(marcaciones.fotosVencidas(any(), any(), any(), any(Pageable.class)))
                .thenReturn(List.of(entrada, salida), List.of());

        assertThat(servicio.eliminarFotosVencidas()).isEqualTo(2);

        verify(s3).deleteFile("asistencia/a.jpg");
        verify(s3).deleteFile("asistencia/b.jpg");
        assertThat(entrada.getFotoRuta()).isNull();
        assertThat(entrada.getFotoEliminadaEn()).isEqualTo(AHORA);
        assertThat(entrada.getAsistencia().getFotoEntradaRuta()).isNull();
        assertThat(salida.getAsistencia().getFotoSalidaRuta()).isNull();
        assertThat(salida.getAsistencia().getFotoEntradaRuta()).isEqualTo("otra.jpg"); // no toca la otra foto
    }

    @Test
    void siFallaElBucket_conservaLaRuta_yNoSeQuedaEnBucle() {
        MarcacionAsistencia m = marcacion(1, TipoMarcacion.ENTRADA, "asistencia/a.jpg");
        when(marcaciones.fotosVencidas(any(), any(), any(), any(Pageable.class))).thenReturn(List.of(m));
        doThrow(new RuntimeException("S3 caído")).when(s3).deleteFile(any());

        assertThat(servicio.eliminarFotosVencidas()).isZero();
        assertThat(m.getFotoRuta()).isEqualTo("asistencia/a.jpg");
        assertThat(m.getAsistencia().getFotoEntradaRuta()).isEqualTo("asistencia/a.jpg");
        verify(marcaciones, times(1)).fotosVencidas(any(), any(), any(), any(Pageable.class));
    }
}
