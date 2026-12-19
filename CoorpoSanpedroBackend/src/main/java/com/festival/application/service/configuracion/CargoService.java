package com.festival.application.service.configuracion;

import com.festival.application.dto.configuracion.CargoDTO;
import com.festival.application.dto.configuracion.CargoRequestDTO;
import com.festival.entity.Rol;
import com.festival.entity.Usuario;
import com.festival.infrastructure.logging.Trazas;
import com.festival.infrastructure.persistence.repository.PersonalRepository;
import com.festival.infrastructure.persistence.repository.RolRepository;
import com.festival.infrastructure.security.Roles;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Collator;
import java.util.*;

/**
 * Cargos del personal. Comparten la tabla "roles" con los roles de acceso al sistema, que aquí no se muestran
 * ni se editan (se administran en la parte de permisos).
 */
@Slf4j
@Service
public class CargoService {

    static final Set<String> ROLES_DE_SISTEMA = Set.of(Roles.SUPER_ADMIN, Roles.ADMIN_LOGISTICA, Roles.ADMIN_PRENSA,
            Roles.ADMIN_ADMINISTRATIVO, Roles.TRABAJADOR, Roles.ENCARGADO_PLANTA);

    private final RolRepository roles;
    private final PersonalRepository personal;

    public CargoService(RolRepository roles, PersonalRepository personal) {
        this.roles = roles;
        this.personal = personal;
    }

    @Transactional(readOnly = true)
    public List<CargoDTO> listar() {
        Collator es = Collator.getInstance(Locale.forLanguageTag("es"));
        return roles.findAll().stream().filter(r -> !esDeSistema(r.getNombre()))
                .sorted(Comparator.comparing(Rol::getNombre, es))
                .map(this::dto).toList();
    }

    @Transactional
    public CargoDTO crear(CargoRequestDTO r, Usuario usuario) {
        String nombre = nombreValido(r.nombre(), null);
        Rol c = new Rol(nombre);
        c.setDescripcion(descripcion(r.descripcion()));
        c.setActivo(true);
        Rol guardado = roles.save(c);
        log.info("Cargo creado por {}", Trazas.correo(usuario.getEmail()));
        return dto(guardado);
    }

    @Transactional
    public CargoDTO actualizar(Long id, CargoRequestDTO r, Usuario usuario) {
        Rol c = cargo(id);
        c.setNombre(nombreValido(r.nombre(), id));
        c.setDescripcion(descripcion(r.descripcion()));
        Rol guardado = roles.save(c);
        log.info("Cargo {} actualizado por {}", id, Trazas.correo(usuario.getEmail()));
        return dto(guardado);
    }

    /** Desactivar no quita el cargo a quienes ya lo tienen; solo deja de ofrecerse para nuevos trabajadores. */
    @Transactional
    public CargoDTO cambiarActivo(Long id, Usuario usuario) {
        Rol c = cargo(id);
        c.setActivo(!c.isActivo());
        Rol guardado = roles.save(c);
        log.info("Cargo {} {} por {}", id, c.isActivo() ? "activado" : "desactivado", Trazas.correo(usuario.getEmail()));
        return dto(guardado);
    }

    // ─── Apoyo ───

    private Rol cargo(Long id) {
        Rol c = roles.findById(id).orElseThrow(() -> new IllegalArgumentException("El cargo no existe."));
        if (esDeSistema(c.getNombre())) throw new IllegalArgumentException("Los roles del sistema no se editan aquí.");
        return c;
    }

    private String nombreValido(String nombre, Long idPropio) {
        String n = nombre == null ? "" : nombre.strip().replaceAll("\\s+", " ");
        if (n.isEmpty()) throw new IllegalArgumentException("El nombre del cargo es obligatorio.");
        if (n.length() > 100) throw new IllegalArgumentException("El nombre del cargo admite máximo 100 caracteres.");
        if (esDeSistema(n)) throw new IllegalArgumentException("Ese nombre está reservado para un rol del sistema.");
        boolean repetido = roles.findAll().stream()
                .anyMatch(r -> r.getNombre().equalsIgnoreCase(n) && !r.getId().equals(idPropio));
        if (repetido) throw new IllegalArgumentException("Ya existe un cargo con ese nombre.");
        return n;
    }

    private static String descripcion(String d) {
        if (d == null || d.isBlank()) return null;
        String s = d.strip();
        return s.length() > 255 ? s.substring(0, 255) : s;
    }

    static boolean esDeSistema(String nombre) {
        return nombre != null && ROLES_DE_SISTEMA.contains(nombre.strip().toUpperCase(Locale.ROOT));
    }

    private CargoDTO dto(Rol r) {
        return new CargoDTO(r.getId(), r.getNombre(), r.getDescripcion(), r.isActivo(), personal.countByCargo_Id(r.getId()));
    }
}
