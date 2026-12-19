package com.festival.application.service.auth;

import com.festival.application.dto.auth.AppLoginRequestDTO;
import com.festival.application.dto.auth.AppLoginResponseDTO;
import com.festival.application.dto.auth.CambiarPasswordRequestDTO;
import com.festival.application.usecase.auth.AppAuthUseCase;
import com.festival.application.dto.encargado.PlantaResumenDTO;
import com.festival.infrastructure.security.AccesoEncargada;
import com.festival.entity.Usuario;
import com.festival.infrastructure.persistence.repository.UsuarioRepository;
import com.festival.infrastructure.security.JwtService;
import com.festival.infrastructure.security.Roles;
import com.festival.infrastructure.logging.Trazas;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class AppAuthServiceImpl implements AppAuthUseCase {

    private final UsuarioRepository usuarioRepository;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;
    private final AccesoEncargada accesoEncargada;

    // Se usa IllegalArgumentException (400) y no BadCredentialsException (401):
    // la app interpreta cualquier 401 como sesión expirada y cierra la sesión.

    @Override
    @Transactional(readOnly = true)
    public AppLoginResponseDTO login(AppLoginRequestDTO request) {
        String correo = Trazas.correo(request.email());
        Usuario usuario = usuarioRepository.findByEmail(request.email().trim())
                .filter(u -> passwordEncoder.matches(request.password(), u.getPassword()))
                .orElseThrow(() -> {
                    log.warn("Login app rechazado ({}): correo o contraseña incorrectos", correo);
                    return new IllegalArgumentException("Correo o contraseña incorrectos");
                });
        if (!usuario.isActivo()) {
            log.warn("Login app rechazado (usuario={}): cuenta inactiva", usuario.getId());
            throw new IllegalStateException("Tu cuenta no se encuentra activa");
        }
        if (usuario.getRol() == null || !Roles.ENCARGADO_PLANTA.equals(usuario.getRol().getNombre())) {
            log.warn("Login app rechazado (usuario={}): rol {} no es encargada de planta", usuario.getId(),
                    usuario.getRol() != null ? usuario.getRol().getNombre() : "sin rol");
            throw new IllegalArgumentException("Esta app es para las encargadas de planta.");
        }
        // Sin plantas también puede entrar: la app le muestra que no tiene plantas asignadas
        List<PlantaResumenDTO> plantas = accesoEncargada.plantasDe(usuario).stream()
                .map(p -> new PlantaResumenDTO(p.getId(), p.getNombre()))
                .toList();
        log.info("Login app correcto: usuario={} ({}), plantas={}", usuario.getId(), correo,
                plantas.stream().map(PlantaResumenDTO::id).toList());

        return new AppLoginResponseDTO(
                jwtService.generateToken(usuario),
                usuario.getId(),
                (usuario.getNombre() + " " + usuario.getApellido()).trim(),
                usuario.getEmail(),
                usuario.getRol().getNombre(),
                plantas
        );
    }

    @Override
    @Transactional
    public void cambiarPassword(Usuario usuario, CambiarPasswordRequestDTO request) {
        if (!passwordEncoder.matches(request.passwordActual(), usuario.getPassword())) {
            log.warn("Cambio de contraseña rechazado (usuario={}): la actual no coincide", usuario.getId());
            throw new IllegalArgumentException("La contraseña actual no es correcta");
        }
        usuario.setPassword(passwordEncoder.encode(request.passwordNueva()));
        usuarioRepository.save(usuario);
        log.info("Contraseña cambiada por el propio usuario={}", usuario.getId());
    }
}
