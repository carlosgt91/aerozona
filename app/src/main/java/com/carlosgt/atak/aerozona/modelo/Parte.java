package com.carlosgt.atak.aerozona.modelo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Un contorno exterior y sus huecos. */
public final class Parte {

    public final Anillo exterior;
    public final List<Anillo> huecos;

    public Parte(Anillo exterior, List<Anillo> huecos) {
        this.exterior = exterior;
        this.huecos = Collections.unmodifiableList(new ArrayList<>(huecos));
    }

    public boolean contiene(double lat, double lon) {
        if (!exterior.contiene(lat, lon))
            return false;
        for (Anillo h : huecos)
            if (h.contiene(lat, lon))
                return false;
        return true;
    }

    /**
     * Los anillos de ArcGIS, {longitud, latitud} por vértice. El primero válido fija el sentido
     * de giro de los contornos: otro con el mismo sentido abre una parte y uno contrario es un
     * hueco de la última.
     */
    public static List<Parte> deArcGis(List<?> anillos) {
        final List<Parte> partes = new ArrayList<>();
        if (anillos == null)
            return partes;
        Anillo exterior = null;
        List<Anillo> huecos = new ArrayList<>();
        double sentido = 0d;
        for (Object o : anillos) {
            final Anillo a = o instanceof List ? anillo((List<?>) o) : null;
            if (a == null)
                continue;
            final double giro = Math.signum(a.area());
            if (exterior == null) {
                exterior = a;
                sentido = giro;
            } else if (giro == sentido) {
                partes.add(new Parte(exterior, huecos));
                exterior = a;
                huecos = new ArrayList<>();
            } else {
                huecos.add(a);
            }
        }
        if (exterior != null)
            partes.add(new Parte(exterior, huecos));
        return partes;
    }

    private static Anillo anillo(List<?> vertices) {
        final double[] lat = new double[vertices.size()], lon = new double[vertices.size()];
        for (int i = 0; i < lat.length; i++) {
            final Object v = vertices.get(i);
            final List<?> par = v instanceof List ? (List<?>) v : null;
            lon[i] = par != null && par.size() > 1 ? grados(par.get(0)) : Double.NaN;
            lat[i] = par != null && par.size() > 1 ? grados(par.get(1)) : Double.NaN;
        }
        return Anillo.de(lat, lon);
    }

    private static double grados(Object o) {
        return o instanceof Number ? ((Number) o).doubleValue() : Double.NaN;
    }
}
