package com.festival.application.service.programacion;

import com.festival.application.dto.programacion.AsignarRequestDTO;
import com.festival.entity.*;
import com.festival.infrastructure.persistence.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.*;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ProgramacionServiceTest {

    static final ZoneId BOGOTA = ZoneId.of("America/Bogota");
    static final LocalDate LUNES = LocalDate.of(2026, 12, 21);

    AsignacionRepository asignaciones;
    PersonalRepository personal;
    PlantaRepository plantas;
    TurnoRepository turnos;
    ProgramacionService servicio;
    Planta palermo, funza;
    Turno mananaPalermo, tardeFunza;
    Personal ana;
    Map<String, Asignacion> guardadas = new HashMap<>();

    @BeforeEach
    void preparar() {
        asignaciones = mock(AsignacionRepository.class);
        personal = mock(PersonalRepository.class);
        plantas = mock(PlantaRepository.class);
        turnos = mock(TurnoRepository.class);
        Clock reloj = Clock.fixed(LUNES.atTime(10, 0).atZone(BOGOTA).toInstant(), BOGOTA);
        servicio = new ProgramacionService(asignaciones, personal, plantas, turnos, reloj);

        palermo = planta(1L, "Palermo");
        funza = planta(2L, "Funza");
        mananaPalermo = turno(10L, "Mañana", palermo, 6, 14);
        tardeFunza = turno(20L, "Tarde", funza, 14, 22);
        ana = new Personal();
        ana.setId(5L);
        ana.setPrimerNombre("Ana");
        ana.setPlanta(palermo);
        ana.setTurno(mananaPalermo);

        when(personal.findById(5L)).thenReturn(Optional.of(ana));
        when(plantas.findById(1L)).thenReturn(Optional.of(palermo));
        when(plantas.findById(2L)).thenReturn(Optional.of(funza));
        when(turnos.findById(10L)).thenReturn(Optional.of(mananaPalermo));
        when(turnos.findById(20L)).thenReturn(Optional.of(tardeFunza));
        when(turnos.findByPlantaIdOrderByHoraInicioAsc(2L)).thenReturn(List.of(tardeFunza));
        when(asignaciones.findByPersonalIdAndFecha(anyLong(), any()))
                .thenAnswer(i -> Optional.ofNullable(guardadas.get(i.getArgument(0) + "|" + i.getArgument(1))));
        when(asignaciones.save(any())).thenAnswer(i -> {
            Asignacion a = i.getArgument(0);
            guardadas.put(a.getPersonal().getId() + "|" + a.getFecha(), a);
            return a;
        });
    }

    static Planta planta(Long id, String nombre) {
        Planta p = new Planta();
        p.setId(id);
        p.setNombre(nombre);
        return p;
    }

    static Turno turno(Long id, String nombre, Planta p, int desde, int hasta) {
        Turno t = new Turno();
        t.setId(id);
        t.setNombre(nombre);
        t.setPlanta(p);
        t.setHoraInicio(LocalTime.of(desde, 0));
        t.setHoraFin(LocalTime.of(hasta, 0));
        t.setActivo(true);
        return t;
    }

    Asignacion existente(LocalDate fecha, Planta p, Turno t) {
        Asignacion a = new Asignacion();
        a.setPersonal(ana);
        a.setFecha(fecha);
        a.setPlanta(p);
        a.setTurno(t);
        a.setActualizadaEn(LUNES.atTime(8, 0));
        guardadas.put(ana.getId() + "|" + fecha, a);
        return a;
    }

    @Test
    void sinAsignacion_devuelvePlantaYTurnoFijos() {
        ProgramacionService.PlantaDelDia d = servicio.plantaDelDia(ana, LUNES);
        assertThat(d.planta()).isSameAs(palermo);
        assertThat(d.turno()).isSameAs(mananaPalermo);
        assertThat(d.asignada()).isFalse();
    }

    @Test
    void conAsignacion_devuelvePlantaYTurnoAsignados() {
        existente(LUNES, funza, tardeFunza);
        ProgramacionService.PlantaDelDia d = servicio.plantaDelDia(ana, LUNES);
        assertThat(d.planta()).isSameAs(funza);
        assertThat(d.turno()).isSameAs(tardeFunza);
        assertThat(d.asignada()).isTrue();
    }

    @Test
    void asignacionQuitada_seIgnora() {
        existente(LUNES, funza, tardeFunza).setQuitada(true);
        ProgramacionService.PlantaDelDia d = servicio.plantaDelDia(ana, LUNES);
        assertThat(d.planta()).isSameAs(palermo);
        assertThat(d.asignada()).isFalse();
    }

    @Test
    void turnoAsignadoDesactivado_plantaAsignadaSinTurno() {
        existente(LUNES, funza, tardeFunza);
        tardeFunza.setActivo(false);
        ProgramacionService.PlantaDelDia d = servicio.plantaDelDia(ana, LUNES);
        assertThat(d.planta()).isSameAs(funza);
        assertThat(d.turno()).isNull();
        assertThat(d.asignada()).isTrue();
    }

    @Test
    void asignar_fechaPasada_rechaza() {
        AsignarRequestDTO dto = new AsignarRequestDTO(5L, List.of(LUNES.minusDays(1)), 2L, 20L, null);
        assertThatThrownBy(() -> servicio.asignar(dto, "admin@x.com"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("No se puede cambiar la programación de días pasados.");
        verify(asignaciones, never()).save(any());
    }

    @Test
    void asignar_turnoDeOtraPlanta_rechaza() {
        AsignarRequestDTO dto = new AsignarRequestDTO(5L, List.of(LUNES), 2L, 10L, null);
        assertThatThrownBy(() -> servicio.asignar(dto, "admin@x.com"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no pertenece");
        verify(asignaciones, never()).save(any());
    }

    @Test
    void asignar_sinTurno_sugiereElFijoSiEsSuPlanta() {
        List<Asignacion> r = servicio.asignar(new AsignarRequestDTO(5L, List.of(LUNES), 1L, null, null), "admin@x.com");
        assertThat(r).singleElement().satisfies(a -> assertThat(a.getTurno()).isSameAs(mananaPalermo));
    }

    @Test
    void asignar_sinTurno_sugiereElPrimeroDeLaPlantaDestino() {
        List<Asignacion> r = servicio.asignar(new AsignarRequestDTO(5L, List.of(LUNES), 2L, null, "Llevar EPP"), "admin@x.com");
        assertThat(r).singleElement().satisfies(a -> {
            assertThat(a.getTurno()).isSameAs(tardeFunza);
            assertThat(a.getNota()).isEqualTo("Llevar EPP");
            assertThat(a.getActualizadaPor()).isEqualTo("admin@x.com");
        });
    }

    @Test
    void asignar_mismaFecha_actualizaNoDuplica() {
        Asignacion previa = existente(LUNES, palermo, mananaPalermo);
        List<Asignacion> r = servicio.asignar(new AsignarRequestDTO(5L, List.of(LUNES), 2L, 20L, null), "admin@x.com");
        assertThat(r).singleElement().isSameAs(previa);
        assertThat(previa.getPlanta()).isSameAs(funza);
        assertThat(guardadas).hasSize(1);
    }

    @Test
    void quitar_noNotificada_borra_notificada_marcaQuitada() {
        Asignacion nueva = existente(LUNES, funza, tardeFunza);
        Asignacion avisada = existente(LUNES.plusDays(1), funza, tardeFunza);
        avisada.setNotificadaEn(LUNES.atTime(9, 0));

        servicio.quitar(5L, List.of(LUNES, LUNES.plusDays(1)), "admin@x.com");

        verify(asignaciones).delete(nueva);
        verify(asignaciones, never()).delete(avisada);
        assertThat(avisada.isQuitada()).isTrue();
        assertThat(servicio.pendienteDeAviso(avisada)).isTrue();
    }

    @Test
    void copiarSemanaAnterior_soloLlenaVacias() {
        Asignacion lunAnt = existente(LUNES.minusDays(7), funza, tardeFunza);
        Asignacion marAnt = existente(LUNES.minusDays(6), funza, tardeFunza);
        Asignacion lunActual = existente(LUNES, palermo, mananaPalermo);
        when(asignaciones.findByFechaBetween(LUNES.minusDays(7), LUNES.minusDays(1))).thenReturn(List.of(lunAnt, marAnt));

        int creadas = servicio.copiarSemanaAnterior(LUNES, "admin@x.com");

        assertThat(creadas).isEqualTo(1);
        assertThat(lunActual.getPlanta()).isSameAs(palermo);
        assertThat(guardadas.get("5|" + LUNES.plusDays(1)).getPlanta()).isSameAs(funza);
    }

    @Test
    void pendienteDeAviso_trasCambioPosteriorAlEnvio() {
        Asignacion a = existente(LUNES, funza, tardeFunza);
        assertThat(servicio.pendienteDeAviso(a)).isTrue();
        a.setNotificadaEn(LUNES.atTime(9, 0));
        assertThat(servicio.pendienteDeAviso(a)).isFalse();
        a.setActualizadaEn(LUNES.atTime(9, 30));
        assertThat(servicio.pendienteDeAviso(a)).isTrue();
    }
}
