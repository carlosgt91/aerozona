package com.carlosgt.atak.aerozona.fuentes;

import com.carlosgt.atak.aerozona.modelo.Anillo;
import com.carlosgt.atak.aerozona.red.Copia;
import com.carlosgt.atak.aerozona.red.ErrorRed;

import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.helpers.DefaultHandler;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;

import javax.xml.parsers.SAXParser;
import javax.xml.parsers.SAXParserFactory;

/**
 * Avisos de Meteoalerta (AEMET, CAP 1.2). AEMET entrega un tar con un XML por aviso y zona, cada
 * uno con su polígono. Un aviso cuenta si no es verde, no ha caducado, ningún otro del mismo tar
 * lo sustituye o lo anula y el punto está dentro. Java sin ATAK.
 */
public final class AvisosAemet extends Copia<List<AvisosAemet.Aviso>> {

    public static final long CADUCIDAD_MS = 15L * 60_000;
    static final String RUTA = "avisos_cap/ultimoelaborado/area/esp";
    private static final long TOPE = 32L * 1024 * 1024;
    private static final int TOPE_FICHERO = 4 * 1024 * 1024;

    public static final class Aviso {
        public String id = "", nivel = "", fenomeno = "", titular = "", descripcion = "";
        public long desde, hasta;
        final List<Anillo> zonas = new ArrayList<>();

        /** Amarillo 1, naranja 2, rojo 3; verde o desconocido, 0. */
        public int gravedad() {
            switch (nivel) {
                case "rojo":
                    return 3;
                case "naranja":
                    return 2;
                case "amarillo":
                    return 1;
                default:
                    return 0;
            }
        }
    }

    private final Aemet aemet;

    public AvisosAemet(Aemet aemet, File carpeta) {
        super(new File(carpeta, "aemet_avisos.tar.gz"), CADUCIDAD_MS);
        this.aemet = aemet;
    }

    @Override
    protected void descargar(OutputStream salida) throws IOException {
        aemet.volcar(RUTA, salida, TOPE);
    }

    @Override
    protected List<Aviso> interpretar(InputStream entrada) throws IOException {
        return vigentes(ficheros(entrada));
    }

    /** Los que cubren el punto y no han caducado, los más graves primero. */
    public static List<Aviso> en(List<Aviso> todos, double lat, double lon, long ahora) {
        final List<Aviso> l = new ArrayList<>();
        final Set<String> vistos = new HashSet<>();
        for (Aviso a : todos) {
            if (a.hasta > 0 && a.hasta < ahora)
                continue;
            boolean dentro = false;
            for (Anillo z : a.zonas)
                dentro |= z.contiene(lat, lon);
            // El mismo aviso puede venir en varios ficheros, uno por zona.
            if (dentro && vistos.add(a.nivel + '|' + a.titular + '|' + a.desde + '|' + a.hasta))
                l.add(a);
        }
        java.util.Collections.sort(l, (x, y) -> x.gravedad() != y.gravedad() ? y.gravedad() - x.gravedad()
                : Long.compare(x.desde, y.desde));
        return l;
    }

    // ---- el tar

    /** Los ficheros normales de un tar, comprimido o no. */
    static List<byte[]> ficheros(InputStream bruto) throws IOException {
        InputStream in = new BufferedInputStream(bruto, 65536);
        in.mark(2);
        final int a = in.read(), b = in.read();
        in.reset();
        if (a == 0x1f && b == 0x8b)
            in = new GZIPInputStream(in, 65536);
        final List<byte[]> l = new ArrayList<>();
        final byte[] cabecera = new byte[512];
        while (leer(in, cabecera, true) && cabecera[0] != 0) {
            final long tamano = octal(cabecera, 124, 12);
            if (tamano < 0 || tamano > TOPE_FICHERO)
                throw new ErrorRed(ErrorRed.Motivo.RESPUESTA, "AEMET: fichero de aviso anómalo");
            final long relleno = (512 - tamano % 512) % 512;
            final byte tipo = cabecera[156];
            if (tipo == '0' || tipo == 0) {
                final byte[] f = new byte[(int) tamano];
                leer(in, f, false);
                l.add(f);
                saltar(in, relleno);
            } else {
                saltar(in, tamano + relleno);
            }
        }
        return l;
    }

    private static long octal(byte[] b, int desde, int largo) {
        long v = 0;
        boolean empezado = false;
        for (int i = desde; i < desde + largo; i++) {
            final int c = b[i];
            if (c >= '0' && c <= '7') {
                v = v * 8 + (c - '0');
                empezado = true;
            } else if (empezado || (c != ' ' && c != 0)) {
                break;
            }
        }
        return v;
    }

    /** @param alFinal si se admite que el tar acabe justo aquí */
    private static boolean leer(InputStream in, byte[] b, boolean alFinal) throws IOException {
        int hecho = 0;
        while (hecho < b.length) {
            final int n = in.read(b, hecho, b.length - hecho);
            if (n < 0) {
                if (hecho == 0 && alFinal)
                    return false;
                throw new ErrorRed(ErrorRed.Motivo.RESPUESTA, "AEMET: avisos cortados");
            }
            hecho += n;
        }
        return true;
    }

    private static void saltar(InputStream in, long n) throws IOException {
        while (n > 0) {
            final long s = in.skip(n);
            if (s > 0) {
                n -= s;
            } else {
                if (in.read() < 0)
                    throw new ErrorRed(ErrorRed.Motivo.RESPUESTA, "AEMET: avisos cortados");
                n--;
            }
        }
    }

    // ---- CAP

    /** Un fichero CAP, con lo que se usa. */
    static final class Cap {
        String id = "", estado = "", tipo = "", referencias = "";
        final List<Info> infos = new ArrayList<>();
    }

    static final class Info {
        String idioma = "", desde = "", hasta = "", titular = "", descripcion = "";
        final Map<String, String> valores = new HashMap<>();
        final List<String> poligonos = new ArrayList<>();
    }

    /** SAX, sin DTD ni entidades externas. */
    static Cap cap(byte[] xml) throws Exception {
        final SAXParserFactory f = SAXParserFactory.newInstance();
        f.setNamespaceAware(false);
        for (String c : new String[] { "http://apache.org/xml/features/disallow-doctype-decl",
                "http://xml.org/sax/features/external-general-entities",
                "http://xml.org/sax/features/external-parameter-entities" })
            try {
                f.setFeature(c, c.contains("disallow"));
            } catch (Exception e) {
                // Este analizador no la tiene; el de Android no lee entidades externas.
            }
        final SAXParser p = f.newSAXParser();
        final Cap cap = new Cap();
        p.parse(new InputSource(new ByteArrayInputStream(xml)), new DefaultHandler() {
            private final List<String> ruta = new ArrayList<>();
            private final StringBuilder texto = new StringBuilder();
            private Info info;
            private String nombre = "";

            @Override
            public void startElement(String u, String l, String q, Attributes a) {
                final String e = local(q);
                ruta.add(e);
                texto.setLength(0);
                if ("info".equals(e) && ruta.size() == 2) {
                    info = new Info();
                    cap.infos.add(info);
                }
            }

            @Override
            public void characters(char[] c, int desde, int n) {
                texto.append(c, desde, n);
            }

            @Override
            public void endElement(String u, String l, String q) {
                final String e = local(q), t = texto.toString().trim();
                texto.setLength(0);
                final int nivel = ruta.size();
                final String padre = nivel >= 2 ? ruta.get(nivel - 2) : "";
                if (nivel == 2) {
                    if ("identifier".equals(e))
                        cap.id = t;
                    else if ("status".equals(e))
                        cap.estado = t;
                    else if ("msgType".equals(e))
                        cap.tipo = t;
                    else if ("references".equals(e))
                        cap.referencias = t;
                } else if (info != null && nivel == 3) {
                    if ("language".equals(e))
                        info.idioma = t;
                    else if ("onset".equals(e))
                        info.desde = t;
                    else if ("expires".equals(e))
                        info.hasta = t;
                    else if ("headline".equals(e))
                        info.titular = t;
                    else if ("description".equals(e))
                        info.descripcion = t;
                } else if (info != null && nivel == 4) {
                    if ("valueName".equals(e))
                        nombre = t;
                    else if ("value".equals(e)
                            && ("parameter".equals(padre) || "eventCode".equals(padre)))
                        info.valores.put(nombre.toLowerCase(Locale.ROOT), t);
                    else if ("polygon".equals(e) && "area".equals(padre))
                        info.poligonos.add(t);
                }
                ruta.remove(nivel - 1);
                if ("info".equals(e))
                    info = null;
            }
        });
        return cap;
    }

    private static String local(String nombre) {
        return nombre.substring(nombre.indexOf(':') + 1);
    }

    /** Todos los avisos que siguen en pie dentro del tar, con sus zonas. */
    static List<Aviso> vigentes(List<byte[]> ficheros) {
        final List<Cap> caps = new ArrayList<>();
        final Set<String> sustituidos = new HashSet<>();
        for (byte[] f : ficheros) {
            try {
                final Cap c = cap(f);
                if (!"Actual".equals(c.estado))
                    continue;
                caps.add(c);
                // «emisor,identificador,fecha» separados por espacios: esos quedan sustituidos.
                for (String r : c.referencias.split("\\s+")) {
                    final String[] p = r.split(",");
                    if (p.length >= 2)
                        sustituidos.add(p[1]);
                }
            } catch (Exception e) {
                // Un fichero ilegible no esconde los demás.
            }
        }
        final List<Aviso> l = new ArrayList<>();
        for (Cap c : caps) {
            if (sustituidos.contains(c.id) || "Cancel".equals(c.tipo))
                continue;
            final Info i = enEspanol(c);
            if (i == null)
                continue;
            final Aviso a = new Aviso();
            a.id = c.id;
            a.nivel = valor(i, "AEMET-Meteoalerta nivel").toLowerCase(Locale.ROOT);
            if (a.gravedad() == 0)
                continue;
            final String fen = valor(i, "AEMET-Meteoalerta fenomeno");
            a.fenomeno = fen.substring(fen.indexOf(';') + 1);
            a.titular = i.titular;
            a.descripcion = i.descripcion;
            a.desde = Fechas.iso(i.desde);
            a.hasta = Fechas.iso(i.hasta);
            for (String p : i.poligonos) {
                final Anillo z = poligono(p);
                if (z != null)
                    a.zonas.add(z);
            }
            if (!a.zonas.isEmpty())
                l.add(a);
        }
        return l;
    }

    private static String valor(Info i, String nombre) {
        final String v = i.valores.get(nombre.toLowerCase(Locale.ROOT));
        return v == null ? "" : v;
    }

    private static Info enEspanol(Cap c) {
        for (Info i : c.infos)
            if (i.idioma.toLowerCase(Locale.ROOT).startsWith("es"))
                return i;
        return c.infos.isEmpty() ? null : c.infos.get(0);
    }

    /** «lat,lon lat,lon …». Null si no hay tres vértices válidos. */
    static Anillo poligono(String texto) {
        final String[] pares = texto.trim().split("\\s+");
        final double[] lat = new double[pares.length], lon = new double[pares.length];
        int n = 0;
        for (String p : pares) {
            final String[] c = p.split(",");
            if (c.length != 2)
                continue;
            try {
                lat[n] = Double.parseDouble(c[0]);
                lon[n] = Double.parseDouble(c[1]);
                n++;
            } catch (NumberFormatException e) {
                // Vértice no numérico: se ignora.
            }
        }
        return Anillo.de(java.util.Arrays.copyOf(lat, n), java.util.Arrays.copyOf(lon, n));
    }
}
