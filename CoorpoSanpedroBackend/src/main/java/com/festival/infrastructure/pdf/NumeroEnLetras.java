package com.festival.infrastructure.pdf;

/** Pesos en letras para documentos: 1090548 → "Un millón noventa mil quinientos cuarenta y ocho pesos M/CTE". */
public final class NumeroEnLetras {

    private static final String[] UNIDADES = {"", "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve",
            "diez", "once", "doce", "trece", "catorce", "quince", "dieciséis", "diecisiete", "dieciocho", "diecinueve",
            "veinte", "veintiuno", "veintidós", "veintitrés", "veinticuatro", "veinticinco", "veintiséis", "veintisiete",
            "veintiocho", "veintinueve"};
    private static final String[] DECENAS = {"", "", "", "treinta", "cuarenta", "cincuenta", "sesenta", "setenta", "ochenta", "noventa"};
    private static final String[] CENTENAS = {"", "ciento", "doscientos", "trescientos", "cuatrocientos", "quinientos",
            "seiscientos", "setecientos", "ochocientos", "novecientos"};

    private NumeroEnLetras() {}

    public static String pesos(long valor) {
        if (valor < 0) return "Menos " + pesos(-valor).toLowerCase();
        String t = valor == 0 ? "cero" : letras(valor);
        // "un millón de pesos" cuando termina en millones exactos
        String sufijo = valor != 0 && valor % 1_000_000 == 0 ? " de pesos M/CTE" : " pesos M/CTE";
        return Character.toUpperCase(t.charAt(0)) + t.substring(1) + sufijo;
    }

    static String letras(long n) {
        if (n >= 1_000_000_000_000L) return letras(n / 1_000_000_000_000L) + " billones" + resto(n % 1_000_000_000_000L);
        if (n >= 1_000_000) {
            long m = n / 1_000_000;
            return (m == 1 ? "un millón" : apocope(letras(m)) + " millones") + resto(n % 1_000_000);
        }
        if (n >= 1000) {
            long m = n / 1000;
            return (m == 1 ? "mil" : apocope(letras(m)) + " mil") + resto(n % 1000);
        }
        return centenas((int) n);
    }

    private static String resto(long n) {
        return n == 0 ? "" : " " + letras(n);
    }

    private static String centenas(int n) {
        if (n == 100) return "cien";
        String c = CENTENAS[n / 100];
        int d = n % 100;
        String r = d < 30 ? UNIDADES[d] : DECENAS[d / 10] + (d % 10 != 0 ? " y " + UNIDADES[d % 10] : "");
        return (c + (c.isEmpty() || r.isEmpty() ? "" : " ") + r).trim();
    }

    /** "uno" → "un" y "veintiuno" → "veintiún" antes de mil o millones. */
    private static String apocope(String s) {
        if (s.endsWith("veintiuno")) return s.substring(0, s.length() - 9) + "veintiún";
        if (s.endsWith("uno")) return s.substring(0, s.length() - 3) + "un";
        return s;
    }
}
