package com.carlosgt.atak.aerozona.mapa;

import static org.junit.Assert.*;

import org.junit.Test;

public class EscalaTest {

    private static void es(String texto, double valor, String unidad) {
        final Escala e = Escala.leer(texto);
        assertEquals(texto, valor, e.valor, 1e-9);
        assertEquals(texto, unidad, e.unidad);
    }

    @Test
    public void textosDeLaBarra() {
        es("12.5 km", 12.5, "km");
        es("12,5km", 12.5, "km");
        es("800 m", 0.8, "km");
        es("3 mi", 3, "mi");
        es("2,640 ft", 0.5, "mi");
        es("1.200 m", 1.2, "km");
        es("0.125 km", 0.125, "km");
        es("1,234.5 km", 1234.5, "km");
        es("2 NM", 2, "NM");
        assertNull(Escala.leer(null));
        assertNull(Escala.leer("--"));
        assertNull(Escala.leer("0 m"));
    }

    @Test
    public void margenSoloSiYaSeVe() {
        assertTrue(Escala.leer("10 km").dentro(10, false));
        assertFalse(Escala.leer("10.1 km").dentro(10, false));
        assertTrue(Escala.leer("10.1 km").dentro(10, true));
        assertFalse(Escala.leer("10.3 km").dentro(10, true));
        assertTrue(Escala.leer("900 km").dentro(Escala.SIEMPRE, false));
    }

    /** §8.4: 1, 5, 10, 25, 50, 100 y siempre; sin el 2. */
    @Test
    public void opciones() {
        assertArrayEquals(new int[] { 1, 5, 10, 25, 50, 100, Escala.SIEMPRE }, Escala.UMBRALES);
        // Obstáculos y tendidos sí lo llevan: es su valor de partida (§11.2, punto 3).
        assertArrayEquals(new int[] { 1, 2, 5, 10, 25, 50, 100, Escala.SIEMPRE },
                Escala.UMBRALES_CON_DOS);
    }
}
