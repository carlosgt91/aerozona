package com.carlosgt.atak.aerozona;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

public class Ad218Test {

    private static final Locale ORIGINAL = Locale.getDefault();

    @After
    public void restoreLocale() {
        Locale.setDefault(ORIGINAL);
    }

    private static final String CSV = "# ENAIRE AIP AD 2.18, AIRAC 13/26. Source: ENAIRE, holder of the rights.\n"
            + "icao,service,callsign,freq,unit,hours,remarks\n"
            + "LEVC,TWR,Valencia TWR,118.305,C,H24,—\n"
            + "LEVC,GMC,Valencia Ground,121.700,MHz,H24,\"GMC, apron\"\n"
            + "LEVC,EMERG,-,121.500,MHz,H24,\"Say \"\"MAYDAY\"\"\"\n"
            + "GCLP,APP,Canarias APP,124.300,MHz,H24,—\n";

    private static Ad218 read(String s) throws Exception {
        return Ad218.read(new ByteArrayInputStream(s.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    public void leeElCsvDePython() throws Exception {
        Ad218 t = read(CSV);
        assertEquals("13/26", t.airac());
        assertEquals(2, t.aerodromes());
        List<Ad218.Freq> l = t.of("levc");
        assertEquals(3, l.size());
        assertEquals("GMC, apron", l.get(1).remarks);
        assertEquals("Say \"MAYDAY\"", l.get(2).remarks);
        assertTrue(t.of("LEZZ").isEmpty());
        assertTrue(t.of(null).isEmpty());
    }

    @Test
    public void canal833SeMarca() throws Exception {
        Locale.setDefault(Locale.ENGLISH);
        String line = read(CSV).of("LEVC").get(0).line();
        assertTrue(line, line.contains("118.305 MHz (8.33)"));
        assertTrue(line, !line.contains("—"));
    }

    @Test
    public void icaoDesdeElIdentODelNombre() throws Exception {
        Ad218 t = read(CSV);
        assertEquals("LEVC", t.icaoIn("LEVC CTR", "Valencia"));
        assertEquals("GCLP", t.icaoIn("", "TMA GCLP sector 2"));
        assertNull(t.icaoIn("LEZZ", "Sin aeródromo"));
        assertNull(t.icaoIn((String) null));
    }

    @Test
    public void bloqueParaLaFicha() throws Exception {
        Locale.setDefault(new Locale("es"));
        String b = read(CSV).block("LEVC");
        assertTrue(b, b.startsWith("Frecuencias de LEVC (AIP AD 2.18, AIRAC 13/26):"));
        assertEquals("", read(CSV).block("LEZZ"));
    }

    /** The real asset parses, has the main aerodromes and no row without a frequency. */
    @Test
    public void elAssetRealSeLee() throws Exception {
        File f = new File("src/main/assets/ad218.csv");
        if (!f.exists())
            f = new File("app/src/main/assets/ad218.csv");
        try (InputStream in = new FileInputStream(f)) {
            Ad218 t = Ad218.read(in);
            assertTrue("aerodromes: " + t.aerodromes(), t.aerodromes() >= 40);
            assertTrue(t.airac().matches("\\d{2}/\\d{2}"));
            for (String icao : new String[] { "LEMD", "LEBL", "LEVC", "GCLP" })
                assertTrue(icao, !t.of(icao).isEmpty());
            for (String icao : new String[] { "LEMD", "LEBL" })
                for (Ad218.Freq q : t.of(icao))
                    assertTrue(icao + " " + q.freq, q.freq.matches("\\d{3,5}\\.\\d{2,3}"));
        }
    }
}
