package com.carlosgt.atak.aerozona.modelo;

import static org.junit.Assert.*;

import com.carlosgt.atak.aerozona.modelo.Limite.Referencia;

import org.junit.Test;

public class LimiteTest {

    private static void comprobar(String texto, Referencia r, double pies, String mostrado) {
        final Limite l = Limite.leer(texto);
        assertEquals(texto, r, l.referencia);
        assertEquals(texto, pies, l.pies(), 0.5);
        assertEquals(texto, mostrado, l.texto("no publicado"));
    }

    @Test
    public void textosPublicados() {
        comprobar("SFC", Referencia.SUPERFICIE, 0, "SFC");
        comprobar("00120M AGL", Referencia.AGL, 394, "00120M AGL");
        comprobar("05000FT AMSL", Referencia.AMSL, 5000, "05000FT AMSL");
        comprobar("4000ft ALT", Referencia.AMSL, 4000, "4000ft ALT");
        comprobar("FL145", Referencia.NIVEL_DE_VUELO, 14500, "FL145 (14500 ft)");
        comprobar("1000ft AGL ; 1650 ft AMSL", Referencia.AGL, 1000, "1000ft AGL ; 1650 ft AMSL");
        comprobar("UNL", Referencia.AUSENTE, Double.NaN, "no publicado");
        comprobar("", Referencia.AUSENTE, Double.NaN, "no publicado");
        comprobar("a determinar", Referencia.AUSENTE, Double.NaN, "a determinar");
    }

    @Test
    public void porSeparado() {
        assertEquals("120 m AGL", Limite.de(120, "M", "AGL").texto(""));
        assertEquals("1000 ft AMSL", Limite.de(1000, "FT", "AMSL").texto(""));
        assertEquals(Referencia.SUPERFICIE, Limite.de(0, "M", "AGL").referencia);
        assertFalse(Limite.de(Double.NaN, "M", "AGL").presente());
    }

    @Test
    public void unidadOReferenciaDesconocidas() {
        assertFalse(Limite.de(120, "M", "AGL").dudoso);
        assertFalse(Limite.de(1000, "FT", "MSL").dudoso);
        assertTrue(Limite.de(120, "", "AGL").dudoso);
        assertTrue(Limite.de(120, "M", "WGS84").dudoso);
    }
}
