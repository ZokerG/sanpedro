package com.festival.application.service.nomina.calculo;

/**
 * Minutos trabajados por tipo: ordinarios o extra; diurnos o nocturnos; día normal o dominical/festivo.
 */
public record Minutos(int ordDiu, int ordNoc, int ordDomDiu, int ordDomNoc,
                      int extDiu, int extNoc, int extDomDiu, int extDomNoc) {

    public static final Minutos CERO = new Minutos(0, 0, 0, 0, 0, 0, 0, 0);

    public int ordinarios() { return ordDiu + ordNoc + ordDomDiu + ordDomNoc; }
    public int extra() { return extDiu + extNoc + extDomDiu + extDomNoc; }
    public int total() { return ordinarios() + extra(); }

    public Minutos mas(Minutos o) {
        return new Minutos(ordDiu + o.ordDiu, ordNoc + o.ordNoc, ordDomDiu + o.ordDomDiu, ordDomNoc + o.ordDomNoc,
                extDiu + o.extDiu, extNoc + o.extNoc, extDomDiu + o.extDomDiu, extDomNoc + o.extDomNoc);
    }
}
