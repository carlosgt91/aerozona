package com.carlosgt.atak.aerozona.modelo;

import java.util.Locale;

/** Pequeñas ayudas para montar los textos que ve el usuario. */
public final class Textos {

    private Textos() {
    }

    public static String numero(double v) {
        return v == Math.rint(v) ? Long.toString((long) v) : String.format(Locale.ROOT, "%.1f", v);
    }

    public static String unir(String a, String b) {
        if (a.isEmpty() || b.isEmpty())
            return a + b;
        return a + " · " + b;
    }

    /** Añade «rótulo: valor» en su línea, solo si hay valor. */
    public static void linea(StringBuilder b, String rotulo, String valor) {
        if (valor != null && !valor.isEmpty())
            b.append(rotulo).append(": ").append(valor).append('\n');
    }
}
