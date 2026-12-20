package com.carlosgt.atak.aerozona.mapa;

import com.atakmap.map.layer.feature.Feature.AltitudeMode;
import com.atakmap.map.layer.feature.geometry.Geometry;
import com.atakmap.map.layer.feature.style.Style;

/**
 * Un elemento del mapa pendiente de montar. La geometría y el estilo de ATAK ocupan memoria
 * nativa, así que se crean justo al escribir cada uno.
 */
public final class Dibujo {

    public interface Montaje {
        Forma montar();
    }

    public static final class Forma {
        final Geometry geometria;
        final Style estilo;
        final AltitudeMode modo;
        final double extrusion;

        Forma(Geometry geometria, Style estilo) {
            this(geometria, estilo, AltitudeMode.ClampToGround, 0d);
        }

        Forma(Geometry geometria, Style estilo, AltitudeMode modo, double extrusion) {
            this.geometria = geometria;
            this.estilo = estilo;
            this.modo = modo;
            this.extrusion = extrusion;
        }
    }

    /** Qué elemento es: lo que se busca al tocarlo. */
    final String id;
    /** Lo que enseña el selector de ATAK cuando hay varios. */
    final String nombre;
    /** Cambia si cambia lo que se ve. */
    final long firma;
    final Montaje montaje;

    public Dibujo(String id, String nombre, long firma, Montaje montaje) {
        this.id = id;
        this.nombre = nombre;
        this.firma = firma;
        this.montaje = montaje;
    }
}
