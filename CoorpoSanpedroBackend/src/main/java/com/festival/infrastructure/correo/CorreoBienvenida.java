package com.festival.infrastructure.correo;

import com.festival.application.dto.configuracion.EmpresaDTO;

import java.util.ArrayList;
import java.util.List;

import static com.festival.infrastructure.correo.CorreoDesprendible.*;

/** Correo de bienvenida al dar de alta a un trabajador. */
public final class CorreoBienvenida {

    /** {@code turno}: p. ej. "Mañana · 06:00–14:00"; null si no tiene. */
    public record Datos(EmpresaDTO empresa, boolean hayLogo, String primerNombre, String cargo, String planta,
                        String direccionPlanta, String turno) {}

    private CorreoBienvenida() {}

    public static CorreoDesprendible.Mensaje construir(Datos d) {
        EmpresaDTO e = d.empresa();
        String empresa = nombreEmpresa(e);
        String asunto = "Bienvenido(a) a " + empresa;
        String nombre = nz(d.primerNombre(), "");
        String intro = "Ya haces parte del equipo de " + empresa + ". Aquí tienes los datos con los que empiezas; "
                + "cuando te programemos en otra planta te llegará tu itinerario por este medio.";
        List<String[]> f = new ArrayList<>();
        f.add(new String[]{"Cargo", d.cargo()});
        f.add(new String[]{"Planta", d.planta()});
        f.add(new String[]{"Dirección", d.direccionPlanta()});
        f.add(new String[]{"Turno", d.turno()});
        String html = PlantillaAviso.armar(e, d.hayLogo(), asunto, "Tus datos de ingreso a " + empresa + ".",
                "Bienvenida", nombre, intro, PlantillaAviso.filas(f, color(e.colorPrimario())));
        StringBuilder t = new StringBuilder("Hola, ").append(nombre).append("\n\n").append(intro).append("\n\n");
        for (String[] x : f) if (x[1] != null && !x[1].isBlank()) t.append(x[0]).append(": ").append(x[1]).append("\n");
        t.append("\n").append(PlantillaAviso.contactoTexto(e)).append("\n\nUn saludo,\nEquipo de ").append(empresa)
                .append("\n\n--\n").append(PlantillaAviso.pie(e));
        return new CorreoDesprendible.Mensaje(asunto, html, t.toString());
    }
}
