package com.festival.infrastructure.config;

import com.festival.entity.Rol;
import com.festival.entity.Usuario;
import com.festival.infrastructure.persistence.repository.RolRepository;
import com.festival.infrastructure.persistence.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** El super administrador inicial sale de variables de entorno, nunca de una clave escrita en el código. */
class AdminInicialTest {

    UsuarioRepository usuarios;
    RolRepository roles;
    PasswordEncoder encoder;

    @BeforeEach
    void preparar() {
        usuarios = mock(UsuarioRepository.class);
        roles = mock(RolRepository.class);
        encoder = mock(PasswordEncoder.class);
        Rol r = new Rol();
        r.setNombre("SUPER_ADMIN");
        when(roles.findByNombre("SUPER_ADMIN")).thenReturn(Optional.of(r));
        when(encoder.encode(anyString())).thenAnswer(i -> "hash:" + i.getArgument(0));
        when(usuarios.count()).thenReturn(0L);
    }

    private AdminInicial con(String email, String clave) {
        return new AdminInicial(usuarios, roles, encoder, email, clave);
    }

    @Test
    void baseVaciaConVariables_creaElAdminConEsosDatos() {
        con("gerencia@empresa.com", "una-clave-muy-larga-1").crearSiNoHay();
        ArgumentCaptor<Usuario> u = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarios).save(u.capture());
        assertThat(u.getValue().getEmail()).isEqualTo("gerencia@empresa.com");
        assertThat(u.getValue().getPassword()).isEqualTo("hash:una-clave-muy-larga-1");
        assertThat(u.getValue().getRol().getNombre()).isEqualTo("SUPER_ADMIN");
    }

    @Test
    void sinVariables_noCreaNingunUsuario() {
        con("", "").crearSiNoHay();
        con(null, null).crearSiNoHay();
        verify(usuarios, never()).save(any());
    }

    @Test
    void claveCorta_noCreaNingunUsuario() {
        con("gerencia@empresa.com", "admin1234").crearSiNoHay();
        verify(usuarios, never()).save(any());
    }

    @Test
    void yaHayUsuarios_noHaceNada() {
        when(usuarios.count()).thenReturn(3L);
        con("gerencia@empresa.com", "una-clave-muy-larga-1").crearSiNoHay();
        verify(usuarios, never()).save(any());
    }
}
