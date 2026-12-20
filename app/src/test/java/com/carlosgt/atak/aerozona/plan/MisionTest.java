package com.carlosgt.atak.aerozona.plan;

import static com.carlosgt.atak.aerozona.plan.Mision.Veredicto.*;
import static org.junit.Assert.*;

import com.carlosgt.atak.aerozona.modelo.Limite;
import com.carlosgt.atak.aerozona.modelo.Zona;
import com.carlosgt.atak.aerozona.plan.Mision.Categoria;

import org.junit.Test;

public class MisionTest {

    private static Zona zona(String capa, double suelo, String referencia) {
        final Zona z = new Zona(Zona.Origen.UAS, "z");
        z.capa = capa;
        z.tipo = "REQ_AUTHORIZATION";
        z.suelo = Limite.de(suelo, "M", referencia);
        z.techo = Limite.de(120, "M", "AGL");
        return z;
    }

    private static Mision mision(Categoria c, double altura) {
        return new Mision(true, c, altura, false, false, false, false);
    }

    @Test
    public void apagadoNoCambiaNada() {
        final Mision m = new Mision(false, Categoria.A3, 30, true, false, false, false);
        assertEquals(SE_VE, m.veredicto(zona("Urbano", 60, "AGL")));
        assertTrue(m.gestiones(zona("Urbano", 60, "AGL")).isEmpty());
    }

    @Test
    public void ocultaLoQueEmpiezaPorEncimaDelVuelo() {
        final Zona z = zona("Infraestructuras", 60, "AGL");
        assertEquals(OCULTA, mision(Categoria.A1, 30).veredicto(z));
        assertEquals(SE_VE, mision(Categoria.A1, 90).veredicto(z));
        // A la altura exacta del suelo, o con un error de redondeo, ya está dentro.
        assertEquals(SE_VE, mision(Categoria.A1, 60).veredicto(z));
        assertEquals(SE_VE, mision(Categoria.A1, 59.9999).veredicto(z));
    }

    @Test
    public void anteLaDudaSeVe() {
        final Mision m = mision(Categoria.A1, 5);
        assertEquals("superficie", SE_VE, m.veredicto(zona("Aero", 0, "AGL")));
        assertEquals("sin referencia", SE_VE, m.veredicto(zona("Infraestructuras", 60, "")));
        assertEquals("referencia rara", SE_VE, m.veredicto(zona("Infraestructuras", 60, "W84")));
        assertEquals("sin suelo", SE_VE,
                m.veredicto(zona("Infraestructuras", Double.NaN, "AGL")));
        final Zona sinUnidad = zona("Infraestructuras", 0, "AGL");
        sinUnidad.suelo = Limite.de(200, "", "AGL");
        assertEquals("sin unidad", SE_VE, m.veredicto(sinUnidad));
        assertEquals("altura desconocida", SE_VE, mision(Categoria.A1, Double.NaN)
                .veredicto(zona("Infraestructuras", 60, "AGL")));
    }

    @Test
    public void elPuntoDeReferenciaDelAerodromoNoOculta() {
        final Zona z = zona("Aero", 45, "AGL");
        assertEquals("sin texto", SE_VE, mision(Categoria.A1, 30).veredicto(z));
        z.mensaje = "altura máxima de 45 m medidos desde el Punto de Referencia del aeródromo";
        assertEquals(SE_VE, mision(Categoria.A1, 30).veredicto(z));
        assertEquals(mision(Categoria.A1, 60).gestiones(z).size() + 1,
                mision(Categoria.A1, 30).gestiones(z).size());
        z.mensaje = "Espacio aéreo controlado CTR VALENCIA. VLOS a una altura máxima de 60 m.";
        assertEquals(OCULTA, mision(Categoria.A1, 30).veredicto(z));
        assertEquals(SE_VE, mision(Categoria.A1, 45).veredicto(z));
    }

    @Test
    public void sobreElNivelDelMar() {
        final Mision m = mision(Categoria.A1, 120);
        assertEquals(OCULTA, m.veredicto(zona("Aero", 4420, "AMSL")));
        assertEquals(SE_VE, m.veredicto(zona("Aero", 3800, "AMSL")));
        assertEquals(SE_VE, m.veredicto(zona("Aero", 900, "AMSL")));
        assertTrue(m.gestiones(zona("Aero", 900, "AMSL")).toString().contains("nivel del mar"));
    }

    @Test
    public void a3EnZonaUrbana() {
        final Zona z = zona("Urbano", 0, "AGL");
        assertEquals(NO_PERMITIDA, mision(Categoria.A3, 30).veredicto(z));
        assertEquals("aunque empiece más arriba", NO_PERMITIDA,
                mision(Categoria.A3, 30).veredicto(zona("Urbano", 60, "AGL")));
        assertEquals(SE_VE, mision(Categoria.A2, 30).veredicto(z));
        assertEquals(SE_VE,
                new Mision(true, Categoria.A3, 30, false, true, false, false).veredicto(z));
    }

    @Test
    public void enInteriorNoHayZonasUas() {
        final Mision m = new Mision(true, Categoria.A3, 30, true, false, false, false);
        assertEquals(OCULTA, m.veredicto(zona("Urbano", 0, "AGL")));
        assertEquals(OCULTA, m.veredicto(zona("Aero", 0, "AGL")));
    }

    @Test
    public void lasCasillasDeContextoNoOcultan() {
        final Zona infra = zona("Infraestructuras", 0, "AGL");
        final Mision m = new Mision(true, Categoria.A2, 30, false, true, true, true);
        assertEquals(SE_VE, m.veredicto(infra));
        assertEquals(SE_VE, m.veredicto(zona("Urbano", 0, "AGL")));
        assertNotEquals(mision(Categoria.A2, 30).gestiones(infra), m.gestiones(infra));
    }

    @Test
    public void soloFiltraZonasUas() {
        final Zona z = new Zona(Zona.Origen.NOTAM, "n");
        z.suelo = Limite.de(500, "M", "AGL");
        final Mision m = new Mision(true, Categoria.A1, 30, true, false, false, false);
        assertEquals(SE_VE, m.veredicto(z));
        assertTrue(m.gestiones(z).isEmpty());
    }
}
