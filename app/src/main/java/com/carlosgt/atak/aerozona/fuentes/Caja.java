package com.carlosgt.atak.aerozona.fuentes;

/** Rectángulo en grados. */
public final class Caja {

    private static final double METROS_POR_GRADO = 111_320d;

    public final double sur, oeste, norte, este;

    public Caja(double sur, double oeste, double norte, double este) {
        this.sur = sur;
        this.oeste = oeste;
        this.norte = norte;
        this.este = este;
    }

    /** La que contiene el círculo de ese radio en metros. Girar el mapa no la cambia. */
    public static Caja alrededor(double lat, double lon, double radio) {
        final double dy = Math.min(90d, radio / METROS_POR_GRADO);
        final double dx = Math.min(180d,
                dy / Math.max(0.01d, Math.cos(Math.toRadians(lat))));
        return new Caja(Math.max(-90d, lat - dy), Math.max(-180d, lon - dx),
                Math.min(90d, lat + dy), Math.min(180d, lon + dx));
    }

    /** Crece por cada lado una fracción de su tamaño, y como mínimo {@code minimo} grados. */
    public Caja ampliada(double fraccion, double minimo) {
        final double dy = Math.max((norte - sur) * fraccion, minimo);
        final double dx = Math.max((este - oeste) * fraccion, minimo);
        return new Caja(Math.max(-90d, sur - dy), Math.max(-180d, oeste - dx),
                Math.min(90d, norte + dy), Math.min(180d, este + dx));
    }

    public boolean contiene(Caja c) {
        return c.sur >= sur && c.norte <= norte && c.oeste >= oeste && c.este <= este;
    }

    public boolean contiene(double lat, double lon) {
        return lat >= sur && lat <= norte && lon >= oeste && lon <= este;
    }
}
