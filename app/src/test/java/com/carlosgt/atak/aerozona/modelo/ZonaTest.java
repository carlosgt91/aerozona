package com.carlosgt.atak.aerozona.modelo;

import static org.junit.Assert.*;

import com.carlosgt.atak.aerozona.red.Json;

import org.junit.Test;

import java.util.List;

public class ZonaTest {

    // Sentido horario, como los contornos de ArcGIS, y huecos en antihorario.
    private static final String CUADRO = "[[0,0],[0,10],[10,10],[10,0],[0,0]]";
    private static final String HUECO = "[[4,4],[6,4],[6,6],[4,6],[4,4]]";
    private static final String OTRO = "[[20,0],[20,2],[22,2],[22,0],[20,0]]";

    private static Zona zona(String... anillos) throws Exception {
        final Zona z = new Zona(Zona.Origen.UAS, "z");
        z.partes = Parte.deArcGis(
                (List<?>) Json.leer("[" + String.join(",", anillos) + "]"));
        return z;
    }

    /** Caso 6 de las pruebas de aceptación. */
    @Test
    public void elHuecoEsFuera() throws Exception {
        final Zona z = zona(CUADRO, HUECO);
        assertEquals(1, z.partes.size());
        assertFalse(z.contiene(5, 5));
        assertTrue(z.contiene(2, 2));
        assertTrue(z.contiene(5, 8));
        assertFalse(z.contiene(5, 11));
    }

    @Test
    public void variasPartesYElHuecoVaConLaSuya() throws Exception {
        final Zona z = zona(CUADRO, HUECO, OTRO);
        assertEquals(2, z.partes.size());
        assertEquals(1, z.partes.get(0).huecos.size());
        assertEquals(0, z.partes.get(1).huecos.size());
        assertTrue(z.contiene(1, 21));
        assertSame(z.partes.get(0), z.mayor());
    }

    @Test
    public void anillosMalosSeIgnoran() throws Exception {
        assertTrue(zona("[[0,0],[1,1],[0,0]]", "[]", "[null,[\"NaN\",1],[2]]").partes.isEmpty());
        final Zona z = zona("[[0,0],[0,10],[null,3],[10,10],[10,0]]");
        assertEquals(4, z.partes.get(0).exterior.vertices());
    }

    @Test
    public void unVerticeCuentaUnaVez() {
        // Rombo: el paralelo del punto pasa justo por los vértices laterales.
        final Anillo a = Anillo.de(new double[] { 0, 5, 10, 5 }, new double[] { 5, 10, 5, 0 });
        assertTrue(a.contiene(5, 5));
        assertFalse(a.contiene(5, -1));
        assertFalse(a.contiene(5, 11));
        assertFalse(a.contiene(10, 1));
    }

    @Test
    public void centroPorArea() {
        // Más vértices en un lado no desplazan el centro.
        final Anillo a = Anillo.de(new double[] { 0, 0, 0, 0, 4, 4 },
                new double[] { 0, 1, 2, 4, 4, 0 });
        assertArrayEquals(new double[] { 2, 2 }, a.centro(), 1e-9);
        final Anillo recto = Anillo.de(new double[] { 0, 1, 2 }, new double[] { 0, 1, 2 });
        assertArrayEquals(new double[] { 1, 1 }, recto.centro(), 1e-9);
    }

    @Test
    public void vigenciaConLosExtremosIncluidos() {
        final Zona z = new Zona(Zona.Origen.NOTAM, "n");
        assertTrue(z.vigente(5));
        z.desde = 10;
        z.hasta = 20;
        assertFalse(z.vigente(9));
        assertTrue(z.vigente(10));
        assertTrue(z.vigente(20));
        assertFalse(z.vigente(21));
        assertTrue(z.caducada(21));
    }

    @Test
    public void gruposDeNotamYTiposDesconocidos() {
        final Zona z = new Zona(Zona.Origen.NOTAM, "n");
        z.tipo = "WULW";
        assertEquals("notam:WU", z.grupo());
        z.tipo = "RTCA";
        assertEquals("notam:R", z.grupo());
        z.tipo = "WELW";
        assertEquals("notam:OTRO", z.grupo());
        final Zona u = new Zona(Zona.Origen.UAS, "u");
        u.tipo = "NUEVO_TIPO";
        assertEquals("NUEVO_TIPO", Grupos.nombre(u.grupo()));
    }
}
