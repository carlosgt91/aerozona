package com.carlosgt.atak.aerozona.modelo;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public class VigilanciaTest {

    private static Zona zona(String id, long hasta) {
        final Zona z = new Zona(Zona.Origen.UAS, id);
        z.tipo = "PROHIBITED";
        z.hasta = hasta;
        z.partes = Collections.singletonList(new Parte(
                Anillo.de(new double[] { 0, 0, 1, 1 }, new double[] { 0, 1, 1, 0 }),
                Collections.<Anillo>emptyList()));
        return z;
    }

    @Test
    public void estados() {
        final Zona z = zona("uas:1", 2000L);
        final Map<String, Zona> cargadas = new HashMap<>();
        final Vigilancia.Registro r = Vigilancia.de(z);
        assertEquals(Vigilancia.Estado.SIN_COMPROBAR, Vigilancia.estado(r, true, cargadas, 1000L));
        cargadas.put(z.id, z);
        assertEquals(Vigilancia.Estado.VIGENTE, Vigilancia.estado(r, true, cargadas, 1000L));
        assertEquals(Vigilancia.Estado.CADUCADA, Vigilancia.estado(r, true, cargadas, 2001L));
        assertEquals(Vigilancia.Estado.NO_VIGILADA, Vigilancia.estado(r, false, cargadas, 1000L));
        final Zona cambiada = zona("uas:1", 2000L);
        cambiada.techo = Limite.de(120, "M", "AGL");
        cargadas.put(z.id, cambiada);
        assertEquals(Vigilancia.Estado.CAMBIADA, Vigilancia.estado(r, true, cargadas, 1000L));
        // La del plan no depende de ninguna zona.
        assertEquals(Vigilancia.Estado.VIGENTE,
                Vigilancia.estado(Vigilancia.delPlan(), true, cargadas, 1000L));
    }

    @Test
    public void registroIdaYVuelta() {
        final Vigilancia.Registro r = Vigilancia.de(zona("uas:7", 123L));
        final Vigilancia.Registro l = Vigilancia.Registro.leer(r.codificar());
        assertEquals("uas:7", l.zona);
        assertEquals(123L, l.hasta);
        assertEquals(r.firma, l.firma);
        assertNull(Vigilancia.Registro.leer("basura"));
    }

    /** Caso 11: lo que apuntaba la 1.x se conserva. */
    @Test
    public void geocercasDeLa1x() {
        final Vigilancia.Registro r = Vigilancia.de1x("LEZ01\n1797408000000\n123|SFC|...");
        assertEquals("LEZ01", r.zona);
        assertEquals(1797408000000L, r.hasta);
        assertTrue(r.firma.isEmpty());
        assertTrue(Vigilancia.de1x("plan:abc\n0\n").delPlan());
        assertEquals(0L, Vigilancia.de1x("LEZ02\nx\n").hasta);
        assertNull(Vigilancia.de1x(""));
        assertTrue(r.de1x());
        assertFalse(Vigilancia.de1x("plan:abc\n0\n").de1x());
    }

    /** §13: las traídas de la 1.x tienen su propio estado, nunca «sin comprobar» ni «vigente». */
    @Test
    public void traidaDeLa1xConSangriaDeAndroid() {
        // Así la devolvieron las preferencias de Android en el emulador (18-12).
        final Vigilancia.Registro r = Vigilancia.Registro.leer("2\neas:1248\n0\n    ");
        assertEquals(Vigilancia.Estado.TRAIDA_1X,
                Vigilancia.estado(r, true, new HashMap<>(), 1000L));
    }

    @Test
    public void estadoDeLasTraidasDeLa1x() {
        final Vigilancia.Registro r = Vigilancia.de1x("eas:1248\n1797408000000\nfirma-1x");
        final Map<String, Zona> m = new HashMap<>();
        // Su zona no está cargada (el identificador de la 1.x ya no existe): no es «sin comprobar».
        assertEquals(Vigilancia.Estado.TRAIDA_1X, Vigilancia.estado(r, true, m, 1000L));
        // Aunque una zona cargada tuviera ese identificador, no hay firma con que compararla.
        m.put("eas:1248", zona("eas:1248", 0L));
        assertEquals(Vigilancia.Estado.TRAIDA_1X, Vigilancia.estado(r, true, m, 1000L));
        assertEquals("traída de la 1.x: no se puede comprobar si ENAIRE la ha cambiado; bórrela y "
                + "créela de nuevo desde la ficha.", Vigilancia.Estado.TRAIDA_1X.texto);
        // Lo que sí se sabe sigue mandando: ATAK ya no la vigila, o su vigencia ha pasado.
        assertEquals(Vigilancia.Estado.NO_VIGILADA, Vigilancia.estado(r, false, m, 1000L));
        assertEquals(Vigilancia.Estado.CADUCADA,
                Vigilancia.estado(r, true, m, 1797408000001L));
        // Sin fin de vigencia no caduca nunca.
        final Vigilancia.Registro sinFin = Vigilancia.de1x("eas:1321\n0\n");
        assertEquals(Vigilancia.Estado.TRAIDA_1X,
                Vigilancia.estado(sinFin, true, m, Long.MAX_VALUE));
        // El estado se conserva al guardarlo y leerlo de nuevo.
        assertEquals(Vigilancia.Estado.TRAIDA_1X,
                Vigilancia.estado(Vigilancia.Registro.leer(r.codificar()), true, m, 1000L));
        // Las del plan traídas de la 1.x no dependen de ninguna zona.
        assertEquals(Vigilancia.Estado.VIGENTE,
                Vigilancia.estado(Vigilancia.de1x("plan:abc\n0\n"), true, m, 1000L));
        // Las creadas con la 2.0 no se ven afectadas.
        assertFalse(Vigilancia.de(zona("uas:1", 0L)).de1x());
    }

    @Test
    public void parteQueContieneElPunto() {
        final Zona z = zona("z", 0L);
        final Parte otra = new Parte(Anillo.de(new double[] { 5, 5, 9, 9 },
                new double[] { 5, 9, 9, 5 }), Collections.<Anillo>emptyList());
        z.partes = Arrays.asList(z.partes.get(0), otra);
        assertSame(z.partes.get(0), Vigilancia.parte(z, 0.5, 0.5));
        assertSame(otra, Vigilancia.parte(z, 50, 50)); // ninguna: la mayor
    }
}
