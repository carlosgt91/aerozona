package com.carlosgt.atak.aerozona.mapa;

import com.atakmap.coremap.maps.conversion.EGM96;
import com.atakmap.map.elevation.ElevationManager;
import com.atakmap.map.layer.feature.Feature.AltitudeMode;
import com.atakmap.map.layer.feature.geometry.Geometry;
import com.atakmap.map.layer.feature.geometry.LineString;
import com.atakmap.map.layer.feature.geometry.Point;
import com.atakmap.map.layer.feature.geometry.Polygon;
import com.atakmap.map.layer.feature.style.BasicFillStyle;
import com.atakmap.map.layer.feature.style.BasicPointStyle;
import com.atakmap.map.layer.feature.style.BasicStrokeStyle;
import com.atakmap.map.layer.feature.style.CompositeStyle;
import com.atakmap.map.layer.feature.style.LabelPointStyle;
import com.atakmap.map.layer.feature.style.Style;
import com.carlosgt.atak.aerozona.mapa.Dibujo.Forma;
import com.carlosgt.atak.aerozona.modelo.Anillo;
import com.carlosgt.atak.aerozona.modelo.Boletin;
import com.carlosgt.atak.aerozona.modelo.Ficha;
import com.carlosgt.atak.aerozona.modelo.Grupos;
import com.carlosgt.atak.aerozona.modelo.Limite;
import com.carlosgt.atak.aerozona.modelo.Obstaculos;
import com.carlosgt.atak.aerozona.modelo.Parte;
import com.carlosgt.atak.aerozona.modelo.Punto;
import com.carlosgt.atak.aerozona.modelo.Tendido;
import com.carlosgt.atak.aerozona.modelo.Zona;
import com.carlosgt.atak.aerozona.plan.Mision;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Convierte los datos en elementos del mapa, agrupados por clave de conjunto. */
public final class Pintor {

    /** Clases de conjunto: última parte de la clave. */
    public static final String PLANTA = "planta", VOLUMEN = "volumen", ETIQUETA = "etiqueta";

    private static final float LINEA_PX = 2f;
    private static final int RELLENO_PLANTA = alfa(0.09), RELLENO_PARED = alfa(0.19);
    /** Con extrusión negativa, ATAK baja las paredes hasta el terreno. */
    private static final double HASTA_EL_SUELO = -1d;

    private Pintor() {
    }

    private static int alfa(double fraccion) {
        return (int) Math.round(fraccion * 255d) << 24;
    }

    public static String clave(String capa, String grupo, String clase) {
        return capa + "|" + grupo + "|" + clase;
    }

    private static void poner(Map<String, List<Dibujo>> m, String clave, Dibujo d) {
        List<Dibujo> l = m.get(clave);
        if (l == null) {
            l = new ArrayList<>();
            m.put(clave, l);
        }
        l.add(d);
    }

    // ---- zonas

    /**
     * La clave de cada conjunto lleva al final de qué depende el filtro por misión (véase
     * {@link Mision#clase}), para poder apagar las zonas sin volver a dibujarlas.
     */
    public static Map<String, List<Dibujo>> zonas(String capa, Collection<Zona> zonas,
            boolean volumenes, Mision mision) {
        final Map<String, List<Dibujo>> m = new TreeMap<>();
        final List<Zona> aLaVista = new ArrayList<>();
        for (Zona z : zonas) {
            final String grupo = z.grupo();
            final long firma = z.firma();
            final int color = color(z, mision);
            final String filtro = filtro(z, mision);
            if (mision.veredicto(z) != Mision.Veredicto.OCULTA)
                aLaVista.add(z);
            // Del espacio aéreo solo se rellenan P y R: el resto taparía las zonas UAS.
            final boolean rellena = z.origen != Zona.Origen.AEREO || "aereo:P".equals(grupo)
                    || "aereo:R".equals(grupo);
            for (Parte p : z.partes) {
                poner(m, clave(capa, grupo, PLANTA) + filtro, new Dibujo(z.id, nombre(z), firma,
                        () -> new Forma(poligono(p, Double.NaN),
                                area(color, rellena ? RELLENO_PLANTA : 0))));
                if (volumenes)
                    poner(m, clave(capa, grupo, VOLUMEN) + filtro,
                            new Dibujo(z.id, nombre(z), firma, () -> volumen(z, p, color)));
            }
        }
        for (Zona z : rotulables(aLaVista)) {
            final String grupo = z.grupo();
            final int color = color(z, mision);
            final Parte mayor = z.mayor();
            final String rotulo = z.identificador.isEmpty() ? z.titulo() : z.identificador;
            poner(m, clave(capa, grupo, ETIQUETA) + filtro(z, mision),
                    new Dibujo(z.id, nombre(z), z.firma(), () -> {
                        final double[] c = mayor.exterior.centro();
                        return new Forma(new Point(c[1], c[0]), etiqueta(rotulo, color, 0f));
                    }));
        }
        return m;
    }

    private static final String NO_PERMITIDA = "!";

    private static String filtro(Zona z, Mision mision) {
        return "|" + Mision.clase(z)
                + (mision.veredicto(z) == Mision.Veredicto.NO_PERMITIDA ? NO_PERMITIDA : "");
    }

    /** Lo que la clave dice para el filtro por misión. Vacío si no depende de él. */
    public static String claseDeFiltro(String clave) {
        final String[] k = clave.split("\\|");
        return k.length < 4 ? "" : k[3].replace(NO_PERMITIDA, "");
    }

    private static int color(Zona z, Mision mision) {
        return Grupos.color(mision.veredicto(z) == Mision.Veredicto.NO_PERMITIDA
                ? "uas:PROHIBITED" : z.grupo());
    }

    /**
     * ENAIRE publica algunas zonas en varios registros con el mismo identificador. De cada una
     * se rotula solo el trozo mayor.
     */
    static Collection<Zona> rotulables(Collection<Zona> zonas) {
        final Map<String, Zona> m = new LinkedHashMap<>();
        for (Zona z : zonas) {
            final String logica = z.identificador.isEmpty() ? z.id
                    : z.capa + "|" + z.grupo() + "|" + z.identificador;
            final Zona otra = m.get(logica);
            if (otra == null || Math.abs(z.mayor().exterior.area())
                    > Math.abs(otra.mayor().exterior.area()))
                m.put(logica, z);
        }
        return m.values();
    }

    /** Lo que enseña el selector de ATAK: nombre y límites ya convertidos. */
    private static String nombre(Zona z) {
        return Ficha.rotuloSelector(z);
    }

    private static Style area(int color, int relleno) {
        final Style linea = new BasicStrokeStyle(color, LINEA_PX);
        return relleno == 0 ? linea : new CompositeStyle(new Style[] {
                new BasicFillStyle(relleno | (color & 0xFFFFFF)), linea });
    }

    /**
     * El volumen entre los dos límites. Sin techo publicado no se inventa uno: queda el plano del
     * suelo de la zona, sin paredes.
     */
    private static Forma volumen(Zona z, Parte p, int color) {
        final double[] centro = p.exterior.centro();
        final boolean desdeSuelo = !z.suelo.presente()
                || z.suelo.referencia == Limite.Referencia.SUPERFICIE;
        if (!z.techo.presente()) {
            if (desdeSuelo)
                return new Forma(poligono(p, Double.NaN), area(color, RELLENO_PARED));
            final boolean relativo = z.suelo.sobreElTerreno();
            return new Forma(poligono(p, altura(z.suelo, relativo, centro)),
                    area(color, RELLENO_PARED),
                    relativo ? AltitudeMode.Relative : AltitudeMode.Absolute, 0d);
        }
        // Los dos límites en la misma referencia; si no coinciden, en altitud absoluta.
        final boolean relativo = z.techo.sobreElTerreno()
                && (desdeSuelo || z.suelo.sobreElTerreno());
        final AltitudeMode modo = relativo ? AltitudeMode.Relative : AltitudeMode.Absolute;
        final double techo = altura(z.techo, relativo, centro);
        if (desdeSuelo)
            return new Forma(poligono(p, techo), area(color, RELLENO_PARED), modo, HASTA_EL_SUELO);
        final double suelo = altura(z.suelo, relativo, centro);
        if (techo <= suelo)
            return new Forma(poligono(p, suelo), area(color, RELLENO_PARED), modo, 0d);
        return new Forma(poligono(p, suelo), area(color, RELLENO_PARED), modo, techo - suelo);
    }

    /** Metros sobre el terreno, o sobre el elipsoide (que es lo que entiende el mapa). */
    private static double altura(Limite l, boolean relativo, double[] centro) {
        if (relativo)
            return l.metros();
        if (!l.sobreElTerreno())
            return EGM96.getHAE(centro[0], centro[1], l.metros());
        final double terreno = ElevationManager.getElevation(centro[0], centro[1], null);
        return (Double.isNaN(terreno) ? EGM96.getHAE(centro[0], centro[1], 0d) : terreno)
                + l.metros();
    }

    private static Geometry poligono(Parte p, double z) {
        final Polygon g = new Polygon(linea(p.exterior, z));
        for (Anillo h : p.huecos)
            g.addRing(linea(h, z));
        return g;
    }

    private static LineString linea(Anillo a, double z) {
        final boolean plano = Double.isNaN(z);
        final LineString l = new LineString(plano ? 2 : 3);
        for (int i = 0; i <= a.vertices(); i++) {
            final int k = i % a.vertices();
            if (plano)
                l.addPoint(a.lon[k], a.lat[k]);
            else
                l.addPoint(a.lon[k], a.lat[k], z);
        }
        return l;
    }

    /** @param bajar desplazamiento en píxeles hacia abajo, para no tapar el punto */
    private static Style etiqueta(String texto, int color, float bajar) {
        return new LabelPointStyle(texto, color, 0xA0000000, LabelPointStyle.ScrollMode.OFF, 0f,
                0f, bajar, 0, 0, 0f, false, Double.MAX_VALUE, 1f);
    }

    /** Sin esto, ATAK rotula el punto con su nombre y duplica nuestra etiqueta. */
    private static Style sinRotulo() {
        return new LabelPointStyle("", 0, 0, LabelPointStyle.ScrollMode.OFF);
    }

    // ---- puntos

    public static Map<String, List<Dibujo>> puntos(String capa, Collection<Punto> puntos) {
        final Map<String, List<Dibujo>> m = new TreeMap<>();
        for (Punto p : puntos)
            punto(m, capa, p.grupo, p.id, p.titulo(), p.titulo(), p.lat, p.lon, 22f);
        return m;
    }

    public static Map<String, List<Dibujo>> boletines(String capa, Collection<Boletin> boletines) {
        final Map<String, List<Dibujo>> m = new TreeMap<>();
        for (Boletin b : boletines)
            punto(m, capa, b.grupo(), idMetar(b), "METAR " + b.oaci, b.oaci, b.lat, b.lon, 30f);
        return m;
    }

    public static String idMetar(Boletin b) {
        return "metar:" + b.oaci;
    }

    private static void punto(Map<String, List<Dibujo>> m, String capa, String grupo, String id,
            String nombre, String rotulo, double lat, double lon, float tamano) {
        final int color = Grupos.color(grupo);
        final long firma = (id + nombre + rotulo + lat + lon).hashCode();
        poner(m, clave(capa, grupo, PLANTA), new Dibujo(id, nombre, firma,
                () -> new Forma(new Point(lon, lat), new CompositeStyle(new Style[] {
                        new BasicPointStyle(color, tamano), sinRotulo() }))));
        poner(m, clave(capa, grupo, ETIQUETA), new Dibujo(id, nombre, firma,
                () -> new Forma(new Point(lon, lat), etiqueta(rotulo, color, tamano))));
    }

    // ---- obstáculos

    public static Map<String, List<Dibujo>> obstaculos(String capa,
            Collection<Obstaculos.Uno> obstaculos, Collection<Tendido> tendidos) {
        final Map<String, List<Dibujo>> m = new TreeMap<>();
        for (Obstaculos.Uno o : obstaculos)
            punto(m, capa, o.grupo(), o.id(),
                    Grupos.nombre(o.grupo()) + " " + Math.round(o.altura) + " m",
                    Math.round(o.altura) + " m", o.lat, o.lon, 16f);
        for (Tendido t : tendidos) {
            final int color = Grupos.color(t.grupo());
            poner(m, clave(capa, t.grupo(), PLANTA), new Dibujo(t.id, Grupos.nombre(t.grupo()),
                    t.id.hashCode(), () -> {
                        final LineString l = new LineString(2);
                        for (int i = 0; i < t.lat.length; i++)
                            l.addPoint(t.lon[i], t.lat[i]);
                        return new Forma(l, new BasicStrokeStyle(color, LINEA_PX + 1f));
                    }));
        }
        return m;
    }
}
