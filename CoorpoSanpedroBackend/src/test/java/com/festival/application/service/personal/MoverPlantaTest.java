package com.festival.application.service.personal;

import com.festival.application.dto.personal.MoverPlantaRequestDTO;
import com.festival.entity.*;
import com.festival.infrastructure.persistence.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class MoverPlantaTest {

    private PersonalRepository personalRepo;
    private AsistenciaRepository asistencias;
    private MovimientoPlantaService servicio;
    private Planta norte, sur;
    private Area areaSur, areaNorte;
    private Personal ana, beto;
    private final Usuario admin = new Usuario();

    @BeforeEach
    void setUp() {
        personalRepo = mock(PersonalRepository.class);
        asistencias = mock(AsistenciaRepository.class);
        PlantaRepository plantas = mock(PlantaRepository.class);
        AreaRepository areas = mock(AreaRepository.class);
        TurnoRepository turnos = mock(TurnoRepository.class);
        servicio = new MovimientoPlantaService(personalRepo, plantas, areas, turnos, asistencias);
        admin.setId(1L);

        norte = planta(1L, "Norte");
        sur = planta(2L, "Sur");
        areaSur = area(20L, sur);
        areaNorte = area(10L, norte);
        Turno turnoNorte = new Turno();
        turnoNorte.setId(11L);
        turnoNorte.setPlanta(norte);
        ana = persona(7L, "Ana", norte);
        beto = persona(8L, "Beto", norte);
        ana.setArea(areaNorte);
        ana.setTurno(turnoNorte);

        when(plantas.findById(2L)).thenReturn(Optional.of(sur));
        when(plantas.findById(1L)).thenReturn(Optional.of(norte));
        when(areas.findById(20L)).thenReturn(Optional.of(areaSur));
        when(areas.findById(10L)).thenReturn(Optional.of(areaNorte));
        when(personalRepo.findAllById(List.of(7L, 8L))).thenReturn(List.of(ana, beto));
        when(personalRepo.findAllById(List.of(7L))).thenReturn(List.of(ana));
        when(asistencias.findFirstByPersonalIdAndEstadoNotOrderByHoraEntradaDesc(any(), any())).thenReturn(Optional.empty());
    }

    private static Planta planta(Long id, String nombre) {
        Planta p = new Planta(nombre);
        p.setId(id);
        return p;
    }

    private static Area area(Long id, Planta p) {
        Area a = new Area();
        a.setId(id);
        a.setPlanta(p);
        return a;
    }

    private static Personal persona(Long id, String nombre, Planta p) {
        Personal x = new Personal();
        x.setId(id);
        x.setPrimerNombre(nombre);
        x.setPrimerApellido("Prueba");
        x.setPlanta(p);
        return x;
    }

    @Test
    void mueveVarios_yLimpiaTurno() {
        int movidos = servicio.moverDePlanta(new MoverPlantaRequestDTO(List.of(7L, 8L), 2L, 20L, null), admin);
        assertThat(movidos).isEqualTo(2);
        assertThat(ana.getPlanta()).isSameAs(sur);
        assertThat(ana.getArea()).isSameAs(areaSur);
        assertThat(ana.getTurno()).isNull();
        assertThat(beto.getPlanta()).isSameAs(sur);
    }

    @Test
    void conEntradaAbierta_rechazaTodos_sinGuardar() {
        Asistencia abierta = new Asistencia();
        abierta.setPlanta(norte);
        when(asistencias.findFirstByPersonalIdAndEstadoNotOrderByHoraEntradaDesc(8L, EstadoAsistencia.FINALIZADO))
                .thenReturn(Optional.of(abierta));
        assertThatThrownBy(() -> servicio.moverDePlanta(new MoverPlantaRequestDTO(List.of(7L, 8L), 2L, 20L, null), admin))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("No se puede mover a Beto Prueba: tiene una entrada abierta en Norte. Marca su salida primero.");
        assertThat(ana.getPlanta()).isSameAs(norte);
        verify(personalRepo, never()).saveAll(any());
    }

    @Test
    void areaDeOtraPlanta_rechazado() {
        assertThatThrownBy(() -> servicio.moverDePlanta(new MoverPlantaRequestDTO(List.of(7L), 2L, 10L, null), admin))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("El área no pertenece a la planta.");
    }

    @Test
    void mismaPlanta_noFalla() {
        assertThat(servicio.moverDePlanta(new MoverPlantaRequestDTO(List.of(7L), 1L, 10L, null), admin)).isEqualTo(1);
        assertThat(ana.getPlanta()).isSameAs(norte);
    }
}
