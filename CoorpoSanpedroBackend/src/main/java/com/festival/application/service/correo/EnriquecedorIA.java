package com.festival.application.service.correo;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.festival.application.service.contrato.ArchivoAdjunto;
import com.festival.entity.AlertaCorreo;
import com.festival.entity.IntencionCorreo;
import com.festival.infrastructure.persistence.repository.PlantaRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Clasifica la alerta con Jev y, si es un trabajo claro, prellena la solicitud con un modelo económico de OpenRouter.
 * Cualquier fallo de la IA deja la alerta como la crearon las reglas.
 */
@Slf4j
@Component
public class EnriquecedorIA implements EnriquecedorAlertas {

    static final int MAX_PDFS = 2;
    static final long MAX_BYTES_PDF = 5L * 1024 * 1024;
    static final int MAX_IMAGENES = 4;
    static final long MIN_BYTES_IMAGEN = 10L * 1024;
    static final long MAX_BYTES_IMAGEN = 4L * 1024 * 1024;
    private static final Set<IntencionCorreo> PRELLENABLES =
            Set.of(IntencionCorreo.SOLICITUD_NUEVA, IntencionCorreo.ORDEN_COMPRA, IntencionCorreo.APROBACION_COTIZACION);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final Clasificador clasificador;
    private final Extractor extractor;
    private final BuzonGmail buzon;
    private final PlantaRepository plantas;
    private final double umbral;

    public EnriquecedorIA(Clasificador clasificador, Extractor extractor, BuzonGmail buzon, PlantaRepository plantas,
                          @Value("${app.ia.jev.umbral:0.80}") double umbral) {
        this.clasificador = clasificador;
        this.extractor = extractor;
        this.buzon = buzon;
        this.plantas = plantas;
        this.umbral = umbral;
    }

    @Override
    public void enriquecer(AlertaCorreo a, CorreoEntrante c, Coincidencia m) {
        boolean jev = clasificador.configurado();
        if (jev) clasificar(a, c, m);

        boolean prellenar = jev
                ? a.getIntencion() != null && PRELLENABLES.contains(a.getIntencion()) && !a.isRequiereRevision()
                : "DOMINIO".equals(m.motivo()) && a.getIntencion() != IntencionCorreo.SEGUIMIENTO;
        if (prellenar && extractor.configurado()) prellenar(a, c);
    }

    @Override
    public boolean prellenarAhora(AlertaCorreo a, CorreoEntrante c) {
        if (!extractor.configurado()) return false;
        prellenar(a, c);
        return a.getPrellenado() != null;
    }

    private void clasificar(AlertaCorreo a, CorreoEntrante c, Coincidencia m) {
        Optional<ClasificacionCorreo> r;
        try {
            r = clasificador.clasificar(c, m);
        } catch (Exception e) {
            log.warn("Jev no clasificó la alerta {}: {}", a.getId(), e.getClass().getSimpleName());
            r = Optional.empty();
        }
        if (r.isEmpty()) {
            a.setRequiereRevision(true);
            return;
        }
        ClasificacionCorreo k = r.get();
        if (a.getIntencion() != IntencionCorreo.SEGUIMIENTO) a.setIntencion(k.intencion());
        a.setConfianza(k.confianza());
        a.setEsTrabajo(k.esTrabajo());
        a.setUrgencia(k.urgencia());
        a.setJevCrudo(k.crudo());
        a.setRequiereRevision(k.confianza() < umbral);
        log.info("Alerta {} clasificada: intencion={} confianza={}", a.getId(), k.intencion(), String.format(Locale.ROOT, "%.2f", k.confianza()));
    }

    private void prellenar(AlertaCorreo a, CorreoEntrante c) {
        try {
            Optional<Prellenado> p = extractor.extraer(c, archivos(c), plantas.findByActivaTrueOrderByNombreAsc().stream()
                    .map(pl -> new PlantaRef(pl.getId(), pl.getNombre(), pl.getDireccion())).toList());
            if (p.isPresent()) {
                a.setPrellenado(JSON.writeValueAsString(p.get().comoMapa()));
                log.info("Alerta {} prellenada ({} campos)", a.getId(), p.get().comoMapa().size());
            }
        } catch (Exception e) {
            log.warn("No se prellenó la alerta {}: {}", a.getId(), e.getClass().getSimpleName());
        }
    }

    /** PDF (máx. 2, ≤ 5 MB) y luego imágenes JPG/WEBP (máx. 4, entre 10 KB y 4 MB). Los PNG se omiten: suelen ser logos. */
    private List<ArchivoAdjunto> archivos(CorreoEntrante c) {
        List<ArchivoAdjunto> pdfs = new ArrayList<>();
        List<ArchivoAdjunto> imagenes = new ArrayList<>();
        for (AdjuntoInfo info : c.adjuntos()) {
            String nombre = info.nombre() == null ? "" : info.nombre().toLowerCase(Locale.ROOT);
            boolean esPdf = "application/pdf".equalsIgnoreCase(info.tipo()) || nombre.endsWith(".pdf");
            String tipoImagen = tipoImagen(info.tipo(), nombre);
            if (esPdf && pdfs.size() < MAX_PDFS && info.tamano() <= MAX_BYTES_PDF) {
                pdfs.add(new ArchivoAdjunto(info.nombre(), "application/pdf", buzon.adjunto(c.gmailId(), info.attachmentId())));
            } else if (tipoImagen != null && imagenes.size() < MAX_IMAGENES
                    && info.tamano() >= MIN_BYTES_IMAGEN && info.tamano() <= MAX_BYTES_IMAGEN) {
                imagenes.add(new ArchivoAdjunto(info.nombre(), tipoImagen, buzon.adjunto(c.gmailId(), info.attachmentId())));
            }
        }
        pdfs.addAll(imagenes);
        return pdfs;
    }

    private static String tipoImagen(String tipo, String nombre) {
        String t = tipo == null ? "" : tipo.toLowerCase(Locale.ROOT);
        // PNG no: en estos correos casi siempre son logos de firma
        if (t.equals("image/png") || nombre.endsWith(".png")) return null;
        if (t.equals("image/jpeg") || t.equals("image/jpg") || nombre.endsWith(".jpg") || nombre.endsWith(".jpeg")) return "image/jpeg";
        if (t.equals("image/webp") || nombre.endsWith(".webp")) return "image/webp";
        return null;
    }
}
