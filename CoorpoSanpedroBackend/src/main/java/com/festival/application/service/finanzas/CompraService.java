package com.festival.application.service.finanzas;

import com.festival.application.dto.finanzas.*;
import com.festival.entity.*;
import com.festival.infrastructure.persistence.repository.*;
import com.festival.infrastructure.s3.S3StorageService;
import com.festival.infrastructure.security.Roles;
import com.festival.infrastructure.web.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Compras de la empresa. Lo que cuesta menos que el tope (con IVA) queda aprobado al registrarse;
 * desde el tope lo aprueba el super administrador, para no frenar las compras pequeñas.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CompraService {

    static final BigDecimal TOPE_POR_DEFECTO = new BigDecimal("1000000");
    private static final Set<String> EXTENSIONES = Set.of("pdf", "jpg", "jpeg", "png", "webp", "heic");

    private final CompraRepository compraRepository;
    private final PagoCompraRepository pagoRepository;
    private final EventoCompraRepository eventoRepository;
    private final CompraSoporteRepository soporteRepository;
    private final ProveedorRepository proveedorRepository;
    private final CategoriaGastoRepository categoriaRepository;
    private final PlantaRepository plantaRepository;
    private final ConfigFinanzasRepository configRepository;
    private final S3StorageService s3StorageService;
    private final Clock clock;

    // ─── Registro y edición ─────────────────────────────────────────────────

    @Transactional
    public CompraDTO registrar(CompraRequestDTO dto, List<MultipartFile> soportes, Usuario usuario) {
        Compra c = new Compra();
        aplicar(c, dto, true);
        c.setRegistradaPor(usuario);
        evaluarAprobacion(c, usuario);
        Compra guardada = compraRepository.save(c);
        subirSoportes(guardada, soportes);
        evento(guardada, TipoEventoCompra.REGISTRADA, "Total " + pesos(guardada.getTotal())
                + (guardada.retencionOCero().signum() > 0 ? " · retención " + pesos(guardada.retencionOCero()) : "")
                + (guardada.getEstado() == EstadoCompra.POR_APROBAR ? " · por aprobar" : " · aprobada"), usuario);
        log.info("Compra registrada: id={}, total={}, estado={}, usuario={}",
                guardada.getId(), guardada.getTotal(), guardada.getEstado(), usuario.getId());
        return toDTO(guardada);
    }

    @Transactional
    public CompraDTO editar(Long id, CompraRequestDTO dto, Usuario usuario) {
        Compra c = buscar(id);
        if (c.getEstado() != EstadoCompra.APROBADA && c.getEstado() != EstadoCompra.POR_APROBAR) {
            throw new IllegalStateException(c.getEstado() == EstadoCompra.RECHAZADA
                    ? "La compra fue rechazada: corrígela y reenvíala."
                    : "Esta compra está anulada.");
        }
        BigDecimal totalAnterior = c.getTotal();
        aplicar(c, dto, false);
        boolean cambioTotal = totalAnterior.compareTo(c.getTotal()) != 0;
        if (cambioTotal) evaluarAprobacion(c, usuario);
        evento(c, TipoEventoCompra.EDITADA, cambioTotal
                ? "Total " + pesos(totalAnterior) + " → " + pesos(c.getTotal())
                + (c.getEstado() == EstadoCompra.POR_APROBAR ? " · vuelve a aprobación" : "")
                : "Datos actualizados", usuario);
        log.info("Compra editada: id={}, total={} -> {}, estado={}, usuario={}",
                id, totalAnterior, c.getTotal(), c.getEstado(), usuario.getId());
        return toDTO(compraRepository.save(c));
    }

    /** Quien la registró (o el super administrador) corrige una compra rechazada y la vuelve a enviar. */
    @Transactional
    public CompraDTO reenviar(Long id, CompraRequestDTO dto, Usuario usuario) {
        Compra c = buscar(id);
        if (c.getEstado() != EstadoCompra.RECHAZADA) {
            throw new IllegalStateException("Solo se reenvían compras rechazadas.");
        }
        if (!esSuperAdmin(usuario) && !Objects.equals(c.getRegistradaPor().getId(), usuario.getId())) {
            throw new AccessDeniedException("Solo quien registró la compra puede reenviarla.");
        }
        aplicar(c, dto, false);
        c.setMotivoRechazo(null);
        evaluarAprobacion(c, usuario);
        evento(c, TipoEventoCompra.REENVIADA, "Total " + pesos(c.getTotal()), usuario);
        log.info("Compra reenviada: id={}, total={}, estado={}, usuario={}", id, c.getTotal(), c.getEstado(), usuario.getId());
        return toDTO(compraRepository.save(c));
    }

    @Transactional
    public CompraDTO agregarSoportes(Long id, List<MultipartFile> soportes, Usuario usuario) {
        Compra c = buscar(id);
        int n = subirSoportes(c, soportes);
        if (n > 0) evento(c, TipoEventoCompra.SOPORTE, n == 1 ? "1 soporte agregado" : n + " soportes agregados", usuario);
        return toDTO(c);
    }

    // ─── Aprobación ─────────────────────────────────────────────────────────

    @Transactional
    public CompraDTO aprobar(Long id, Usuario usuario) {
        exigirSuperAdmin(usuario, "Solo el super administrador puede aprobar compras.");
        Compra c = porAprobar(id);
        c.setEstado(EstadoCompra.APROBADA);
        c.setAprobadaPor(usuario);
        c.setAprobadaEn(LocalDateTime.now(clock));
        evento(c, TipoEventoCompra.APROBADA, null, usuario);
        log.info("Compra aprobada: id={}, total={}, usuario={}", id, c.getTotal(), usuario.getId());
        return toDTO(compraRepository.save(c));
    }

    @Transactional
    public CompraDTO rechazar(Long id, String motivo, Usuario usuario) {
        exigirSuperAdmin(usuario, "Solo el super administrador puede rechazar compras.");
        if (motivo == null || motivo.isBlank()) throw new IllegalArgumentException("Escribe el motivo del rechazo.");
        Compra c = porAprobar(id);
        c.setEstado(EstadoCompra.RECHAZADA);
        c.setMotivoRechazo(recortar(motivo.trim(), 300));
        evento(c, TipoEventoCompra.RECHAZADA, c.getMotivoRechazo(), usuario);
        log.info("Compra rechazada: id={}, total={}, usuario={}", id, c.getTotal(), usuario.getId());
        return toDTO(compraRepository.save(c));
    }

    @Transactional
    public CompraDTO anular(Long id, String motivo, Usuario usuario) {
        Compra c = buscar(id);
        if (c.getEstado() == EstadoCompra.ANULADA) throw new IllegalStateException("La compra ya está anulada.");
        if (c.getPagado().signum() > 0) {
            throw new IllegalStateException("No se puede anular una compra con pagos registrados.");
        }
        if (c.getEstado() == EstadoCompra.APROBADA) {
            exigirSuperAdmin(usuario, "Solo el super administrador puede anular una compra aprobada.");
        }
        if (motivo == null || motivo.isBlank()) throw new IllegalArgumentException("Escribe el motivo de la anulación.");
        c.setEstado(EstadoCompra.ANULADA);
        evento(c, TipoEventoCompra.ANULADA, recortar(motivo.trim(), 300), usuario);
        log.info("Compra anulada: id={}, total={}, usuario={}", id, c.getTotal(), usuario.getId());
        return toDTO(compraRepository.save(c));
    }

    // ─── Pagos ──────────────────────────────────────────────────────────────

    @Transactional
    public CompraDTO registrarPago(Long compraId, PagoRequestDTO dto, MultipartFile comprobante, Usuario usuario) {
        Compra c = buscar(compraId);
        if (c.getEstado() != EstadoCompra.APROBADA) {
            throw new IllegalStateException("La compra debe estar aprobada para registrar pagos.");
        }
        BigDecimal saldo = saldo(c);
        if (dto.valor().compareTo(saldo) > 0) {
            throw new IllegalArgumentException("El pago supera el saldo pendiente (" + pesos(saldo) + ").");
        }
        PagoCompra p = new PagoCompra();
        p.setCompra(c);
        p.setFecha(dto.fecha());
        p.setValor(dto.valor());
        p.setFormaPago(dto.formaPago());
        p.setReferencia(dto.referencia() != null && !dto.referencia().isBlank() ? dto.referencia().trim() : null);
        p.setRegistradoPor(usuario.getEmail());
        p.setRegistradoEn(LocalDateTime.now(clock));
        if (comprobante != null && !comprobante.isEmpty()) {
            p.setComprobanteRuta(subir(c, "pago", comprobante));
        }
        pagoRepository.save(p);
        c.setPagado(c.getPagado().add(dto.valor()));
        evento(c, TipoEventoCompra.PAGO, pesos(dto.valor()) + " · " + dto.formaPago().name().toLowerCase(), usuario);
        log.info("Pago registrado: compra={}, valor={}, usuario={}", compraId, dto.valor(), usuario.getId());
        return toDTO(compraRepository.save(c));
    }

    @Transactional
    public CompraDTO eliminarPago(Long pagoId, Usuario usuario) {
        PagoCompra p = pagoRepository.findById(pagoId)
                .orElseThrow(() -> new ResourceNotFoundException("Pago no encontrado con ID: " + pagoId));
        if (p.isEliminado()) throw new IllegalStateException("Este pago ya fue eliminado.");
        Compra c = p.getCompra();
        p.setEliminado(true);
        pagoRepository.save(p);
        c.setPagado(c.getPagado().subtract(p.getValor()).max(BigDecimal.ZERO));
        evento(c, TipoEventoCompra.PAGO_ELIMINADO, pesos(p.getValor()), usuario);
        log.info("Pago eliminado: compra={}, pago={}, valor={}, usuario={}", c.getId(), pagoId, p.getValor(), usuario.getId());
        return toDTO(compraRepository.save(c));
    }

    // ─── Consultas ──────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<CompraDTO> listar(LocalDate desde, LocalDate hasta, Long plantaId, Long categoriaId, Long proveedorId,
                                  EstadoCompra estado, String estadoPago, String q) {
        String texto = q != null && !q.isBlank() ? q.trim().toLowerCase() : null;
        return compraRepository.buscarEnRango(desde, hasta).stream()
                .filter(c -> plantaId == null || (c.getPlanta() != null && plantaId.equals(c.getPlanta().getId())))
                .filter(c -> categoriaId == null || categoriaId.equals(c.getCategoria().getId()))
                .filter(c -> proveedorId == null || proveedorId.equals(c.getProveedor().getId()))
                .filter(c -> estado == null || c.getEstado() == estado)
                .map(this::toDTO)
                .filter(d -> estadoPago == null || estadoPago.isBlank() || estadoPago.equals(d.estadoPago()))
                .filter(d -> texto == null
                        || d.descripcion().toLowerCase().contains(texto)
                        || (d.numeroFactura() != null && d.numeroFactura().toLowerCase().contains(texto))
                        || d.proveedorNombre().toLowerCase().contains(texto))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CompraDTO> porAprobar() {
        return compraRepository.buscarPorEstado(EstadoCompra.POR_APROBAR).stream().map(this::toDTO).toList();
    }

    /** Compras aprobadas con saldo, primero las que vencen antes (sin vencimiento al final). */
    @Transactional(readOnly = true)
    public List<CompraDTO> porPagar() {
        return compraRepository.buscarPorEstado(EstadoCompra.APROBADA).stream()
                .filter(c -> saldo(c).signum() > 0)
                .sorted(Comparator.comparing(Compra::getFechaVencimiento, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Compra::getFechaCompra))
                .map(this::toDTO)
                .toList();
    }

    @Transactional(readOnly = true)
    public CompraDetalleDTO detalle(Long id) {
        Compra c = buscar(id);
        var soportes = soporteRepository.findByCompraIdOrderByIdAsc(id).stream()
                .map(s -> new CompraDetalleDTO.Soporte(s.getId(), s.getNombreOriginal(), s.getTipoContenido(),
                        s3StorageService.getPresignedUrl(s.getRuta()), s.getSubidoEn()))
                .toList();
        var pagos = pagoRepository.findByCompraIdOrderByFechaAscIdAsc(id).stream()
                .map(p -> new CompraDetalleDTO.Pago(p.getId(), p.getFecha(), p.getValor(), p.getFormaPago(),
                        p.getReferencia(), s3StorageService.getPresignedUrl(p.getComprobanteRuta()),
                        p.getRegistradoPor(), p.getRegistradoEn(), p.isEliminado()))
                .toList();
        var eventos = eventoRepository.findByCompraIdOrderByFechaAscIdAsc(id).stream()
                .map(e -> new CompraDetalleDTO.Evento(e.getTipo(), e.getDetalle(), e.getUsuario(), e.getFecha()))
                .toList();
        return new CompraDetalleDTO(toDTO(c), soportes, pagos, eventos);
    }

    @Transactional(readOnly = true)
    public ResumenFinanzasDTO resumen(LocalDate desde, LocalDate hasta, Long plantaId) {
        LocalDate hoy = LocalDate.now(clock);
        Function<Compra, Boolean> dePlanta = c -> plantaId == null
                || (c.getPlanta() != null && plantaId.equals(c.getPlanta().getId()));

        List<Compra> aprobadasRango = compraRepository.buscarEnRango(desde, hasta).stream()
                .filter(dePlanta::apply)
                .filter(c -> c.getEstado() == EstadoCompra.APROBADA)
                .toList();
        List<Compra> pendientes = compraRepository.buscarPorEstado(EstadoCompra.POR_APROBAR).stream()
                .filter(dePlanta::apply).toList();
        List<Compra> conSaldo = compraRepository.buscarPorEstado(EstadoCompra.APROBADA).stream()
                .filter(dePlanta::apply)
                .filter(c -> saldo(c).signum() > 0)
                .toList();

        // Serie de los últimos 6 meses hasta el mes de "hasta"
        YearMonth fin = YearMonth.from(hasta);
        YearMonth inicio = fin.minusMonths(5);
        Map<YearMonth, List<Compra>> porMes = compraRepository.buscarEnRango(inicio.atDay(1), fin.atEndOfMonth()).stream()
                .filter(dePlanta::apply)
                .filter(c -> c.getEstado() == EstadoCompra.APROBADA)
                .collect(Collectors.groupingBy(c -> YearMonth.from(c.getFechaCompra())));
        List<ResumenFinanzasDTO.Grupo> meses = new ArrayList<>();
        for (YearMonth m = inicio; !m.isAfter(fin); m = m.plusMonths(1)) {
            List<Compra> l = porMes.getOrDefault(m, List.of());
            meses.add(new ResumenFinanzasDTO.Grupo(m.toString(), suma(l, Compra::getTotal), l.size()));
        }

        return new ResumenFinanzasDTO(
                desde, hasta,
                suma(aprobadasRango, Compra::getTotal),
                aprobadasRango.size(),
                pendientes.size(),
                suma(pendientes, Compra::getTotal),
                suma(conSaldo, this::saldo),
                suma(conSaldo.stream().filter(c -> vencida(c, hoy)).toList(), this::saldo),
                suma(conSaldo.stream().filter(c -> c.getFechaVencimiento() != null
                        && !c.getFechaVencimiento().isBefore(hoy)
                        && !c.getFechaVencimiento().isAfter(hoy.plusDays(7))).toList(), this::saldo),
                meses,
                agrupar(aprobadasRango, c -> c.getPlanta() != null ? c.getPlanta().getNombre() : "Gastos generales", 0),
                agrupar(aprobadasRango, c -> c.getCategoria().getNombre(), 0),
                agrupar(aprobadasRango, c -> c.getProveedor().getNombre(), 10),
                suma(aprobadasRango, Compra::getTotal), BigDecimal.ZERO, 0, BigDecimal.ZERO);
    }

    public BigDecimal tope() {
        return configRepository.findById(ConfigFinanzas.ID)
                .map(ConfigFinanzas::getTopeAprobacion)
                .orElse(TOPE_POR_DEFECTO);
    }

    public CompraDTO toDTO(Compra c) {
        BigDecimal saldo = saldo(c);
        String estadoPago = saldo.signum() <= 0 ? "PAGADA" : c.getPagado().signum() > 0 ? "ABONADA" : "PENDIENTE";
        return new CompraDTO(
                c.getId(), c.getFechaCompra(),
                c.getProveedor().getId(), c.getProveedor().getNombre(),
                c.getPlanta() != null ? c.getPlanta().getId() : null,
                c.getPlanta() != null ? c.getPlanta().getNombre() : null,
                c.getCategoria().getId(), c.getCategoria().getNombre(),
                c.getDescripcion(), c.getNumeroFactura(),
                c.getSubtotal(), c.getIva(), c.getTotal(),
                c.getIvaPorcentaje(),
                c.getTramosIva().stream().map(t -> new TramoIvaDTO(t.getBase(), t.getPorcentaje())).toList(),
                c.getRetencionPorcentaje() != null ? c.getRetencionPorcentaje() : BigDecimal.ZERO,
                c.retencionOCero(), c.totalAPagar(),
                c.getPagado(), saldo,
                c.getFechaVencimiento(), c.getFormaPago(), c.getEstado(), estadoPago,
                c.getEstado() == EstadoCompra.APROBADA && vencida(c, LocalDate.now(clock)),
                c.getMotivoRechazo(),
                c.getRegistradaPor() != null ? c.getRegistradaPor().getEmail() : null,
                c.getAprobadaPor() != null ? c.getAprobadaPor().getEmail() : null,
                c.getAprobadaEn(), c.getCreatedAt());
    }

    // ─── Helpers ────────────────────────────────────────────────────────────

    private void aplicar(Compra c, CompraRequestDTO dto, boolean nueva) {
        MontosCompra m = MontosCompra.calcular(dto.valor(), dto.ivaIncluido(), dto.ivaPorcentaje(),
                dto.tramosIva(), dto.retencionPorcentaje());
        if (m.totalAPagar().compareTo(c.getPagado()) < 0) {
            throw new IllegalArgumentException("El total no puede ser menor que lo ya pagado (" + pesos(c.getPagado()) + ").");
        }
        Proveedor proveedor = proveedorRepository.findById(dto.proveedorId())
                .orElseThrow(() -> new ResourceNotFoundException("Proveedor no encontrado con ID: " + dto.proveedorId()));
        // Uno inactivo no se elige en compras nuevas, pero las viejas lo conservan
        boolean mismoProveedor = !nueva && c.getProveedor() != null && c.getProveedor().getId().equals(proveedor.getId());
        if (!proveedor.isActivo() && !mismoProveedor) throw new IllegalArgumentException("El proveedor está inactivo.");
        CategoriaGasto categoria = categoriaRepository.findById(dto.categoriaId())
                .orElseThrow(() -> new ResourceNotFoundException("Categoría no encontrada con ID: " + dto.categoriaId()));
        boolean mismaCategoria = !nueva && c.getCategoria() != null && c.getCategoria().getId().equals(categoria.getId());
        if (!categoria.isActiva() && !mismaCategoria) throw new IllegalArgumentException("La categoría está inactiva.");
        Planta planta = dto.plantaId() == null ? null : plantaRepository.findById(dto.plantaId())
                .orElseThrow(() -> new ResourceNotFoundException("Planta no encontrada con ID: " + dto.plantaId()));

        c.setFechaCompra(dto.fechaCompra());
        c.setProveedor(proveedor);
        c.setPlanta(planta);
        c.setCategoria(categoria);
        c.setDescripcion(dto.descripcion().trim());
        c.setNumeroFactura(dto.numeroFactura() != null && !dto.numeroFactura().isBlank() ? dto.numeroFactura().trim() : null);
        c.setSubtotal(m.subtotal());
        c.setIva(m.iva());
        c.setTotal(m.total());
        c.setIvaPorcentaje(m.ivaPorcentaje());
        c.getTramosIva().clear();
        m.tramos().forEach(t -> c.getTramosIva().add(new TramoIva(t.base(), t.porcentaje())));
        c.setRetencionPorcentaje(m.retencionPorcentaje());
        c.setRetencion(m.retencion());
        c.setFechaVencimiento(dto.fechaVencimiento());
        c.setFormaPago(dto.formaPago());
    }

    /** Bajo el tope, o registrada por el super administrador → aprobada; si no, espera aprobación. */
    private void evaluarAprobacion(Compra c, Usuario usuario) {
        if (esSuperAdmin(usuario) || c.getTotal().compareTo(tope()) < 0) {
            c.setEstado(EstadoCompra.APROBADA);
            c.setAprobadaPor(esSuperAdmin(usuario) ? usuario : null);
            c.setAprobadaEn(LocalDateTime.now(clock));
        } else {
            c.setEstado(EstadoCompra.POR_APROBAR);
            c.setAprobadaPor(null);
            c.setAprobadaEn(null);
        }
    }

    private Compra porAprobar(Long id) {
        Compra c = buscar(id);
        if (c.getEstado() != EstadoCompra.POR_APROBAR) throw new IllegalStateException("Esta compra no está por aprobar.");
        return c;
    }

    private Compra buscar(Long id) {
        return compraRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Compra no encontrada con ID: " + id));
    }

    private int subirSoportes(Compra c, List<MultipartFile> archivos) {
        if (archivos == null) return 0;
        int n = 0;
        for (MultipartFile f : archivos) {
            if (f == null || f.isEmpty()) continue;
            CompraSoporte s = new CompraSoporte();
            s.setCompra(c);
            s.setRuta(subir(c, "soporte", f));
            s.setNombreOriginal(f.getOriginalFilename() != null ? recortar(f.getOriginalFilename(), 200) : "soporte");
            s.setTipoContenido(f.getContentType());
            s.setSubidoEn(LocalDateTime.now(clock));
            soporteRepository.save(s);
            n++;
        }
        return n;
    }

    private String subir(Compra c, String prefijo, MultipartFile f) {
        String nombre = f.getOriginalFilename() != null ? f.getOriginalFilename() : "";
        int punto = nombre.lastIndexOf('.');
        String ext = punto >= 0 ? nombre.substring(punto + 1).toLowerCase() : "";
        if (!EXTENSIONES.contains(ext)) {
            throw new IllegalArgumentException("Los soportes deben ser PDF o imágenes (JPG, PNG, WEBP, HEIC).");
        }
        String key = String.format("finanzas/compras/%d/%s_%s.%s", c.getId(), prefijo, UUID.randomUUID(), ext);
        try {
            return s3StorageService.uploadFile(key, f);
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo guardar el archivo. Intenta de nuevo.", e);
        }
    }

    private void evento(Compra c, TipoEventoCompra tipo, String detalle, Usuario usuario) {
        EventoCompra e = new EventoCompra();
        e.setCompra(c);
        e.setTipo(tipo);
        e.setDetalle(detalle != null ? recortar(detalle, 300) : null);
        e.setUsuario(usuario.getEmail());
        e.setFecha(LocalDateTime.now(clock));
        eventoRepository.save(e);
    }

    private BigDecimal saldo(Compra c) {
        return c.totalAPagar().subtract(c.getPagado()).max(BigDecimal.ZERO);
    }

    private static boolean vencida(Compra c, LocalDate hoy) {
        return c.getFechaVencimiento() != null && c.getFechaVencimiento().isBefore(hoy)
                && c.totalAPagar().compareTo(c.getPagado()) > 0;
    }

    private static boolean esSuperAdmin(Usuario u) {
        return u.getRol() != null && Roles.SUPER_ADMIN.equals(u.getRol().getNombre());
    }

    private static void exigirSuperAdmin(Usuario u, String mensaje) {
        if (!esSuperAdmin(u)) throw new AccessDeniedException(mensaje);
    }

    private static BigDecimal suma(List<Compra> l, Function<Compra, BigDecimal> valor) {
        return l.stream().map(valor).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static List<ResumenFinanzasDTO.Grupo> agrupar(List<Compra> l, Function<Compra, String> clave, int limite) {
        var grupos = l.stream()
                .collect(Collectors.groupingBy(clave))
                .entrySet().stream()
                .map(e -> new ResumenFinanzasDTO.Grupo(e.getKey(), suma(e.getValue(), Compra::getTotal), e.getValue().size()))
                .sorted(Comparator.comparing(ResumenFinanzasDTO.Grupo::total).reversed());
        return (limite > 0 ? grupos.limit(limite) : grupos).toList();
    }

    private static String recortar(String s, int max) {
        return s.length() > max ? s.substring(0, max) : s;
    }

    /** "$ 1.250.000" (pesos colombianos; centavos solo si los hay). */
    static String pesos(BigDecimal v) {
        DecimalFormatSymbols s = new DecimalFormatSymbols(new Locale("es", "CO"));
        s.setGroupingSeparator('.');
        s.setDecimalSeparator(',');
        boolean conCentavos = v.stripTrailingZeros().scale() > 0;
        DecimalFormat f = new DecimalFormat(conCentavos ? "#,##0.00" : "#,##0", s);
        f.setRoundingMode(RoundingMode.HALF_UP);
        return "$ " + f.format(v);
    }
}
