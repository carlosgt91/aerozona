package com.carlosgt.atak.aerozona.mapa;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * El número de la barra de escala de ATAK, leído de su propio texto: así el umbral se compara con
 * lo mismo que ve el usuario, en su unidad.
 */
public final class Escala {

    /** Umbral que no limita. */
    public static final int SIEMPRE = 0;
    /** Las opciones que se ofrecen, en la unidad grande del usuario. Sin el 2 (Carlos, 18-12). */
    public static final int[] UMBRALES = { 1, 5, 10, 25, 50, 100, SIEMPRE };
    /** Obstáculos y tendidos: con el 2, que es su valor de partida (§8.4). */
    public static final int[] UMBRALES_CON_DOS = { 1, 2, 5, 10, 25, 50, 100, SIEMPRE };
    /** Sin este margen, la capa parpadea al pararse justo en el límite. */
    private static final double MARGEN = 1.02d;
    private static final Pattern TEXTO =
            Pattern.compile("([0-9][0-9.,\\s]*)\\s*([\\p{L}]+)");

    /** En la unidad grande: km, mi o NM. */
    public final double valor;
    public final String unidad;

    private Escala(double valor, String unidad) {
        this.valor = valor;
        this.unidad = unidad;
    }

    /** «12,5 km», «800 m», «3 mi», «1.200 ft», «2 NM». Null si no se entiende. */
    public static Escala leer(String texto) {
        final Matcher m = TEXTO.matcher(texto == null ? "" : texto);
        if (!m.find())
            return null;
        final double v = numero(m.group(1));
        if (!(v > 0))
            return null;
        switch (m.group(2).toLowerCase(Locale.ROOT)) {
            case "km":
                return new Escala(v, "km");
            case "m":
                return new Escala(v / 1000d, "km");
            case "mi":
                return new Escala(v, "mi");
            case "ft":
                return new Escala(v / 5280d, "mi");
            case "yd":
            case "yds":
                return new Escala(v / 1760d, "mi");
            case "nm":
                return new Escala(v, "NM");
            default:
                return null;
        }
    }

    public static Escala deMetros(double metros) {
        return new Escala(metros / 1000d, "km");
    }

    /** Con punto o coma. Si solo hay uno y le siguen tres cifras, separa millares. */
    private static double numero(String s) {
        String t = s.replaceAll("\\s", "");
        final int ultimo = Math.max(t.lastIndexOf('.'), t.lastIndexOf(','));
        if (ultimo >= 0) {
            final boolean millares = t.length() - ultimo - 1 == 3 && !t.startsWith("0");
            final String entera = t.substring(0, ultimo).replaceAll("[.,]", "");
            t = entera + (millares ? "" : ".") + t.substring(ultimo + 1);
        }
        try {
            return Double.parseDouble(t);
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    public double km() {
        return "mi".equals(unidad) ? valor * 1.609344d
                : "NM".equals(unidad) ? valor * 1.852d : valor;
    }

    /** @param visible si la capa ya se ve: entonces aguanta un poco más */
    public boolean dentro(double umbral, boolean visible) {
        return umbral == SIEMPRE || valor <= (visible ? umbral * MARGEN : umbral);
    }
}
