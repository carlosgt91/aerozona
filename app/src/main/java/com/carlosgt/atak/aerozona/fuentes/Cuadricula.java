package com.carlosgt.atak.aerozona.fuentes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Cuadrícula fija de 0,25° con la que se piden y se guardan las zonas UAS. */
public final class Cuadricula {

    static final double LADO = 0.25d;
    /** España con Canarias y un margen: fuera no se pide nada. */
    private static final double SUR = 27d, OESTE = -18.75d, NORTE = 44.5d, ESTE = 5d;

    /** Esquina suroeste, en lados desde el ecuador y Greenwich. */
    final int fila, columna;

    Cuadricula(int fila, int columna) {
        this.fila = fila;
        this.columna = columna;
    }

    double sur() {
        return fila * LADO;
    }

    double oeste() {
        return columna * LADO;
    }

    /** Si el punto cae en esta cuadrícula. */
    public boolean contiene(double lat, double lon) {
        return lat >= sur() && lat < sur() + LADO && lon >= oeste() && lon < oeste() + LADO;
    }

    String clave() {
        return String.format(Locale.ROOT, "%.2f_%.2f", sur(), oeste());
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Cuadricula && ((Cuadricula) o).fila == fila
                && ((Cuadricula) o).columna == columna;
    }

    @Override
    public int hashCode() {
        return fila * 1000 + columna;
    }

    /**
     * Las que tocan la caja, de la más cercana al punto a la más lejana, hasta {@code max}. El
     * punto es el centro del mapa, que no siempre es el de la caja.
     */
    public static List<Cuadricula> para(Caja caja, double lat, double lon, int max) {
        final double s = Math.max(caja.sur, SUR), n = Math.min(caja.norte, NORTE);
        final double o = Math.max(caja.oeste, OESTE), e = Math.min(caja.este, ESTE);
        final List<Cuadricula> todas = new ArrayList<>();
        if (s >= n || o >= e)
            return todas;
        for (int f = (int) Math.floor(s / LADO); f * LADO < n; f++)
            for (int c = (int) Math.floor(o / LADO); c * LADO < e; c++)
                todas.add(new Cuadricula(f, c));
        final double cf = lat / LADO - 0.5d;
        final double cc = lon / LADO - 0.5d;
        Collections.sort(todas, (a, b) -> Double.compare(
                Math.hypot(a.fila - cf, a.columna - cc), Math.hypot(b.fila - cf, b.columna - cc)));
        return todas.size() <= max ? todas : new ArrayList<>(todas.subList(0, max));
    }
}
