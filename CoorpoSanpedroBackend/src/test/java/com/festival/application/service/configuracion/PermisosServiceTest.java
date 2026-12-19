package com.festival.application.service.configuracion;

import com.festival.application.dto.configuracion.PerfilAccesoDTO;
import com.festival.application.dto.configuracion.PerfilAccesoRequestDTO;
import com.festival.application.dto.configuracion.PersonaAccesoDTO;
import com.festival.entity.*;
import com.festival.infrastructure.persistence.repository.PerfilAccesoRepository;
import com.festival.infrastructure.persistence.repository.PersonalRepository;
import com.festival.infrastructure.persistence.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class PermisosServiceTest {

    PerfilAccesoRepository perfiles;
    PersonalRepository personal;
    UsuarioRepository usuarios;
    PermisosService servicio;
    List<PerfilAcceso> tabla = new ArrayList<>();
    Usuario admin = new Usuario();
    Personal carlos;

    @BeforeEach
    void setUp() {
        perfiles = mock(PerfilAccesoRepository.class);
        personal = mock(PersonalRepository.class);
        usuarios = mock(UsuarioRepository.class);
        when(perfiles.findAll()).thenReturn(tabla);
        when(perfiles.findById(any())).thenAnswer(i -> tabla.stream().filter(p -> p.getId().equals(i.getArgument(0))).findFirst());
        when(perfiles.save(any())).thenAnswer(i -> {
            PerfilAcceso p = i.getArgument(0);
            if (p.getId() == null) { p.setId((long) tabla.size() + 1); tabla.add(p); }
            return p;
        });
        when(usuarios.save(any())).thenAnswer(i -> i.getArgument(0));

        PerfilAcceso gerente = new PerfilAcceso();
        gerente.setId(1L);
        gerente.setNombre("Gerente");
        gerente.setActivo(true);
        gerente.getModulos().addAll(Set.of(ModuloPanel.FINANZAS, ModuloPanel.ASISTENCIA));
        tabla.add(gerente);

        carlos = new Personal();
        carlos.setId(10L);
        carlos.setPrimerNombre("Carlos");
        carlos.setPrimerApellido("Quintero");
        Usuario u = new Usuario();
        u.setId(100L);
        u.setEmail("carlos@empresa.com");
        u.setRol(new Rol("TRABAJADOR"));
        u.setActivo(true);
        u.setPerfilAcceso(gerente);
        carlos.setUsuario(u);
        when(personal.findById(10L)).thenReturn(Optional.of(carlos));
        when(personal.findAll()).thenReturn(List.of(carlos));

        servicio = new PermisosService(perfiles, personal, usuarios);
        admin.setId(1L);
        admin.setEmail("admin@empresa.com");
    }

    @Test
    void listarPerfiles_cuentaPersonas() {
        List<PerfilAccesoDTO> l = servicio.perfiles();
        assertThat(l).hasSize(1);
        assertThat(l.get(0).personas()).isEqualTo(1L);
        assertThat(l.get(0).modulos()).containsExactly(ModuloPanel.ASISTENCIA, ModuloPanel.FINANZAS);
    }

    @Test
    void crear_nombreRepetido_oSinModulos_falla() {
        assertThatThrownBy(() -> servicio.crear(new PerfilAccesoRequestDTO(" gerente ", null, Set.of(ModuloPanel.FINANZAS)), admin))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Ya existe un perfil con ese nombre.");
        assertThatThrownBy(() -> servicio.crear(new PerfilAccesoRequestDTO("Contabilidad", null, Set.of()), admin))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Elige al menos un módulo.");
    }

    @Test
    void crear_valido() {
        PerfilAccesoDTO p = servicio.crear(new PerfilAccesoRequestDTO("  Contabilidad ", " Facturas ",
                Set.of(ModuloPanel.FINANZAS, ModuloPanel.CONTRATOS)), admin);
        assertThat(p.nombre()).isEqualTo("Contabilidad");
        assertThat(p.activo()).isTrue();
        assertThat(p.modulos()).containsExactly(ModuloPanel.CONTRATOS, ModuloPanel.FINANZAS);
    }

    @Test
    void asignar_yQuitarPerfil() {
        PerfilAcceso otro = new PerfilAcceso();
        otro.setId(2L);
        otro.setNombre("Logística");
        otro.setActivo(true);
        otro.getModulos().add(ModuloPanel.PLANTAS);
        tabla.add(otro);

        PersonaAccesoDTO d = servicio.asignar(10L, 2L, admin);
        assertThat(d.perfilId()).isEqualTo(2L);
        assertThat(carlos.getUsuario().getPerfilAcceso()).isSameAs(otro);

        d = servicio.asignar(10L, null, admin);
        assertThat(d.perfilId()).isNull();
        assertThat(carlos.getUsuario().getPerfilAcceso()).isNull();
    }

    @Test
    void asignar_aPersonalSinUsuario_oSuperAdmin_oPerfilInactivo_falla() {
        Personal sinUsuario = new Personal();
        sinUsuario.setId(11L);
        when(personal.findById(11L)).thenReturn(Optional.of(sinUsuario));
        assertThatThrownBy(() -> servicio.asignar(11L, 1L, admin))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Este trabajador no tiene usuario de acceso.");

        carlos.getUsuario().setRol(new Rol("SUPER_ADMIN"));
        assertThatThrownBy(() -> servicio.asignar(10L, 1L, admin))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("El super administrador ya tiene acceso a todo.");

        carlos.getUsuario().setRol(new Rol("TRABAJADOR"));
        tabla.get(0).setActivo(false);
        assertThatThrownBy(() -> servicio.asignar(10L, 1L, admin))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("El perfil está inactivo.");
    }
}
