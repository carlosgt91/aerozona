package com.carlosgt.atak.aerozona.modelo;

/** Un tendido eléctrico: un vértice por apoyo. */
public final class Tendido {

    public final String id;
    /** 1, menos de 100 kV; 2, de 100 a 150; 3, 220; 4, 400; 0, sin publicar. */
    public final int tension;
    public final double[] lat, lon;

    public Tendido(String id, int tension, double[] lat, double[] lon) {
        this.id = id;
        this.tension = tension;
        this.lat = lat;
        this.lon = lon;
    }

    public String grupo() {
        return "tendido:" + tension;
    }

    public boolean toca(double sur, double oeste, double norte, double este) {
        double s = 90, n = -90, o = 180, e = -180;
        for (int i = 0; i < lat.length; i++) {
            s = Math.min(s, lat[i]);
            n = Math.max(n, lat[i]);
            o = Math.min(o, lon[i]);
            e = Math.max(e, lon[i]);
        }
        return s <= norte && n >= sur && o <= este && e >= oeste;
    }
}
