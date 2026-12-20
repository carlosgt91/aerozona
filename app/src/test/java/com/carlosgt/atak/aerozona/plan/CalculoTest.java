package com.carlosgt.atak.aerozona.plan;

import static org.junit.Assert.*;

import com.carlosgt.atak.aerozona.modelo.Anillo;

import org.junit.Test;

public class CalculoTest {

    private static final double PIE = 0.3048;

    @Test
    public void techoQueHayQuePedir() {
        final Calculo c = Calculo.necesario(612, 60);
        assertEquals(2300, c.techoPies);
        assertEquals(641, (long) c.operable);
        assertEquals(0, c.faltanPies());
        assertFalse(c.hayPorEncima);
    }

    @Test
    public void techoAsignadoQueNoLlega() {
        final Calculo c = Calculo.asignado(2200, 60, 612);
        assertEquals(5, c.faltanPies());
        assertEquals(0, c.sobranPies());
        assertTrue(c.hayPorEncima);
    }

    @Test
    public void terrenoJustoEnElLimiteCuentaComoPorEncima() {
        final Calculo c = Calculo.asignado(2200, 60, 2200 * PIE - 60);
        assertTrue(c.hayPorEncima);
        assertEquals(0, c.faltanPies());
        assertEquals(0, c.sobranPies());
    }

    @Test
    public void elTechoCalculadoNuncaDejaTerrenoPorEncima() {
        // 2.200 ft justos: con 2.200 el terreno quedaría en el límite.
        assertEquals(2300, Calculo.necesario(2200 * PIE - 60, 60).techoPies);
        for (double cota = -5; cota < 3800; cota += 0.37) {
            final Calculo c = Calculo.necesario(cota, 60);
            assertEquals(0, c.techoPies % 100);
            assertFalse("cota " + cota, c.hayPorEncima);
            assertTrue("cota " + cota, c.margen <= 100 * PIE + 1e-6);
        }
    }

    @Test
    public void sobreElDespegue() {
        assertEquals(2300 * PIE - 500, Calculo.necesario(612, 60).sobreDespegue(500), 1e-9);
        assertTrue(Double.isNaN(Calculo.necesario(612, 60).sobreDespegue(Double.NaN)));
    }

    private static Plan plan() {
        final Plan p = new Plan();
        p.lat = 39.123456789;
        p.lon = -0.5;
        return p;
    }

    @Test
    public void valoresDePartida() {
        assertEquals(1000, plan().radio, 0);
        assertEquals(60, plan().altura, 0);
        assertFalse(new Plan().hayDespegue());
    }

    @Test
    public void textoDelResultado() {
        final Plan p = plan();
        String t = p.resultado(612, 500, 0);
        assertTrue(t, t.contains("Techo necesario: 2.300 ft AMSL"));
        assertTrue(t, t.contains("Terreno operable: hasta 641 m"));
        assertFalse(t, t.contains("ATENCIÓN"));
        p.asignado = true;
        assertTrue(p.resultado(612, 500, 0).startsWith("Escriba el techo"));
        p.techoPies = 2200;
        t = p.resultado(612, Double.NaN, 1);
        assertTrue(t, t.contains("Faltan 5 ft"));
        assertTrue(t, t.contains("desconocido"));
        assertTrue(t, t.contains("falta la elevación del 1 %"));
        p.altura = 121;
        assertTrue(p.resultado(612, 500, 0).contains("fuera de la categoría abierta"));
    }

    @Test
    public void avisaSiElDespegueQuedaFueraDelPoligono() {
        final Plan p = plan();
        p.poligono = Anillo.de(new double[] { 39, 39, 39.01, 39.01 },
                new double[] { -0.6, -0.59, -0.59, -0.6 });
        assertTrue(p.resultado(612, 500, 0).contains("fuera del polígono"));
        p.lat = 39.005;
        p.lon = -0.595;
        assertFalse(p.resultado(612, 500, 0).contains("fuera del polígono"));
    }

    @Test
    public void resumen() {
        final Plan p = plan();
        String t = p.resumen(612, 0, "km");
        assertTrue(t, t.contains("Despegue: 39.12346, -0.50000"));
        assertTrue(t, t.contains("círculo de 1 km de radio"));
        assertTrue(t, t.contains("Altura de vuelo: 60 m"));
        assertTrue(t, t.contains("Techo: 2.300 ft AMSL"));
        // Sin terreno no se inventa un techo.
        t = p.resumen(Double.NaN, 0, "km");
        assertTrue(t, t.contains("Techo: sin calcular"));
        p.asignado = true;
        p.techoPies = 2200;
        t = p.resumen(612, 3, "km");
        assertTrue(t, t.contains("Techo asignado: 2.200 ft AMSL"));
        assertTrue(t, t.contains("Hay terreno por encima"));
        assertTrue(t, t.contains("en el 3 %"));
    }

    @Test
    public void distancias() {
        assertEquals("1 km", Plan.distancia(1000, "km"));
        assertEquals("0,5 NM", Plan.distancia(926, "NM"));
        assertEquals("10 km", Plan.distancia(10000, "km"));
        assertEquals(0.5, Plan.radios("mi")[0], 0);
    }

    @Test
    public void techoPasoAPaso() {
        final Plan p = new Plan();
        p.altura = 60;
        final String t = p.pasos(612, 500);
        assertTrue(t, t.contains("1. Terreno más alto del área: 612 m AMSL."));
        assertTrue(t, t.contains("2. Más la altura de vuelo, 60 m: 672 m, 2.205 ft AMSL."));
        assertTrue(t, t.contains("3. Redondeado al alza a 100 ft: 2.300 ft AMSL."));
        // 2300 ft = 701,04 m; menos 500 m de cota: 201 m, 659 ft.
        assertTrue(t, t.contains("4. Sobre el despegue: 659 ft (201 m)."));
        assertTrue(p.pasos(612, Double.NaN).contains("falta la cota del despegue"));
        assertNull(p.pasos(Double.NaN, 500));
    }
}
