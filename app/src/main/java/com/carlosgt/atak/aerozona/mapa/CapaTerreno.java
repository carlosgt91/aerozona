package com.carlosgt.atak.aerozona.mapa;

import com.atakmap.map.layer.AbstractLayer;

/**
 * El terreno de un plan, coloreado. Parte del ejemplo del SDK de TAK (helloworld, ExampleLayer).
 */
public final class CapaTerreno extends AbstractLayer {

    /** Una imagen orientada al norte y dónde va. No cambia. */
    public static final class Imagen {
        final int[] colores;
        final int ancho, alto;
        final double sur, oeste, norte, este;

        public Imagen(int[] colores, int ancho, int alto, double sur, double oeste, double norte,
                double este) {
            this.colores = colores;
            this.ancho = ancho;
            this.alto = alto;
            this.sur = sur;
            this.oeste = oeste;
            this.norte = norte;
            this.este = este;
        }
    }

    interface AlCambiar {
        void cambio(Imagen nueva);
    }

    private Imagen imagen;
    private AlCambiar oyente;

    public CapaTerreno() {
        super("AeroZona: terreno");
    }

    /** Null para no enseñar nada. Desde cualquier hilo. */
    public synchronized void poner(Imagen nueva) {
        if (nueva == null && imagen == null)
            return;
        imagen = nueva;
        if (oyente != null)
            oyente.cambio(nueva);
    }

    /** El que dibuja recibe también lo que ya hubiera. Null para dejar de oír. */
    synchronized void oyente(AlCambiar o) {
        oyente = o;
        if (o != null && imagen != null)
            o.cambio(imagen);
    }
}
