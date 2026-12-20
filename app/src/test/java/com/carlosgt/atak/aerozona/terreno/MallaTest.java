package com.carlosgt.atak.aerozona.terreno;

import static org.junit.Assert.*;

import com.carlosgt.atak.aerozona.modelo.Anillo;
import com.carlosgt.atak.aerozona.modelo.Area;
import com.carlosgt.atak.aerozona.terreno.Sondeo.Dato;
import com.carlosgt.atak.aerozona.terreno.Sondeo.Motivo;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class MallaTest {

    private static final int ROJO = 1, AZUL = 2;

    /** Un rectángulo de unos 200 × 200 m. */
    private static Malla cuadrada() {
        final double d = 100 / 111_000d, k = d / Math.cos(Math.toRadians(39));
        return new Malla(Area.poligono(Anillo.de(new double[] { 39 - d, 39 - d, 39 + d, 39 + d },
                new double[] { -k, k, k, -k })));
    }

    private static double[] llano(Malla m, double cota) {
        final double[] v = new double[m.total()];
        Arrays.fill(v, cota);
        return v;
    }

    private static int cuenta(int[] colores, int cual) {
        int n = 0;
        for (int c : colores)
            if (c == cual)
                n++;
        return n;
    }

    @Test
    public void tamanoDeLaMalla() {
        final Malla m = new Malla(Area.circulo(39, 0, 1000));
        assertEquals(200, m.filas, 1);
        assertEquals(200, m.columnas, 1);
        assertEquals(512, new Malla(Area.circulo(39, 0, 5000)).filas);
        assertEquals(2, new Malla(Area.circulo(39, 0, 3)).filas);
    }

    @Test
    public void unAreaDemasiadoGrandeNoCabe() {
        assertTrue(Malla.cabe(Area.circulo(39, 0, 3 * 1852)));
        assertFalse(Malla.cabe(Area.circulo(39, 0, 8000)));
    }

    @Test
    public void justoEnLaOperableCuentaComoPorEncima() {
        final Malla m = cuadrada();
        final double[] v = llano(m, 640.99);
        v[7] = 641;
        m.rellenar(v);
        assertEquals(641, m.cotaMaxima(), 0);
        final int[] c = m.colores(641, ROJO, AZUL);
        assertEquals(1, cuenta(c, ROJO));
        assertEquals(m.total() - 1, cuenta(c, AZUL));
    }

    @Test
    public void sinDatoNoSePintaYSeCuenta() {
        final Malla m = cuadrada();
        assertEquals(100, m.porcentajeSinDato());
        final double[] v = llano(m, 100);
        m.rellenar(v);
        assertEquals(0, m.porcentajeSinDato());
        v[0] = Double.NaN;
        m.rellenar(v);
        assertEquals(1, m.porcentajeSinDato());
        final int[] c = m.colores(50, ROJO, AZUL);
        assertEquals(m.total() - 1, cuenta(c, ROJO));
        assertEquals(0, cuenta(c, AZUL));
        m.rellenar(llano(m, Double.NaN));
        assertTrue(Double.isNaN(m.cotaMaxima()));
    }

    @Test
    public void elPorcentajeNoSeRedondeaAExtremos() {
        assertEquals(1, Malla.porcentaje(1, 512 * 512));
        assertEquals(99, Malla.porcentaje(512 * 512 - 1, 512 * 512));
        assertEquals(100, Malla.porcentaje(5, 5));
        assertEquals(0, Malla.porcentaje(0, 5));
    }

    @Test
    public void lasCeldasVanDeNorteASurYDeOesteAEste() {
        final Malla m = cuadrada();
        final double[][] c = m.centros();
        final double[] v = llano(m, 100);
        v[0] = 500;
        m.rellenar(v);
        assertEquals(ROJO, m.colores(500, ROJO, AZUL)[0]);
        assertTrue(c[0][0] > c[0][c[0].length - 1]);
        assertTrue(c[1][0] < c[1][1]);
    }

    @Test
    public void unAreaMasEstrechaQueUnaCeldaTieneCeldas() {
        final Malla m = new Malla(Area.poligono(Anillo.de(new double[] { 39, 39.01, 39.01 },
                new double[] { 0, 0.01, 0.01001 })));
        assertTrue(m.total() >= 100);
    }

    @Test
    public void sondeo() {
        assertNull(Sondeo.valorar(Collections.nCopies(144, Dato.FINO)));
        assertNull(Sondeo.valorar(Arrays.asList(Dato.FINO, Dato.NINGUNO)));
        assertEquals(Motivo.MEZCLA,
                Sondeo.valorar(Arrays.asList(Dato.FINO, Dato.GRUESO, Dato.FINO)));
        assertEquals(Motivo.GRUESO, Sondeo.valorar(Arrays.asList(Dato.GRUESO, Dato.NINGUNO)));
        assertEquals(Motivo.SIN_DATOS, Sondeo.valorar(Collections.nCopies(3, Dato.NINGUNO)));
        assertEquals(Motivo.SIN_DATOS, Sondeo.valorar(Collections.<Dato>emptyList()));
    }

    @Test
    public void puntosDelSondeo() {
        final int enCirculo = Sondeo.puntos(Area.circulo(39, 0, 1000)).size();
        assertTrue(enCirculo > 110 && enCirculo <= 144);
        assertEquals(144, Sondeo.puntos(cuadrada().area).size());
    }
}
