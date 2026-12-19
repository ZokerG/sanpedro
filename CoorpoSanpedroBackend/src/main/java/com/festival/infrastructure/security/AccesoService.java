package com.festival.infrastructure.security;

import com.festival.entity.Usuario;
import com.festival.infrastructure.persistence.repository.PersonalRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

/**
 * Verifica que un trabajador solo acceda a sus propios recursos.
 * Los administradores tienen acceso a todo.
 */
@Service
@RequiredArgsConstructor
public class AccesoService {

    private final PersonalRepository personalRepository;

    /** Administra el personal: super administrador o perfil con el módulo Trabajadores. */
    public boolean esAdmin(Usuario usuario) {
        return usuario.esSuperAdmin() || usuario.modulos().contains(com.festival.entity.ModuloPanel.TRABAJADORES);
    }

    /** Lanza 403 si el usuario no es admin ni es el dueño del registro de personal. */
    public void verificarPersonal(Usuario usuario, Long personalId) {
        if (esAdmin(usuario)) return;
        boolean propio = personalRepository.findByUsuarioId(usuario.getId())
                .map(p -> p.getId().equals(personalId))
                .orElse(false);
        if (!propio) {
            throw new AccessDeniedException("No tienes acceso a este recurso");
        }
    }
}
