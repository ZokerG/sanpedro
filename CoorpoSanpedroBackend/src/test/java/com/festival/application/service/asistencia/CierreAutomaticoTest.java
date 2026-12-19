package com.festival.application.service.asistencia;

import com.festival.application.usecase.biometria.BiometriaUseCase;
import com.festival.application.usecase.verificacion.VerificacionUseCase;
import com.festival.entity.Asistencia;
import com.festival.entity.EstadoAsistencia;
import com.festival.entity.Personal;
import com.festival.entity.Planta;
import com.festival.infrastructure.persistence.repository.AsistenciaRepository;
import com.festival.infrastructure.persistence.repository.MarcacionAsistenciaRepository;
import com.festival.infrastructure.persistence.repository.PersonalRepository;
import com.festival.infrastructure.s3.S3StorageService;
import com.festival.infrastructure.security.AccesoEncargada;
import org.junit.jupiter.api.Test;

import java.time.*;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CierreAutomaticoTest {

    private static final LocalDateTime ENTRADA = LocalDateTime.of(2026, 12, 14, 6, 0);
    private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");

    private static Asistencia asistencia(LocalDateTime finProgramado) {
        Asistencia a = new Asistencia();
        a.setId(1L);
        Personal p = new Personal();
        p.setId(7L);
        a.setPersonal(p);
        a.setPlanta(new Planta("Norte"));
        a.setEstado(EstadoAsistencia.EN_TURNO);
        a.setHoraEntrada(ENTRADA);
        a.setFecha(ENTRADA.toLocalDate());
        if (finProgramado != null) {
            a.setInicioProgramado(ENTRADA);
            a.setFinProgramado(finProgramado);
        }
        return a;
    }

    @Test
    void conTurnoCorto_usaFinDelTurno() {
        assertThat(AsistenciaServiceImpl.salidaAutomatica(asistencia(ENTRADA.withHour(14)))).isEqualTo(ENTRADA.withHour(14));
    }

    @Test
    void sinTurno_usaEntradaMas14() {
        assertThat(AsistenciaServiceImpl.salidaAutomatica(asistencia(null))).isEqualTo(ENTRADA.plusHours(14));
    }

    @Test
    void turnoMasLargoQue14_usaEntradaMas14() {
        assertThat(AsistenciaServiceImpl.salidaAutomatica(asistencia(ENTRADA.withHour(22)))).isEqualTo(ENTRADA.plusHours(14));
    }

    @Test
    void finAntesDeEntrada_usaEntradaMas14() {
        assertThat(AsistenciaServiceImpl.salidaAutomatica(asistencia(ENTRADA.minusHours(1)))).isEqualTo(ENTRADA.plusHours(14));
    }

    private AsistenciaServiceImpl servicioA(LocalDateTime ahora, AsistenciaRepository repo) {
        Clock clock = Clock.fixed(ahora.atZone(BOGOTA).toInstant(), BOGOTA);
        return ServiciosDePrueba.asistencia(repo, clock);
    }

    @Test
    void noCierraAntesDe14h() {
        AsistenciaRepository repo = mock(AsistenciaRepository.class);
        when(repo.findByEstadoNot(EstadoAsistencia.FINALIZADO)).thenReturn(List.of(asistencia(ENTRADA.withHour(14))));
        assertThat(servicioA(ENTRADA.plusHours(14).minusMinutes(1), repo).cerrarTurnosAbandonados()).isZero();
        verify(repo, never()).save(any());
    }

    @Test
    void cierraA14h() {
        AsistenciaRepository repo = mock(AsistenciaRepository.class);
        Asistencia a = asistencia(ENTRADA.withHour(14));
        when(repo.findByEstadoNot(EstadoAsistencia.FINALIZADO)).thenReturn(List.of(a));
        assertThat(servicioA(ENTRADA.plusHours(14), repo).cerrarTurnosAbandonados()).isEqualTo(1);
        assertThat(a.getEstado()).isEqualTo(EstadoAsistencia.FINALIZADO);
        assertThat(a.isCierreAutomatico()).isTrue();
        assertThat(a.getHoraSalida()).isEqualTo(ENTRADA.withHour(14));
    }
}
