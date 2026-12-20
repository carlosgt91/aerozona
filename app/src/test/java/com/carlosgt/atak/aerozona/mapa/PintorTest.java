package com.carlosgt.atak.aerozona.mapa;

import static org.junit.Assert.*;

import com.carlosgt.atak.aerozona.modelo.Anillo;
import com.carlosgt.atak.aerozona.modelo.Limite;
import com.carlosgt.atak.aerozona.modelo.Parte;
import com.carlosgt.atak.aerozona.modelo.Zona;
import com.carlosgt.atak.aerozona.plan.Mision;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;

public class PintorTest {

    private static Zona zona(String id, String identificador, double lado) {
        final Zona z = new Zona(Zona.Origen.UAS, id);
        z.identificador = identificador;
        z.partes = Collections.singletonList(new Parte(Anillo.de(new double[] { 0, 0, lado, lado },
                new double[] { 0, lado, lado, 0 }), Collections.<Anillo>emptyList()));
        return z;
    }

    @Test
    public void unaEtiquetaPorZonaEnElTrozoMayor() {
        final Zona menor = zona("1", "INF", 1), mayor = zona("2", "INF", 2);
        final Collection<Zona> r = Pintor.rotulables(
                Arrays.asList(menor, mayor, zona("3", "OTRA", 1), zona("4", "", 1), zona("5", "", 1)));
        assertEquals(4, r.size());
        assertTrue(r.contains(mayor));
        assertFalse(r.contains(menor));
    }

    private static Mision mision(Mision.Categoria c, double altura) {
        return new Mision(true, c, altura, false, false, false, false);
    }

    @Test
    public void elFiltroPorMisionVaEnLaClave() {
        final Zona alta = zona("1", "A", 1), urbana = zona("2", "B", 1);
        alta.capa = "Infraestructuras";
        alta.suelo = Limite.de(60, "M", "AGL");
        urbana.capa = "Urbano";
        final List<Zona> zonas = Arrays.asList(alta, urbana);
        final Mision baja = mision(Mision.Categoria.A1, 30), a3 = mision(Mision.Categoria.A3, 30);

        int ocultas = 0, vistas = 0;
        for (String clave : Pintor.zonas("UAS", zonas, false, baja).keySet())
            if (baja.veredicto(Pintor.claseDeFiltro(clave)) == Mision.Veredicto.OCULTA)
                ocultas++;
            else
                vistas++;
        assertEquals("solo la planta: la zona oculta no se rotula", 1, ocultas);
        assertEquals(2, vistas);

        // La no permitida cambia de conjunto, porque se vuelve a dibujar en rojo.
        final Set<String> normales = Pintor.zonas("UAS", zonas, false, baja).keySet();
        int nuevas = 0;
        for (String clave : Pintor.zonas("UAS", zonas, false, a3).keySet())
            if (!normales.contains(clave)) {
                nuevas++;
                assertEquals(Mision.Veredicto.NO_PERMITIDA,
                        a3.veredicto(Pintor.claseDeFiltro(clave)));
            }
        assertEquals(2, nuevas);
    }

    @Test
    public void lasDemasCapasNoLlevanFiltro() {
        assertEquals("", Pintor.claseDeFiltro("NOTAM|notam:R|planta|"));
        assertEquals("", Pintor.claseDeFiltro("METAR|metar:VFR|planta"));
    }
}
