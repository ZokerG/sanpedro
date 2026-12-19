package com.festival.entity;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;

import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class UsuarioPermisosTest {

    static Usuario usuario(String rol) {
        Usuario u = new Usuario();
        u.setRol(new Rol(rol));
        u.setActivo(true);
        return u;
    }

    static Set<String> autoridades(Usuario u) {
        return u.getAuthorities().stream().map(GrantedAuthority::getAuthority).collect(Collectors.toSet());
    }

    static PerfilAcceso perfil(boolean activo, ModuloPanel... modulos) {
        PerfilAcceso p = new PerfilAcceso();
        p.setNombre("Gerente");
        p.setActivo(activo);
        p.getModulos().addAll(Set.of(modulos));
        return p;
    }

    @Test
    void superAdmin_tieneTodosLosModulos() {
        Usuario u = usuario("SUPER_ADMIN");
        assertThat(autoridades(u)).contains("ROLE_SUPER_ADMIN", "PANEL", "MOD_FINANZAS", "MOD_CONFIGURACION", "MOD_ASISTENCIA");
        assertThat(u.tieneAccesoPanel()).isTrue();
        assertThat(u.modulos()).containsExactlyInAnyOrder(ModuloPanel.values());
    }

    @Test
    void perfilActivo_daSusModulosYPanel() {
        Usuario u = usuario("TRABAJADOR");
        u.setPerfilAcceso(perfil(true, ModuloPanel.FINANZAS, ModuloPanel.ASISTENCIA, ModuloPanel.TRABAJADORES));
        assertThat(autoridades(u)).containsExactlyInAnyOrder("ROLE_TRABAJADOR", "PANEL",
                "MOD_FINANZAS", "MOD_ASISTENCIA", "MOD_TRABAJADORES");
        assertThat(u.tieneAccesoPanel()).isTrue();
    }

    @Test
    void perfilInactivo_oSinPerfil_noDaNada() {
        Usuario u = usuario("TRABAJADOR");
        u.setPerfilAcceso(perfil(false, ModuloPanel.FINANZAS));
        assertThat(autoridades(u)).containsExactly("ROLE_TRABAJADOR");
        assertThat(u.tieneAccesoPanel()).isFalse();
        u.setPerfilAcceso(null);
        assertThat(u.tieneAccesoPanel()).isFalse();
        assertThat(u.modulos()).isEmpty();
    }

    @Test
    void usuarioInactivo_noEntraAlPanel() {
        Usuario u = usuario("TRABAJADOR");
        u.setPerfilAcceso(perfil(true, ModuloPanel.FINANZAS));
        u.setActivo(false);
        assertThat(u.tieneAccesoPanel()).isFalse();
    }
}
