package com.carlosgt.atak.aerozona.modelo;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Límite vertical de una zona. Conserva el valor tal como se publica y ofrece su
 * equivalente en pies solo para comparar.
 */
public final class Limite {

    public enum Referencia {
        AUSENTE, SUPERFICIE, AGL, AMSL, NIVEL_DE_VUELO
    }

    public static final double METROS_POR_PIE = 0.3048d;
    public static final Limite AUSENTE = new Limite(Referencia.AUSENTE, 0d, false, "");

    private static final Pattern NIVEL = Pattern.compile("^FL\\s*(\\d{1,3})\\b.*");
    private static final Pattern ALTURA = Pattern.compile(
            "^(\\d+(?:[.,]\\d+)?)\\s*(FT|M)\\b\\s*(AGL|AMSL|MSL|ALT)?.*");

    public final Referencia referencia;
    /** En metros, pies o centenares de pies (nivel de vuelo), según se publique. */
    public final double valor;
    public final boolean enMetros;
    /** El texto original, o vacío si la fuente da los datos por separado. */
    public final String publicado;
    /** La unidad o la referencia no son las conocidas: vale para mostrarlo, no para descartar. */
    public final boolean dudoso;

    private Limite(Referencia referencia, double valor, boolean enMetros, String publicado) {
        this(referencia, valor, enMetros, publicado, false);
    }

    private Limite(Referencia referencia, double valor, boolean enMetros, String publicado,
            boolean dudoso) {
        this.referencia = referencia;
        this.valor = valor;
        this.enMetros = enMetros;
        this.publicado = publicado;
        this.dudoso = dudoso;
    }

    /** Valor, unidad (M o FT) y referencia (AGL o AMSL) por separado, como en las zonas UAS. */
    public static Limite de(double valor, String unidad, String referencia) {
        if (Double.isNaN(valor))
            return AUSENTE;
        final boolean metros = !"FT".equalsIgnoreCase(unidad);
        final boolean amsl =
                "AMSL".equalsIgnoreCase(referencia) || "MSL".equalsIgnoreCase(referencia);
        final boolean dudoso = !(amsl || "AGL".equalsIgnoreCase(referencia))
                || (metros && !"M".equalsIgnoreCase(unidad));
        return new Limite(amsl ? Referencia.AMSL
                : valor == 0d ? Referencia.SUPERFICIE : Referencia.AGL, valor, metros, "", dudoso);
    }

    /**
     * Texto de un NOTAM o del AIP: «SFC», «00120M AGL», «3500ft AMSL», «4000ft ALT», «FL100»,
     * «UNL». Con dos límites («1000ft AGL ; 1650 ft AMSL») cuenta el primero y se muestran los
     * dos. Sin referencia se entiende sobre el nivel del mar. Lo que no se entiende queda como
     * ausente, pero se conserva para mostrarlo.
     */
    public static Limite leer(String texto) {
        final String original = texto == null ? "" : texto.trim();
        final String t = original.toUpperCase(Locale.ROOT);
        if (t.isEmpty())
            return AUSENTE;
        if (t.startsWith("SFC") || t.startsWith("GND"))
            return new Limite(Referencia.SUPERFICIE, 0d, false, original);
        final Matcher nivel = NIVEL.matcher(t);
        if (nivel.matches())
            return new Limite(Referencia.NIVEL_DE_VUELO, Integer.parseInt(nivel.group(1)), false,
                    original);
        final Matcher altura = ALTURA.matcher(t);
        if (!altura.matches())
            return new Limite(Referencia.AUSENTE, 0d, false, original);
        final double valor = Double.parseDouble(altura.group(1).replace(',', '.'));
        return new Limite("AGL".equals(altura.group(3)) ? Referencia.AGL : Referencia.AMSL, valor,
                "M".equals(altura.group(2)), original);
    }

    public boolean presente() {
        return referencia != Referencia.AUSENTE;
    }

    public boolean sobreElTerreno() {
        return referencia == Referencia.AGL || referencia == Referencia.SUPERFICIE;
    }

    /** Solo para comparar. Cero si es la superficie; NaN si no se publica. */
    public double pies() {
        switch (referencia) {
            case AUSENTE:
                return Double.NaN;
            case SUPERFICIE:
                return 0d;
            case NIVEL_DE_VUELO:
                return valor * 100d;
            default:
                return enMetros ? valor / METROS_POR_PIE : valor;
        }
    }

    public double metros() {
        return enMetros ? valor : pies() * METROS_POR_PIE;
    }

    /** En la unidad publicada. {@code siFalta} es lo que se dice cuando no hay dato. */
    public String texto(String siFalta) {
        // Como lo publica ENAIRE: «SFC», no «Superficie» (Carlos, 18-12-2026).
        if (referencia == Referencia.SUPERFICIE)
            return publicado.isEmpty() ? "SFC" : publicado;
        if (referencia == Referencia.NIVEL_DE_VUELO)
            return String.format(Locale.ROOT, "FL%03.0f (%.0f ft)", valor, pies());
        if (!publicado.isEmpty() && !"UNL".equalsIgnoreCase(publicado))
            return publicado;
        if (referencia == Referencia.AUSENTE)
            return siFalta;
        return Textos.numero(valor) + (enMetros ? " m " : " ft ")
                + (referencia == Referencia.AGL ? "AGL" : "AMSL");
    }

    /**
     * Para el selector de ATAK: en la unidad que se pida, sin cotas negativas. El nivel de vuelo
     * se queda como nivel de vuelo.
     *
     * @param siFalta lo que se dice si no se publica
     */
    public String corto(boolean metros, String siFalta) {
        switch (referencia) {
            case AUSENTE:
                return siFalta;
            case SUPERFICIE:
                return "SFC";
            case NIVEL_DE_VUELO:
                return String.format(Locale.ROOT, "FL%03.0f", valor);
            default:
                final double v = metros ? metros() : pies();
                if (v <= 0d && referencia == Referencia.AGL)
                    return "SFC";
                return Math.round(Math.max(0d, v)) + (metros ? " m " : " ft ")
                        + (referencia == Referencia.AGL ? "AGL" : "AMSL");
        }
    }
}
