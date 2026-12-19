package com.festival.application.service.contrato;

import com.festival.application.dto.contrato.ValorCotizacionDTO;
import com.festival.application.dto.contrato.*;
import com.festival.application.usecase.contrato.ContratoUseCase;
import com.festival.entity.*;
import com.festival.infrastructure.persistence.repository.*;
import com.festival.infrastructure.s3.S3StorageService;
import com.festival.infrastructure.web.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import java.util.stream.Collectors;

@lombok.extern.slf4j.Slf4j
@Service
@RequiredArgsConstructor
public class ContratoServiceImpl implements ContratoUseCase {

    /** Días sin respuesta a una cotización antes de alertar. */
    private static final long DIAS_ALERTA_COTIZACION = 15;
    /** Días finalizado sin facturar antes de alertar. */
    private static final long DIAS_ALERTA_FACTURACION = 30;
    private static final Set<String> EXTENSIONES_PERMITIDAS =
            Set.of("pdf", "jpg", "jpeg", "png", "webp", "doc", "docx", "xls", "xlsx");
    private static final DateTimeFormatter DD_MM_AAAA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ClienteRepository clienteRepository;
    private final ContratoRepository contratoRepository;
    private final DocumentoContratoRepository documentoRepository;
    private final EventoContratoRepository eventoRepository;
    private final PlantaRepository plantaRepository;
    private final S3StorageService s3StorageService;
    private final Clock clock;

    // ─── Clientes ───────────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public List<ClienteDTO> obtenerClientes() {
        Map<Long, Long> activosPorCliente = contratoRepository.findAll().stream()
                .filter(c -> !c.getEtapa().esFinal())
                .collect(Collectors.groupingBy(c -> c.getCliente().getId(), Collectors.counting()));
        return clienteRepository.findAllByOrderByNombreAsc().stream()
                .map(c -> toDTO(c, activosPorCliente.getOrDefault(c.getId(), 0L)))
                .toList();
    }

    @Override
    @Transactional
    public ClienteDTO crearCliente(ClienteRequestDTO dto) {
        String nombre = dto.nombre().trim();
        String nit = blankToNull(dto.nit());
        if (clienteRepository.existsByNombreIgnoreCase(nombre)) {
            throw new IllegalArgumentException("Ya existe un cliente llamado: " + nombre);
        }
        if (nit != null && clienteRepository.existsByNit(nit)) {
            throw new IllegalArgumentException("Ya existe un cliente con el NIT: " + nit);
        }
        Cliente c = new Cliente();
        aplicar(dto, c);
        return toDTO(clienteRepository.save(c), 0);
    }

    @Override
    @Transactional
    public ClienteDTO actualizarCliente(Long id, ClienteRequestDTO dto) {
        Cliente c = buscarCliente(id);
        String nombre = dto.nombre().trim();
        String nit = blankToNull(dto.nit());
        if (!c.getNombre().equalsIgnoreCase(nombre) && clienteRepository.existsByNombreIgnoreCase(nombre)) {
            throw new IllegalArgumentException("Ya existe un cliente llamado: " + nombre);
        }
        if (nit != null && !nit.equals(c.getNit()) && clienteRepository.existsByNit(nit)) {
            throw new IllegalArgumentException("Ya existe un cliente con el NIT: " + nit);
        }
        aplicar(dto, c);
        return toDTO(clienteRepository.save(c), 0);
    }

    @Override
    @Transactional
    public void toggleActivoCliente(Long id) {
        Cliente c = buscarCliente(id);
        c.setActivo(!c.isActivo());
        clienteRepository.save(c);
    }

    private void aplicar(ClienteRequestDTO dto, Cliente c) {
        c.setNombre(dto.nombre().trim());
        c.setNit(blankToNull(dto.nit()));
        c.setContactoNombre(blankToNull(dto.contactoNombre()));
        c.setContactoEmail(blankToNull(dto.contactoEmail()));
        c.setContactoTelefono(blankToNull(dto.contactoTelefono()));
        c.setCorreoFacturacion(blankToNull(dto.correoFacturacion()));
        c.setDominiosCorreo(normalizarDominios(dto.dominiosCorreo()));
        c.setPatronReferencia(validarPatron(dto.patronReferencia()));
    }

    /** " @Italcol.com, italcol.com.co ," → "italcol.com,italcol.com.co" (null si queda vacío). */
    static String normalizarDominios(String dominios) {
        if (dominios == null) return null;
        String r = Arrays.stream(dominios.split("[,;\\s]+"))
                .map(d -> d.trim().toLowerCase(Locale.ROOT).replaceFirst("^@", ""))
                .filter(d -> !d.isEmpty())
                .distinct()
                .collect(Collectors.joining(","));
        return r.isEmpty() ? null : r;
    }

    static String validarPatron(String patron) {
        String p = blankToNull(patron);
        if (p == null) return null;
        p = p.trim();
        try {
            Pattern.compile(p, Pattern.CASE_INSENSITIVE);
        } catch (PatternSyntaxException e) {
            throw new IllegalArgumentException("El patrón de referencia no es válido.");
        }
        return p;
    }

    // ─── Contratos: consulta ────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public ContratosTableroDTO obtenerTablero(EtapaContrato etapa, Long clienteId, String busqueda) {
        List<Contrato> todos = contratoRepository.findAllByOrderByCreatedAtDesc();

        Map<EtapaContrato, Long> porEtapa = new EnumMap<>(EtapaContrato.class);
        for (EtapaContrato e : EtapaContrato.values()) porEtapa.put(e, 0L);
        todos.forEach(c -> porEtapa.merge(c.getEtapa(), 1L, Long::sum));

        LocalDate inicioMes = LocalDate.now(clock).withDayOfMonth(1);
        long finalizadosMes = eventoRepository.findAll().stream()
                .filter(e -> e.getTipo() == TipoEventoContrato.CAMBIO_ETAPA && e.getEtapaNueva() == EtapaContrato.FINALIZADO)
                .filter(e -> !e.getFecha().toLocalDate().isBefore(inicioMes))
                .map(e -> e.getContrato().getId())
                .distinct().count();

        String q = busqueda == null ? "" : busqueda.trim().toLowerCase();
        List<ContratoResumenDTO> filas = todos.stream()
                .filter(c -> etapa == null || c.getEtapa() == etapa)
                .filter(c -> clienteId == null || c.getCliente().getId().equals(clienteId))
                .filter(c -> q.isEmpty() || coincide(c, q))
                .map(this::toResumen)
                .toList();
        long conAlerta = todos.stream().map(this::alerta).filter(Objects::nonNull).count();
        return new ContratosTableroDTO(porEtapa, finalizadosMes, conAlerta, filas);
    }

    @Override
    @Transactional(readOnly = true)
    public ContratoDetalleDTO obtenerDetalle(Long id) {
        return toDetalle(buscarContrato(id));
    }

    // ─── Contratos: cambios ─────────────────────────────────────────────────

    @Override
    @Transactional
    public ContratoDetalleDTO crear(ContratoRequestDTO dto, MultipartFile solicitud, String numero, Usuario usuario) {
        validarArchivo(solicitud);
        Contrato c = nuevoContrato(dto, usuario, "");
        String numeroDoc = blankToNull(numero) != null ? numero : c.getReferenciaCliente();
        DocumentoContrato doc = guardarDocumento(c, TipoDocumentoContrato.SOLICITUD, adjunto(solicitud), numeroDoc, null, usuario);
        registrarEvento(c, TipoEventoContrato.DOCUMENTO, descripcionDocumento(doc), null, null, doc, usuario);
        return toDetalle(c);
    }

    @Override
    @Transactional
    public ContratoDetalleDTO crearDesdeCorreo(ContratoRequestDTO dto, String gmailId, List<ArchivoAdjunto> adjuntos,
                                               LocalDate fechaCorreo, Usuario usuario) {
        Contrato c = nuevoContrato(dto, usuario,
                fechaCorreo != null ? " · creado desde correo del " + fechaCorreo.format(DD_MM_AAAA) : " · creado desde correo");
        c.setCorreoGmailId(gmailId);
        contratoRepository.save(c);
        // El correo no se guarda: se abre en Gmail desde el contrato. El primer PDF hace de documento de solicitud.
        List<ArchivoAdjunto> validos = adjuntos.stream()
                .filter(a -> a.datos() != null && a.datos().length > 0 && EXTENSIONES_PERMITIDAS.contains(extension(a.nombre())))
                .toList();
        ArchivoAdjunto solicitud = validos.stream().filter(a -> "pdf".equals(extension(a.nombre()))).findFirst().orElse(null);
        List<ArchivoAdjunto> orden = new ArrayList<>();
        if (solicitud != null) orden.add(solicitud);
        validos.stream().filter(a -> a != solicitud).forEach(orden::add);
        for (ArchivoAdjunto a : orden) {
            boolean esSolicitud = a == solicitud;
            DocumentoContrato d = guardarDocumento(c, esSolicitud ? TipoDocumentoContrato.SOLICITUD : TipoDocumentoContrato.OTRO, a,
                    esSolicitud ? c.getReferenciaCliente() : null, esSolicitud ? null : "Adjunto del correo", usuario);
            registrarEvento(c, TipoEventoContrato.DOCUMENTO, descripcionDocumento(d), null, null, d, usuario);
        }
        return toDetalle(c);
    }

    private Contrato nuevoContrato(ContratoRequestDTO dto, Usuario usuario, String sufijoEvento) {
        Cliente cliente = buscarCliente(dto.clienteId());
        if (!cliente.isActivo()) {
            throw new IllegalArgumentException("El cliente está inactivo.");
        }
        LocalDateTime ahora = LocalDateTime.now(clock);

        Contrato c = new Contrato();
        c.setCliente(cliente);
        aplicar(dto, c);
        c.setFechaSolicitud(dto.fechaSolicitud() != null ? dto.fechaSolicitud() : ahora.toLocalDate());
        c.setEtapa(EtapaContrato.SOLICITUD);
        c.setFechaEtapaActual(ahora);
        c.setCreadoPor(usuario.getEmail());
        contratoRepository.save(c);

        registrarEvento(c, TipoEventoContrato.CREADO,
                "Solicitud registrada para " + cliente.getNombre()
                        + (c.getReferenciaCliente() != null ? " (N.° " + c.getReferenciaCliente() + ")" : "")
                        + sufijoEvento,
                null, EtapaContrato.SOLICITUD, null, usuario);
        return c;
    }

    @Override
    @Transactional
    public ContratoDetalleDTO actualizar(Long id, ContratoRequestDTO dto, Usuario usuario) {
        Contrato c = buscarContrato(id);
        if (!c.getCliente().getId().equals(dto.clienteId())) {
            throw new IllegalArgumentException("No se puede cambiar el cliente de un contrato existente.");
        }
        String ordenAnterior = c.getNumeroOrdenCompra();
        aplicar(dto, c);
        if (dto.fechaSolicitud() != null) c.setFechaSolicitud(dto.fechaSolicitud());
        contratoRepository.save(c);

        String ordenNueva = c.getNumeroOrdenCompra();
        String descripcion = Objects.equals(ordenAnterior, ordenNueva)
                ? "Datos del contrato actualizados"
                : ordenAnterior == null ? "Orden de compra registrada: " + ordenNueva
                : ordenNueva == null ? "Se quitó la orden de compra " + ordenAnterior
                : "Orden de compra cambiada de " + ordenAnterior + " a " + ordenNueva;
        registrarEvento(c, TipoEventoContrato.EDITADO, descripcion, null, null, null, usuario);
        return toDetalle(c);
    }

    @Override
    @Transactional
    public ContratoDetalleDTO avanzar(Long id, MultipartFile archivo, String numero, String nota,
                                      DatosOrdenCompraDTO orden, ValorCotizacionDTO valor, java.time.LocalDate facturaVence,
                                      Usuario usuario) {
        Contrato c = buscarContrato(id);
        EtapaContrato actual = c.getEtapa();
        EtapaContrato siguiente = actual.siguiente()
                .orElseThrow(() -> new IllegalStateException("El contrato ya está " + nombre(actual).toLowerCase() + "."));
        TipoDocumentoContrato requerido = siguiente.getDocumentoRequerido();
        validarArchivo(archivo);
        validarNumero(requerido, numero);
        if (requerido == TipoDocumentoContrato.COTIZACION) validarValor(valor);
        if (requerido == TipoDocumentoContrato.ORDEN_COMPRA) validarValor(valor, "de la orden de compra");
        if (requerido == TipoDocumentoContrato.FACTURA) validarValor(valor, "de la factura");

        // La orden de compra se vuelve el identificador del contrato
        if (requerido == TipoDocumentoContrato.ORDEN_COMPRA) {
            asignarOrdenCompra(c, numero.trim());
            if (orden != null) aplicarOrden(orden, c);
        }

        DocumentoContrato doc = guardarDocumento(c, requerido, adjunto(archivo), numero, nota, usuario);
        c.setEtapa(siguiente);
        c.setFechaEtapaActual(LocalDateTime.now(clock));
        contratoRepository.save(c);

        registrarEvento(c, TipoEventoContrato.DOCUMENTO, descripcionDocumento(doc), null, null, doc, usuario);
        registrarEvento(c, TipoEventoContrato.CAMBIO_ETAPA,
                "Pasó de " + nombre(actual) + " a " + nombre(siguiente) + (blankToNull(nota) != null ? ": " + nota.trim() : ""),
                actual, siguiente, doc, usuario);
        if (requerido == TipoDocumentoContrato.COTIZACION) {
            aplicarValor(c, valor);
            contratoRepository.save(c);
            registrarEvento(c, TipoEventoContrato.EDITADO, "Valor cotizado: $ " + pesos(c.getValorSubtotal())
                    + " + IVA " + porcentaje(c.getIvaPorcentaje()) + " % = $ " + pesos(c.getValorTotal()), null, null, null, usuario);
        }
        if (requerido == TipoDocumentoContrato.ORDEN_COMPRA) {
            aplicarValorOrden(c, valor);
            contratoRepository.save(c);
            registrarEvento(c, TipoEventoContrato.EDITADO, "Valor de la orden de compra: $ " + pesos(c.getOrdenSubtotal())
                    + " + IVA " + porcentaje(c.getOrdenIvaPorcentaje()) + " % = $ " + pesos(c.getOrdenTotal()), null, null, null, usuario);
        }
        if (requerido == TipoDocumentoContrato.FACTURA) {
            aplicarValorFactura(c, valor);
            c.setFacturaVence(facturaVence);
            contratoRepository.save(c);
            registrarEvento(c, TipoEventoContrato.EDITADO, "Valor facturado: $ " + pesos(c.getFacturaSubtotal())
                    + " + IVA " + porcentaje(c.getFacturaIvaPorcentaje()) + " % = $ " + pesos(c.getFacturaTotal())
                    + (facturaVence != null ? " · vence el " + facturaVence : ""), null, null, null, usuario);
            log.info("Contrato {} facturado por {}", c.getId(), c.getFacturaTotal());
        }
        return toDetalle(c);
    }

    @Override
    @Transactional
    public ContratoDetalleDTO subirDocumento(Long id, TipoDocumentoContrato tipo, MultipartFile archivo, String numero,
                                             String nota, ValorCotizacionDTO valor, Usuario usuario) {
        Contrato c = buscarContrato(id);
        if (c.getEtapa() == EtapaContrato.CANCELADO) {
            throw new IllegalStateException("El contrato está cancelado; no admite más documentos.");
        }
        if (tipo != TipoDocumentoContrato.OTRO && tipo != documentoDeEtapa(c.getEtapa())) {
            throw new IllegalArgumentException(String.format(
                    "En la etapa %s solo se pueden agregar documentos de tipo %s u Otro. Para cambiar de etapa usa \"Avanzar\".",
                    nombre(c.getEtapa()), nombre(documentoDeEtapa(c.getEtapa()))));
        }
        validarArchivo(archivo);
        validarNumero(tipo, numero);
        if (tipo == TipoDocumentoContrato.COTIZACION) validarValor(valor);
        if (tipo == TipoDocumentoContrato.ORDEN_COMPRA && valor != null && valor.subtotal() != null) {
            validarValor(valor, "de la orden de compra");
        }
        boolean corrigeFactura = tipo == TipoDocumentoContrato.FACTURA && valor != null && valor.subtotal() != null;
        if (corrigeFactura) validarValor(valor, "de la factura");

        // Una nueva versión de la orden de compra puede traer otro número
        if (tipo == TipoDocumentoContrato.ORDEN_COMPRA && blankToNull(numero) != null
                && !numero.trim().equals(c.getNumeroOrdenCompra())) {
            String anterior = c.getNumeroOrdenCompra();
            asignarOrdenCompra(c, numero.trim());
            contratoRepository.save(c);
            registrarEvento(c, TipoEventoContrato.EDITADO,
                    "Orden de compra cambiada de " + anterior + " a " + c.getNumeroOrdenCompra(), null, null, null, usuario);
        }

        DocumentoContrato doc = guardarDocumento(c, tipo, adjunto(archivo), numero, nota, usuario);
        registrarEvento(c, TipoEventoContrato.DOCUMENTO, descripcionDocumento(doc)
                + (blankToNull(nota) != null ? ": " + nota.trim() : ""), null, null, doc, usuario);

        // Nueva versión de la factura con otro valor: cambia lo que queda por cobrar
        if (corrigeFactura) {
            BigDecimal anterior = c.getFacturaTotal();
            aplicarValorFactura(c, valor);
            contratoRepository.save(c);
            if (anterior == null || anterior.compareTo(c.getFacturaTotal()) != 0) {
                registrarEvento(c, TipoEventoContrato.EDITADO, anterior == null
                        ? "Valor facturado: $ " + pesos(c.getFacturaTotal())
                        : "Valor facturado cambió de $ " + pesos(anterior) + " a $ " + pesos(c.getFacturaTotal()), null, null, null, usuario);
            }
        }

        // Nueva versión de la cotización: el contrato queda con el último precio y la bitácora guarda el cambio
        if (tipo == TipoDocumentoContrato.COTIZACION) {
            BigDecimal anterior = c.getValorTotal();
            aplicarValor(c, valor);
            contratoRepository.save(c);
            String sufijo = " (IVA " + porcentaje(c.getIvaPorcentaje()) + " % incluido)";
            registrarEvento(c, TipoEventoContrato.EDITADO, anterior == null
                    ? "Valor cotizado: $ " + pesos(c.getValorTotal()) + sufijo
                    : "Valor cotizado cambió de $ " + pesos(anterior) + " a $ " + pesos(c.getValorTotal()) + sufijo,
                    null, null, null, usuario);
        }
        if (tipo == TipoDocumentoContrato.ORDEN_COMPRA && valor != null && valor.subtotal() != null) {
            BigDecimal anterior = c.getOrdenTotal();
            aplicarValorOrden(c, valor);
            contratoRepository.save(c);
            String sufijo = " (IVA " + porcentaje(c.getOrdenIvaPorcentaje()) + " % incluido)";
            if (anterior == null || anterior.compareTo(c.getOrdenTotal()) != 0) {
                registrarEvento(c, TipoEventoContrato.EDITADO, anterior == null
                        ? "Valor de la orden de compra: $ " + pesos(c.getOrdenTotal()) + sufijo
                        : "Valor de la orden de compra cambió de $ " + pesos(anterior) + " a $ " + pesos(c.getOrdenTotal()) + sufijo,
                        null, null, null, usuario);
            }
        }
        return toDetalle(c);
    }

    @Override
    @Transactional
    public ContratoDetalleDTO comentar(Long id, String texto, Usuario usuario) {
        Contrato c = buscarContrato(id);
        registrarEvento(c, TipoEventoContrato.COMENTARIO, texto.trim(), null, null, null, usuario);
        return toDetalle(c);
    }

    @Override
    @Transactional
    public ContratoDetalleDTO cancelar(Long id, String motivo, Usuario usuario) {
        Contrato c = buscarContrato(id);
        if (c.getEtapa().esFinal()) {
            throw new IllegalStateException("El contrato ya está " + nombre(c.getEtapa()).toLowerCase() + ".");
        }
        EtapaContrato anterior = c.getEtapa();
        c.setEtapa(EtapaContrato.CANCELADO);
        c.setFechaEtapaActual(LocalDateTime.now(clock));
        c.setMotivoCancelacion(motivo.trim());
        contratoRepository.save(c);
        registrarEvento(c, TipoEventoContrato.CANCELADO, "Cancelado: " + motivo.trim(),
                anterior, EtapaContrato.CANCELADO, null, usuario);
        return toDetalle(c);
    }

    // ─── Helpers ────────────────────────────────────────────────────────────

    private void aplicar(ContratoRequestDTO dto, Contrato c) {
        c.setReferenciaCliente(blankToNull(dto.referenciaCliente()));
        c.setTitulo(dto.titulo().trim());
        c.setDescripcion(blankToNull(dto.descripcion()));
        c.setResponsable(blankToNull(dto.responsable()));
        c.setFechaFinEstimada(dto.fechaFinEstimada());
        c.setPlanta(dto.plantaId() != null ? buscarPlanta(dto.plantaId()) : null);

        String orden = blankToNull(dto.numeroOrdenCompra());
        if (orden != null) {
            asignarOrdenCompra(c, orden);
        } else if (c.getNumeroOrdenCompra() != null && c.getEtapa() != null && c.getEtapa() != EtapaContrato.SOLICITUD
                && c.getEtapa() != EtapaContrato.COTIZACION && c.getEtapa() != EtapaContrato.CANCELADO) {
            throw new IllegalArgumentException("Desde la ejecución el contrato debe conservar su número de orden de compra.");
        } else {
            c.setNumeroOrdenCompra(null);
        }
        c.setFechaOrden(dto.fechaOrden());
        c.setSitioEntrega(blankToNull(dto.sitioEntrega()));
        c.setSolicitadoPor(blankToNull(dto.solicitadoPor()));
        c.setComprador(blankToNull(dto.comprador()));
        c.setCentroCosto(blankToNull(dto.centroCosto()));
    }

    /** Datos de la orden al pasar a ejecución; la fecha de entrega se vuelve el fin estimado. */
    private void aplicarOrden(DatosOrdenCompraDTO o, Contrato c) {
        if (o.fechaOrden() != null) c.setFechaOrden(o.fechaOrden());
        if (o.fechaEntrega() != null) c.setFechaFinEstimada(o.fechaEntrega());
        if (blankToNull(o.sitioEntrega()) != null) c.setSitioEntrega(o.sitioEntrega().trim());
        if (o.plantaId() != null) c.setPlanta(buscarPlanta(o.plantaId()));
        if (blankToNull(o.solicitadoPor()) != null) c.setSolicitadoPor(o.solicitadoPor().trim());
        if (blankToNull(o.comprador()) != null) c.setComprador(o.comprador().trim());
        if (blankToNull(o.centroCosto()) != null) c.setCentroCosto(o.centroCosto().trim());
    }

    /** Asigna el número de orden de compra validando que no lo tenga otro contrato. */
    private void asignarOrdenCompra(Contrato c, String numero) {
        if (numero.length() > 50) {
            throw new IllegalArgumentException("El número de orden de compra admite máximo 50 caracteres.");
        }
        boolean cambia = c.getNumeroOrdenCompra() == null || !c.getNumeroOrdenCompra().equalsIgnoreCase(numero);
        if (cambia && contratoRepository.existsByNumeroOrdenCompraIgnoreCase(numero)) {
            throw new IllegalArgumentException("La orden de compra " + numero + " ya está registrada en otro contrato.");
        }
        c.setNumeroOrdenCompra(numero);
    }

    private static ArchivoAdjunto adjunto(MultipartFile archivo) {
        try {
            return new ArchivoAdjunto(archivo.getOriginalFilename() != null ? archivo.getOriginalFilename() : "archivo",
                    archivo.getContentType(), archivo.getBytes());
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo leer el archivo. Intenta de nuevo.", e);
        }
    }

    private DocumentoContrato guardarDocumento(Contrato c, TipoDocumentoContrato tipo, ArchivoAdjunto archivo,
                                               String numero, String nota, Usuario usuario) {
        int version = documentoRepository.countByContratoIdAndTipo(c.getId(), tipo) + 1;
        String original = archivo.nombre() != null && !archivo.nombre().isBlank() ? archivo.nombre() : "archivo";
        // Por id: el número de orden se puede corregir y no debe mover la carpeta
        String key = String.format("contratos/%d/%s_v%d_%s.%s",
                c.getId(), tipo.name(), version, UUID.randomUUID(), extension(original));
        try {
            s3StorageService.uploadBytes(key, archivo.datos(),
                    archivo.tipo() != null ? archivo.tipo() : "application/octet-stream");
        } catch (RuntimeException e) {
            throw new IllegalStateException("No se pudo guardar el archivo. Intenta de nuevo.", e);
        }
        DocumentoContrato d = new DocumentoContrato();
        d.setContrato(c);
        d.setTipo(tipo);
        d.setVersion(version);
        d.setNumero(blankToNull(numero));
        d.setNombreArchivo(original);
        d.setRutaArchivo(key);
        d.setTamanoBytes((long) archivo.datos().length);
        d.setNota(blankToNull(nota));
        d.setSubidoPor(usuario.getEmail());
        d.setSubidoEn(LocalDateTime.now(clock));
        return documentoRepository.save(d);
    }

    private void registrarEvento(Contrato c, TipoEventoContrato tipo, String descripcion, EtapaContrato anterior,
                                 EtapaContrato nueva, DocumentoContrato doc, Usuario usuario) {
        EventoContrato e = new EventoContrato();
        e.setContrato(c);
        e.setTipo(tipo);
        e.setDescripcion(descripcion.length() > 1000 ? descripcion.substring(0, 1000) : descripcion);
        e.setEtapaAnterior(anterior);
        e.setEtapaNueva(nueva);
        e.setDocumento(doc);
        e.setUsuarioEmail(usuario.getEmail());
        e.setUsuarioNombre(((usuario.getNombre() != null ? usuario.getNombre() : "") + " "
                + (usuario.getApellido() != null ? usuario.getApellido() : "")).trim());
        e.setFecha(LocalDateTime.now(clock));
        eventoRepository.save(e);
    }

    private void validarArchivo(MultipartFile archivo) {
        if (archivo == null || archivo.isEmpty()) {
            throw new IllegalArgumentException("Debes adjuntar el documento.");
        }
        String ext = extension(archivo.getOriginalFilename() != null ? archivo.getOriginalFilename() : "");
        if (!EXTENSIONES_PERMITIDAS.contains(ext)) {
            throw new IllegalArgumentException("Formato no permitido. Usa PDF, imagen, Word o Excel.");
        }
    }

    private void validarNumero(TipoDocumentoContrato tipo, String numero) {
        if (blankToNull(numero) != null) return;
        if (tipo == TipoDocumentoContrato.FACTURA) {
            throw new IllegalArgumentException("Indica el número de la factura.");
        }
        if (tipo == TipoDocumentoContrato.ORDEN_COMPRA) {
            throw new IllegalArgumentException("Indica el número de la orden de compra.");
        }
    }

    // ─── Valor cotizado ──────────────────────────────────────────────────────

    private static final BigDecimal CIEN = new BigDecimal("100");

    private static void validarValor(ValorCotizacionDTO v) {
        validarValor(v, "de la cotización");
    }

    private static void validarValor(ValorCotizacionDTO v, String de) {
        if (v == null || v.subtotal() == null || v.subtotal().setScale(0, RoundingMode.HALF_UP).signum() <= 0) {
            throw new IllegalArgumentException("Indica el valor " + de + " antes de IVA.");
        }
        BigDecimal pct = v.ivaPorcentaje() != null ? v.ivaPorcentaje() : BigDecimal.ZERO;
        if (pct.signum() < 0 || pct.compareTo(CIEN) > 0) {
            throw new IllegalArgumentException("El IVA debe estar entre 0 % y 100 %.");
        }
    }

    /** Subtotal en pesos enteros; IVA = subtotal × % (redondeado al peso); total = subtotal + IVA. */
    private static void aplicarValor(Contrato c, ValorCotizacionDTO v) {
        BigDecimal subtotal = v.subtotal().setScale(0, RoundingMode.HALF_UP);
        BigDecimal pct = v.ivaPorcentaje() != null ? v.ivaPorcentaje() : BigDecimal.ZERO;
        BigDecimal iva = subtotal.multiply(pct).divide(CIEN, 0, RoundingMode.HALF_UP);
        c.setValorSubtotal(subtotal);
        c.setIvaPorcentaje(pct);
        c.setValorIva(iva);
        c.setValorTotal(subtotal.add(iva));
    }

    /** Valor de la orden de compra: mismo cálculo que la cotización, en sus propias columnas. */
    private static void aplicarValorOrden(Contrato c, ValorCotizacionDTO v) {
        Contrato calc = new Contrato();
        aplicarValor(calc, v);
        c.setOrdenSubtotal(calc.getValorSubtotal());
        c.setOrdenIvaPorcentaje(calc.getIvaPorcentaje());
        c.setOrdenIva(calc.getValorIva());
        c.setOrdenTotal(calc.getValorTotal());
    }

    private static void aplicarValorFactura(Contrato c, ValorCotizacionDTO v) {
        Contrato calc = new Contrato();
        aplicarValor(calc, v);
        c.setFacturaSubtotal(calc.getValorSubtotal());
        c.setFacturaIvaPorcentaje(calc.getIvaPorcentaje());
        c.setFacturaIva(calc.getValorIva());
        c.setFacturaTotal(calc.getValorTotal());
    }

    /** 1190000 → "1.190.000". */
    static String pesos(BigDecimal v) {
        java.text.DecimalFormatSymbols sim = new java.text.DecimalFormatSymbols(Locale.ROOT);
        sim.setGroupingSeparator('.');
        sim.setDecimalSeparator(',');
        return new java.text.DecimalFormat("#,##0", sim).format(v);
    }

    /** 19.00 → "19"; 5.5 → "5,5". */
    static String porcentaje(BigDecimal v) {
        return v.stripTrailingZeros().toPlainString().replace('.', ',');
    }

    /** Documento propio de cada etapa (el que se puede volver a cargar como nueva versión). */
    private static TipoDocumentoContrato documentoDeEtapa(EtapaContrato etapa) {
        return etapa == EtapaContrato.SOLICITUD ? TipoDocumentoContrato.SOLICITUD : etapa.getDocumentoRequerido();
    }

    private String alerta(Contrato c) {
        LocalDateTime ahora = LocalDateTime.now(clock);
        long dias = Duration.between(c.getFechaEtapaActual(), ahora).toDays();
        if (c.getEtapa() == EtapaContrato.COTIZACION && dias > DIAS_ALERTA_COTIZACION) {
            return "Cotización sin respuesta hace " + dias + " días";
        }
        if (c.getEtapa() == EtapaContrato.EN_EJECUCION && c.getFechaFinEstimada() != null
                && c.getFechaFinEstimada().isBefore(ahora.toLocalDate())) {
            return "Entrega vencida desde " + c.getFechaFinEstimada().format(DD_MM_AAAA);
        }
        if (c.getEtapa() == EtapaContrato.FINALIZADO && dias > DIAS_ALERTA_FACTURACION) {
            return "Finalizado sin facturar hace " + dias + " días";
        }
        return null;
    }

    private boolean coincide(Contrato c, String q) {
        return contiene(c.getNumeroOrdenCompra(), q)
                || contiene(c.getReferenciaCliente(), q)
                || contiene(c.getTitulo(), q)
                || contiene(c.getCliente().getNombre(), q)
                || contiene(c.getCentroCosto(), q);
    }

    private static boolean contiene(String valor, String q) {
        return valor != null && valor.toLowerCase().contains(q);
    }

    private Cliente buscarCliente(Long id) {
        return clienteRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cliente no encontrado con ID: " + id));
    }

    private Contrato buscarContrato(Long id) {
        return contratoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Contrato no encontrado con ID: " + id));
    }

    private Planta buscarPlanta(Long id) {
        return plantaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Planta no encontrada con ID: " + id));
    }

    private static String extension(String nombreArchivo) {
        int punto = nombreArchivo.lastIndexOf('.');
        return punto >= 0 ? nombreArchivo.substring(punto + 1).toLowerCase() : "";
    }

    private static String blankToNull(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }

    private static String nombre(EtapaContrato e) {
        return switch (e) {
            case SOLICITUD -> "Solicitud";
            case COTIZACION -> "Cotización";
            case EN_EJECUCION -> "En ejecución";
            case FINALIZADO -> "Finalizado";
            case FACTURADO -> "Facturado";
            case CANCELADO -> "Cancelado";
        };
    }

    private static String nombre(TipoDocumentoContrato t) {
        return switch (t) {
            case SOLICITUD -> "Solicitud";
            case COTIZACION -> "Cotización";
            case ORDEN_COMPRA -> "Orden de compra";
            case ACTA_FINALIZACION -> "Acta de finalización";
            case FACTURA -> "Factura";
            case OTRO -> "Otro";
        };
    }

    private String descripcionDocumento(DocumentoContrato d) {
        StringBuilder sb = new StringBuilder("Documento cargado: ").append(nombre(d.getTipo()));
        if (d.getVersion() > 1) sb.append(" (versión ").append(d.getVersion()).append(")");
        if (d.getNumero() != null) sb.append(" N.° ").append(d.getNumero());
        // Las facturas quedan atadas a la orden de compra del cliente
        if (d.getTipo() == TipoDocumentoContrato.FACTURA && d.getContrato().getNumeroOrdenCompra() != null) {
            sb.append(" · Orden de compra ").append(d.getContrato().getNumeroOrdenCompra());
        }
        return sb.toString();
    }

    // ─── Mapeo ──────────────────────────────────────────────────────────────

    private ClienteDTO toDTO(Cliente c, long contratosActivos) {
        return new ClienteDTO(c.getId(), c.getNombre(), c.getNit(), c.getContactoNombre(), c.getContactoEmail(),
                c.getContactoTelefono(), c.getCorreoFacturacion(), c.getDominiosCorreo(), c.getPatronReferencia(),
                c.isActivo(), contratosActivos);
    }

    private ContratoResumenDTO toResumen(Contrato c) {
        return new ContratoResumenDTO(c.getId(), c.getIdentificador(), c.getNumeroOrdenCompra(),
                c.getCliente().getId(), c.getCliente().getNombre(), c.getTitulo(), c.getReferenciaCliente(),
                c.getResponsable(), c.getPlanta() != null ? c.getPlanta().getNombre() : null, c.getEtapa(),
                c.getFechaSolicitud(), c.getFechaEtapaActual(), c.getFechaFinEstimada(),
                Duration.between(c.getFechaEtapaActual(), LocalDateTime.now(clock)).toDays(), alerta(c), c.getValorTotal(), c.getOrdenTotal(), c.getFacturaTotal());
    }

    private ContratoDetalleDTO toDetalle(Contrato c) {
        List<DocumentoContratoDTO> documentos = documentoRepository.findByContratoIdOrderBySubidoEnAsc(c.getId())
                .stream()
                .map(d -> new DocumentoContratoDTO(d.getId(), d.getTipo(), d.getVersion(), d.getNumero(),
                        d.getNombreArchivo(), d.getTamanoBytes(), d.getNota(), d.getSubidoPor(), d.getSubidoEn(),
                        s3StorageService.getPresignedUrl(d.getRutaArchivo())))
                .toList();
        List<EventoContratoDTO> eventos = eventoRepository.findByContratoIdOrderByFechaDesc(c.getId()).stream()
                .map(e -> new EventoContratoDTO(e.getId(), e.getTipo(), e.getDescripcion(), e.getEtapaAnterior(),
                        e.getEtapaNueva(), e.getDocumento() != null ? e.getDocumento().getId() : null,
                        e.getUsuarioEmail(), e.getUsuarioNombre(), e.getFecha()))
                .toList();
        Optional<EtapaContrato> siguiente = c.getEtapa().siguiente();
        return new ContratoDetalleDTO(c.getId(), c.getIdentificador(), toDTO(c.getCliente(), 0),
                c.getReferenciaCliente(), c.getTitulo(), c.getDescripcion(), c.getResponsable(), c.getEtapa(),
                c.getFechaSolicitud(), c.getFechaEtapaActual(), c.getFechaFinEstimada(),
                c.getPlanta() != null ? c.getPlanta().getId() : null,
                c.getPlanta() != null ? c.getPlanta().getNombre() : null,
                c.getNumeroOrdenCompra(), c.getFechaOrden(), c.getSitioEntrega(), c.getSolicitadoPor(),
                c.getComprador(), c.getCentroCosto(),
                c.getValorSubtotal(), c.getIvaPorcentaje(), c.getValorIva(), c.getValorTotal(),
                c.getOrdenSubtotal(), c.getOrdenIvaPorcentaje(), c.getOrdenIva(), c.getOrdenTotal(),
                c.getFacturaSubtotal(), c.getFacturaIvaPorcentaje(), c.getFacturaIva(), c.getFacturaTotal(), c.getFacturaVence(),
                c.getMotivoCancelacion(), c.getCreadoPor(),
                c.getCorreoGmailId() != null ? "https://mail.google.com/mail/u/0/#all/" + c.getCorreoGmailId() : null,
                siguiente.orElse(null), siguiente.map(EtapaContrato::getDocumentoRequerido).orElse(null),
                documentos, eventos);
    }
}
