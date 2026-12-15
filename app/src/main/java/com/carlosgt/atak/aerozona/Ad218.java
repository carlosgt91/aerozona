package com.carlosgt.atak.aerozona;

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
 * Every ATS frequency of each aerodrome, from AD 2.18 of ENAIRE's AIP (assets/ad218.csv,
 * written by tools/ad218.py once per AIRAC cycle). The airspace service gives at most one
 * frequency per zone and some aerodromes none; this is the full list, offline.
 */
public final class Ad218 {

    /** One frequency of one aerodrome. */
    public static final class Freq {
        public final String service, callsign, freq, unit, hours, remarks;

        Freq(String service, String callsign, String freq, String unit, String hours, String remarks) {
            this.service = service;
            this.callsign = callsign;
            this.freq = freq;
            this.unit = unit;
            this.hours = hours;
            this.remarks = remarks;
        }

        /** "TWR  Valencia TWR  118.305 MHz (8.33)  H24". */
        public String line() {
            final StringBuilder b = new StringBuilder();
            b.append(service);
            if (!callsign.isEmpty() && !"-".equals(callsign) && !"—".equals(callsign))
                b.append("  ").append(callsign);
            b.append("  ").append(freq).append(' ')
                    .append("C".equals(unit) ? "MHz (8.33)" : unit);
            if (!hours.isEmpty() && !"-".equals(hours) && !"—".equals(hours))
                b.append("  ").append(hours);
            if (!remarks.isEmpty() && !"-".equals(remarks) && !"—".equals(remarks))
                b.append("\n      ").append(remarks);
            return b.toString();
        }
    }

    private static final Pattern AIRAC = Pattern.compile("AIRAC\\s+(\\S+)");
    private static final Pattern ICAO = Pattern.compile("\\b((?:LE|GC|GE)[A-Z]{2})\\b");

    private final Map<String, List<Freq>> byIcao;
    private final String airac;

    private Ad218(Map<String, List<Freq>> byIcao, String airac) {
        this.byIcao = byIcao;
        this.airac = airac;
    }

    public static Ad218 empty() {
        return new Ad218(Collections.<String, List<Freq>>emptyMap(), "");
    }

    public static Ad218 read(InputStream in) throws IOException {
        final Map<String, List<Freq>> m = new HashMap<>();
        String airac = "";
        final BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        boolean header = false;
        String ln;
        while ((ln = r.readLine()) != null) {
            if (ln.startsWith("#")) {
                final Matcher a = AIRAC.matcher(ln);
                if (a.find())
                    airac = a.group(1).replaceAll("[.,]$", "");
                continue;
            }
            if (ln.trim().isEmpty())
                continue;
            if (!header) {
                header = true; // icao,service,callsign,freq,unit,hours,remarks
                continue;
            }
            final List<String> c = fields(ln);
            if (c.size() < 7 || c.get(0).length() != 4)
                continue;
            List<Freq> l = m.get(c.get(0));
            if (l == null) {
                l = new ArrayList<>();
                m.put(c.get(0), l);
            }
            l.add(new Freq(c.get(1), c.get(2), c.get(3), c.get(4), c.get(5), c.get(6)));
        }
        return new Ad218(m, airac);
    }

    /** One CSV line as written by Python's csv module (double quotes, "" inside quotes). */
    static List<String> fields(String ln) {
        final List<String> out = new ArrayList<>(7);
        final StringBuilder f = new StringBuilder();
        boolean q = false;
        for (int i = 0; i < ln.length(); i++) {
            final char ch = ln.charAt(i);
            if (q) {
                if (ch == '"') {
                    if (i + 1 < ln.length() && ln.charAt(i + 1) == '"') {
                        f.append('"');
                        i++;
                    } else {
                        q = false;
                    }
                } else {
                    f.append(ch);
                }
            } else if (ch == '"') {
                q = true;
            } else if (ch == ',') {
                out.add(f.toString().trim());
                f.setLength(0);
            } else {
                f.append(ch);
            }
        }
        out.add(f.toString().trim());
        return out;
    }

    public String airac() {
        return airac;
    }

    public int aerodromes() {
        return byIcao.size();
    }

    public List<Freq> of(String icao) {
        if (icao == null)
            return Collections.emptyList();
        final List<Freq> l = byIcao.get(icao.trim().toUpperCase(Locale.ROOT));
        return l == null ? Collections.<Freq>emptyList() : l;
    }

    /**
     * The aerodrome an airspace belongs to, from an ICAO code in its ident or name (LEVC CTR,
     * ATZ LEBG…), or null if none of them is in the table.
     */
    public String icaoIn(String... texts) {
        for (String t : texts) {
            if (t == null)
                continue;
            final Matcher m = ICAO.matcher(t.toUpperCase(Locale.ROOT));
            while (m.find())
                if (byIcao.containsKey(m.group(1)))
                    return m.group(1);
        }
        return null;
    }

    /** The block for a details page, or empty when the aerodrome is not in the table. */
    public String block(String icao) {
        final List<Freq> l = of(icao);
        if (l.isEmpty())
            return "";
        final StringBuilder b = new StringBuilder();
        b.append(Lang.t("Frecuencias de ", "Frequencies of ")).append(icao)
                .append(" (AIP AD 2.18");
        if (!airac.isEmpty())
            b.append(", AIRAC ").append(airac);
        b.append("):");
        for (Freq f : l)
            b.append("\n  ").append(f.line());
        return b.toString();
    }
}
