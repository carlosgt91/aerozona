package com.carlosgt.atak.aerozona.fuentes;

import com.carlosgt.atak.aerozona.red.Copia;
import com.carlosgt.atak.aerozona.red.Json;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * El tiempo de AEMET en un punto: la predicción por horas del municipio más cercano, la última
 * lectura de la estación más cercana (viento y racha reales, que es lo que decide un vuelo) y los
 * avisos de Meteoalerta. Java sin ATAK.
 */
public final class TiempoAemet {

    public static final long PREDICCION_MS = 60L * 60_000, OBSERVACION_MS = 30L * 60_000;
    static final long INVENTARIO_MS = 30L * 24 * 3600_000;
    /** Más allá, la estación o el municipio ya no dicen nada del punto. */
    static final double ALCANCE_KM = 60d;
    /** Algunas estaciones solo son climatológicas: se prueba con las siguientes. */
    static final int ESTACIONES = 3;
    static final int HORAS = 12;
    /** Racha a partir de la que se avisa: el límite habitual de un dron pequeño. */
    static final double RACHA_AVISO_KMH = 36d;

    public static final class Municipio {
        public final String ine, nombre;
        public final double lat, lon;

        Municipio(String ine, double lat, double lon, String nombre) {
            this.ine = ine;
            this.lat = lat;
            this.lon = lon;
            this.nombre = nombre;
        }
    }

    /** Una hora de la predicción. NaN o vacío si AEMET no da el valor. */
    public static final class Hora {
        public long ms;
        public double temperatura = Double.NaN, vientoKmh = Double.NaN, rachaKmh = Double.NaN;
        public double lluviaMm = Double.NaN, probLluvia = Double.NaN, probTormenta = Double.NaN;
        public String direccion = "", cielo = "";
    }

    public static final class Observacion {
        public String estacion = "", nombre = "", hora = "";
        public double lat, lon, km;
        public double temperatura = Double.NaN, vientoMs = Double.NaN, rachaMs = Double.NaN;
        public double direccion = Double.NaN, visibilidadKm = Double.NaN, lluviaMm = Double.NaN;
    }

    public static final class Informe {
        public Municipio municipio;
        public double kmMunicipio;
        public final List<Hora> horas = new ArrayList<>();
        public Observacion observacion;
        public List<AvisosAemet.Aviso> avisos;
        /** Por qué falta cada parte; null si no falta. */
        public String sinPrediccion, sinObservacion, sinAvisos;
    }

    private TiempoAemet() {
    }

    // ---- municipios

    /** Lee {@code municipios.csv}: código INE;lat;lon;nombre. Las filas malas se saltan. */
    public static List<Municipio> municipios(InputStream in) throws IOException {
        final List<Municipio> l = new ArrayList<>(8200);
        final BufferedReader r =
                new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        for (String s = r.readLine(); s != null; s = r.readLine()) {
            final String[] c = s.split(";", 4);
            if (s.startsWith("#") || c.length < 4)
                continue;
            try {
                l.add(new Municipio(c[0], Double.parseDouble(c[1]), Double.parseDouble(c[2]),
                        c[3]));
            } catch (NumberFormatException e) {
                // Fila mala: fuera.
            }
        }
        return l;
    }

    static Municipio masCercano(List<Municipio> l, double lat, double lon) {
        Municipio mejor = null;
        double d = Double.MAX_VALUE;
        for (Municipio m : l) {
            final double k = km(lat, lon, m.lat, m.lon);
            if (k < d) {
                d = k;
                mejor = m;
            }
        }
        return mejor;
    }

    // ---- todo junto

    /**
     * Todo lo de un punto. Nunca falla: lo que no se puede leer queda explicado en el informe. En
     * un hilo de trabajo.
     */
    public static Informe para(Aemet aemet, File carpeta, List<Municipio> municipios, double lat,
            double lon) {
        final Informe r = new Informe();
        final long ahora = System.currentTimeMillis();
        r.municipio = masCercano(municipios, lat, lon);
        if (r.municipio == null || km(lat, lon, r.municipio.lat, r.municipio.lon) > ALCANCE_KM) {
            r.municipio = null;
            r.sinPrediccion = "no hay ningún municipio cerca";
        } else {
            r.kmMunicipio = km(lat, lon, r.municipio.lat, r.municipio.lon);
            try {
                horas(new Dato(aemet, carpeta, "aemet_prediccion_" + r.municipio.ine,
                        "prediccion/especifica/municipio/horaria/" + r.municipio.ine,
                        PREDICCION_MS).obtener(true).datos, ahora, r.horas);
            } catch (IOException | RuntimeException e) {
                r.sinPrediccion = Aemet.explicar(e);
            }
        }
        try {
            r.observacion = observacion(aemet, carpeta, lat, lon);
            if (r.observacion == null)
                r.sinObservacion = "no hay ninguna estación con datos recientes cerca";
        } catch (IOException | RuntimeException e) {
            r.sinObservacion = Aemet.explicar(e);
        }
        try {
            r.avisos = AvisosAemet.en(new AvisosAemet(aemet, carpeta).obtener(true).datos, lat,
                    lon, ahora);
        } catch (IOException | RuntimeException e) {
            r.sinAvisos = Aemet.explicar(e);
        }
        return r;
    }

    /** Un documento JSON de AEMET guardado en disco. */
    static final class Dato extends Copia<Object> {
        private final Aemet aemet;
        private final String ruta;

        Dato(Aemet aemet, File carpeta, String nombre, String ruta, long caducidad) {
            super(new File(carpeta, nombre + ".json.gz"), caducidad);
            this.aemet = aemet;
            this.ruta = ruta;
        }

        @Override
        protected void descargar(OutputStream salida) throws IOException {
            aemet.volcar(ruta, salida, 4L * 1024 * 1024);
        }

        @Override
        protected Object interpretar(InputStream entrada) throws IOException {
            return Json.leer(Aemet.texto(todo(entrada)));
        }
    }

    static byte[] todo(InputStream in) throws IOException {
        final ByteArrayOutputStream b = new ByteArrayOutputStream(65536);
        final byte[] bloque = new byte[16384];
        for (int n = in.read(bloque); n >= 0; n = in.read(bloque))
            b.write(bloque, 0, n);
        return b.toByteArray();
    }

    // ---- predicción

    /** Las próximas {@link #HORAS} horas (y la que está en curso). Viento y racha en km/h. */
    static void horas(Object json, long ahora, List<Hora> salida) {
        final List<?> raiz = Json.lista(json);
        final Map<String, Object> pred = raiz == null || raiz.isEmpty() ? null
                : Json.mapa(Json.mapa(raiz.get(0)).get("prediccion"));
        final List<?> dias = pred == null ? null : Json.lista(pred.get("dia"));
        if (dias == null)
            throw new IllegalArgumentException("predicción sin días");
        final Map<Long, Hora> porHora = new TreeMap<>();
        for (Object o : dias) {
            final Map<String, Object> dia = Json.mapa(o);
            final String fecha = Json.texto(dia, "fecha");
            if (fecha.length() < 10)
                continue;
            final long base;
            try {
                base = Fechas.formato("yyyy-MM-dd", "Europe/Madrid")
                        .parse(fecha.substring(0, 10)).getTime();
            } catch (java.text.ParseException e) {
                continue;
            }
            for (int h = 0; h < 24; h++) {
                // Con el cambio de hora un día no tiene 24 h, pero AEMET numera por la del reloj.
                final long t = base + h * 3600_000L;
                if (t < ahora - 3600_000L || t > ahora + HORAS * 3600_000L)
                    continue;
                final Hora x = new Hora();
                x.ms = t;
                x.temperatura = numero(valor(dia, "temperatura", h));
                x.lluviaMm = numero(valor(dia, "precipitacion", h));
                x.probLluvia = numero(enTramo(dia, "probPrecipitacion", h));
                x.probTormenta = numero(enTramo(dia, "probTormenta", h));
                final Map<String, Object> cielo = entrada(dia, "estadoCielo", h);
                x.cielo = Json.texto(cielo, "descripcion");
                viento(dia, h, x);
                if (!Double.isNaN(x.temperatura) || !Double.isNaN(x.vientoKmh))
                    porHora.put(t, x);
            }
        }
        salida.addAll(porHora.values());
    }

    private static boolean esHora(Map<String, Object> m, int h) {
        final String p = Json.texto(m, "periodo");
        return p.length() <= 2 && !p.isEmpty() && p.matches("\\d+") && Integer.parseInt(p) == h;
    }

    private static Map<String, Object> entrada(Map<String, Object> dia, String campo, int h) {
        final List<?> l = Json.lista(dia.get(campo));
        if (l != null)
            for (Object o : l) {
                final Map<String, Object> m = Json.mapa(o);
                if (m != null && esHora(m, h))
                    return m;
            }
        return null;
    }

    private static String valor(Map<String, Object> dia, String campo, int h) {
        return Json.texto(entrada(dia, campo, h), "value");
    }

    /** Las probabilidades van por tramos de seis horas: «0208» es de 02 a 08. */
    private static String enTramo(Map<String, Object> dia, String campo, int h) {
        final List<?> l = Json.lista(dia.get(campo));
        if (l == null)
            return "";
        for (Object o : l) {
            final Map<String, Object> m = Json.mapa(o);
            final String p = Json.texto(m, "periodo");
            if (p.length() != 4 || !p.matches("\\d{4}"))
                continue;
            final int de = Integer.parseInt(p.substring(0, 2)), a = Integer.parseInt(p.substring(2));
            if (de < a ? h >= de && h < a : h >= de || h < a)
                return Json.texto(m, "value");
        }
        return "";
    }

    /**
     * En «vientoAndRachaMax» cada hora trae dos entradas: una con dirección y velocidad (el
     * viento) y otra con un solo valor (la racha).
     */
    private static void viento(Map<String, Object> dia, int h, Hora x) {
        final List<?> l = Json.lista(dia.get("vientoAndRachaMax"));
        if (l == null)
            return;
        for (Object o : l) {
            final Map<String, Object> m = Json.mapa(o);
            if (m == null || !esHora(m, h))
                continue;
            final List<?> dir = Json.lista(m.get("direccion"));
            final List<?> vel = Json.lista(m.get("velocidad"));
            if (vel != null && !vel.isEmpty()) {
                x.vientoKmh = numero(String.valueOf(vel.get(0)));
                x.direccion = dir == null || dir.isEmpty() ? "" : String.valueOf(dir.get(0));
            } else if (m.containsKey("value")) {
                x.rachaKmh = numero(Json.texto(m, "value"));
            }
        }
    }

    /** «Ip» (inapreciable) es cero; vacío, sin dato. */
    static double numero(String s) {
        final String t = s == null ? "" : s.trim();
        if ("ip".equalsIgnoreCase(t))
            return 0d;
        try {
            return t.isEmpty() ? Double.NaN : Double.parseDouble(t.replace(',', '.'));
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    // ---- observación

    /**
     * La lista de estaciones (unos 170 kB, guardada un mes) y las últimas 24 h de una sola
     * estación (unos 4 kB). Bajar todo el país son 7 MB: demasiado para el teléfono.
     */
    static Observacion observacion(Aemet aemet, File carpeta, double lat, double lon)
            throws IOException {
        final Object inventario = new Dato(aemet, carpeta, "aemet_estaciones",
                "valores/climatologicos/inventarioestaciones/todasestaciones", INVENTARIO_MS)
                .obtener(true).datos;
        IOException fallo = null;
        for (String id : estaciones(inventario, lat, lon, ESTACIONES)) {
            try {
                final Observacion o = ultima(new Dato(aemet, carpeta, "aemet_obs_" + id,
                        "observacion/convencional/datos/estacion/" + id, OBSERVACION_MS)
                        .obtener(true).datos, lat, lon);
                if (o != null)
                    return o;
            } catch (IOException e) {
                fallo = e;
            }
        }
        if (fallo != null)
            throw fallo;
        return null;
    }

    /** Los indicativos de las {@code n} estaciones más cercanas, a {@link #ALCANCE_KM} o menos. */
    static List<String> estaciones(Object inventario, double lat, double lon, int n) {
        final List<double[]> cerca = new ArrayList<>();
        final List<String> ids = new ArrayList<>();
        final List<?> l = Json.lista(inventario);
        if (l != null)
            for (Object o : l) {
                final Map<String, Object> m = Json.mapa(o);
                final String id = Json.texto(m, "indicativo");
                final double la = gms(Json.texto(m, "latitud"));
                final double lo = gms(Json.texto(m, "longitud"));
                // El indicativo va en la dirección: solo letras y cifras.
                if (Double.isNaN(la) || Double.isNaN(lo) || !id.matches("[0-9A-Z]{4,6}"))
                    continue;
                final double d = km(lat, lon, la, lo);
                if (d <= ALCANCE_KM) {
                    cerca.add(new double[] { d, ids.size() });
                    ids.add(id);
                }
            }
        Collections.sort(cerca, (a, b) -> Double.compare(a[0], b[0]));
        final List<String> r = new ArrayList<>();
        for (int i = 0; i < cerca.size() && r.size() < n; i++)
            r.add(ids.get((int) cerca.get(i)[1]));
        return r;
    }

    /** Grados, minutos y segundos como los escribe AEMET: «394924N», «0025309W». */
    static double gms(String s) {
        if (s == null || !s.matches("\\d{6,7}[NSEW]"))
            return Double.NaN;
        final int g = s.length() - 5; // cifras de los grados
        final double v = Integer.parseInt(s.substring(0, g))
                + Integer.parseInt(s.substring(g, g + 2)) / 60d
                + Integer.parseInt(s.substring(g + 2, g + 4)) / 3600d;
        final char h = s.charAt(s.length() - 1);
        return h == 'S' || h == 'W' ? -v : v;
    }

    /** La lectura más reciente del documento de una estación. Null si no hay ninguna. */
    static Observacion ultima(Object json, double lat, double lon) {
        Observacion mejor = null;
        final List<?> l = Json.lista(json);
        if (l == null)
            return null;
        for (Object o : l) {
            final Map<String, Object> m = Json.mapa(o);
            final double la = Json.numero(m, "lat"), lo = Json.numero(m, "lon");
            final String hora = Json.texto(m, "fint");
            if (Double.isNaN(la) || Double.isNaN(lo) || km(lat, lon, la, lo) > ALCANCE_KM
                    || (mejor != null && hora.compareTo(mejor.hora) <= 0))
                continue;
            final Observacion x = new Observacion();
            x.estacion = Json.texto(m, "idema");
            x.nombre = Json.texto(m, "ubi");
            x.hora = hora;
            x.lat = la;
            x.lon = lo;
            x.km = km(lat, lon, la, lo);
            x.temperatura = Json.numero(m, "ta");
            x.vientoMs = Json.numero(m, "vv");
            x.rachaMs = Json.numero(m, "vmax");
            x.direccion = Json.numero(m, "dv");
            x.visibilidadKm = Json.numero(m, "vis");
            x.lluviaMm = Json.numero(m, "prec");
            mejor = x;
        }
        return mejor;
    }

    // ---- texto

    private static final Locale ES = new Locale("es", "ES");

    /** Lo que enseña la pantalla Meteo: primero los avisos, luego lo medido y lo previsto. */
    public static String texto(Informe r, double lon) {
        final String huso = lon < -12d ? "Atlantic/Canary" : "Europe/Madrid";
        final SimpleDateFormat dia = Fechas.formato("EEE d HH:mm", huso);
        final SimpleDateFormat hora = Fechas.formato("EEE HH:mm", huso);
        final StringBuilder b = new StringBuilder();
        if (r.avisos != null && !r.avisos.isEmpty()) {
            b.append("AVISOS (Meteoalerta)\n");
            for (AvisosAemet.Aviso a : r.avisos) {
                b.append(a.nivel.toUpperCase(ES)).append(": ")
                        .append(a.titular.isEmpty() ? a.fenomeno : a.titular).append('\n');
                if (a.desde > 0 || a.hasta > 0)
                    b.append("   ").append(a.desde > 0 ? dia.format(new Date(a.desde)) : "…")
                            .append(" → ").append(a.hasta > 0 ? dia.format(new Date(a.hasta)) : "…")
                            .append('\n');
                if (!a.descripcion.isEmpty())
                    b.append("   ").append(a.descripcion).append('\n');
            }
        } else if (r.avisos != null) {
            b.append("Sin avisos de AEMET en este punto.\n");
        } else {
            b.append("Avisos no disponibles: ").append(r.sinAvisos).append('\n');
        }
        b.append('\n');
        final Observacion o = r.observacion;
        if (o != null) {
            b.append("MEDIDO · ").append(o.nombre)
                    .append(String.format(ES, " (a %.0f km)", o.km)).append('\n');
            final long t = Fechas.iso(o.hora);
            b.append(t == 0 ? o.hora : hora.format(new Date(t)) + " (hora local)").append('\n');
            b.append("Viento: ").append(ms(o.vientoMs));
            if (!Double.isNaN(o.direccion))
                b.append(String.format(Locale.ROOT, " de %03.0f°", o.direccion));
            b.append("\nRacha: ").append(ms(o.rachaMs))
                    .append(!Double.isNaN(o.rachaMs) && o.rachaMs * 3.6d >= RACHA_AVISO_KMH
                            ? "  (fuerte)" : "")
                    .append("\nTemperatura: ").append(dato(o.temperatura, "%.1f °C"))
                    .append("\nVisibilidad: ").append(dato(o.visibilidadKm, "%.0f km"))
                    .append("\nLluvia en la última hora: ").append(dato(o.lluviaMm, "%.1f mm"))
                    .append('\n');
        } else {
            b.append("Medida no disponible: ").append(r.sinObservacion).append('\n');
        }
        b.append('\n');
        if (r.municipio != null)
            b.append("PREVISTO · ").append(r.municipio.nombre)
                    .append(String.format(ES, " (a %.0f km)", r.kmMunicipio)).append('\n');
        if (!r.horas.isEmpty()) {
            for (Hora h : r.horas) {
                b.append(hora.format(new Date(h.ms))).append("  ")
                        .append(dato(h.temperatura, "%.0f °C")).append("  viento ")
                        .append(h.direccion).append(' ').append(dato(h.vientoKmh, "%.0f"));
                if (!Double.isNaN(h.rachaKmh))
                    b.append(String.format(ES, ", racha %.0f", h.rachaKmh))
                            .append(h.rachaKmh >= RACHA_AVISO_KMH ? " (fuerte)" : "");
                b.append(" km/h");
                if (h.probLluvia > 0)
                    b.append(String.format(ES, " · lluvia %.0f %%", h.probLluvia));
                if (h.probTormenta > 0)
                    b.append(String.format(ES, " · tormenta %.0f %%", h.probTormenta));
                if (!h.cielo.isEmpty())
                    b.append(" · ").append(h.cielo.toLowerCase(ES));
                b.append('\n');
            }
        } else {
            b.append("Predicción no disponible: ").append(r.sinPrediccion).append('\n');
        }
        if (racheado(r))
            b.append("\nHay rachas de 36 km/h (10 m/s) o más: por encima del límite habitual de"
                    + " un dron pequeño. Compruebe el de su aeronave.\n");
        return b.append("\nFuente: AEMET (© AEMET).").toString();
    }

    static boolean racheado(Informe r) {
        if (r.observacion != null && r.observacion.rachaMs * 3.6d >= RACHA_AVISO_KMH)
            return true;
        for (Hora h : r.horas)
            if (h.rachaKmh >= RACHA_AVISO_KMH)
                return true;
        return false;
    }

    private static String ms(double ms) {
        return Double.isNaN(ms) ? "no informado"
                : String.format(ES, "%.0f km/h (%.1f m/s)", ms * 3.6d, ms);
    }

    private static String dato(double v, String formato) {
        return Double.isNaN(v) ? "—" : String.format(ES, formato, v);
    }

    static double km(double la1, double lo1, double la2, double lo2) {
        final double f1 = Math.toRadians(la1), f2 = Math.toRadians(la2);
        final double df = f2 - f1, dl = Math.toRadians(lo2 - lo1);
        final double s = Math.sin(df / 2) * Math.sin(df / 2)
                + Math.cos(f1) * Math.cos(f2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 2 * 6371d * Math.asin(Math.sqrt(Math.min(1d, s)));
    }
}
