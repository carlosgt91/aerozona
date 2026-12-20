package com.carlosgt.atak.aerozona.modelo;

import static org.junit.Assert.*;

import com.carlosgt.atak.aerozona.fuentes.Ad218;

import org.junit.Test;

public class FichaTest {

    @Test
    public void zonaSinTecho() {
        final Zona z = new Zona(Zona.Origen.UAS, "z");
        z.tipo = "PROHIBITED";
        z.identificador = "A1";
        z.motivo = "AIR_TRAFFIC, NUEVO";
        final Ficha f = Ficha.de(z, new Ad218());
        assertEquals("A1", f.titulo);
        assertEquals("Prohibido", f.subtitulo);
        assertTrue(f.texto, f.texto.contains("hasta sin techo publicado."));
        assertTrue(f.texto, f.texto.contains("Motivo: tráfico aéreo, NUEVO."));
        assertTrue(f.texto, f.texto.contains("responsabilidad del vuelo es del piloto"));
        assertTrue(f.texto, f.texto.contains("ENAIRE, titular"));
        assertEquals("z", f.zona);
    }

    @Test
    public void espacioAereoEnTextoCorrido() {
        final Zona z = new Zona(Zona.Origen.AEREO, "a");
        z.tipo = "CTR";
        z.identificador = "LEVC";
        z.clase = "D";
        z.suelo = Limite.leer("SFC");
        z.techo = Limite.leer("FL095");
        z.servicio = "Valencia TWR";
        z.frecuencia = "118.150 MHz";
        final String t = Ficha.de(z, new Ad218()).texto;
        assertTrue(t, t.startsWith("CTR LEVC, clase D. Va desde SFC hasta FL095"));
        assertTrue(t, t.contains("Servicio Valencia TWR en 118.150 MHz."));
    }

    @Test
    public void tendidoSinAltura() {
        final String t = Ficha.de(new Tendido("t", 4, new double[2], new double[2])).texto;
        assertTrue(t, t.startsWith("ATENCIÓN: LA ALTURA NO ESTÁ PUBLICADA"));
        assertTrue(t, t.contains("No es un inventario completo"));
        assertTrue(t, t.contains("CC BY 4.0"));
        assertNull(Ficha.de(new Tendido("t", 4, new double[2], new double[2])).zona);
    }

    @Test
    public void selectorEnLaMismaUnidad() {
        final Zona z = new Zona(Zona.Origen.UAS, "z");
        z.tipo = "PROHIBITED";
        z.nombre = "Base";
        z.suelo = Limite.de(-5, "M", "AGL");
        z.techo = Limite.de(400, "FT", "AMSL");
        assertEquals("Base (Prohibido): SFC – 400 ft AMSL", Ficha.rotuloSelector(z));
        z.techo = Limite.de(120, "M", "AGL");
        assertEquals("Base (Prohibido): SFC – 120 m AGL", Ficha.rotuloSelector(z));
        z.suelo = Limite.de(60, "M", "AGL");
        z.techo = Limite.AUSENTE;
        assertEquals("Base (Prohibido): 60 m AGL – sin techo", Ficha.rotuloSelector(z));
    }

    @Test
    public void notamEnUtc() {
        final Zona z = new Zona(Zona.Origen.NOTAM, "n");
        z.tipo = "RTCA";
        z.hasta = 1797408000000L;
        final String t = Ficha.de(z, new Ad218()).texto;
        assertTrue(t, t.contains("En vigor sin fecha de inicio hasta el 16/12/2026 08:00 UTC."));
        assertTrue(t, t.contains("código QRTCA"));
        assertTrue(t, t.contains("Ícaro"));
    }

    @Test
    public void loNoInformadoNoEsCero() {
        final String t = Ficha.de(new Boletin("LEVC", 39, 0)).texto;
        assertTrue(t, t.contains("Temperatura: no informado"));
        assertFalse(t, t.contains("NaN"));
    }

    @Test
    public void antelacion() {
        assertEquals("7 días", Ficha.antelacion("P7D"));
        assertEquals("1 hora", Ficha.antelacion("PT1H"));
        assertEquals("P1M", Ficha.antelacion("P1M"));
    }

    @Test
    public void gestionesDeLaMision() {
        final Zona z = new Zona(Zona.Origen.UAS, "z");
        final String t = Ficha.de(z, new Ad218(), java.util.Arrays.asList("Una", "Otra")).texto;
        assertTrue(t, t.startsWith("Para esta misión:\n• Una\n• Otra\n\n"));
        assertFalse(Ficha.de(z, new Ad218()).texto.contains("misión"));
    }
}
