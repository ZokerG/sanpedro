package com.festival.application.service.programacion;

import com.festival.application.dto.programacion.ServicioDTO;
import com.festival.entity.*;
import com.festival.infrastructure.persistence.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.*;
import java.util.ArrayList;
import java.util.List;

import static com.festival.application.service.programacion.ProgramacionServiceTest.planta;
import static com.festival.application.service.programacion.ProgramacionServiceTest.turno;
import static com.festival.application.service.programacion.SemanaProgramacionServiceTest.persona;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ServiciosServiceTest {

    static final ZoneId BOGOTA = ZoneId.of("America/Bogota");
    static final LocalDate LUNES = LocalDate.of(2026, 12, 21);
    static final LocalDate HOY = LUNES.plusDays(2);

    AsignacionRepository asignaciones;
    AsistenciaRepository asistencias;
    ServiciosService servicio;
    Planta palermo, funza, oficina;
    Personal ana;
    List<Asignacion> filas = new ArrayList<>();
    List<Asistencia> marcadas = new ArrayList<>();

    @BeforeEach
    void preparar() {
        asignaciones = mock(AsignacionRepository.class);
        asistencias = mock(AsistenciaRepository.class);
        Clock reloj = Clock.fixed(HOY.atTime(10, 0).atZone(BOGOTA).toInstant(), BOGOTA);
        ProgramacionService programacion = new ProgramacionService(asignaciones, mock(PersonalRepository.class),
                mock(PlantaRepository.class), mock(TurnoRepository.class), reloj);
        servicio = new ServiciosService(asignaciones, asistencias, programacion);
        palermo = planta(1L, "Palermo");
        funza = planta(2L, "Funza");
        oficina = planta(3L, "Oficina");
        ana = persona(5L, "Ana", "Gómez", palermo, turno(10L, "Mañana", palermo, 6, 14));
        when(asignaciones.findByFechaBetween(any(), any())).thenReturn(filas);
        when(asistencias.findByFechaBetween(any(), any())).thenReturn(marcadas);
    }

    void asignada(LocalDate f) {
        Asignacion a = new Asignacion();
        a.setPersonal(ana);
        a.setFecha(f);
        a.setPlanta(funza);
        a.setTurno(turno(20L, "Tarde", funza, 14, 22));
        a.setActualizadaEn(LUNES.atTime(8, 0));
        filas.add(a);
    }

    void marco(LocalDate f, Planta p, int minutos) {
        Asistencia a = new Asistencia();
        a.setPersonal(ana);
        a.setFecha(f);
        a.setPlanta(p);
        a.setMinutosTrabajados(minutos);
        marcadas.add(a);
    }

    ServicioDTO unico() {
        return servicio.servicios(LUNES, LUNES.plusDays(6), null).get(0);
    }

    @Test
    void asistenciaEnLaPlantaAsignada_cumplidoConMinutos() {
        asignada(LUNES);
        marco(LUNES, funza, 480);
        ServicioDTO s = unico();
        assertThat(s.estado()).isEqualTo(ServicioDTO.EstadoServicio.CUMPLIDO);
        assertThat(s.minutosTrabajados()).isEqualTo(480);
        assertThat(s.plantaAsignada()).isEqualTo("Funza");
        assertThat(s.turno()).isEqualTo("Tarde");
    }

    @Test
    void asistenciaEnOtraPlanta_otraPlanta() {
        asignada(LUNES);
        marco(LUNES, oficina, 300);
        ServicioDTO s = unico();
        assertThat(s.estado()).isEqualTo(ServicioDTO.EstadoServicio.OTRA_PLANTA);
        assertThat(s.plantaMarcada()).isEqualTo("Oficina");
    }

    @Test
    void sinAsistenciaPasado_noAsistio_futuro_pendiente() {
        asignada(LUNES);
        asignada(HOY.plusDays(1));
        List<ServicioDTO> r = servicio.servicios(LUNES, LUNES.plusDays(6), null);
        assertThat(r).extracting(ServicioDTO::estado)
                .containsExactly(ServicioDTO.EstadoServicio.PENDIENTE, ServicioDTO.EstadoServicio.NO_ASISTIO);
    }

    @Test
    void filtraPorPlantaAsignada() {
        asignada(LUNES);
        assertThat(servicio.servicios(LUNES, LUNES.plusDays(6), 1L)).isEmpty();
        assertThat(servicio.servicios(LUNES, LUNES.plusDays(6), 2L)).hasSize(1);
    }

    @Test
    void rangoMayorA92Dias_rechaza() {
        assertThatThrownBy(() -> servicio.servicios(LUNES, LUNES.plusDays(93), null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("El rango máximo es de 92 días.");
    }
}
