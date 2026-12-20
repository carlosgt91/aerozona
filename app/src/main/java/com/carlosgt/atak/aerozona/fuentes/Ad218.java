package com.carlosgt.atak.aerozona.fuentes;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Todas las frecuencias ATS de cada aeródromo (AIP, AD 2.18), de {@code assets/ad218.csv}, que
 * genera {@code tools/ad218.py} en cada ciclo AIRAC. El servicio de espacio aéreo da como mucho
 * una por zona.
 */
public final class Ad218 {

    public static final class Frecuencia {
        public final String servicio, distintivo, valor, unidad, horario, notas;

        Frecuencia(List<String> c) {
            servicio = c.get(1);
            distintivo = c.get(2);
            valor = c.get(3);
            unidad = c.get(4);
            horario = c.get(5);
            notas = c.get(6);
        }

        /** «TWR  Valencia TWR  118.305 MHz (8,33)  H24». */
        public String linea() {
            final StringBuilder b = new StringBuilder(servicio);
            if (hay(distintivo))
                b.append("  ").append(distintivo);
            b.append("  ").append(valor).append("C".equals(unidad) ? " MHz (8,33)" : " " + unidad);
            if (hay(horario))
                b.append("  ").append(horario);
            if (hay(notas))
                b.append("\n      ").append(notas);
            return b.toString();
        }

        private static boolean hay(String s) {
            return !s.isEmpty() && !"-".equals(s) && !"—".equals(s);
        }
    }

    private static final Pattern AIRAC = Pattern.compile("AIRAC\\s+(\\d{2}/\\d{2})");
    /**
     * Sin exigir un límite de palabra detrás: ENAIRE escribe «LEVC AT», pero también «LEVC_CT» o
     * «LEVC45» en las zonas UAS.
     */
    private static final Pattern OACI =
            Pattern.compile("(?<![A-Z0-9])((?:LE|GC|GE)[A-Z]{2})(?![A-Z])");

    private final Map<String, List<Frecuencia>> porOaci = new HashMap<>();
    private String airac = "";

    public static Ad218 leer(InputStream entrada) throws IOException {
        final Ad218 tabla = new Ad218();
        final BufferedReader r = new BufferedReader(
                new InputStreamReader(entrada, StandardCharsets.UTF_8));
        boolean cabecera = false;
        for (String l = r.readLine(); l != null; l = r.readLine()) {
            if (l.startsWith("#")) {
                final Matcher m = AIRAC.matcher(l);
                if (m.find())
                    tabla.airac = m.group(1);
            } else if (!cabecera) {
                cabecera = !l.trim().isEmpty();
            } else {
                final List<String> c = campos(l);
                if (c.size() >= 7 && c.get(0).length() == 4)
                    tabla.poner(c.get(0), new Frecuencia(c));
            }
        }
        return tabla;
    }

    private void poner(String oaci, Frecuencia f) {
        List<Frecuencia> l = porOaci.get(oaci);
        if (l == null) {
            l = new ArrayList<>();
            porOaci.put(oaci, l);
        }
        l.add(f);
    }

    /** Una línea de CSV con comillas dobles, duplicadas dentro de un campo. */
    static List<String> campos(String linea) {
        final List<String> campos = new ArrayList<>(7);
        final StringBuilder b = new StringBuilder();
        boolean entreComillas = false;
        for (int i = 0; i < linea.length(); i++) {
            final char c = linea.charAt(i);
            final boolean doble = c == '"' && entreComillas && i + 1 < linea.length()
                    && linea.charAt(i + 1) == '"';
            if (doble) {
                b.append('"');
                i++;
            } else if (c == '"') {
                entreComillas = !entreComillas;
            } else if (c == ',' && !entreComillas) {
                campos.add(b.toString().trim());
                b.setLength(0);
            } else {
                b.append(c);
            }
        }
        campos.add(b.toString().trim());
        return campos;
    }

    public String airac() {
        return airac;
    }

    public int aerodromos() {
        return porOaci.size();
    }

    public List<Frecuencia> de(String oaci) {
        final List<Frecuencia> l = oaci == null ? null
                : porOaci.get(oaci.trim().toUpperCase(Locale.ROOT));
        return l == null ? Collections.<Frecuencia>emptyList() : l;
    }

    /** El primer indicador OACI de los textos que esté en la tabla (LEVC ATZ, LEVC_CT, LEVC45…). */
    public String oaciEn(String... textos) {
        for (String t : textos) {
            final Matcher m = OACI.matcher(t == null ? "" : t.toUpperCase(Locale.ROOT));
            while (m.find())
                if (porOaci.containsKey(m.group(1)))
                    return m.group(1);
        }
        return null;
    }

    /** El bloque para la ficha, o vacío si el aeródromo no está. */
    public String bloque(String oaci) {
        final List<Frecuencia> l = de(oaci);
        if (l.isEmpty())
            return "";
        final StringBuilder b = new StringBuilder("Frecuencias de ").append(oaci)
                .append(" (AIP AD 2.18").append(airac.isEmpty() ? "" : ", AIRAC " + airac)
                .append("):");
        for (Frecuencia f : l)
            b.append("\n  ").append(f.linea());
        return b.toString();
    }
}
