package com.carlosgt.atak.aerozona.red;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lector de JSON por partes. Las respuestas de ENAIRE se recorren elemento a elemento: enteras
 * en memoria agotan la de ATAK. Cada valor sale como Map, List, String, Double, Boolean o null.
 * No usa Android, así que las fuentes se prueban en el PC.
 */
public final class Json {

    /** Qué hacer con cada elemento de una lista; después se olvida. */
    public interface Visita {
        void elemento(Object valor) throws IOException;
    }

    /** Qué hacer con cada clave de un objeto. Tiene que consumir el valor. */
    public interface Campo {
        void campo(String clave, Json lector) throws IOException;
    }

    private static final int PROFUNDIDAD_MAXIMA = 40;

    private final Reader entrada;
    private final char[] bloque = new char[8192];
    private int pos, fin, profundidad;

    public Json(Reader entrada) {
        this.entrada = entrada;
    }

    /** Un documento entero y nada detrás. */
    public static Object leer(String texto) throws IOException {
        final Json j = new Json(new StringReader(texto));
        final Object v = j.valor();
        j.terminar();
        return v;
    }

    /** Falla si queda algo más que espacios: un fichero cortado o pegado a otro no es bueno. */
    public void terminar() throws IOException {
        if (mirar() != -1)
            throw ilegible();
    }

    public void objeto(Campo c) throws IOException {
        abrir('{');
        if (mirar() == '}') {
            cerrar();
            return;
        }
        while (true) {
            if (mirar() != '"')
                throw ilegible();
            final String clave = cadena();
            exigir(':');
            c.campo(clave, this);
            if (mirar() == '}') {
                cerrar();
                return;
            }
            exigir(',');
        }
    }

    public void lista(Visita v) throws IOException {
        elementos(() -> v.elemento(valor()));
    }

    /** Lo que hace falta para leer un objeto sin montarlo entero. */
    public interface Objeto {
        void objeto(Json lector) throws IOException;
    }

    /** Una lista cuyos elementos lee el que llama, sin guardarlos. */
    public void listaDeObjetos(Objeto o) throws IOException {
        elementos(() -> o.objeto(this));
    }

    private interface Paso {
        void dar() throws IOException;
    }

    private void elementos(Paso p) throws IOException {
        abrir('[');
        if (mirar() == ']') {
            cerrar();
            return;
        }
        while (true) {
            p.dar();
            if (mirar() == ']') {
                cerrar();
                return;
            }
            exigir(',');
        }
    }

    public boolean esLista() throws IOException {
        return mirar() == '[';
    }

    public boolean esObjeto() throws IOException {
        return mirar() == '{';
    }

    /** Lee y descarta un valor sin guardarlo. */
    public void saltar() throws IOException {
        final int c = mirar();
        if (c == '{')
            objeto((clave, j) -> j.saltar());
        else if (c == '[')
            elementos(this::saltar);
        else
            valor();
    }

    public Object valor() throws IOException {
        final int c = mirar();
        switch (c) {
            case '{': {
                final Map<String, Object> m = new LinkedHashMap<>();
                objeto((clave, j) -> m.put(clave, j.valor()));
                return m;
            }
            case '[': {
                final List<Object> l = new ArrayList<>();
                elementos(() -> l.add(valor()));
                return l;
            }
            case '"':
                return cadena();
            case 't':
                palabra("true");
                return Boolean.TRUE;
            case 'f':
                palabra("false");
                return Boolean.FALSE;
            case 'n':
                palabra("null");
                return null;
            default:
                return numero();
        }
    }

    private void abrir(char c) throws IOException {
        exigir(c);
        if (++profundidad > PROFUNDIDAD_MAXIMA)
            throw ilegible();
    }

    private void cerrar() {
        pos++;
        profundidad--;
    }

    private Double numero() throws IOException {
        final StringBuilder b = new StringBuilder(24);
        int c = siguiente();
        while (c != -1 && "+-.eE0123456789".indexOf(c) >= 0) {
            b.append((char) c);
            c = siguiente();
        }
        if (c != -1)
            pos--;
        try {
            return Double.valueOf(b.toString());
        } catch (NumberFormatException e) {
            throw ilegible();
        }
    }

    private void palabra(String p) throws IOException {
        for (int i = 0; i < p.length(); i++)
            if (siguiente() != p.charAt(i))
                throw ilegible();
    }

    private String cadena() throws IOException {
        pos++; // la comilla, ya comprobada
        final StringBuilder b = new StringBuilder();
        while (true) {
            int c = siguiente();
            if (c == '"')
                return b.toString();
            if (c == '\\')
                c = escape();
            if (c == -1)
                throw ilegible();
            b.append((char) c);
        }
    }

    private int escape() throws IOException {
        final int c = siguiente();
        switch (c) {
            case 'n':
                return '\n';
            case 't':
                return '\t';
            case 'r':
                return '\r';
            case 'b':
                return '\b';
            case 'f':
                return '\f';
            case 'u': {
                int v = 0;
                for (int i = 0; i < 4; i++) {
                    final int d = Character.digit(siguiente(), 16);
                    if (d < 0)
                        throw ilegible();
                    v = v * 16 + d;
                }
                return v;
            }
            case '"':
            case '\\':
            case '/':
                return c;
            default:
                throw ilegible();
        }
    }

    private void exigir(char c) throws IOException {
        if (mirar() != c)
            throw ilegible();
        pos++;
    }

    /** El siguiente carácter que no es espacio, sin consumirlo; -1 al final. */
    private int mirar() throws IOException {
        while (true) {
            final int c = siguiente();
            if (c == -1)
                return -1;
            if (c != ' ' && c != '\n' && c != '\r' && c != '\t') {
                pos--;
                return c;
            }
        }
    }

    private int siguiente() throws IOException {
        if (pos == fin) {
            fin = entrada.read(bloque, 0, bloque.length);
            pos = 0;
            if (fin <= 0) {
                fin = 0;
                return -1;
            }
        }
        return bloque[pos++];
    }

    private static IOException ilegible() {
        return new ErrorRed(ErrorRed.Motivo.RESPUESTA, "respuesta ilegible o cortada");
    }

    // ---- lectura cómoda de valores ya leídos

    @SuppressWarnings("unchecked")
    public static Map<String, Object> mapa(Object o) {
        return o instanceof Map ? (Map<String, Object>) o : null;
    }

    public static List<?> lista(Object o) {
        return o instanceof List ? (List<?>) o : null;
    }

    /** Vacío si falta, es null o viene escrito «null». */
    public static String texto(Map<String, Object> m, String clave) {
        final Object v = m == null ? null : m.get(clave);
        if (v == null)
            return "";
        if (v instanceof Double) {
            final double d = (Double) v;
            if (d == Math.rint(d) && Math.abs(d) < 1e15)
                return Long.toString((long) d);
        }
        final String s = v.toString().trim();
        return "null".equalsIgnoreCase(s) ? "" : s;
    }

    /** NaN si falta o no es un número. */
    public static double numero(Map<String, Object> m, String clave) {
        final Object v = m == null ? null : m.get(clave);
        if (v instanceof Double)
            return (Double) v;
        if (!(v instanceof String))
            return Double.NaN;
        try {
            return Double.parseDouble(((String) v).trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }
}
