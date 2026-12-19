package com.festival.infrastructure.correo;

import com.festival.application.dto.configuracion.EmpresaDTO;

import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;

import static com.festival.infrastructure.correo.CorreoDesprendible.*;

/** Itinerario semanal del trabajador: a qué planta y turno va cada día, con lo que cambió desde el último aviso. */
public final class CorreoItinerario {

    private static final Locale ES = Locale.forLanguageTag("es-CO");

    public record Datos(EmpresaDTO empresa, boolean hayLogo, String primerNombre, LocalDate lunes, List<Dia> dias) {}

    /**
     * Un día. {@code asignada=false}: está en su planta fija ({@code planta}). {@code quitada=true}: ya no va a
     * {@code planta}; ese día aplica su planta fija ({@code plantaFija}).
     */
    public record Dia(LocalDate fecha, String planta, String direccion, String turno, String horario, String nota,
                      boolean asignada, boolean cambio, boolean quitada, String plantaFija) {}

    private CorreoItinerario() {}

    public static CorreoDesprendible.Mensaje construir(Datos d) {
        EmpresaDTO e = d.empresa();
        String empresa = nombreEmpresa(e);
        String color = color(e.colorPrimario());
        String asunto = "Tu itinerario de la semana del " + d.lunes().getDayOfMonth() + "/" + d.lunes().getMonthValue();
        String nombre = nz(d.primerNombre(), "");
        boolean hayCambios = d.dias().stream().anyMatch(Dia::cambio);
        String intro = "Esta es tu programación de la semana del " + fecha(d.lunes()) + " al " + fecha(d.lunes().plusDays(6)) + "."
                + (hayCambios ? " Marcamos lo que cambió desde el último aviso." : "")
                + " Marca tu asistencia en la planta que te corresponde cada día.";

        StringBuilder html = new StringBuilder("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" "
                + "style=\"font-family:Helvetica,Arial,sans-serif;font-size:14px;color:#2D1B0E;\">");
        StringBuilder texto = new StringBuilder("Hola, ").append(nombre).append("\n\n").append(intro).append("\n\n");
        for (int i = 0; i < d.dias().size(); i++) {
            Dia x = d.dias().get(i);
            String borde = i < d.dias().size() - 1 ? "border-bottom:1px solid #EFE9E1;" : "";
            String dia = diaSemana(x.fecha());
            html.append("<tr><td valign=\"top\" width=\"110\" style=\"padding:12px 0;").append(borde)
                    .append("color:#8B7B6B;font-weight:bold;\">").append(esc(dia)).append("</td><td style=\"padding:12px 0;")
                    .append(borde).append("\">");
            texto.append(dia).append(": ");
            if (x.cambio()) {
                html.append("<span style=\"display:inline-block;padding:2px 8px;margin-bottom:4px;border-radius:20px;background-color:")
                        .append(tinte(color)).append(";color:").append(color).append(";font-size:11px;font-weight:bold;\">Cambió</span><br>");
                texto.append("[Cambió] ");
            }
            if (x.quitada()) {
                html.append("<span style=\"color:#9A8B7C;text-decoration:line-through;\">Ya no vas a ").append(esc(x.planta()))
                        .append("</span><br>");
                texto.append("Ya no vas a ").append(x.planta()).append(". ");
            }
            if (x.asignada()) {
                html.append("<strong>").append(esc(x.planta())).append("</strong>");
                if (x.horario() != null) html.append(" · ").append(esc(nz(x.turno(), "Turno"))).append(" ").append(esc(x.horario()));
                if (x.direccion() != null && !x.direccion().isBlank())
                    html.append("<br><span style=\"color:#8B7B6B;font-size:13px;\">").append(esc(x.direccion())).append("</span>");
                if (x.nota() != null && !x.nota().isBlank())
                    html.append("<br><span style=\"color:#5C4A3A;font-size:13px;\">Nota: ").append(esc(x.nota())).append("</span>");
                texto.append(x.planta());
                if (x.horario() != null) texto.append(" · ").append(nz(x.turno(), "Turno")).append(" ").append(x.horario());
                if (x.direccion() != null && !x.direccion().isBlank()) texto.append(" · ").append(x.direccion());
                if (x.nota() != null && !x.nota().isBlank()) texto.append(" · Nota: ").append(x.nota());
            } else {
                String fija = x.quitada() ? x.plantaFija() : x.planta();
                String linea = fija != null ? "Tu planta de siempre: " + fija : "Sin programación";
                html.append("<span style=\"color:#5C4A3A;\">").append(esc(linea)).append("</span>");
                if (!x.quitada() && x.horario() != null) html.append(" · ").append(esc(x.horario()));
                texto.append(linea);
                if (!x.quitada() && x.horario() != null) texto.append(" · ").append(x.horario());
            }
            html.append("</td></tr>");
            texto.append("\n");
        }
        html.append("</table>");
        texto.append("\n").append(PlantillaAviso.contactoTexto(e)).append("\n\nUn saludo,\nEquipo de ").append(empresa)
                .append("\n\n--\n").append(PlantillaAviso.pie(e));
        String cuerpo = PlantillaAviso.armar(e, d.hayLogo(), asunto,
                "Tu programación de la semana del " + fecha(d.lunes()) + ".", "Itinerario semanal", nombre, intro, html.toString());
        return new CorreoDesprendible.Mensaje(asunto, cuerpo, texto.toString());
    }

    private static String diaSemana(LocalDate f) {
        String n = f.getDayOfWeek().getDisplayName(TextStyle.FULL, ES);
        return Character.toUpperCase(n.charAt(0)) + n.substring(1) + " " + f.getDayOfMonth();
    }
}
