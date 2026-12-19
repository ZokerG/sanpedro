package com.festival.application.service.finanzas;

import com.festival.application.dto.finanzas.CobroDTO;
import com.festival.application.dto.finanzas.CobroRequestDTO;
import com.festival.application.dto.finanzas.PorCobrarDTO;
import com.festival.entity.*;
import com.festival.infrastructure.web.exception.ResourceNotFoundException;
import com.festival.infrastructure.persistence.repository.CobroContratoRepository;
import com.festival.infrastructure.persistence.repository.ContratoRepository;
import com.festival.infrastructure.s3.S3StorageService;
import lombok.extern.slf4j.Slf4j;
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
import java.util.*;
import java.util.stream.Collectors;

/** Cobros a clientes por las facturas de los contratos: lo que entra a caja. */
@Slf4j
@Service
public class CobroService {

    private static final Set<String> EXTENSIONES = Set.of("pdf", "jpg", "jpeg", "png", "webp", "heic");

    private final CobroContratoRepository cobros;
    private final ContratoRepository contratos;
    private final S3StorageService s3;
    private final Clock clock;

    public CobroService(CobroContratoRepository cobros, ContratoRepository contratos, S3StorageService s3, Clock clock) {
        this.cobros = cobros;
        this.contratos = contratos;
        this.s3 = s3;
        this.clock = clock;
    }

    /** Contratos facturados (con valor de factura) que aún tienen saldo, el más vencido primero. */
    @Transactional(readOnly = true)
    public List<PorCobrarDTO> porCobrar() {
        Map<Long, BigDecimal> cobrado = cobradoPorContrato();
        LocalDate hoy = LocalDate.now(clock);
        return contratos.findAllByOrderByCreatedAtDesc().stream()
                .filter(c -> c.getEtapa() == EtapaContrato.FACTURADO && c.getFacturaTotal() != null)
                .map(c -> {
                    BigDecimal pagado = cobrado.getOrDefault(c.getId(), BigDecimal.ZERO);
                    BigDecimal saldo = c.getFacturaTotal().subtract(pagado).max(BigDecimal.ZERO);
                    boolean vencido = c.getFacturaVence() != null && c.getFacturaVence().isBefore(hoy);
                    return new PorCobrarDTO(c.getId(), c.getNumeroOrdenCompra(), c.getTitulo(),
                            c.getCliente() != null ? c.getCliente().getNombre() : null,
                            c.getFacturaTotal(), pagado, saldo, c.getFacturaVence(), vencido);
                })
                .filter(d -> d.saldo().signum() > 0)
                .sorted(Comparator.comparing(PorCobrarDTO::vence, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CobroDTO> deContrato(Long contratoId) {
        return cobros.findByContratoIdOrderByFechaDescIdDesc(contratoId).stream().map(this::dto).toList();
    }

    @Transactional
    public CobroDTO registrar(Long contratoId, CobroRequestDTO dto, MultipartFile comprobante, Usuario usuario) {
        Contrato c = contratos.findById(contratoId)
                .orElseThrow(() -> new ResourceNotFoundException("Contrato no encontrado con ID: " + contratoId));
        if (c.getEtapa() != EtapaContrato.FACTURADO || c.getFacturaTotal() == null) {
            throw new IllegalStateException("El contrato debe estar facturado y con el valor de la factura para registrar cobros.");
        }
        BigDecimal valor = dto.valor().setScale(0, RoundingMode.HALF_UP);
        if (valor.signum() <= 0) throw new IllegalArgumentException("El valor recibido debe ser mayor que cero.");
        BigDecimal saldo = c.getFacturaTotal().subtract(cobradoPorContrato().getOrDefault(c.getId(), BigDecimal.ZERO)).max(BigDecimal.ZERO);
        if (valor.compareTo(saldo) > 0) {
            throw new IllegalArgumentException("El cobro supera el saldo pendiente (" + pesos(saldo) + ").");
        }
        CobroContrato k = new CobroContrato();
        k.setContrato(c);
        k.setFecha(dto.fecha());
        k.setValor(valor);
        k.setFormaPago(dto.formaPago());
        k.setReferencia(dto.referencia() != null && !dto.referencia().isBlank() ? dto.referencia().strip() : null);
        k.setRegistradoPor(usuario.getEmail());
        k.setRegistradoEn(LocalDateTime.now(clock));
        if (comprobante != null && !comprobante.isEmpty()) k.setComprobanteRuta(subir(c.getId(), comprobante));
        CobroContrato g = cobros.save(k);
        log.info("Cobro registrado: contrato={}, valor={}, usuario={}", c.getId(), valor, usuario.getId());
        return dto(g);
    }

    @Transactional
    public CobroDTO anular(Long cobroId, Usuario usuario) {
        CobroContrato k = cobros.findById(cobroId)
                .orElseThrow(() -> new ResourceNotFoundException("Cobro no encontrado con ID: " + cobroId));
        if (k.isEliminado()) throw new IllegalStateException("Este cobro ya fue anulado.");
        k.setEliminado(true);
        cobros.save(k);
        log.info("Cobro anulado: cobro={}, contrato={}, valor={}, usuario={}", cobroId, k.getContrato().getId(), k.getValor(), usuario.getId());
        return dto(k);
    }

    private Map<Long, BigDecimal> cobradoPorContrato() {
        return cobros.findByEliminadoFalse().stream().collect(Collectors.groupingBy(k -> k.getContrato().getId(),
                Collectors.reducing(BigDecimal.ZERO, CobroContrato::getValor, BigDecimal::add)));
    }

    private String subir(Long contratoId, MultipartFile f) {
        String nombre = f.getOriginalFilename() != null ? f.getOriginalFilename() : "";
        int punto = nombre.lastIndexOf('.');
        String ext = punto >= 0 ? nombre.substring(punto + 1).toLowerCase() : "";
        if (!EXTENSIONES.contains(ext)) {
            throw new IllegalArgumentException("El comprobante debe ser PDF o imagen (JPG, PNG, WEBP, HEIC).");
        }
        try {
            return s3.uploadFile(String.format("finanzas/cobros/%d/cobro_%s.%s", contratoId, UUID.randomUUID(), ext), f);
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo guardar el comprobante. Intenta de nuevo.", e);
        }
    }

    private CobroDTO dto(CobroContrato k) {
        return new CobroDTO(k.getId(), k.getContrato().getId(), k.getFecha(), k.getValor(), k.getFormaPago(), k.getReferencia(),
                k.getComprobanteRuta() != null ? s3.getPresignedUrl(k.getComprobanteRuta()) : null,
                k.getRegistradoPor(), k.getRegistradoEn(), k.isEliminado());
    }

    static String pesos(BigDecimal v) {
        DecimalFormatSymbols sim = new DecimalFormatSymbols(Locale.ROOT);
        sim.setGroupingSeparator('.');
        sim.setDecimalSeparator(',');
        return new DecimalFormat("#,##0", sim).format(v);
    }
}
