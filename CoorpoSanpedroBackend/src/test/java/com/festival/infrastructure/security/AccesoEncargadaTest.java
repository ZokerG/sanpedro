package com.festival.infrastructure.security;

import com.festival.entity.Personal;
import com.festival.entity.Planta;
import com.festival.entity.Rol;
import com.festival.entity.Usuario;
import com.festival.infrastructure.persistence.repository.PersonalRepository;
import com.festival.infrastructure.persistence.repository.PlantaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AccesoEncargadaTest {

    private PlantaRepository plantas;
    private PersonalRepository personalRepo;
    private AccesoEncargada acceso;
    private Usuario encargada;

    @BeforeEach
    void setUp() {
        plantas = mock(PlantaRepository.class);
        personalRepo = mock(PersonalRepository.class);
        java.time.Clock reloj = java.time.Clock.systemDefaultZone();
        acceso = new AccesoEncargada(plantas, personalRepo,
                new com.festival.application.service.programacion.ProgramacionService(
                        mock(com.festival.infrastructure.persistence.repository.AsignacionRepository.class), personalRepo, plantas,
                        mock(com.festival.infrastructure.persistence.repository.TurnoRepository.class), reloj),
                mock(com.festival.infrastructure.persistence.repository.AsistenciaRepository.class));
        encargada = usuario(Roles.ENCARGADO_PLANTA);
    }

    private static Usuario usuario(String rol) {
        Usuario u = new Usuario();
        u.setId(5L);
        Rol r = new Rol();
        r.setNombre(rol);
        u.setRol(r);
        return u;
    }

    private static Planta planta(long id, String nombre, boolean activa) {
        Planta p = new Planta(nombre);
        p.setId(id);
        p.setActiva(activa);
        return p;
    }

    @Test
    void plantaAsignada_devuelveLaPlanta() {
        Planta p = planta(10, "Norte", true);
        when(plantas.findAsignada(5L, 10L)).thenReturn(Optional.of(p));
        assertThat(acceso.plantaAsignada(encargada, 10L)).isSameAs(p);
    }

    @Test
    void plantaNoAsignada_403() {
        when(plantas.findAsignada(5L, 11L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> acceso.plantaAsignada(encargada, 11L))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage("No tienes acceso a esta planta.");
    }

    @Test
    void plantaInactiva_403() {
        when(plantas.findAsignada(5L, 12L)).thenReturn(Optional.of(planta(12, "Cerrada", false)));
        assertThatThrownBy(() -> acceso.plantaAsignada(encargada, 12L))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage("No tienes acceso a esta planta.");
    }

    @Test
    void sinPlantaId_400() {
        assertThatThrownBy(() -> acceso.plantaAsignada(encargada, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Falta la planta.");
    }

    @Test
    void noEsEncargada_403() {
        assertThatThrownBy(() -> acceso.plantaAsignada(usuario("ADMIN"), 10L))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> acceso.plantasDe(usuario("ADMIN")))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void plantasDe_soloActivasOrdenadas() {
        List<Planta> activas = List.of(planta(1, "A", true), planta(2, "B", true));
        when(plantas.findAsignadasActivas(5L)).thenReturn(activas);
        assertThat(acceso.plantasDe(encargada)).containsExactlyElementsOf(activas);
    }

    private Personal trabajadorDe(Planta p) {
        Personal t = new Personal();
        t.setId(7L);
        t.setPlanta(p);
        when(personalRepo.findById(7L)).thenReturn(Optional.of(t));
        return t;
    }

    @Test
    void sinPlantaId_usaPlantaDelTrabajadorSiEstaAsignada() {
        Planta norte = planta(10, "Norte", true);
        Personal t = trabajadorDe(norte);
        when(plantas.findAsignada(5L, 10L)).thenReturn(Optional.of(norte));
        assertThat(acceso.trabajadorDeEncargada(encargada, null, 7L)).isSameAs(t);
    }

    @Test
    void sinPlantaId_plantaDelTrabajadorNoAsignada_403() {
        trabajadorDe(planta(11, "Sur", true));
        when(plantas.findAsignada(5L, 11L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> acceso.trabajadorDeEncargada(encargada, null, 7L))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void trabajadorDeOtraPlanta_rechazado() {
        Planta norte = planta(10, "Norte", true);
        trabajadorDe(planta(11, "Sur", true));
        when(plantas.findAsignada(5L, 10L)).thenReturn(Optional.of(norte));
        assertThatThrownBy(() -> acceso.trabajadorDeEncargada(encargada, 10L, 7L))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage("Este trabajador no está programado hoy en esta planta.");
    }
}
