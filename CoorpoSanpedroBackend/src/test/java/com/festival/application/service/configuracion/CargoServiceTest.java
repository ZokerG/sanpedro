package com.festival.application.service.configuracion;

import com.festival.application.dto.configuracion.CargoDTO;
import com.festival.application.dto.configuracion.CargoRequestDTO;
import com.festival.entity.Rol;
import com.festival.entity.Usuario;
import com.festival.infrastructure.persistence.repository.PersonalRepository;
import com.festival.infrastructure.persistence.repository.RolRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CargoServiceTest {

    RolRepository roles;
    PersonalRepository personal;
    CargoService servicio;
    List<Rol> tabla = new ArrayList<>();
    Usuario admin = new Usuario();

    static Rol rol(long id, String nombre) {
        Rol r = new Rol(nombre);
        r.setId(id);
        return r;
    }

    @BeforeEach
    void setUp() {
        roles = mock(RolRepository.class);
        personal = mock(PersonalRepository.class);
        tabla.add(rol(1, "SUPER_ADMIN"));
        tabla.add(rol(2, "ENCARGADO_PLANTA"));
        tabla.add(rol(3, "Soldador"));
        tabla.add(rol(4, "Coordinadora comercial"));
        when(roles.findAll()).thenReturn(tabla);
        when(roles.findById(any())).thenAnswer(i -> tabla.stream().filter(r -> r.getId().equals(i.getArgument(0))).findFirst());
        when(roles.save(any())).thenAnswer(i -> i.getArgument(0));
        when(personal.countByCargo_Id(3L)).thenReturn(5L);
        servicio = new CargoService(roles, personal);
        admin.setEmail("admin@empresa.com");
    }

    @Test
    void listar_excluyeRolesDeSistema_ordenaYCuentaTrabajadores() {
        List<CargoDTO> l = servicio.listar();
        assertThat(l).extracting(CargoDTO::nombre).containsExactly("Coordinadora comercial", "Soldador");
        assertThat(l.get(1).trabajadores()).isEqualTo(5L);
    }

    @Test
    void crear_nombreRepetido_sinImportarMayusculas_falla() {
        assertThatThrownBy(() -> servicio.crear(new CargoRequestDTO("  soldador ", null), admin))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Ya existe un cargo con ese nombre.");
    }

    @Test
    void crear_nombreDeSistema_falla() {
        assertThatThrownBy(() -> servicio.crear(new CargoRequestDTO("super_admin", null), admin))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Ese nombre está reservado para un rol del sistema.");
    }

    @Test
    void crear_valido_quedaActivo() {
        CargoDTO c = servicio.crear(new CargoRequestDTO("  Electricista ", " Redes eléctricas "), admin);
        assertThat(c.nombre()).isEqualTo("Electricista");
        assertThat(c.descripcion()).isEqualTo("Redes eléctricas");
        assertThat(c.activo()).isTrue();
    }

    @Test
    void actualizar_oDesactivar_rolDeSistema_falla() {
        assertThatThrownBy(() -> servicio.actualizar(1L, new CargoRequestDTO("Jefe", null), admin))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Los roles del sistema no se editan aquí.");
        assertThatThrownBy(() -> servicio.cambiarActivo(2L, admin))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Los roles del sistema no se editan aquí.");
    }

    @Test
    void cambiarActivo_cargoConTrabajadores_sePermite() {
        CargoDTO c = servicio.cambiarActivo(3L, admin);
        assertThat(c.activo()).isFalse();
        assertThat(c.trabajadores()).isEqualTo(5L);
    }
}
