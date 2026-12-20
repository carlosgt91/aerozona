package com.carlosgt.atak.aerozona.terreno;

import com.carlosgt.atak.aerozona.modelo.Area;

import java.util.Arrays;

/**
 * El terreno de un área en celdas, con la cota del centro de cada una sobre el nivel medio del
 * mar. La fila 0 es la del norte.
 */
public final class Malla {

    private static final double CELDA = 10d;
    private static final int MINIMO = 2, MAXIMO = 512;
    /** Por encima de esto la malla es más gruesa que el propio terreno y se saltaría cumbres. */
    private static final double CELDA_MAXIMA = 30d;

    public final Area area;
    public final int filas, columnas;
    /** NaN, sin dato. */
    private final double[] cotas;
    private final boolean[] dentro;
    /** Celdas del área y, de ellas, las que no tienen dato. */
    private final int total;
    private int sinDato;

    public Malla(Area area) {
        this.area = area;
        filas = celdas(area.alto());
        columnas = celdas(area.ancho());
        cotas = new double[filas * columnas];
        Arrays.fill(cotas, Double.NaN);
        dentro = new boolean[cotas.length];
        // Cuenta la celda que toque el área, aunque su centro quede fuera.
        final double margen =
                Math.hypot(area.alto() / filas, area.ancho() / columnas) / 2d;
        int n = 0;
        for (int i = 0; i < cotas.length; i++) {
            dentro[i] = area.toca(lat(i), lon(i), margen);
            if (dentro[i])
                n++;
        }
        total = n;
        sinDato = n;
    }

    private static int celdas(double metros) {
        return (int) Math.max(MINIMO, Math.min(MAXIMO, Math.ceil(metros / CELDA)));
    }

    /** Si el área es tan grande que las celdas no recogerían todo el detalle. */
    public static boolean cabe(Area a) {
        return Math.max(a.alto(), a.ancho()) <= CELDA_MAXIMA * MAXIMO;
    }

    private double lat(int celda) {
        return area.norte - (celda / columnas + 0.5d) * (area.norte - area.sur) / filas;
    }

    private double lon(int celda) {
        return area.oeste + (celda % columnas + 0.5d) * (area.este - area.oeste) / columnas;
    }

    public int total() {
        return total;
    }

    /** Los centros de las celdas del área: {latitudes, longitudes}. */
    public double[][] centros() {
        final double[][] c = new double[2][total];
        int n = 0;
        for (int i = 0; i < dentro.length; i++)
            if (dentro[i]) {
                c[0][n] = lat(i);
                c[1][n++] = lon(i);
            }
        return c;
    }

    /** @param valores las cotas, en el orden de {@link #centros()} */
    public void rellenar(double[] valores) {
        int n = 0;
        sinDato = 0;
        for (int i = 0; i < dentro.length; i++)
            if (dentro[i]) {
                cotas[i] = valores[n++];
                if (Double.isNaN(cotas[i]))
                    sinDato++;
            }
    }

    /** NaN si ninguna celda tiene dato. */
    public double cotaMaxima() {
        double m = Double.NaN;
        for (double c : cotas)
            if (!Double.isNaN(c) && !(c <= m))
                m = c;
        return m;
    }

    /** Entero y hacia arriba: si falta algo, nunca es 0; si hay algo, nunca es 100. */
    public int porcentajeSinDato() {
        return porcentaje(sinDato, total);
    }

    static int porcentaje(int parte, int total) {
        if (parte == 0)
            return 0;
        if (parte == total)
            return 100;
        return (int) Math.min(99, Math.ceil(100d * parte / total));
    }

    /** Un color por celda; transparente fuera del área y donde no hay dato. */
    public int[] colores(double operable, int encima, int debajo) {
        final int[] c = new int[cotas.length];
        for (int i = 0; i < c.length; i++)
            if (!Double.isNaN(cotas[i]))
                c[i] = porEncima(cotas[i], operable) ? encima : debajo;
        return c;
    }

    /** El terreno que llega justo a la cota operable ya cuenta como por encima. */
    public static boolean porEncima(double cota, double operable) {
        return cota >= operable - 1e-6;
    }
}
