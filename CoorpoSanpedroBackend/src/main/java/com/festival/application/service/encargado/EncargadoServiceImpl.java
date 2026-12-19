package com.festival.application.service.encargado;

import com.festival.application.dto.encargado.EncargadoDTO;
import com.festival.application.dto.encargado.EncargadoRequestDTO;
import com.festival.application.dto.encargado.PlantaResumenDTO;
import com.festival.application.usecase.encargado.EncargadoUseCase;
import com.festival.entity.Planta;
import com.festival.entity.Rol;
import com.festival.entity.Usuario;
import com.festival.infrastructure.persistence.repository.PlantaRepository;
import com.festival.infrastructure.persistence.repository.RolRepository;
import com.festival.infrastructure.persistence.repository.UsuarioRepository;
import com.festival.infrastructure.security.Roles;
import com.festival.infrastructure.web.exception.ResourceNotFoundException;
import com.festival.infrastructure.logging.Trazas;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class EncargadoServiceImpl implements EncargadoUseCase {

    private final UsuarioRepository usuarioRepository;
    private final RolRepository rolRepository;
    private final PlantaRepository plantaRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional(readOnly = true)
    public List<EncargadoDTO> obtenerTodos(Long plantaId) {
        return usuarioRepository.findByRol(rolEncargado()).stream()
                .filter(u -> plantaId == null || u.getPlantas().stream().anyMatch(pl -> pl.getId().equals(plantaId)))
                .sorted(Comparator.comparing(Usuario::getNombre).thenComparing(Usuario::getApellido))
                .map(this::toDTO)
                .toList();
    }

    @Override
    @Transactional
    public EncargadoDTO crear(EncargadoRequestDTO dto) {
        String email = dto.email().trim().toLowerCase();
        usuarioRepository.findByEmail(email).ifPresent(existente -> {
            if (existente.getRol() != null && Roles.ENCARGADO_PLANTA.equals(existente.getRol().getNombre())) {
                throw new IllegalStateException("Ya existe una encargada con ese correo; edítala para sumarle esta planta.");
            }
            throw new IllegalArgumentException("Ya existe un usuario con el correo " + email + ".");
        });
        validarPassword(dto.password());
        Usuario u = Usuario.builder()
                .nombre(dto.nombre().trim())
                .apellido(dto.apellido().trim())
                .email(email)
                .password(passwordEncoder.encode(dto.password()))
                .rol(rolEncargado())
                .activo(true)
                .build();
        u.setPlantas(buscarPlantas(dto.plantaIds()));
        Usuario guardada = usuarioRepository.save(u);
        log.info("Encargada creada: usuario={} ({}), plantas={}", guardada.getId(), Trazas.correo(email), dto.plantaIds());
        return toDTO(guardada);
    }

    @Override
    @Transactional
    public EncargadoDTO actualizar(Long id, EncargadoRequestDTO dto) {
        Usuario u = buscarEncargado(id);
        String email = dto.email().trim().toLowerCase();
        if (!u.getEmail().equalsIgnoreCase(email) && usuarioRepository.existsByEmail(email)) {
            throw new IllegalArgumentException("Ya existe un usuario con el correo " + email + ".");
        }
        u.setNombre(dto.nombre().trim());
        u.setApellido(dto.apellido().trim());
        u.setEmail(email);
        u.getPlantas().clear();
        u.getPlantas().addAll(buscarPlantas(dto.plantaIds()));
        log.info("Encargada actualizada: usuario={}, plantas={}", id, dto.plantaIds());
        return toDTO(usuarioRepository.save(u));
    }

    @Override
    @Transactional
    public void toggleActivo(Long id) {
        Usuario u = buscarEncargado(id);
        u.setActivo(!u.isActivo());
        usuarioRepository.save(u);
        log.info("Encargada {}: usuario={}", u.isActivo() ? "activada" : "desactivada", id);
    }

    @Override
    @Transactional
    public void asignarPassword(Long id, String password) {
        Usuario u = buscarEncargado(id);
        validarPassword(password);
        u.setPassword(passwordEncoder.encode(password));
        usuarioRepository.save(u);
        log.info("Contraseña de encargada asignada por un administrador: usuario={}", id);
    }

    private Rol rolEncargado() {
        return rolRepository.findByNombre(Roles.ENCARGADO_PLANTA)
                .orElseThrow(() -> new IllegalStateException("No existe el rol " + Roles.ENCARGADO_PLANTA));
    }

    private Usuario buscarEncargado(Long id) {
        Usuario u = usuarioRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Encargada no encontrada con ID: " + id));
        if (u.getRol() == null || !Roles.ENCARGADO_PLANTA.equals(u.getRol().getNombre())) {
            throw new ResourceNotFoundException("Encargada no encontrada con ID: " + id);
        }
        return u;
    }

    private Set<Planta> buscarPlantas(List<Long> ids) {
        Set<Planta> plantas = new HashSet<>();
        for (Long id : new LinkedHashSet<>(ids)) plantas.add(buscarPlanta(id));
        return plantas;
    }

    private Planta buscarPlanta(Long id) {
        Planta p = plantaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Planta no encontrada con ID: " + id));
        if (!p.isActiva()) {
            throw new IllegalArgumentException("La planta " + p.getNombre() + " está inactiva.");
        }
        return p;
    }

    private void validarPassword(String password) {
        if (password == null || password.length() < 8) {
            throw new IllegalArgumentException("La contraseña debe tener al menos 8 caracteres.");
        }
    }

    private EncargadoDTO toDTO(Usuario u) {
        return new EncargadoDTO(u.getId(), u.getNombre(), u.getApellido(), u.getEmail(),
                u.getPlantas().stream()
                        .sorted(Comparator.comparing(Planta::getNombre))
                        .map(pl -> new PlantaResumenDTO(pl.getId(), pl.getNombre()))
                        .toList(),
                u.isActivo());
    }
}
