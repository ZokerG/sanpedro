package com.festival.infrastructure.pdf;

import com.festival.application.dto.configuracion.EmpresaDTO;
import com.festival.application.dto.nomina.LiquidacionDTO;
import com.festival.application.service.nomina.calculo.FestivosColombia;
import com.festival.application.service.nomina.calculo.Minutos;
import com.festival.entity.FormaPagoNomina;
import com.festival.entity.NovedadNomina;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Desprendible de pago de nómina (carta, PDF): encabezado con logo y datos de la empresa, datos del trabajador,
 * devengados y deducciones, neto en números y letras, detalle de jornadas y firmas.
 */
public final class DesprendibleNominaPdf {

    /** Todo lo que necesita el documento. logo/logoTipo pueden ser null. */
    public record Datos(EmpresaDTO empresa, byte[] logo, LiquidacionDTO liquidacion, Long nominaId, LocalDate desde,
                        LocalDate hasta, String planta, LocalDate fechaPago, String estado, LocalDateTime generado) {}

    private static final Locale ES = Locale.forLanguageTag("es-CO");
    private static final float ANCHO = PDRectangle.LETTER.getWidth(), ALTO = PDRectangle.LETTER.getHeight();
    private static final float M = 40, W = ANCHO - 2 * M;
    private static final Color TEXTO = new Color(0x2D, 0x1B, 0x0E), GRIS = new Color(0x8B, 0x7B, 0x6B),
            LINEA = new Color(0xE6, 0xDF, 0xD5), FONDO = new Color(0xF8, 0xF5, 0xF1);
    private static final float FILA = 12.5f;
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private final PDType1Font normal = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private final PDType1Font negrita = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
    private final PDType1Font cursiva = new PDType1Font(Standard14Fonts.FontName.HELVETICA_OBLIQUE);

    private final Datos d;
    private final Color primario;
    private PDDocument doc;
    private PDPageContentStream cs;
    private float y;
    private final List<PDPage> paginas = new ArrayList<>();

    private DesprendibleNominaPdf(Datos d) {
        this.d = d;
        this.primario = color(d.empresa().colorPrimario(), new Color(0xC0, 0x39, 0x2B));
    }

    public static byte[] generar(Datos d) {
        try {
            return new DesprendibleNominaPdf(d).construir();
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo generar el desprendible.", e);
        }
    }

    private byte[] construir() throws IOException {
        try (PDDocument documento = new PDDocument()) {
            doc = documento;
            nuevaPagina();
            encabezado();
            trabajador();
            conceptos();
            neto();
            jornadas();
            firmas();
            cs.close();
            pies();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            doc.save(out);
            return out.toByteArray();
        }
    }

    // ─── Secciones ───

    private void encabezado() throws IOException {
        EmpresaDTO e = d.empresa();
        float alto = 48;
        float top = y;
        // Logo (PNG o JPG); si no hay o no se puede leer, iniciales sobre el color de la marca
        boolean conLogo = false;
        if (d.logo() != null) {
            try {
                PDImageXObject img = PDImageXObject.createFromByteArray(doc, d.logo(), "logo");
                float esc = Math.min(150f / img.getWidth(), alto / img.getHeight());
                cs.drawImage(img, M, top - img.getHeight() * esc, img.getWidth() * esc, img.getHeight() * esc);
                conLogo = true;
            } catch (Exception ignorado) {
                // WEBP u otro formato que PDFBox no lee: se usan las iniciales
            }
        }
        if (!conLogo) {
            rect(M, top - alto, alto, alto, primario);
            String ini = iniciales(nombre(e));
            float fs = 20;
            texto(ini, M + (alto - ancho(ini, negrita, fs)) / 2, top - alto / 2 - fs * 0.35f, negrita, fs, Color.WHITE);
        }
        // Datos de la empresa, a la derecha
        float yy = top - 11;
        derecha(nombre(e).toUpperCase(ES), M + W, yy, negrita, 11.5f, TEXTO);
        yy -= 13;
        if (e.razonSocial() != null && !e.razonSocial().equalsIgnoreCase(nombre(e))) {
            derecha(e.razonSocial(), M + W, yy, normal, 8.5f, GRIS);
            yy -= 11;
        }
        derecha("NIT " + nz(e.nit(), "—"), M + W, yy, normal, 8.5f, TEXTO);
        yy -= 11;
        String dir = unir(" · ", e.direccion(), e.ciudad());
        if (!dir.isEmpty()) { derecha(dir, M + W, yy, normal, 8.5f, GRIS); yy -= 11; }
        String contacto = unir(" · ", e.telefono(), e.correo());
        if (!contacto.isEmpty()) derecha(contacto, M + W, yy, normal, 8.5f, GRIS);

        y = top - alto - 12;
        // Banda de título
        float banda = 36;
        rect(M, y - banda, W, banda, primario);
        texto("COMPROBANTE DE PAGO DE NÓMINA", M + 14, y - 15, negrita, 12.5f, Color.WHITE);
        texto("Periodo del " + fecha(d.desde()) + " al " + fecha(d.hasta()) + (d.planta() != null ? "  ·  " + d.planta() : ""),
                M + 14, y - 28, normal, 8.5f, new Color(255, 255, 255, 230));
        derecha("N.º " + numero(), M + W - 14, y - 15, negrita, 10, Color.WHITE);
        derecha(estado(), M + W - 14, y - 28, normal, 8.5f, Color.WHITE);
        y -= banda + 12;
    }

    private void trabajador() throws IOException {
        LiquidacionDTO l = d.liquidacion();
        float alto = 62;
        rect(M, y - alto, W, alto, FONDO);
        float col = W / 3;
        campo("TRABAJADOR", l.nombre(), M + 14, y - 16);
        campo("DOCUMENTO", nz(l.documento(), "—"), M + 14 + col, y - 16);
        campo("CARGO", nz(l.cargo(), "—"), M + 14 + 2 * col, y - 16);
        campo("FORMA DE PAGO", formaPago(l), M + 14, y - 42);
        campo(l.formaPago() == FormaPagoNomina.SALARIO ? "DÍAS PAGADOS" : "DÍAS TRABAJADOS", l.formaPago() == FormaPagoNomina.SALARIO
                ? l.diasPagados() + " de " + l.diasPeriodo() + " · trabajados " + l.diasTrabajados()
                        + (l.inicioLabores() != null ? " · desde " + l.inicioLabores().getDayOfMonth() + " "
                        + l.inicioLabores().getMonth().getDisplayName(TextStyle.SHORT, ES).replace(".", "") : "")
                : String.valueOf(l.diasTrabajados()),
                M + 14 + col, y - 42);
        campo("FECHA DE PAGO", d.fechaPago() != null ? fecha(d.fechaPago()) : "Pendiente", M + 14 + 2 * col, y - 42);
        y -= alto + 12;
    }

    private void conceptos() throws IOException {
        LiquidacionDTO l = d.liquidacion();
        Minutos m = l.minutos();
        List<String[]> dev = new ArrayList<>();
        switch (l.formaPago()) {
            case SALARIO -> dev.add(new String[]{"Salario básico", l.diasPagados() + " días", pesos(l.basico())});
            case DIA -> dev.add(new String[]{"Jornales", l.diasTrabajados() + " días", pesos(l.basico())});
            case HORA -> dev.add(new String[]{"Horas ordinarias", horas(m.ordinarios()) + " h", pesos(l.basico())});
        }
        if (l.recargos().signum() != 0) {
            List<String> partes = new ArrayList<>();
            if (m.ordNoc() > 0) partes.add("nocturno " + horas(m.ordNoc()) + " h");
            if (m.ordDomDiu() > 0) partes.add("dominical " + horas(m.ordDomDiu()) + " h");
            if (m.ordDomNoc() > 0) partes.add("dom. nocturno " + horas(m.ordDomNoc()) + " h");
            dev.add(new String[]{"Recargos (" + String.join(", ", partes) + ")", horas(m.ordNoc() + m.ordDomDiu() + m.ordDomNoc()) + " h", pesos(l.recargos())});
        }
        if (l.extras().signum() != 0) {
            List<String> partes = new ArrayList<>();
            if (m.extDiu() > 0) partes.add("diurnas " + horas(m.extDiu()));
            if (m.extNoc() > 0) partes.add("nocturnas " + horas(m.extNoc()));
            if (m.extDomDiu() + m.extDomNoc() > 0) partes.add("dom./fest. " + horas(m.extDomDiu() + m.extDomNoc()));
            dev.add(new String[]{"Horas extra (" + String.join(", ", partes) + ")", horas(m.extra()) + " h", pesos(l.extras())});
        }
        if (l.auxilio().signum() != 0) dev.add(new String[]{"Auxilio de transporte", l.diasPagados() + " días", pesos(l.auxilio())});
        List<String[]> ded = new ArrayList<>();
        if (l.salud().signum() != 0) ded.add(new String[]{"Salud (aporte trabajador)", pesos(l.salud())});
        if (l.pension().signum() != 0) ded.add(new String[]{"Pensión (aporte trabajador)", pesos(l.pension())});
        for (LiquidacionDTO.Novedad n : l.novedades()) {
            if (n.tipo() == NovedadNomina.Tipo.BONIFICACION) dev.add(new String[]{"Bonificación: " + n.concepto(), "", pesos(n.valor())});
            else ded.add(new String[]{n.concepto(), pesos(n.valor())});
        }

        float wIzq = W * 0.58f, gap = 14, wDer = W - wIzq - gap, xDer = M + wIzq + gap;
        float top = y;
        // Encabezados
        rect(M, top - 20, wIzq, 20, tinte(primario, 0.12f));
        rect(xDer, top - 20, wDer, 20, tinte(primario, 0.12f));
        texto("DEVENGADOS", M + 8, top - 13.5f, negrita, 8, primario);
        derecha("CANTIDAD", M + wIzq - 92, top - 13.5f, negrita, 8, primario);
        derecha("VALOR", M + wIzq - 8, top - 13.5f, negrita, 8, primario);
        texto("DEDUCCIONES", xDer + 8, top - 13.5f, negrita, 8, primario);
        derecha("VALOR", xDer + wDer - 8, top - 13.5f, negrita, 8, primario);

        float fila = 16, yi = top - 20, yd = top - 20;
        for (String[] r : dev) {
            texto(recortar(r[0], normal, 8.5f, wIzq - 110), M + 8, yi - 12, normal, 8.5f, TEXTO);
            derecha(r[1], M + wIzq - 92, yi - 12, normal, 8.5f, GRIS);
            derecha(r[2], M + wIzq - 8, yi - 12, normal, 8.5f, TEXTO);
            yi -= fila;
            linea(M, yi, M + wIzq, yi, LINEA);
        }
        if (ded.isEmpty()) {
            texto("Sin deducciones", xDer + 8, yd - 12, cursiva, 8.5f, GRIS);
            yd -= fila;
            linea(xDer, yd, xDer + wDer, yd, LINEA);
        }
        for (String[] r : ded) {
            texto(recortar(r[0], normal, 8.5f, wDer - 70), xDer + 8, yd - 12, normal, 8.5f, TEXTO);
            derecha(r[1], xDer + wDer - 8, yd - 12, normal, 8.5f, TEXTO);
            yd -= fila;
            linea(xDer, yd, xDer + wDer, yd, LINEA);
        }
        float base = Math.min(yi, yd);
        // Totales alineados
        rect(M, base - 20, wIzq, 20, FONDO);
        rect(xDer, base - 20, wDer, 20, FONDO);
        texto("Total devengado", M + 8, base - 13.5f, negrita, 9, TEXTO);
        derecha(pesos(l.devengado()), M + wIzq - 8, base - 13.5f, negrita, 9, TEXTO);
        texto("Total deducciones", xDer + 8, base - 13.5f, negrita, 9, TEXTO);
        derecha(pesos(l.deducciones()), xDer + wDer - 8, base - 13.5f, negrita, 9, TEXTO);
        y = base - 20 - 12;
    }

    private void neto() throws IOException {
        LiquidacionDTO l = d.liquidacion();
        float alto = 46;
        rect(M, y - alto, W, alto, tinte(primario, 0.08f));
        rect(M, y - alto, 4, alto, primario);
        texto("NETO A PAGAR", M + 16, y - 19, negrita, 11, TEXTO);
        String letras = NumeroEnLetras.pesos(l.neto().longValue());
        texto(recortar("Son: " + letras, cursiva, 8.5f, W - 200), M + 16, y - 34, cursiva, 8.5f, GRIS);
        derecha(pesos(l.neto()), M + W - 16, y - 30, negrita, 19, primario);
        y -= alto + 16;
    }

    private void jornadas() throws IOException {
        LiquidacionDTO l = d.liquidacion();
        texto("Detalle de jornadas", M, y, negrita, 10, TEXTO);
        texto("Horas según el registro de asistencia (sin el tiempo de descanso)", M + 112, y, normal, 7.5f, GRIS);
        y -= 10;
        String[] cab = {"FECHA", "ENTRADA", "SALIDA", "HORAS", "DIURNAS", "NOCTURNAS", "DOM./FEST.", "EXTRA"};
        // Las tres primeras alinean a la izquierda; desde HORAS, borde derecho de cada columna
        float[] x = {M + 8, M + 120, M + 180, M + 265, M + 330, M + 405, M + 470, M + W - 8};
        if (l.dias().isEmpty()) {
            texto("No hay jornadas registradas en el periodo.", M + 8, y - 14, cursiva, 8.5f, GRIS);
            y -= 26;
        } else {
            cabeceraJornadas(cab, x);
            boolean alterna = false;
            for (LiquidacionDTO.Dia dia : l.dias()) {
                if (y < 60) {
                    nuevaPagina();
                    texto("Detalle de jornadas (continuación)", M, y, negrita, 10, TEXTO);
                    y -= 10;
                    cabeceraJornadas(cab, x);
                }
                Minutos m = dia.minutos();
                if (alterna) rect(M, y - FILA, W, FILA, FONDO);
                alterna = !alterna;
                float ty = y - 9.2f;
                String dom = (m.ordDomDiu() + m.ordDomNoc() + m.extDomDiu() + m.extDomNoc()) > 0 ? horas(m.ordDomDiu() + m.ordDomNoc() + m.extDomDiu() + m.extDomNoc()) : "—";
                texto(diaCorto(dia.fecha()), x[0], ty, normal, 8, TEXTO);
                if (FestivosColombia.esFestivo(dia.fecha())) texto("festivo", x[0] + 50, ty, cursiva, 7, primario);
                texto(dia.entrada().format(HORA), x[1], ty, normal, 8, TEXTO);
                texto(dia.salida().format(HORA) + (dia.salida().toLocalDate().isAfter(dia.fecha()) ? " (+1)" : ""), x[2], ty, normal, 8, TEXTO);
                derechaCol(horas(m.total()), x[3], ty, negrita);
                derechaCol(horasOGuion(m.ordDiu() + m.extDiu()), x[4], ty, normal);
                derechaCol(horasOGuion(m.ordNoc() + m.extNoc()), x[5], ty, normal);
                derechaCol(dom, x[6], ty, normal);
                derechaCol(horasOGuion(m.extra()), x[7], ty, normal);
                y -= FILA;
            }
            linea(M, y, M + W, y, LINEA);
            y -= 12;
        }
        List<LocalDate> descontadas = l.faltas().stream().filter(f -> !f.justificada()).map(LiquidacionDTO.Falta::fecha).toList();
        long justificadas = l.faltas().size() - descontadas.size();
        if (!l.faltas().isEmpty()) {
            String que = l.formaPago() == FormaPagoNomina.SALARIO ? "Faltas descontadas" : "Días laborales sin registro";
            String nota = descontadas.isEmpty() ? "ninguna" : descontadas.size() + " (" + listaDias(descontadas) + ")";
            texto(recortar(que + ": " + nota + (justificadas > 0 ? ". Faltas justificadas y pagadas: " + justificadas : "")
                    + ". Si alguna fue permiso o incapacidad, infórmalo a la empresa.", cursiva, 7.5f, W), M, y, cursiva, 7.5f, GRIS);
            y -= 12;
        }
    }

    private void cabeceraJornadas(String[] cab, float[] x) throws IOException {
        rect(M, y - 16, W, 16, tinte(primario, 0.12f));
        float ty = y - 11;
        texto(cab[0], x[0], ty, negrita, 7, primario);
        texto(cab[1], x[1], ty, negrita, 7, primario);
        texto(cab[2], x[2], ty, negrita, 7, primario);
        derecha(cab[3], x[3], ty, negrita, 7, primario);
        derecha(cab[4], x[4], ty, negrita, 7, primario);
        derecha(cab[5], x[5], ty, negrita, 7, primario);
        derecha(cab[6], x[6], ty, negrita, 7, primario);
        derecha(cab[7], x[7], ty, negrita, 7, primario);
        y -= 16;
    }

    private void firmas() throws IOException {
        if (y < 110) nuevaPagina();
        float base = Math.min(y - 40, 100);
        float w = (W - 40) / 2;
        LiquidacionDTO l = d.liquidacion();
        EmpresaDTO e = d.empresa();
        linea(M, base, M + w, base, GRIS);
        texto("Recibí conforme", M, base - 12, negrita, 8.5f, TEXTO);
        texto(l.nombre() + (l.documento() != null ? "  ·  " + l.documento() : ""), M, base - 24, normal, 8, GRIS);
        float x2 = M + w + 40;
        linea(x2, base, x2 + w, base, GRIS);
        texto("Por la empresa", x2, base - 12, negrita, 8.5f, TEXTO);
        texto(unir("  ·  ", e.representanteNombre(), e.representanteCargo()), x2, base - 24, normal, 8, GRIS);
    }

    private void pies() throws IOException {
        int total = paginas.size();
        for (int i = 0; i < total; i++) {
            try (PDPageContentStream p = new PDPageContentStream(doc, paginas.get(i), PDPageContentStream.AppendMode.APPEND, true)) {
                cs = p;
                linea(M, 40, M + W, 40, LINEA);
                texto("Generado por " + nombre(d.empresa()) + " el " + fecha(d.generado().toLocalDate()) + " a las "
                        + d.generado().format(HORA) + ". Valores en pesos colombianos.", M, 28, normal, 7, GRIS);
                derecha("Página " + (i + 1) + " de " + total, M + W, 28, normal, 7, GRIS);
            }
        }
    }

    // ─── Dibujo ───

    private void nuevaPagina() throws IOException {
        if (cs != null) cs.close();
        PDPage p = new PDPage(PDRectangle.LETTER);
        doc.addPage(p);
        paginas.add(p);
        cs = new PDPageContentStream(doc, p);
        y = ALTO - M;
    }

    private void campo(String etiqueta, String valor, float x, float yy) throws IOException {
        texto(etiqueta, x, yy, negrita, 6.5f, GRIS);
        texto(recortar(valor, negrita, 9.5f, W / 3 - 20), x, yy - 13, negrita, 9.5f, TEXTO);
    }

    private void texto(String s, float x, float yy, PDType1Font f, float size, Color c) throws IOException {
        if (s == null || s.isEmpty()) return;
        cs.beginText();
        cs.setFont(f, size);
        cs.setNonStrokingColor(c);
        cs.newLineAtOffset(x, yy);
        cs.showText(seguro(s, f));
        cs.endText();
    }

    private void derecha(String s, float xDerecha, float yy, PDType1Font f, float size, Color c) throws IOException {
        texto(s, xDerecha - ancho(s, f, size), yy, f, size, c);
    }

    private void derechaCol(String s, float xDerecha, float yy, PDType1Font f) throws IOException {
        derecha(s, xDerecha, yy, f, 8, TEXTO);
    }

    private void rect(float x, float yy, float w, float h, Color c) throws IOException {
        cs.setNonStrokingColor(c);
        cs.addRect(x, yy, w, h);
        cs.fill();
    }

    private void linea(float x1, float y1, float x2, float y2, Color c) throws IOException {
        cs.setStrokingColor(c);
        cs.setLineWidth(0.6f);
        cs.moveTo(x1, y1);
        cs.lineTo(x2, y2);
        cs.stroke();
    }

    private float ancho(String s, PDType1Font f, float size) throws IOException {
        return f.getStringWidth(seguro(s, f)) / 1000 * size;
    }

    private String recortar(String s, PDType1Font f, float size, float max) throws IOException {
        if (ancho(s, f, size) <= max) return s;
        String t = s;
        while (t.length() > 1 && ancho(t + "…", f, size) > max) t = t.substring(0, t.length() - 1);
        return t.stripTrailing() + "…";
    }

    /** Los tipos estándar solo codifican WinAnsi: lo que no se pueda, se reemplaza. */
    private static String seguro(String s, PDType1Font f) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            String ch = new String(Character.toChars(cp));
            try {
                f.encode(ch);
                b.append(ch);
            } catch (Exception e) {
                b.append(cp == 0x2212 ? "-" : "?");
            }
            i += Character.charCount(cp);
        }
        return b.toString();
    }

    // ─── Formatos ───

    private String numero() {
        return String.format("NOM-%05d-%04d", d.nominaId() == null ? 0 : d.nominaId(), d.liquidacion().id() == null ? 0 : d.liquidacion().id() % 10000);
    }

    private String estado() {
        return switch (d.estado() == null ? "" : d.estado()) {
            case "PAGADA" -> "Pagado";
            case "APROBADA" -> "Aprobado · pendiente de pago";
            default -> "Borrador · no válido como soporte de pago";
        };
    }

    private static String formaPago(LiquidacionDTO l) {
        return switch (l.formaPago()) {
            case SALARIO -> "Salario " + pesos(l.valorPago()) + " / mes";
            case DIA -> "Por día · " + pesos(l.valorPago());
            case HORA -> "Por hora · " + pesos(l.valorPago());
        };
    }

    static String pesos(BigDecimal v) {
        long n = v == null ? 0 : v.setScale(0, RoundingMode.HALF_UP).longValue();
        String s = String.format(Locale.ROOT, "%,d", Math.abs(n)).replace(',', '.');
        return (n < 0 ? "-$ " : "$ ") + s;
    }

    private static String horas(int minutos) {
        BigDecimal h = BigDecimal.valueOf(minutos).divide(BigDecimal.valueOf(60), 1, RoundingMode.HALF_UP);
        return h.stripTrailingZeros().scale() <= 0 ? h.setScale(0, RoundingMode.HALF_UP).toPlainString() : h.toPlainString().replace('.', ',');
    }

    private static String horasOGuion(int minutos) {
        return minutos == 0 ? "—" : horas(minutos);
    }

    private static String fecha(LocalDate f) {
        return f.getDayOfMonth() + " " + f.getMonth().getDisplayName(TextStyle.SHORT, ES).replace(".", "") + " " + f.getYear();
    }

    private static String listaDias(List<LocalDate> fechas) {
        List<String> l = new ArrayList<>();
        for (LocalDate f : fechas) l.add(f.getDayOfMonth() + " " + f.getMonth().getDisplayName(TextStyle.SHORT, ES).replace(".", ""));
        return String.join(", ", l);
    }

    private static String diaCorto(LocalDate f) {
        String dia = f.getDayOfWeek().getDisplayName(TextStyle.SHORT, ES).replace(".", "");
        return Character.toUpperCase(dia.charAt(0)) + dia.substring(1) + " " + f.getDayOfMonth() + " "
                + f.getMonth().getDisplayName(TextStyle.SHORT, ES).replace(".", "");
    }

    private static String nombre(EmpresaDTO e) {
        return nz(e.nombreComercial(), nz(e.razonSocial(), "Empresa"));
    }

    private static String iniciales(String s) {
        StringBuilder b = new StringBuilder();
        for (String p : s.trim().split("\\s+")) if (!p.isEmpty() && b.length() < 2) b.append(Character.toUpperCase(p.charAt(0)));
        return b.toString();
    }

    private static String unir(String sep, String... partes) {
        List<String> l = new ArrayList<>();
        for (String p : partes) if (p != null && !p.isBlank()) l.add(p.trim());
        return String.join(sep, l);
    }

    private static String nz(String s, String def) {
        return s == null || s.isBlank() ? def : s;
    }

    private static Color color(String hex, Color def) {
        try {
            return hex != null && hex.matches("#[0-9A-Fa-f]{6}") ? Color.decode(hex) : def;
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /** Mezcla el color con blanco (a = cuánto color queda). */
    private static Color tinte(Color c, float a) {
        return new Color(Math.round(255 - (255 - c.getRed()) * a), Math.round(255 - (255 - c.getGreen()) * a),
                Math.round(255 - (255 - c.getBlue()) * a));
    }
}
