package com.carlosgt.atak.aerozona.modelo;

import java.util.Locale;

/** El último METAR de un aeródromo y su TAF. NaN y vacío significan «no informado», nunca cero. */
public final class Boletin {

    public final String oaci;
    public final double lat, lon;

    public String nombre = "", metar = "", taf = "";
    /** VFR, MVFR, IFR o LIFR, como la publica la fuente. */
    public String categoria = "";
    public long observado;
    public double temperatura = Double.NaN, rocio = Double.NaN, presion = Double.NaN;
    public double viento = Double.NaN, velocidad = Double.NaN, racha = Double.NaN;
    public boolean vientoVariable, visibilidadOMas, tafNoDisponible;
    public double visibilidadKm = Double.NaN, techoPies = Double.NaN;

    public Boletin(String oaci, double lat, double lon) {
        this.oaci = oaci;
        this.lat = lat;
        this.lon = lon;
    }

    public String grupo() {
        switch (categoria) {
            case "VFR":
            case "MVFR":
            case "IFR":
            case "LIFR":
                return "metar:" + categoria;
            default:
                return "metar:?";
        }
    }

    public String textoViento() {
        if (Double.isNaN(velocidad))
            return "no informado";
        if (velocidad == 0d && !(racha > 0d))
            return "calma";
        final String direccion = vientoVariable ? "variable"
                : Double.isNaN(viento) ? "dirección no informada"
                        : String.format(Locale.ROOT, "%03.0f°", viento);
        return direccion + String.format(Locale.ROOT, ", %.0f kt", velocidad)
                + (racha > 0d ? String.format(Locale.ROOT, ", rachas de %.0f kt", racha) : "");
    }

    public String textoVisibilidad() {
        if (Double.isNaN(visibilidadKm))
            return "no informada";
        if (visibilidadOMas && visibilidadKm >= 9.5d)
            return "≥ 10 km";
        final String km = String.format(new Locale("es", "ES"),
                visibilidadKm < 9.5d ? "%.1f km" : "%.0f km", visibilidadKm);
        return visibilidadOMas ? "≥ " + km : km;
    }

    public String textoTecho() {
        return Double.isNaN(techoPies) ? "sin techo informado"
                : String.format(Locale.ROOT, "%.0f ft", techoPies);
    }

    /** El TAF con un grupo de cambio por línea. «PROBnn TEMPO» va junto. */
    public static String tafPorLineas(String taf) {
        return taf.trim().replaceAll(
                "\\s+(?=FM\\d{6}|BECMG\\b|PROB\\d{2}\\b|(?<!PROB\\d{2}\\s)TEMPO\\b)", "\n  ");
    }
}
