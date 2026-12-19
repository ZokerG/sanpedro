package com.festival.application.service.finanzas;

import com.festival.application.dto.finanzas.ConfigFinanzasDTO;
import com.festival.application.dto.finanzas.ProveedorDTO;
import com.festival.entity.Rol;
import com.festival.entity.Usuario;
import com.festival.infrastructure.persistence.repository.CategoriaGastoRepository;
import com.festival.infrastructure.persistence.repository.ConfigFinanzasRepository;
import com.festival.infrastructure.persistence.repository.ProveedorRepository;
import com.festival.infrastructure.security.Roles;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class CatalogoFinanzasServiceTest {

    private final ProveedorRepository proveedores = mock(ProveedorRepository.class);
    private final CatalogoFinanzasService servicio = new CatalogoFinanzasService(proveedores,
            mock(CategoriaGastoRepository.class), mock(ConfigFinanzasRepository.class));

    @Test
    void nitDuplicado_rechazado() {
        when(proveedores.existsByNitIgnoreCase("900123")).thenReturn(true);
        assertThatThrownBy(() -> servicio.crearProveedor(
                new ProveedorDTO(null, "Ferretería", " 900123 ", null, null, null, null, null)))
                .isInstanceOf(IllegalStateException.class).hasMessage("Ya existe un proveedor con ese NIT.");
    }

    @Test
    void cambiarTope_soloSuperAdmin() {
        Usuario u = new Usuario();
        Rol r = new Rol();
        r.setNombre(Roles.ADMIN_ADMINISTRATIVO);
        u.setRol(r);
        assertThatThrownBy(() -> servicio.actualizarConfig(new ConfigFinanzasDTO(BigDecimal.TEN), u))
                .isInstanceOf(AccessDeniedException.class);
    }
}
