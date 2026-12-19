package com.festival.application.service.configuracion;

import com.festival.application.dto.configuracion.*;
import com.festival.entity.*;
import com.festival.infrastructure.persistence.repository.PerfilAccesoRepository;
import com.festival.infrastructure.persistence.repository.PersonalRepository;
import com.festival.infrastructure.persistence.repository.UsuarioRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Collator;
import java.util.*;
import java.util.stream.Collectors;

/** Perfiles de acceso al panel y su asignación a trabajadores. Solo lo usa el super administrador. */
@Slf4j
@Service
public class PermisosService {

    private final PerfilAccesoRepository perfiles;
    private final PersonalRepository personal;
    private final UsuarioRepository usuarios;

    public PermisosService(PerfilAccesoRepository perfiles, PersonalRepository personal, UsuarioRepository usuarios) {
        this.perfiles = perfiles;
        this.personal = personal;
        this.usuarios = usuarios;
    }

    // ─── Perfiles ───

    @Transactional(readOnly = true)
    public List<PerfilAccesoDTO> perfiles() {
        Map<Long, Long> conteo = personal.findAll().stream()
                .map(Personal::getUsuario)
                .filter(u -> u != null && u.getPerfilAcceso() != null)
                .collect(Collectors.groupingBy(u -> u.getPerfilAcceso().getId(), Collectors.counting()));
        Collator es = Collator.getInstance(Locale.forLanguageTag("es"));
        return perfiles.findAll().stream().sorted(Comparator.comparing(PerfilAcceso::getNombre, es))
                .map(p -> dto(p, conteo.getOrDefault(p.getId(), 0L))).toList();
    }

    @Transactional
    public PerfilAccesoDTO crear(PerfilAccesoRequestDTO r, Usuario quien) {
        PerfilAcceso p = new PerfilAcceso();
        aplicar(p, r, null);
        p.setActivo(true);
        PerfilAcceso g = perfiles.save(p);
        log.info("Perfil de acceso {} creado por usuario={} modulos={}", g.getId(), quien.getId(), g.getModulos());
        return dto(g, 0);
    }

    @Transactional
    public PerfilAccesoDTO actualizar(Long id, PerfilAccesoRequestDTO r, Usuario quien) {
        PerfilAcceso p = perfil(id);
        aplicar(p, r, id);
        PerfilAcceso g = perfiles.save(p);
        log.info("Perfil de acceso {} actualizado por usuario={} modulos={}", id, quien.getId(), g.getModulos());
        return dto(g, contar(id));
    }

    /** Desactivar corta el acceso de inmediato a quienes lo tienen asignado (se revisa en cada petición). */
    @Transactional
    public PerfilAccesoDTO cambiarActivo(Long id, Usuario quien) {
        PerfilAcceso p = perfil(id);
        p.setActivo(!p.isActivo());
        PerfilAcceso g = perfiles.save(p);
        log.info("Perfil de acceso {} {} por usuario={}", id, g.isActivo() ? "activado" : "desactivado", quien.getId());
        return dto(g, contar(id));
    }

    // ─── Personas ───

    @Transactional(readOnly = true)
    public List<PersonaAccesoDTO> personas() {
        Collator es = Collator.getInstance(Locale.forLanguageTag("es"));
        return personal.findAll().stream().filter(p -> p.getUsuario() != null)
                .map(this::persona)
                .sorted(Comparator.comparing(PersonaAccesoDTO::nombre, es))
                .toList();
    }

    @Transactional
    public PersonaAccesoDTO asignar(Long personalId, Long perfilId, Usuario quien) {
        Personal p = personal.findById(personalId).orElseThrow(() -> new IllegalArgumentException("El trabajador no existe."));
        Usuario u = p.getUsuario();
        if (u == null) throw new IllegalArgumentException("Este trabajador no tiene usuario de acceso.");
        if (u.esSuperAdmin()) throw new IllegalArgumentException("El super administrador ya tiene acceso a todo.");
        PerfilAcceso nuevo = null;
        if (perfilId != null) {
            nuevo = perfil(perfilId);
            if (!nuevo.isActivo()) throw new IllegalArgumentException("El perfil está inactivo.");
        }
        u.setPerfilAcceso(nuevo);
        usuarios.save(u);
        log.info("Perfil de acceso de usuario={} {} por usuario={}", u.getId(),
                nuevo == null ? "quitado" : "asignado (perfil " + nuevo.getId() + ")", quien.getId());
        return persona(p);
    }

    // ─── Apoyo ───

    private void aplicar(PerfilAcceso p, PerfilAccesoRequestDTO r, Long idPropio) {
        String nombre = r.nombre() == null ? "" : r.nombre().strip().replaceAll("\\s+", " ");
        if (nombre.isEmpty()) throw new IllegalArgumentException("El nombre del perfil es obligatorio.");
        if (nombre.length() > 100) throw new IllegalArgumentException("El nombre del perfil admite máximo 100 caracteres.");
        boolean repetido = perfiles.findAll().stream()
                .anyMatch(x -> x.getNombre().equalsIgnoreCase(nombre) && !x.getId().equals(idPropio));
        if (repetido) throw new IllegalArgumentException("Ya existe un perfil con ese nombre.");
        if (r.modulos() == null || r.modulos().isEmpty()) throw new IllegalArgumentException("Elige al menos un módulo.");
        p.setNombre(nombre);
        String d = r.descripcion() == null || r.descripcion().isBlank() ? null : r.descripcion().strip();
        p.setDescripcion(d != null && d.length() > 255 ? d.substring(0, 255) : d);
        p.getModulos().clear();
        p.getModulos().addAll(r.modulos());
    }

    private PerfilAcceso perfil(Long id) {
        return perfiles.findById(id).orElseThrow(() -> new IllegalArgumentException("El perfil no existe."));
    }

    private long contar(Long perfilId) {
        return personal.findAll().stream().map(Personal::getUsuario)
                .filter(u -> u != null && u.getPerfilAcceso() != null && perfilId.equals(u.getPerfilAcceso().getId()))
                .count();
    }

    private static PerfilAccesoDTO dto(PerfilAcceso p, long personas) {
        List<ModuloPanel> modulos = Arrays.stream(ModuloPanel.values()).filter(p.getModulos()::contains).toList();
        return new PerfilAccesoDTO(p.getId(), p.getNombre(), p.getDescripcion(), p.isActivo(), modulos, personas);
    }

    private PersonaAccesoDTO persona(Personal p) {
        Usuario u = p.getUsuario();
        PerfilAcceso pa = u.getPerfilAcceso();
        return new PersonaAccesoDTO(p.getId(), p.getNombreCompleto(), p.getCargo() != null ? p.getCargo().getNombre() : null,
                u.getEmail(), u.esSuperAdmin(), pa != null ? pa.getId() : null, pa != null ? pa.getNombre() : null, u.isActivo());
    }
}
