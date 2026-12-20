package com.carlosgt.atak.aerozona.servicio;

import com.carlosgt.atak.aerozona.fuentes.Caja;
import com.carlosgt.atak.aerozona.mapa.Escala;
import com.carlosgt.atak.aerozona.mapa.Pintor;
import com.carlosgt.atak.aerozona.plan.Mision;

/** Lo que enseña el mapa en un momento y qué conjuntos tocan con eso. Inmutable. */
final class Vista {

    static final double VOLUMEN_KM = 24d;
    static final double INCLINACION_ETIQUETAS = 2d;

    final Caja caja;
    final Escala escala;
    final double inclinacion;
    /** El punto que está en el centro de la pantalla. */
    final double lat, lon;

    Vista(Caja caja, double lat, double lon, Escala escala, double inclinacion) {
        this.caja = caja;
        this.lat = lat;
        this.lon = lon;
        this.escala = escala;
        this.inclinacion = inclinacion;
    }

    /** @param ahora si el conjunto se está viendo, para el margen del límite */
    boolean visible(Ajustes a, Mision mision, String clave, boolean ahora) {
        final String[] k = clave.split("\\|");
        final Capa capa = Capa.valueOf(k[0]);
        if (!a.encendida(capa) || !escala.dentro(a.umbral(capa), ahora)
                || a.ocultos(capa).contains(k[1]))
            return false;
        if (capa == Capa.UAS
                && mision.veredicto(Pintor.claseDeFiltro(clave)) == Mision.Veredicto.OCULTA)
            return false;
        final boolean volumenes = a.volumenes(capa);
        final boolean cerca = escala.km() <= VOLUMEN_KM;
        switch (k[2]) {
            case Pintor.ETIQUETA:
                return a.etiquetas(capa) && inclinacion <= INCLINACION_ETIQUETAS
                        && escala.dentro(a.umbralEtiquetas(), ahora);
            case Pintor.VOLUMEN:
                return volumenes && cerca;
            default:
                return !(volumenes && cerca);
        }
    }
}
