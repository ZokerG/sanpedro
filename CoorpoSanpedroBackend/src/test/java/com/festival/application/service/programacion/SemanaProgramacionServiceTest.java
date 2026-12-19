package com.festival.application.service.programacion;

import com.festival.application.dto.programacion.SemanaDTO;
import com.festival.entity.*;
import com.festival.infrastructure.persistence.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.*;
import java.util.*;

import static com.festival.application.service.programacion.ProgramacionServiceTest.planta;
import static com.festival.application.service.programacion.ProgramacionServiceTest.turno;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SemanaProgramacionServiceTest {

    static final ZoneId BOGOTA = ZoneId.of("America/Bogota");
    static final LocalDate LUNES = LocalDate.of(2026, 12, 21);
    static final LocalDate HOY = LUNES.plusDays(2); // miércoles

    AsignacionRepository asignaciones;
    PersonalRepository personal;
    AusenciaRepository ausencias;
    SemanaProgramacionService servicio;
    Planta palermo, funza;
    Turno mananaPalermo, tardeFunza;
    Personal ana, beto;
    List<Asignacion> filas = new ArrayList<>();

    @BeforeEach
    void preparar() {
        asignaciones = mock(AsignacionRepository.class);
        personal = mock(PersonalRepository.class);
        ausencias = mock(AusenciaRepository.class);
        Clock reloj = Clock.fixed(HOY.atTime(10, 0).atZone(BOGOTA).toInstant(), BOGOTA);
        ProgramacionService programacion = new ProgramacionService(asignaciones, personal,
                mock(PlantaRepository.class), mock(TurnoRepository.class), reloj);
        servicio = new SemanaProgramacionService(programacion, asignaciones, personal, ausencias);

        palermo = planta(1L, "Palermo");
        funza = planta(2L, "Funza");
        mananaPalermo = turno(10L, "Mañana", palermo, 6, 14);
        tardeFunza = turno(20L, "Tarde", funza, 14, 22);
        ana = persona(5L, "Ana", "Gómez", palermo, mananaPalermo);
        ana.setEmail("ana@x.com");
        beto = persona(6L, "Beto", "Ruiz", palermo, mananaPalermo);
        when(personal.findAll()).thenReturn(List.of(ana, beto));
        when(asignaciones.findByFechaBetween(any(), any())).thenAnswer(i -> {
            LocalDate d = i.getArgument(0), h = i.getArgument(1);
            return filas.stream().filter(a -> !a.getFecha().isBefore(d) && !a.getFecha().isAfter(h)).toList();
        });
        when(asignaciones.findByPersonalIdAndFechaBetween(anyLong(), any(), any())).thenAnswer(i -> {
            Long id = i.getArgument(0);
            LocalDate d = i.getArgument(1), h = i.getArgument(2);
            return filas.stream().filter(a -> a.getPersonal().getId().equals(id)
                    && !a.getFecha().isBefore(d) && !a.getFecha().isAfter(h)).toList();
        });
        when(ausencias.buscarEnRango(any(), any(), any())).thenReturn(List.of());
    }

    static Personal persona(Long id, String nombre, String apellido, Planta p, Turno t) {
        Personal x = new Personal();
        x.setId(id);
        x.setPrimerNombre(nombre);
        x.setPrimerApellido(apellido);
        x.setNumeroDocumento("100" + id);
        x.setPlanta(p);
        x.setTurno(t);
        return x;
    }

    Asignacion asignar(Personal p, LocalDate fecha, Planta pl, Turno t) {
        Asignacion a = new Asignacion();
        a.setPersonal(p);
        a.setFecha(fecha);
        a.setPlanta(pl);
        a.setTurno(t);
        a.setActualizadaEn(HOY.atTime(8, 0));
        filas.add(a);
        return a;
    }

    SemanaDTO.Fila filaDe(SemanaDTO s, Personal p) {
        return s.filas().stream().filter(f -> f.personalId().equals(p.getId())).findFirst().orElseThrow();
    }

    @Test
    void semana_celdaSinAsignacionMuestraPlantaFija() {
        SemanaDTO.Celda jueves = filaDe(servicio.semana(LUNES, null, null, null, null), ana).dias().get(3);
        assertThat(jueves.asignada()).isFalse();
        assertThat(jueves.planta()).isEqualTo("Palermo");
        assertThat(jueves.horario()).isEqualTo("06:00–14:00");
        assertThat(jueves.editable()).isTrue();
    }

    @Test
    void semana_diasPasadosNoEditables() {
        List<SemanaDTO.Celda> dias = filaDe(servicio.semana(LUNES, null, null, null, null), ana).dias();
        assertThat(dias).hasSize(7);
        assertThat(dias.get(0).editable()).isFalse();
        assertThat(dias.get(1).editable()).isFalse();
        assertThat(dias.get(2).editable()).isTrue();
    }

    @Test
    void semana_marcaAusenciaRegistrada() {
        Ausencia au = new Ausencia();
        au.setPersonal(ana);
        au.setFecha(LUNES.plusDays(3));
        when(ausencias.buscarEnRango(LUNES, LUNES.plusDays(6), null)).thenReturn(List.of(au));
        List<SemanaDTO.Celda> dias = filaDe(servicio.semana(LUNES, null, null, null, null), ana).dias();
        assertThat(dias.get(3).ausencia()).isTrue();
        assertThat(dias.get(4).ausencia()).isFalse();
    }

    @Test
    void semana_pendienteDeAvisoSiAlgunaFilaCambio() {
        asignar(ana, LUNES.plusDays(3), funza, tardeFunza);
        Asignacion avisada = asignar(beto, LUNES.plusDays(3), funza, tardeFunza);
        avisada.setNotificadaEn(HOY.atTime(9, 0));
        SemanaDTO s = servicio.semana(LUNES, null, null, null, null);
        assertThat(filaDe(s, ana).pendienteDeAviso()).isTrue();
        assertThat(filaDe(s, ana).tieneCorreo()).isTrue();
        assertThat(filaDe(s, beto).pendienteDeAviso()).isFalse();
        assertThat(filaDe(s, beto).tieneCorreo()).isFalse();
        SemanaDTO.Celda c = filaDe(s, ana).dias().get(3);
        assertThat(c.asignada()).isTrue();
        assertThat(c.planta()).isEqualTo("Funza");
        assertThat(c.turno()).isEqualTo("Tarde");
    }

    @Test
    void semana_lunesInvalido_rechaza() {
        assertThatThrownBy(() -> servicio.semana(LUNES.plusDays(1), null, null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void vistaPlanta_incluyeAsignadosYExcluyeFijosQueSeFueron() {
        asignar(ana, LUNES.plusDays(1), funza, tardeFunza);
        var palermoSemana = servicio.vistaPlanta(1L, LUNES);
        var funzaSemana = servicio.vistaPlanta(2L, LUNES);
        assertThat(palermoSemana.get(1).personas()).extracting(p -> p.personalId()).containsExactly(6L);
        assertThat(palermoSemana.get(0).personas()).extracting(p -> p.personalId()).containsExactly(5L, 6L);
        assertThat(funzaSemana.get(1).personas()).singleElement().satisfies(p -> {
            assertThat(p.personalId()).isEqualTo(5L);
            assertThat(p.asignada()).isTrue();
            assertThat(p.horario()).isEqualTo("14:00–22:00");
        });
    }

    @Test
    void proximas_soloDiasAsignadosDesdeHoy() {
        asignar(ana, HOY.minusDays(1), funza, tardeFunza);
        asignar(ana, HOY, funza, tardeFunza);
        asignar(ana, HOY.plusDays(20), funza, tardeFunza);
        asignar(ana, HOY.plusDays(2), funza, tardeFunza).setQuitada(true);
        assertThat(servicio.proximas(5L)).extracting(SemanaDTO.Celda::fecha).containsExactly(HOY);
    }
}
