package com.carlosgt.atak.aerozona.servicio;

import static org.junit.Assert.*;

import com.carlosgt.atak.aerozona.modelo.Zona;

import org.junit.Test;

import java.util.Arrays;

public class ServicioTest {

    private static Zona zona(long desde, long hasta) {
        final Zona z = new Zona(Zona.Origen.NOTAM, "n");
        z.desde = desde;
        z.hasta = hasta;
        return z;
    }

    @Test
    public void elProximoCambioDejaLaZonaYaCambiada() {
        final Zona caduca = zona(10, 100), empieza = zona(130, 500);
        assertEquals(51, Servicio.proximoCambio(Arrays.asList(caduca, empieza), 50));
        assertFalse(caduca.vigente(50 + 51));
        assertEquals(29, Servicio.proximoCambio(Arrays.asList(caduca, empieza), 101));
        assertTrue(empieza.vigente(101 + 29));
        assertEquals(Long.MAX_VALUE, Servicio.proximoCambio(Arrays.asList(zona(0, 0)), 50));
    }
}
