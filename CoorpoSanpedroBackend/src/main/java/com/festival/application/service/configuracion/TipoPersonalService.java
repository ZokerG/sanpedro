package com.festival.application.service.configuracion;

import com.festival.application.dto.configuracion.TipoPersonalDTO;
import com.festival.application.dto.configuracion.TipoPersonalRequestDTO;
import com.festival.entity.TipoPersonal;
import com.festival.entity.Usuario;
import com.festival.infrastructure.logging.Trazas;
import com.festival.infrastructure.persistence.repository.PersonalRepository;
import com.festival.infrastructure.persistence.repository.TipoPersonalRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Collator;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Catálogo de tipos de personal, administrado en Configuración (antes era una lista fija en el código). */
@Slf4j
@Service
public class TipoPersonalService {

    private final TipoPersonalRepository tipos;
    private final PersonalRepository personal;

    public TipoPersonalService(TipoPersonalRepository tipos, PersonalRepository personal) {
        this.tipos = tipos;
        this.personal = personal;
    }

    @Transactional(readOnly = true)
    public List<TipoPersonalDTO> listar() {
        Collator es = Collator.getInstance(Locale.forLanguageTag("es"));
        return tipos.findAll().stream()
                .sorted(Comparator.comparing(TipoPersonal::getNombre, es))
                .map(this::dto).toList();
    }

    @Transactional
    public TipoPersonalDTO crear(TipoPersonalRequestDTO r, Usuario usuario) {
        TipoPersonal t = new TipoPersonal(nombreValido(r.nombre(), null));
        t.setDescripcion(descripcion(r.descripcion()));
        t.setActivo(true);
        TipoPersonal guardado = tipos.save(t);
        log.info("Tipo de personal creado por {}", Trazas.correo(usuario.getEmail()));
        return dto(guardado);
    }

    @Transactional
    public TipoPersonalDTO actualizar(Long id, TipoPersonalRequestDTO r, Usuario usuario) {
        TipoPersonal t = tipo(id);
        t.setNombre(nombreValido(r.nombre(), id));
        t.setDescripcion(descripcion(r.descripcion()));
        TipoPersonal guardado = tipos.save(t);
        log.info("Tipo de personal {} actualizado por {}", id, Trazas.correo(usuario.getEmail()));
        return dto(guardado);
    }

    /** Desactivar no se lo quita a quienes ya lo tienen; solo deja de ofrecerse para nuevos trabajadores. */
    @Transactional
    public TipoPersonalDTO cambiarActivo(Long id, Usuario usuario) {
        TipoPersonal t = tipo(id);
        t.setActivo(!t.isActivo());
        TipoPersonal guardado = tipos.save(t);
        log.info("Tipo de personal {} {} por {}", id, t.isActivo() ? "activado" : "desactivado",
                Trazas.correo(usuario.getEmail()));
        return dto(guardado);
    }

    /** "CONTRATISTA_EXTERNO" → "Contratista externo" (para pasar los valores fijos de antes al catálogo). */
    public static String nombreLegible(String codigo) {
        String s = codigo.strip().replace('_', ' ').toLowerCase(Locale.forLanguageTag("es"));
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    // ─── Apoyo ───

    private TipoPersonal tipo(Long id) {
        return tipos.findById(id).orElseThrow(() -> new IllegalArgumentException("El tipo de personal no existe."));
    }

    private String nombreValido(String nombre, Long idPropio) {
        String n = nombre == null ? "" : nombre.strip().replaceAll("\\s+", " ");
        if (n.isEmpty()) throw new IllegalArgumentException("El nombre del tipo de personal es obligatorio.");
        if (n.length() > 100) throw new IllegalArgumentException("El nombre admite máximo 100 caracteres.");
        boolean repetido = tipos.findAll().stream()
                .anyMatch(t -> t.getNombre().equalsIgnoreCase(n) && !t.getId().equals(idPropio));
        if (repetido) throw new IllegalArgumentException("Ya existe un tipo de personal con ese nombre.");
        return n;
    }

    private static String descripcion(String d) {
        if (d == null || d.isBlank()) return null;
        String s = d.strip();
        return s.length() > 255 ? s.substring(0, 255) : s;
    }

    private TipoPersonalDTO dto(TipoPersonal t) {
        return new TipoPersonalDTO(t.getId(), t.getNombre(), t.getDescripcion(), t.isActivo(),
                personal.countByTipoPersonal_Id(t.getId()));
    }
}
