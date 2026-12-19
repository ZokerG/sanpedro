package com.festival.application.service.auth;

import com.festival.application.dto.auth.AuthRequestDTO;
import com.festival.application.dto.auth.AuthResponseDTO;
import com.festival.application.usecase.auth.AuthUseCase;
import com.festival.entity.Usuario;
import com.festival.infrastructure.persistence.repository.UsuarioRepository;
import com.festival.infrastructure.security.JwtService;
import com.festival.infrastructure.security.Roles;
import com.festival.infrastructure.logging.Trazas;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthUseCase {

    private final AuthenticationManager authenticationManager;
    private final UserDetailsService userDetailsService;
    private final JwtService jwtService;
    private final UsuarioRepository usuarioRepository;

    @Override
    public AuthResponseDTO authenticate(AuthRequestDTO request) {
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.correo(), request.contrasena())
        );

        Usuario usuario = usuarioRepository.findByEmail(request.correo())
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado (Error Inesperado)."));

        if (!usuario.tieneAccesoPanel()) {
            log.warn("Login web rechazado (usuario={}): sin perfil de acceso activo (rol {})", usuario.getId(),
                    usuario.getRol() != null ? usuario.getRol().getNombre() : "sin rol");
            throw new IllegalArgumentException("Tu usuario no tiene acceso al panel de administración");
        }
        log.info("Login web correcto: usuario={} ({}), rol={}, modulos={}", usuario.getId(),
                Trazas.correo(usuario.getEmail()), usuario.getRol().getNombre(), usuario.modulos());

        String jwtToken = jwtService.generateToken(usuario);

        return new AuthResponseDTO(jwtToken, usuario.getEmail(), usuario.getRol().getNombre());
    }

    @Override
    public AuthResponseDTO renovar(Usuario actual) {
        // Se relee de la base: si lo desactivaron o le quitaron el acceso después del login, no se renueva
        Usuario usuario = usuarioRepository.findById(actual.getId())
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado."));
        if (!usuario.tieneAccesoPanel()) {
            log.info("Renovación de sesión rechazada (usuario={}): sin acceso al panel", usuario.getId());
            throw new IllegalArgumentException("Tu usuario ya no tiene acceso al panel de administración");
        }
        log.debug("Sesión del panel renovada: usuario={}", usuario.getId());
        return new AuthResponseDTO(jwtService.generateToken(usuario), usuario.getEmail(), usuario.getRol().getNombre());
    }
}
