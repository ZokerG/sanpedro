package com.festival.application.service.finanzas;

import com.festival.application.dto.finanzas.CategoriaGastoDTO;
import com.festival.application.dto.finanzas.ConfigFinanzasDTO;
import com.festival.application.dto.finanzas.ProveedorDTO;
import com.festival.entity.CategoriaGasto;
import com.festival.entity.ConfigFinanzas;
import com.festival.entity.Proveedor;
import com.festival.entity.Usuario;
import com.festival.infrastructure.persistence.repository.CategoriaGastoRepository;
import com.festival.infrastructure.persistence.repository.ConfigFinanzasRepository;
import com.festival.infrastructure.persistence.repository.ProveedorRepository;
import com.festival.infrastructure.security.Roles;
import com.festival.infrastructure.web.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Proveedores, categorías de gasto y el tope de aprobación. */
@Slf4j
@Service
@RequiredArgsConstructor
public class CatalogoFinanzasService {

    private final ProveedorRepository proveedorRepository;
    private final CategoriaGastoRepository categoriaRepository;
    private final ConfigFinanzasRepository configRepository;

    // ─── Proveedores ────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<ProveedorDTO> proveedores() {
        return proveedorRepository.findAllByOrderByNombreAsc().stream().map(ProveedorDTO::de).toList();
    }

    @Transactional
    public ProveedorDTO crearProveedor(ProveedorDTO dto) {
        String nit = limpio(dto.nit());
        if (nit != null && proveedorRepository.existsByNitIgnoreCase(nit)) {
            throw new IllegalStateException("Ya existe un proveedor con ese NIT.");
        }
        Proveedor p = new Proveedor();
        aplicar(p, dto, nit);
        Proveedor guardado = proveedorRepository.save(p);
        log.info("Proveedor creado: id={}", guardado.getId());
        return ProveedorDTO.de(guardado);
    }

    @Transactional
    public ProveedorDTO actualizarProveedor(Long id, ProveedorDTO dto) {
        Proveedor p = proveedorRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Proveedor no encontrado con ID: " + id));
        String nit = limpio(dto.nit());
        if (nit != null && proveedorRepository.existsByNitIgnoreCaseAndIdNot(nit, id)) {
            throw new IllegalStateException("Ya existe un proveedor con ese NIT.");
        }
        aplicar(p, dto, nit);
        log.info("Proveedor actualizado: id={}", id);
        return ProveedorDTO.de(proveedorRepository.save(p));
    }

    private static void aplicar(Proveedor p, ProveedorDTO dto, String nit) {
        p.setNombre(dto.nombre().trim());
        p.setNit(nit);
        p.setTelefono(limpio(dto.telefono()));
        p.setEmail(limpio(dto.email()));
        p.setBanco(limpio(dto.banco()));
        p.setNumeroCuenta(limpio(dto.numeroCuenta()));
        if (dto.activo() != null) p.setActivo(dto.activo());
    }

    // ─── Categorías ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<CategoriaGastoDTO> categorias() {
        return categoriaRepository.findAllByOrderByNombreAsc().stream().map(CategoriaGastoDTO::de).toList();
    }

    @Transactional
    public CategoriaGastoDTO crearCategoria(CategoriaGastoDTO dto) {
        if (categoriaRepository.existsByNombreIgnoreCase(dto.nombre().trim())) {
            throw new IllegalStateException("Ya existe una categoría con ese nombre.");
        }
        CategoriaGasto c = new CategoriaGasto(dto.nombre().trim());
        if (dto.activa() != null) c.setActiva(dto.activa());
        return CategoriaGastoDTO.de(categoriaRepository.save(c));
    }

    @Transactional
    public CategoriaGastoDTO actualizarCategoria(Long id, CategoriaGastoDTO dto) {
        CategoriaGasto c = categoriaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Categoría no encontrada con ID: " + id));
        String nombre = dto.nombre().trim();
        if (!c.getNombre().equalsIgnoreCase(nombre) && categoriaRepository.existsByNombreIgnoreCase(nombre)) {
            throw new IllegalStateException("Ya existe una categoría con ese nombre.");
        }
        c.setNombre(nombre);
        if (dto.activa() != null) c.setActiva(dto.activa());
        return CategoriaGastoDTO.de(categoriaRepository.save(c));
    }

    // ─── Configuración ──────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public ConfigFinanzasDTO config() {
        return new ConfigFinanzasDTO(configRepository.findById(ConfigFinanzas.ID)
                .map(ConfigFinanzas::getTopeAprobacion).orElse(CompraService.TOPE_POR_DEFECTO));
    }

    /** Solo afecta compras nuevas y ediciones: las ya registradas conservan su estado. */
    @Transactional
    public ConfigFinanzasDTO actualizarConfig(ConfigFinanzasDTO dto, Usuario usuario) {
        if (usuario.getRol() == null || !Roles.SUPER_ADMIN.equals(usuario.getRol().getNombre())) {
            throw new AccessDeniedException("Solo el super administrador puede cambiar el tope de aprobación.");
        }
        ConfigFinanzas c = configRepository.findById(ConfigFinanzas.ID).orElseGet(ConfigFinanzas::new);
        c.setTopeAprobacion(dto.topeAprobacion());
        configRepository.save(c);
        log.info("Tope de aprobación de compras cambiado a {} por usuario={}", dto.topeAprobacion(), usuario.getId());
        return new ConfigFinanzasDTO(c.getTopeAprobacion());
    }

    private static String limpio(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
