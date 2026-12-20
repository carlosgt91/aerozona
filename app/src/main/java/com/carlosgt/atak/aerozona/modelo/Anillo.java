package com.carlosgt.atak.aerozona.modelo;

import java.util.Arrays;

/** Contorno cerrado. El punto final no se repite. Cálculo plano en grados. */
public final class Anillo {

    public final double[] lat, lon;

    private Anillo(double[] lat, double[] lon) {
        this.lat = lat;
        this.lon = lon;
    }

    /**
     * Quita los vértices no numéricos, los repetidos seguidos y el de cierre. Devuelve null si
     * no quedan tres distintos.
     */
    public static Anillo de(double[] lat, double[] lon) {
        final double[] la = new double[lat.length], lo = new double[lat.length];
        int n = 0;
        for (int i = 0; i < lat.length; i++) {
            if (!valido(lat[i], 90d) || !valido(lon[i], 180d))
                continue;
            if (n > 0 && la[n - 1] == lat[i] && lo[n - 1] == lon[i])
                continue;
            la[n] = lat[i];
            lo[n++] = lon[i];
        }
        while (n > 1 && la[0] == la[n - 1] && lo[0] == lo[n - 1])
            n--;
        if (!tresDistintos(la, lo, n))
            return null;
        return new Anillo(Arrays.copyOf(la, n), Arrays.copyOf(lo, n));
    }

    private static boolean valido(double v, double tope) {
        return Math.abs(v) <= tope; // falso también con NaN
    }

    private static boolean tresDistintos(double[] la, double[] lo, int n) {
        int segundo = -1;
        for (int i = 1; i < n; i++) {
            if (la[i] == la[0] && lo[i] == lo[0])
                continue;
            if (segundo < 0)
                segundo = i;
            else if (la[i] != la[segundo] || lo[i] != lo[segundo])
                return true;
        }
        return false;
    }

    public int vertices() {
        return lat.length;
    }

    /** Área en grados cuadrados; positiva en sentido antihorario. */
    public double area() {
        double suma = 0d;
        for (int i = 0; i < lat.length; i++) {
            final int sig = (i + 1) % lat.length;
            suma += (lon[i] - lon[0]) * (lat[sig] - lat[0])
                    - (lon[sig] - lon[0]) * (lat[i] - lat[0]);
        }
        return suma / 2d;
    }

    /** Cuenta los lados que cruzan el paralelo del punto al este de él. */
    public boolean contiene(double la, double lo) {
        int cruces = 0;
        for (int i = 0; i < lat.length; i++) {
            final int sig = (i + 1) % lat.length;
            // Intervalo semiabierto: un vértice a la altura del punto cuenta en un solo lado.
            final boolean sube = lat[i] <= la && la < lat[sig];
            final boolean baja = lat[sig] <= la && la < lat[i];
            if (!sube && !baja)
                continue;
            final double avance = (la - lat[i]) / (lat[sig] - lat[i]);
            if (lo < lon[i] + avance * (lon[sig] - lon[i]))
                cruces++;
        }
        return cruces % 2 == 1;
    }

    /** Centroide por área, o la media de los vértices si el área es nula. {lat, lon}. */
    public double[] centro() {
        final double area = area();
        double y = 0d, x = 0d;
        if (Math.abs(area) < 1e-14) {
            for (int i = 0; i < lat.length; i++) {
                y += lat[i];
                x += lon[i];
            }
            return new double[] { y / lat.length, x / lat.length };
        }
        for (int i = 0; i < lat.length; i++) {
            final int sig = (i + 1) % lat.length;
            final double ya = lat[i] - lat[0], xa = lon[i] - lon[0];
            final double yb = lat[sig] - lat[0], xb = lon[sig] - lon[0];
            final double peso = xa * yb - xb * ya;
            y += (ya + yb) * peso;
            x += (xa + xb) * peso;
        }
        return new double[] { lat[0] + y / (6d * area), lon[0] + x / (6d * area) };
    }
}
