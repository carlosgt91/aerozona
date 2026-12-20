package com.carlosgt.atak.aerozona.terreno;

import com.carlosgt.atak.aerozona.modelo.Area;

import java.util.ArrayList;
import java.util.List;

/** Comprueba en unos cuantos puntos si el terreno de un área tiene el detalle necesario. */
public final class Sondeo {

    public enum Dato {
        FINO, GRUESO, NINGUNO
    }

    public enum Motivo {
        SIN_DATOS("ATAK no tiene elevaciones de esta zona. Cargue DTED2, DTED3 o SRTM1."),
        GRUESO("Las elevaciones de esta zona son poco detalladas (DTED0, DTED1 o similar) y pueden"
                + " ocultar cumbres. Hacen falta de 30 m o mejores: DTED2, DTED3 o SRTM1."),
        MEZCLA("Parte del área solo tiene elevaciones poco detalladas, que pueden ocultar cumbres."
                + " Cargue DTED2, DTED3 o SRTM1 de toda la zona."),
        AREA_GRANDE("El área pasa de 15 km de lado y la lectura podría saltarse cumbres."
                + " Redúzcala o divídala."),
        ERROR("No se han podido leer las elevaciones de ATAK.");

        public final String texto;

        Motivo(String texto) {
            this.texto = texto;
        }
    }

    private static final int LADO = 12;

    private Sondeo() {
    }

    /** Los puntos del área en una rejilla de 12 × 12 sobre su rectángulo, {lat, lon}. */
    public static List<double[]> puntos(Area a) {
        final double alto = a.alto() / LADO, ancho = a.ancho() / LADO;
        final List<double[]> p = new ArrayList<>();
        for (int f = 0; f < LADO; f++)
            for (int c = 0; c < LADO; c++) {
                final double lat = a.sur + (f + 0.5d) * (a.norte - a.sur) / LADO;
                final double lon = a.oeste + (c + 0.5d) * (a.este - a.oeste) / LADO;
                if (a.toca(lat, lon, Math.hypot(alto, ancho) / 2d))
                    p.add(new double[] { lat, lon });
            }
        return p;
    }

    /** Null si se puede leer. Un solo punto con dato grueso basta para no fiarse. */
    public static Motivo valorar(List<Dato> respuestas) {
        final boolean fino = respuestas.contains(Dato.FINO);
        if (respuestas.contains(Dato.GRUESO))
            return fino ? Motivo.MEZCLA : Motivo.GRUESO;
        return fino ? null : Motivo.SIN_DATOS;
    }
}
