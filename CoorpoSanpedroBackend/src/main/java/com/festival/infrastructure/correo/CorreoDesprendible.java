package com.festival.infrastructure.correo;

import com.festival.application.dto.configuracion.EmpresaDTO;
import com.festival.application.dto.nomina.LiquidacionDTO;
import com.festival.entity.FormaPagoNomina;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Correo del desprendible de nómina: asunto, HTML (plantilla propia en resources/correo) y texto plano.
 * El logo va incrustado (cid) para que se vea aunque el cliente bloquee imágenes externas.
 */
public final class CorreoDesprendible {

    /** Identificador del logo incrustado (cid:logo-empresa). */
    public static final String CID_LOGO = "logo-empresa";

    private static final Locale ES = Locale.forLanguageTag("es-CO");
    private static final String PLANTILLA = leer("/correo/desprendible.html");

    public record Datos(EmpresaDTO empresa, boolean hayLogo, LiquidacionDTO liquidacion, String primerNombre,
                        LocalDate desde, LocalDate hasta, String planta, LocalDate fechaPago, String estado) {}

    public record Mensaje(String asunto, String html, String texto) {}

    private CorreoDesprendible() {}

    /** Formatos de logo que se ven bien en los clientes de correo (WEBP no se ve en Outlook). */
    public static boolean logoCompatible(String tipo) {
        return tipo != null && (tipo.equalsIgnoreCase("image/png") || tipo.equalsIgnoreCase("image/jpeg") || tipo.equalsIgnoreCase("image/jpg"));
    }

    public static Mensaje construir(Datos d) {
        EmpresaDTO e = d.empresa();
        LiquidacionDTO l = d.liquidacion();
        String empresa = nombreEmpresa(e);
        String color = color(e.colorPrimario());
        String asunto = "Tu desprendible de pago · " + fecha(d.desde()) + " al " + fecha(d.hasta());
        boolean pagada = "PAGADA".equals(d.estado());
        String introduccion = pagada
                ? "Ya realizamos el pago de tu nómina. Aquí tienes el resumen y, adjunto, el desprendible con todo el detalle."
                : "Tu nómina de este periodo está aprobada. Aquí tienes el resumen y, adjunto, el desprendible con todo el detalle.";
        String estado = pagada ? "Pagado el " + fecha(d.fechaPago()) : "Aprobado · pendiente de pago";

        Map<String, String> v = new LinkedHashMap<>();
        v.put("asunto", esc(asunto));
        v.put("preencabezado", esc("Periodo del " + fecha(d.desde()) + " al " + fecha(d.hasta()) + ": neto " + pesos(l.neto()) + "."));
        v.put("color", color);
        v.put("colorSuave", tinte(color));
        v.put("logo", d.hayLogo()
                ? "<img src=\"cid:" + CID_LOGO + "\" alt=\"" + esc(empresa) + "\" height=\"44\" style=\"display:block;height:44px;width:auto;max-width:200px;border:0;outline:none;\">"
                : iniciales(empresa, color));
        v.put("empresa", esc(empresa));
        v.put("nit", esc(nz(e.nit(), "—")));
        v.put("nombre", esc(nz(d.primerNombre(), l.nombre())));
        v.put("introduccion", esc(introduccion));
        v.put("neto", esc(pesos(l.neto())));
        v.put("desde", esc(fecha(d.desde())));
        v.put("hasta", esc(fecha(d.hasta())));
        v.put("planta", d.planta() != null ? " · " + esc(d.planta()) : "");
        v.put("estado", esc(estado));
        v.put("estadoColor", pagada ? "#1A6B3C" : "#B7791F");
        v.put("filas", filas(l));
        v.put("contacto", e.correo() != null && !e.correo().isBlank()
                ? "Responde este correo o escríbenos a <a href=\"mailto:" + esc(e.correo()) + "\" style=\"color:" + color + ";font-weight:bold;text-decoration:none;\">" + esc(e.correo()) + "</a>"
                        + (e.telefono() != null && !e.telefono().isBlank() ? " o llámanos al " + esc(e.telefono()) : "") + "."
                : "Responde este correo o habla con el área administrativa.");
        v.put("firma", esc("Equipo de " + empresa));
        v.put("pie", esc(String.join(" · ", partes(nz(e.razonSocial(), empresa), "NIT " + nz(e.nit(), "—"), e.direccion(), e.ciudad()))));

        String html = PLANTILLA;
        for (var x : v.entrySet()) html = html.replace("{{" + x.getKey() + "}}", x.getValue());
        return new Mensaje(asunto, html, texto(d, empresa, introduccion, estado));
    }

    // ─── Partes ───

    private static String filas(LiquidacionDTO l) {
        List<String[]> f = new ArrayList<>();
        if (l.formaPago() == FormaPagoNomina.SALARIO) {
            f.add(new String[]{"Días pagados", l.diasPagados() + " de " + l.diasPeriodo()});
            long descontadas = l.faltas().stream().filter(x -> !x.justificada()).count();
            if (descontadas > 0) f.add(new String[]{"Faltas descontadas", String.valueOf(descontadas)});
        }
        if (l.inicioLabores() != null) f.add(new String[]{"Inicio de labores", fecha(l.inicioLabores())});
        f.add(new String[]{"Días trabajados", String.valueOf(l.diasTrabajados())});
        int extra = l.minutos().extra();
        if (extra > 0) f.add(new String[]{"Horas extra", horas(extra) + " h"});
        f.add(new String[]{"Total devengado", pesos(l.devengado())});
        f.add(new String[]{"Total deducciones", l.deducciones().signum() == 0 ? "$ 0" : "− " + pesos(l.deducciones())});
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < f.size(); i++) {
            String borde = i < f.size() - 1 ? "border-bottom:1px solid #EFE9E1;" : "";
            b.append("<tr><td style=\"padding:10px 0;").append(borde).append("color:#8B7B6B;\">").append(esc(f.get(i)[0]))
                    .append("</td><td align=\"right\" style=\"padding:10px 0;").append(borde).append("font-weight:bold;\">")
                    .append(esc(f.get(i)[1])).append("</td></tr>");
        }
        return b.toString();
    }

    static String iniciales(String empresa, String color) {
        StringBuilder ini = new StringBuilder();
        for (String p : empresa.trim().split("\\s+")) if (!p.isEmpty() && Character.isLetter(p.charAt(0)) && ini.length() < 2) ini.append(Character.toUpperCase(p.charAt(0)));
        return "<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\"><tr><td align=\"center\" valign=\"middle\" width=\"44\" height=\"44\" "
                + "style=\"width:44px;height:44px;background-color:" + color + ";border-radius:10px;font-family:Helvetica,Arial,sans-serif;"
                + "font-size:17px;font-weight:bold;color:#FFFFFF;\">" + esc(ini.toString()) + "</td></tr></table>";
    }

    private static String texto(Datos d, String empresa, String introduccion, String estado) {
        LiquidacionDTO l = d.liquidacion();
        EmpresaDTO e = d.empresa();
        return "Hola, " + nz(d.primerNombre(), l.nombre()) + "\n\n"
                + introduccion + "\n\n"
                + "NETO A PAGAR: " + pesos(l.neto()) + "\n"
                + "Periodo: " + fecha(d.desde()) + " al " + fecha(d.hasta()) + (d.planta() != null ? " · " + d.planta() : "") + "\n"
                + "Estado: " + estado + "\n"
                + (l.formaPago() == FormaPagoNomina.SALARIO ? "Días pagados: " + l.diasPagados() + " de " + l.diasPeriodo() + "\n" : "")
                + "Días trabajados: " + l.diasTrabajados() + "\n"
                + "Total devengado: " + pesos(l.devengado()) + "\n"
                + "Total deducciones: " + pesos(l.deducciones()) + "\n\n"
                + "Adjuntamos el desprendible en PDF con el detalle día por día.\n\n"
                + "¿Algo no cuadra? Responde este correo" + (e.correo() != null && !e.correo().isBlank() ? " o escríbenos a " + e.correo() : "") + ".\n\n"
                + "Un saludo,\nEquipo de " + empresa + "\n\n--\n"
                + String.join(" · ", partes(nz(e.razonSocial(), empresa), "NIT " + nz(e.nit(), "—"), e.direccion(), e.ciudad()));
    }

    // ─── Formatos ───

    public static String nombreEmpresa(EmpresaDTO e) {
        return nz(e.nombreComercial(), nz(e.razonSocial(), "Nómina"));
    }

    static String pesos(BigDecimal v) {
        long n = v == null ? 0 : v.setScale(0, RoundingMode.HALF_UP).longValue();
        return (n < 0 ? "-$ " : "$ ") + String.format(Locale.ROOT, "%,d", Math.abs(n)).replace(',', '.');
    }

    private static String horas(int minutos) {
        BigDecimal h = BigDecimal.valueOf(minutos).divide(BigDecimal.valueOf(60), 1, RoundingMode.HALF_UP).stripTrailingZeros();
        return h.toPlainString().replace('.', ',');
    }

    static String fecha(LocalDate f) {
        if (f == null) return "—";
        return f.getDayOfMonth() + " de " + f.getMonth().getDisplayName(TextStyle.FULL, ES) + " de " + f.getYear();
    }

    static String color(String hex) {
        return hex != null && hex.matches("#[0-9A-Fa-f]{6}") ? hex.toUpperCase() : "#C0392B";
    }

    /** El color de marca mezclado con blanco al 8 %, para el fondo de la tarjeta. */
    static String tinte(String hex) {
        int r = Integer.parseInt(hex.substring(1, 3), 16), g = Integer.parseInt(hex.substring(3, 5), 16), b = Integer.parseInt(hex.substring(5, 7), 16);
        return String.format("#%02X%02X%02X", Math.round(255 - (255 - r) * 0.08f), Math.round(255 - (255 - g) * 0.08f), Math.round(255 - (255 - b) * 0.08f));
    }

    static List<String> partes(String... p) {
        List<String> l = new ArrayList<>();
        for (String x : p) if (x != null && !x.isBlank()) l.add(x.trim());
        return l;
    }

    static String nz(String s, String def) {
        return s == null || s.isBlank() ? def : s;
    }

    static String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }

    static String leer(String ruta) {
        try (InputStream in = CorreoDesprendible.class.getResourceAsStream(ruta)) {
            if (in == null) throw new IllegalStateException("Falta la plantilla " + ruta);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
