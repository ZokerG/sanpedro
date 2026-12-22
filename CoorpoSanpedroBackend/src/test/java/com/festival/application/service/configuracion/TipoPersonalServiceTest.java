package com.festival.application.service.configuracion;

import com.festival.application.dto.configuracion.TipoPersonalDTO;
import com.festival.application.dto.configuracion.TipoPersonalRequestDTO;
import com.festival.entity.TipoPersonal;
import com.festival.entity.Usuario;
import com.festival.infrastructure.persistence.repository.PersonalRepository;
import com.festival.infrastructure.persistence.repository.TipoPersonalRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class TipoPersonalServiceTest {

    TipoPersonalRepository tipos;
    PersonalRepository personal;
    TipoPersonalService servicio;
    List<TipoPersonal> tabla = new ArrayList<>();
    Usuario admin = new Usuario();

    static TipoPersonal tipo(long id, String nombre) {
        TipoPersonal t = new TipoPersonal(nombre);
        t.setId(id);
        return t;
    }

    @BeforeEach
    void setUp() {
        tipos = mock(TipoPersonalRepository.class);
        personal = mock(PersonalRepository.class);
        tabla.add(tipo(1, "Operario"));
        tabla.add(tipo(2, "Administrativo"));
        when(tipos.findAll()).thenReturn(tabla);
        when(tipos.findById(any())).thenAnswer(i -> tabla.stream().filter(t -> t.getId().equals(i.getArgument(0))).findFirst());
        when(tipos.save(any())).thenAnswer(i -> i.getArgument(0));
        when(personal.countByTipoPersonal_Id(1L)).thenReturn(7L);
        servicio = new TipoPersonalService(tipos, personal);
        admin.setEmail("admin@empresa.com");
    }

    @Test
    void listar_ordenaPorNombreYCuentaTrabajadores() {
        List<TipoPersonalDTO> l = servicio.listar();
        assertThat(l).extracting(TipoPersonalDTO::nombre).containsExactly("Administrativo", "Operario");
        assertThat(l.get(1).trabajadores()).isEqualTo(7L);
    }

    @Test
    void crear_limpiaEspaciosYQuedaActivo() {
        TipoPersonalDTO d = servicio.crear(new TipoPersonalRequestDTO("  Contratista   externo ", " Por obra "), admin);
        assertThat(d.nombre()).isEqualTo("Contratista externo");
        assertThat(d.descripcion()).isEqualTo("Por obra");
        assertThat(d.activo()).isTrue();
    }

    @Test
    void crear_nombreRepetido_sinImportarMayusculas_falla() {
        assertThatThrownBy(() -> servicio.crear(new TipoPersonalRequestDTO(" operario ", null), admin))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Ya existe");
        verify(tipos, never()).save(any());
    }

    @Test
    void crear_sinNombre_falla() {
        assertThatThrownBy(() -> servicio.crear(new TipoPersonalRequestDTO("   ", null), admin))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("obligatorio");
    }

    @Test
    void actualizar_conservaSuPropioNombre() {
        TipoPersonalDTO d = servicio.actualizar(1L, new TipoPersonalRequestDTO("OPERARIO", "Planta"), admin);
        assertThat(d.nombre()).isEqualTo("OPERARIO");
    }

    @Test
    void cambiarActivo_alterna() {
        assertThat(servicio.cambiarActivo(2L, admin).activo()).isFalse();
        assertThat(servicio.cambiarActivo(2L, admin).activo()).isTrue();
    }

    @Test
    void tipoInexistente_falla() {
        assertThatThrownBy(() -> servicio.cambiarActivo(99L, admin)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void nombreLegible_delValorAnterior() {
        assertThat(TipoPersonalService.nombreLegible("MANTENIMIENTO")).isEqualTo("Mantenimiento");
        assertThat(TipoPersonalService.nombreLegible("CONTRATISTA_EXTERNO")).isEqualTo("Contratista externo");
    }
}
