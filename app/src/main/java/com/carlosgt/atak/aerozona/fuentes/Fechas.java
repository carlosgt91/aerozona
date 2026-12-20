package com.carlosgt.atak.aerozona.fuentes;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Fechas ISO 8601. Sin java.time, que no está en todos los Android de ATAK. */
public final class Fechas {

    private static final Pattern ISO = Pattern.compile(
            "^(\\d{4}-\\d{2}-\\d{2})(?:[T ](\\d{2}:\\d{2})(:\\d{2})?(?:\\.\\d+)?)?"
                    + "\\s*(Z|UTC|[+-]\\d{2}:?\\d{2})?$");

    private Fechas() {
    }

    /** Milisegundos UTC; sin huso se entiende UTC. 0 si no se entiende. */
    public static long iso(String s) {
        final Matcher m = ISO.matcher(s == null ? "" : s.trim());
        if (!m.matches())
            return 0L;
        final String hora = m.group(2) == null ? "00:00" : m.group(2);
        final String segundos = m.group(3) == null ? ":00" : m.group(3);
        try {
            final long t = formato("yyyy-MM-dd HH:mm:ss", "UTC")
                    .parse(m.group(1) + " " + hora + segundos).getTime();
            return t - desfase(m.group(4));
        } catch (ParseException e) {
            return 0L;
        }
    }

    private static long desfase(String huso) {
        if (huso == null || huso.startsWith("Z") || huso.startsWith("U"))
            return 0L;
        final String cifras = huso.substring(1).replace(":", "");
        final long minutos = Integer.parseInt(cifras.substring(0, 2)) * 60L
                + Integer.parseInt(cifras.substring(2));
        return (huso.charAt(0) == '-' ? -minutos : minutos) * 60_000L;
    }

    public static SimpleDateFormat formato(String patron, String huso) {
        final SimpleDateFormat f = new SimpleDateFormat(patron, new Locale("es", "ES"));
        f.setTimeZone(TimeZone.getTimeZone(huso));
        return f;
    }
}
