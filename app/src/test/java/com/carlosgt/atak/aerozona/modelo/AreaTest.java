package com.carlosgt.atak.aerozona.modelo;

import static org.junit.Assert.*;

import org.junit.Test;

public class AreaTest {

    @Test
    public void circulo() {
        final Area a = Area.circulo(40, -3, 1000);
        assertEquals(2000, a.ancho(), 1e-6);
        assertEquals(2000, a.alto(), 1e-6);
        assertTrue(a.contiene(40, -3));
        // 0,009° de latitud son 999,3 m a 40° (elipsoide WGS 84); de longitud, 768 m.
        assertTrue(a.contiene(40.009, -3));
        assertFalse(a.contiene(40.00902, -3));
        assertTrue(a.contiene(40, -3.0117));
        assertFalse(a.contiene(40, -3.0118));
        assertTrue(a.toca(40, -3.0118, 10));
        assertEquals(72, a.contorno().vertices());
        assertEquals(Math.PI, a.km2(), 1e-9);
    }

    @Test
    public void poligono() {
        final Area a = Area.poligono(Anillo.de(new double[] { 40, 40, 40.01, 40.01 },
                new double[] { -3, -2.99, -2.99, -3 }));
        assertTrue(a.contiene(40.005, -2.995));
        assertFalse(a.contiene(40.005, -3.001));
        assertTrue(a.toca(40.005, -3.001, 100));
        assertFalse(a.toca(40.005, -3.001, 50));
        assertEquals(0.948, a.km2(), 0.005);
    }

    /** En una estrella de cinco puntas, contar cruces dejaría el centro fuera. */
    @Test
    public void unTrazoQueSeCruzaIncluyeElCentro() {
        final double[] lat = new double[5], lon = new double[5];
        for (int i = 0; i < 5; i++) {
            lat[i] = 40 + 0.01 * Math.cos(i * 4 * Math.PI / 5);
            lon[i] = -3 + 0.01 * Math.sin(i * 4 * Math.PI / 5);
        }
        final Anillo estrella = Anillo.de(lat, lon);
        assertFalse(estrella.contiene(40, -3));
        assertTrue(Area.poligono(estrella).contiene(40, -3));
    }
}
