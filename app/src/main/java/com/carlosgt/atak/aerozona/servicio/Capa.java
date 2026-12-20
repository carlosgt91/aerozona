package com.carlosgt.atak.aerozona.servicio;

/** Las seis capas del mapa, con sus valores de partida. */
public enum Capa {

    // Zonas UAS y NOTAM, a 25: no se vuela a más de unos 20 km (Carlos, 18-12-2026).
    UAS("Zonas UAS", "clases", true, 25, true),
    NOTAM("NOTAM", "tipos", true, 25, false),
    AEREO("Espacio aéreo", "tipos", false, 100, true),
    PUNTOS("Helipuertos y vuelo libre", "tipos", false, 100, false),
    OBSTACULOS("Obstáculos y tendidos", "tipos", false, 2, false),
    METAR("METAR", null, false, 50, false);

    public final String titulo;
    /** Cómo se llaman sus grupos en el filtro; null si no tiene filtro. */
    public final String grupos;
    final boolean encendida;
    /** Se ve con la barra de escala en este valor o menos; 0, siempre. */
    final int umbral;
    /** Si se puede ver en 3D y lleva nombres en el mapa que se pueden quitar. */
    public final boolean conVolumen;

    Capa(String titulo, String grupos, boolean encendida, int umbral, boolean conVolumen) {
        this.titulo = titulo;
        this.grupos = grupos;
        this.encendida = encendida;
        this.umbral = umbral;
        this.conVolumen = conVolumen;
    }
}
