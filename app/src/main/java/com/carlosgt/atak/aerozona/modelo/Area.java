package com.carlosgt.atak.aerozona.modelo;

/** El área de un plan: un círculo o un polígono. Trabaja en metros alrededor de su centro. */
public final class Area {

    private static final int LADOS_DEL_CIRCULO = 72;

    /** Radio en metros; 0 si es un polígono. */
    public final double radio;
    /** Null si es un círculo. */
    public final Anillo poligono;
    public final double sur, oeste, norte, este;

    private final double lat0, lon0;
    /** Metros por grado en el centro. */
    private final double kLat, kLon;

    private Area(Anillo poligono, double lat, double lon, double radio) {
        this.poligono = poligono;
        this.radio = radio;
        lat0 = lat;
        lon0 = lon;
        kLat = metrosPorGradoLat(lat);
        kLon = metrosPorGradoLon(lat);
        if (poligono == null) {
            sur = lat - radio / kLat;
            norte = lat + radio / kLat;
            oeste = lon - radio / kLon;
            este = lon + radio / kLon;
        } else {
            double s = 90, n = -90, o = 180, e = -180;
            for (int i = 0; i < poligono.vertices(); i++) {
                s = Math.min(s, poligono.lat[i]);
                n = Math.max(n, poligono.lat[i]);
                o = Math.min(o, poligono.lon[i]);
                e = Math.max(e, poligono.lon[i]);
            }
            sur = s;
            norte = n;
            oeste = o;
            este = e;
        }
    }

    public static Area circulo(double lat, double lon, double radio) {
        return new Area(null, lat, lon, radio);
    }

    public static Area poligono(Anillo a) {
        final double[] c = a.centro();
        return new Area(a, c[0], c[1], 0d);
    }

    // Elipsoide WGS 84.
    private static double metrosPorGradoLat(double lat) {
        final double f = Math.toRadians(lat);
        return 111_132.92d - 559.82d * Math.cos(2 * f) + 1.175d * Math.cos(4 * f);
    }

    private static double metrosPorGradoLon(double lat) {
        final double f = Math.toRadians(lat);
        return Math.max(1d, 111_412.84d * Math.cos(f) - 93.5d * Math.cos(3 * f)
                + 0.118d * Math.cos(5 * f));
    }

    /** Tamaño de su rectángulo, en metros. */
    public double ancho() {
        return (este - oeste) * kLon;
    }

    public double alto() {
        return (norte - sur) * kLat;
    }

    public double km2() {
        return poligono == null ? Math.PI * radio * radio / 1e6
                : Math.abs(poligono.area()) * kLat * kLon / 1e6;
    }

    public boolean contiene(double lat, double lon) {
        return toca(lat, lon, 0d);
    }

    /** Si el punto está dentro o a {@code margen} metros o menos del borde. */
    public boolean toca(double lat, double lon, double margen) {
        final double y = (lat - lat0) * kLat, x = (lon - lon0) * kLon;
        if (poligono == null)
            return Math.hypot(x, y) <= radio + margen;
        // Cuenta vueltas y no cruces: en un trazo que se cruza a sí mismo, lo que queda rodeado
        // dos veces también es área. Dejarlo fuera haría bajar la cota máxima.
        int vueltas = 0;
        final int n = poligono.vertices();
        for (int i = 0; i < n; i++) {
            final int sig = (i + 1) % n;
            final double ya = (poligono.lat[i] - lat0) * kLat, xa = (poligono.lon[i] - lon0) * kLon;
            final double yb = (poligono.lat[sig] - lat0) * kLat;
            final double xb = (poligono.lon[sig] - lon0) * kLon;
            if (distancia(x, y, xa, ya, xb, yb) <= margen)
                return true;
            final double lado = (xb - xa) * (y - ya) - (x - xa) * (yb - ya);
            if (ya <= y && yb > y && lado > 0)
                vueltas++;
            else if (ya > y && yb <= y && lado < 0)
                vueltas--;
        }
        return vueltas != 0;
    }

    private static double distancia(double x, double y, double xa, double ya, double xb,
            double yb) {
        final double dx = xb - xa, dy = yb - ya, largo = dx * dx + dy * dy;
        final double t = largo == 0d ? 0d
                : Math.max(0d, Math.min(1d, ((x - xa) * dx + (y - ya) * dy) / largo));
        return Math.hypot(x - xa - t * dx, y - ya - t * dy);
    }

    /** Su borde: el polígono, o el círculo con 72 lados. */
    public Anillo contorno() {
        if (poligono != null)
            return poligono;
        final double[] lat = new double[LADOS_DEL_CIRCULO], lon = new double[LADOS_DEL_CIRCULO];
        for (int i = 0; i < LADOS_DEL_CIRCULO; i++) {
            final double a = 2d * Math.PI * i / LADOS_DEL_CIRCULO;
            lat[i] = lat0 + radio * Math.cos(a) / kLat;
            lon[i] = lon0 + radio * Math.sin(a) / kLon;
        }
        return Anillo.de(lat, lon);
    }
}
