package com.festival.application.service.auth;

import com.festival.application.dto.auth.AuthResponseDTO;
import com.festival.entity.Rol;
import com.festival.entity.Usuario;
import com.festival.infrastructure.persistence.repository.UsuarioRepository;
import com.festival.infrastructure.security.JwtService;
import com.festival.infrastructure.security.Roles;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.userdetails.UserDetailsService;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

/** Renovar la sesión del panel: con un token vigente se entrega uno nuevo, si el usuario sigue con acceso. */
class RenovarSesionTest {

    UsuarioRepository usuarios;
    JwtService jwt;
    AuthServiceImpl servicio;
    Usuario admin;

    @BeforeEach
    void preparar() {
        usuarios = mock(UsuarioRepository.class);
        jwt = mock(JwtService.class);
        servicio = new AuthServiceImpl(mock(AuthenticationManager.class), mock(UserDetailsService.class), jwt, usuarios);
        Rol rol = new Rol();
        rol.setNombre(Roles.SUPER_ADMIN);
        admin = Usuario.builder().id(1L).email("admin@empresa.test").rol(rol).activo(true).build();
        when(usuarios.findById(1L)).thenReturn(Optional.of(admin));
        when(jwt.generateToken(admin)).thenReturn("token-nuevo");
    }

    @Test
    void conAccesoVigente_entregaUnTokenNuevo() {
        AuthResponseDTO r = servicio.renovar(admin);
        assertThat(r.token()).isEqualTo("token-nuevo");
    }

    @Test
    void usuarioDesactivadoDespuesDelLogin_noRenueva() {
        Usuario guardado = Usuario.builder().id(1L).email("admin@empresa.test").rol(admin.getRol()).activo(false).build();
        when(usuarios.findById(1L)).thenReturn(Optional.of(guardado));
        assertThatThrownBy(() -> servicio.renovar(admin)).isInstanceOf(IllegalArgumentException.class);
        verify(jwt, never()).generateToken(any());
    }
}
