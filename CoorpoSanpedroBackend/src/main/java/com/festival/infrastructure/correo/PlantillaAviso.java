package com.festival.infrastructure.correo;

import com.festival.application.dto.configuracion.EmpresaDTO;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.festival.infrastructure.correo.CorreoDesprendible.*;

/**
 * Plantilla común de los avisos al trabajador (bienvenida, itinerario), con la misma línea gráfica del desprendible.
 * {@code contenidoHtml} ya viene escapado por quien lo arma.
 */
public final class PlantillaAviso {

    private static final String PLANTILLA = leer("/correo/aviso.html");

    private PlantillaAviso() {}

    public static String armar(EmpresaDTO e, boolean hayLogo, String asunto, String preencabezado, String etiqueta,
                               String nombre, String introduccion, String contenidoHtml) {
        String empresa = nombreEmpresa(e);
        String color = color(e.colorPrimario());
        Map<String, String> v = new LinkedHashMap<>();
        v.put("asunto", esc(asunto));
        v.put("preencabezado", esc(preencabezado));
        v.put("color", color);
        v.put("logo", hayLogo
                ? "<img src=\"cid:" + CID_LOGO + "\" alt=\"" + esc(empresa) + "\" height=\"44\" style=\"display:block;height:44px;width:auto;max-width:200px;border:0;outline:none;\">"
                : iniciales(empresa, color));
        v.put("empresa", esc(empresa));
        v.put("nit", esc(nz(e.nit(), "—")));
        v.put("etiqueta", esc(etiqueta));
        v.put("nombre", esc(nombre));
        v.put("introduccion", esc(introduccion));
        v.put("contenido", contenidoHtml);
        v.put("contacto", contacto(e, color));
        v.put("firma", esc("Equipo de " + empresa));
        v.put("pie", esc(pie(e)));
        String html = PLANTILLA;
        for (var x : v.entrySet()) html = html.replace("{{" + x.getKey() + "}}", x.getValue());
        return html;
    }

    /** Filas etiqueta/valor (se omiten las de valor vacío). */
    public static String filas(List<String[]> filas, String color) {
        List<String[]> f = filas.stream().filter(x -> x[1] != null && !x[1].isBlank()).toList();
        StringBuilder b = new StringBuilder("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" "
                + "style=\"font-family:Helvetica,Arial,sans-serif;font-size:14px;color:#2D1B0E;background-color:" + tinte(color)
                + ";border-radius:12px;\">");
        for (int i = 0; i < f.size(); i++) {
            String borde = i < f.size() - 1 ? "border-bottom:1px solid #EFE9E1;" : "";
            b.append("<tr><td style=\"padding:12px 18px;").append(borde).append("color:#8B7B6B;\">").append(esc(f.get(i)[0]))
                    .append("</td><td align=\"right\" style=\"padding:12px 18px;").append(borde).append("font-weight:bold;\">")
                    .append(esc(f.get(i)[1])).append("</td></tr>");
        }
        return b.append("</table>").toString();
    }

    static String contacto(EmpresaDTO e, String color) {
        return e.correo() != null && !e.correo().isBlank()
                ? "Responde este correo o escríbenos a <a href=\"mailto:" + esc(e.correo()) + "\" style=\"color:" + color
                        + ";font-weight:bold;text-decoration:none;\">" + esc(e.correo()) + "</a>"
                        + (e.telefono() != null && !e.telefono().isBlank() ? " o llámanos al " + esc(e.telefono()) : "") + "."
                : "Responde este correo o habla con el área administrativa.";
    }

    static String contactoTexto(EmpresaDTO e) {
        return "¿Tienes dudas? Responde este correo" + (e.correo() != null && !e.correo().isBlank() ? " o escríbenos a " + e.correo() : "") + ".";
    }

    static String pie(EmpresaDTO e) {
        String empresa = nombreEmpresa(e);
        return String.join(" · ", partes(nz(e.razonSocial(), empresa), "NIT " + nz(e.nit(), "—"), e.direccion(), e.ciudad()));
    }
}
