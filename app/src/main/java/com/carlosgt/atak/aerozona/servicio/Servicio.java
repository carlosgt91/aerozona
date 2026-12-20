package com.carlosgt.atak.aerozona.servicio;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.atakmap.android.maps.MapView;
import com.atakmap.android.widgets.RootLayoutWidget;
import com.atakmap.coremap.log.Log;
import com.atakmap.map.AtakMapView;
import com.carlosgt.atak.aerozona.fuentes.Ad218;
import com.carlosgt.atak.aerozona.fuentes.Aemet;
import com.carlosgt.atak.aerozona.fuentes.TiempoAemet;
import com.carlosgt.atak.aerozona.fuentes.Caja;
import com.carlosgt.atak.aerozona.fuentes.Cuadricula;
import com.carlosgt.atak.aerozona.fuentes.Emplazamientos;
import com.carlosgt.atak.aerozona.fuentes.EspacioAereo;
import com.carlosgt.atak.aerozona.fuentes.FuenteObstaculos;
import com.carlosgt.atak.aerozona.fuentes.Metar;
import com.carlosgt.atak.aerozona.fuentes.Notam;
import com.carlosgt.atak.aerozona.fuentes.Tendidos;
import com.carlosgt.atak.aerozona.fuentes.ZonasUas;
import com.carlosgt.atak.aerozona.mapa.Almacen;
import com.carlosgt.atak.aerozona.mapa.Dibujo;
import com.carlosgt.atak.aerozona.mapa.Escala;
import com.carlosgt.atak.aerozona.mapa.Geocercas;
import com.carlosgt.atak.aerozona.mapa.Pintor;
import com.carlosgt.atak.aerozona.modelo.Boletin;
import com.carlosgt.atak.aerozona.modelo.Ficha;
import com.carlosgt.atak.aerozona.modelo.Grupos;
import com.carlosgt.atak.aerozona.modelo.Obstaculos;
import com.carlosgt.atak.aerozona.modelo.Punto;
import com.carlosgt.atak.aerozona.modelo.Tendido;
import com.carlosgt.atak.aerozona.modelo.Vigilancia;
import com.carlosgt.atak.aerozona.modelo.Zona;
import com.carlosgt.atak.aerozona.plan.Mision;
import com.carlosgt.atak.aerozona.red.Copia;
import com.carlosgt.atak.aerozona.red.ErrorRed;
import com.carlosgt.atak.aerozona.red.Hilos;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import com.atakmap.android.maps.Marker;
import com.atakmap.coremap.maps.coords.GeoPoint;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;

import gov.tak.api.widgets.IMapWidget;
import gov.tak.api.widgets.IParentWidget;
import gov.tak.api.widgets.IScaleWidget2;

/**
 * Une el mapa con las fuentes: mira qué se ve, pide lo que falta y lo manda dibujar. Cada capa va
 * en su hilo, para que una fuente lenta o caída no pare a las demás.
 */
public final class Servicio {

    private static final String ETIQUETA = "AeroZona";
    private static final long QUIETO_MS = 400, REVISION_MS = 60_000;
    private static final long REINTENTO_MS = 5 * 60_000, ENTRE_METAR_MS = 20_000;
    private static final int CUADRICULAS = 48, OBSTACULOS_A_LA_VEZ = 1500;
    /** Con descargas por medio, se dibuja lo que ya haya cada poco. */
    private static final long AVANCE_MS = 3000;
    private static final double ESCALA_DESCONOCIDA_PULGADAS = 1d;

    /** Se llama en el hilo principal cuando cambia el estado de alguna capa. */
    public interface Oyente {
        void cambio();
    }

    private final Context contextoPlugin;
    private final MapView mapa;
    private final File copias;
    private final Ajustes ajustes;
    private final Planificador planificador;
    private final Handler principal = new Handler(Looper.getMainLooper());
    private final Map<Capa, Trabajo> trabajos = new EnumMap<>(Capa.class);
    private final Almacen almacen, almacenObstaculos;
    private final File raiz;
    private final Geocercas geocercas;
    private final ScheduledExecutorService meteo = Hilos.uno("meteo");
    private List<TiempoAemet.Municipio> municipios;
    /** Lo que hay que decir al arrancar; null si nada. */
    private String avisoInicial;
    private volatile Vista vista;
    private volatile boolean parado;
    private volatile Ad218 ad218 = new Ad218();
    private IScaleWidget2 barra;
    private boolean inclinado;
    private Oyente oyente;

    /**
     * @param contextoPlugin para leer los ficheros del APK
     * @param iconoDespegue recurso del plugin
     * @param avisoToque lo que se pide al elegir el despegue en el mapa
     */
    public Servicio(Context contextoPlugin, MapView mapa, int iconoDespegue, String avisoToque) {
        this.contextoPlugin = contextoPlugin;
        this.mapa = mapa;
        ajustes = new Ajustes(mapa.getContext());
        geocercas = new Geocercas(mapa);
        if (ajustes.primeraVez())
            avisoInicial = Migracion.desde1x(mapa.getContext(), geocercas);
        planificador = new Planificador(contextoPlugin, mapa, ajustes, geocercas, iconoDespegue,
                avisoToque, this::aplicarAjustes);
        raiz = new File(mapa.getContext().getFilesDir(), "aerozona2");
        copias = new File(raiz, "copias");
        final File bases = new File(raiz, "mapa");
        if ((!copias.isDirectory() && !copias.mkdirs()) || (!bases.isDirectory() && !bases.mkdirs()))
            Log.e(ETIQUETA, "no se puede crear la carpeta de datos");
        almacen = new Almacen(mapa, bases, "zonas", "AeroZona", this::visible);
        almacenObstaculos =
                new Almacen(mapa, bases, "obstaculos", "AeroZona: obstáculos", this::visible);
        trabajos.put(Capa.UAS, new TrabajoUas());
        trabajos.put(Capa.NOTAM, new TrabajoNotam());
        trabajos.put(Capa.AEREO, new TrabajoAereo());
        trabajos.put(Capa.PUNTOS, new TrabajoPuntos());
        trabajos.put(Capa.OBSTACULOS, new TrabajoObstaculos());
        trabajos.put(Capa.METAR, new TrabajoMetar());
    }

    // ---- hilo principal

    public void arrancar() {
        planificador.arrancar(); // la primera capa, para que las zonas queden encima
        almacen.arrancar();
        almacenObstaculos.arrancar();
        barra = buscarBarra((IMapWidget) mapa.getComponentExtra("rootLayoutWidget"));
        if (barra != null)
            barra.addOnTextChangedListener(alCambiarEscala);
        mapa.addOnMapMovedListener(alMover);
        trabajos.get(Capa.PUNTOS).encolar(() -> {
            try (InputStream in = contextoPlugin.getAssets().open("ad218.csv")) {
                ad218 = Ad218.leer(in);
            } catch (IOException e) {
                Log.e(ETIQUETA, "sin la tabla de frecuencias", e);
            }
        });
        revision.run();
    }

    public void parar() {
        parado = true;
        principal.removeCallbacksAndMessages(null);
        mapa.removeOnMapMovedListener(alMover);
        if (barra != null)
            barra.removeOnTextChangedListener(alCambiarEscala);
        for (Trabajo t : trabajos.values())
            t.hilo.shutdownNow();
        meteo.shutdownNow();
        almacen.parar();
        almacenObstaculos.parar();
        planificador.parar();
        oyente = null;
    }

    private final Runnable revision = new Runnable() {
        @Override
        public void run() {
            principal.removeCallbacks(this);
            principal.postDelayed(this, REVISION_MS);
            revisar();
            planificador.revisar();
        }
    };
    private final Runnable quieto = this::revisar;

    private final AtakMapView.OnMapMovedListener alMover = (v, animado) -> {
        principal.removeCallbacks(quieto);
        principal.postDelayed(quieto, QUIETO_MS);
        final boolean ahora = v.getMapTilt() > Vista.INCLINACION_ETIQUETAS;
        if (ahora != inclinado) {
            inclinado = ahora;
            principal.post(this::mirar);
        }
    };
    // Puede llegar en el hilo que dibuja.
    private final IScaleWidget2.OnTextChangedListener alCambiarEscala =
            b -> principal.post(this::mirar);

    /** Toma nota de lo que se ve y ajusta qué conjuntos se enseñan. */
    private void mirar() {
        if (parado)
            return;
        Escala e = barra != null && barra.isVisible() ? Escala.leer(barra.getText()) : null;
        if (e == null) // barra oculta en los ajustes de ATAK: lo que mediría una pulgada
            e = Escala.deMetros(mapa.getMapResolution() * ESCALA_DESCONOCIDA_PULGADAS
                    * mapa.getResources().getDisplayMetrics().xdpi);
        // No vale mapa.getBounds(): inclinado, da una caja que puede no contener ni el centro.
        final double lat = mapa.getLatitude(), lon = mapa.getLongitude();
        final double radio = mapa.getMapResolution()
                * Math.hypot(mapa.getWidth(), mapa.getHeight()) / 2d;
        vista = new Vista(Caja.alrededor(lat, lon, radio), lat, lon, e, mapa.getMapTilt());
        almacen.revisarVisibilidad();
        almacenObstaculos.revisarVisibilidad();
        avisar(); // la cabecera puede medir desde el centro del mapa
    }

    private void avisar() {
        if (oyente != null)
            oyente.cambio();
    }

    private void revisar() {
        mirar();
        for (Trabajo t : trabajos.values())
            t.pedir();
    }

    private static IScaleWidget2 buscarBarra(IMapWidget w) {
        if (w instanceof IScaleWidget2)
            return (IScaleWidget2) w;
        if (w instanceof IParentWidget)
            for (IMapWidget hijo : ((IParentWidget) w).getChildren()) {
                final IScaleWidget2 b = buscarBarra(hijo);
                if (b != null)
                    return b;
            }
        return null;
    }

    private boolean visible(String clave, boolean ahora) {
        final Vista v = vista;
        return v != null && v.visible(ajustes, planificador.mision(), clave, ahora);
    }

    // ---- para el panel, en el hilo principal

    public void oyente(Oyente o) {
        oyente = o;
    }

    public Ajustes ajustes() {
        return ajustes;
    }

    public Planificador planificador() {
        return planificador;
    }

    /** Después de cambiar un ajuste. */
    public void aplicarAjustes() {
        revisar();
    }

    /** Olvida las esperas tras un fallo y vuelve a intentarlo ya. */
    public void reintentar() {
        for (Trabajo t : trabajos.values())
            t.noAntesDe = 0;
        revisar();
    }

    /**
     * Qué pasa con una capa, en una línea: cuántos hay, de cuándo son, si algo ha fallado y
     * cuántos no se ven por los filtros.
     */
    public String estado(Capa c) {
        if (!ajustes.encendida(c))
            return "Apagada";
        final StringBuilder b = new StringBuilder(trabajos.get(c).estado);
        final Vista v = vista;
        if (v != null && !v.escala.dentro(ajustes.umbral(c), false))
            b.insert(0, "Acerque el mapa a " + ajustes.umbral(c) + " " + v.escala.unidad
                    + " o menos para verla · ");
        final int ocultas = c == Capa.UAS ? ocultas() : 0;
        if (ocultas > 0)
            b.append(" · ").append(ocultas).append(" ocultas por la misión");
        int quitados = 0;
        final Set<String> fuera = ajustes.ocultos(c);
        for (Map.Entry<String, Integer> e : recuento(c).entrySet())
            if (fuera.contains(e.getKey()))
                quitados += e.getValue();
        if (quitados > 0)
            b.append(" · ").append(quitados).append(" sin mostrar por el filtro de ")
                    .append(c.grupos);
        return b.toString();
    }

    /** Cuántos elementos cargados hay de cada grupo (tipo o clase) de una capa. */
    public Map<String, Integer> recuento(Capa c) {
        final Map<String, Integer> m = new TreeMap<>();
        for (String g : trabajos.get(c).grupos())
            m.put(g, m.containsKey(g) ? m.get(g) + 1 : 1);
        return m;
    }

    /** Enciende o apaga todas las capas a la vez. */
    public void todas(boolean si) {
        for (Capa c : Capa.values())
            ajustes.encender(c, si);
        revisar();
    }

    // ---- el punto de medida

    /** La posición propia o el centro del mapa, según los ajustes. Null si no hay posición. */
    public double[] puntoDeMedida() {
        if (!ajustes.medirDesdePosicion())
            return new double[] { mapa.getLatitude(), mapa.getLongitude() };
        final Marker yo = mapa.getSelfMarker();
        final GeoPoint p = yo == null || yo.getGroup() == null ? null : yo.getPoint();
        return p == null || !p.isValid() ? null
                : new double[] { p.getLatitude(), p.getLongitude() };
    }

    private static final Capa[] CON_ZONAS = { Capa.UAS, Capa.NOTAM, Capa.AEREO };

    /** Lo que hay en el punto de medida, para la cabecera y su detalle. */
    private static final class EnElPunto {
        final List<Zona> zonas = new ArrayList<>(), notam = new ArrayList<>();
        final List<String> sinMirar = new ArrayList<>();
    }

    /** Null si no hay punto de medida. */
    private EnElPunto enElPunto() {
        final double[] p = puntoDeMedida();
        if (p == null)
            return null;
        final EnElPunto e = new EnElPunto();
        for (Capa c : CON_ZONAS) {
            final TrabajoZonas t = (TrabajoZonas) trabajos.get(c);
            if (!ajustes.encendida(c)) {
                e.sinMirar.add(c.titulo + " (apagada)");
                continue;
            }
            if (!t.cubre(p[0], p[1])) {
                e.sinMirar.add(c.titulo + " (sin datos aquí)");
                continue;
            }
            for (Zona z : t.dibujadas.values())
                if (z.contiene(p[0], p[1]))
                    (c == Capa.NOTAM ? e.notam : e.zonas).add(z);
        }
        final java.util.Comparator<Zona> grave =
                (x, y) -> Grupos.gravedad(y.grupo()) - Grupos.gravedad(x.grupo());
        Collections.sort(e.zonas, grave);
        Collections.sort(e.notam, grave);
        return e;
    }

    private static final String SIN_POSICION =
            "ATAK no tiene su posición. Puede medir desde el centro del mapa en Ajustes.";

    /**
     * La cabecera del panel, en tres líneas como mucho (§11.2, punto 1): la zona más restrictiva
     * del punto de medida, cuántas más hay y qué fuentes faltan, y la frecuencia. El resto, en
     * {@link #cabeceraDetalle()}, al tocarla. Un mapa vacío nunca puede parecer un cielo libre.
     */
    public String cabecera() {
        final EnElPunto e = enElPunto();
        if (e == null)
            return SIN_POSICION;
        final StringBuilder b = new StringBuilder(
                ajustes.medirDesdePosicion() ? "Su posición: " : "Centro del mapa: ");
        final int mas;
        if (!e.zonas.isEmpty()) {
            b.append(Ficha.rotuloSelector(e.zonas.get(0)));
            mas = e.zonas.size() - 1 + e.notam.size();
        } else if (!e.notam.isEmpty()) {
            b.append("NOTAM ").append(e.notam.get(0).identificador);
            mas = e.notam.size() - 1;
        } else {
            b.append("ninguna zona de las capas cargadas");
            mas = 0;
        }
        final StringBuilder segunda = new StringBuilder();
        if (mas > 0)
            segunda.append("y ").append(mas).append(" más");
        if (!e.sinMirar.isEmpty()) {
            if (segunda.length() > 0)
                segunda.append(" · ");
            segunda.append("Sin comprobar: ");
            for (int i = 0; i < e.sinMirar.size(); i++)
                segunda.append(i == 0 ? "" : ", ")
                        .append(e.sinMirar.get(i).replaceFirst(" \\(.*", ""));
        }
        if (segunda.length() > 0)
            b.append('\n').append(segunda);
        for (Zona z : e.zonas)
            if (!z.frecuencia.isEmpty()) {
                b.append('\n').append(z.servicio.isEmpty() ? z.titulo() : z.servicio)
                        .append(' ').append(z.frecuencia);
                break;
            }
        return b.toString();
    }

    /**
     * El detalle de la cabecera: hasta 3 zonas, las más restrictivas primero; hasta 3 NOTAM y el
     * resto contado; hasta 2 frecuencias, y qué fuentes no se han podido mirar y por qué.
     */
    public String cabeceraDetalle() {
        final EnElPunto e = enElPunto();
        if (e == null)
            return SIN_POSICION;
        final StringBuilder b = new StringBuilder(
                ajustes.medirDesdePosicion() ? "En su posición" : "En el centro del mapa");
        if (e.zonas.isEmpty() && e.notam.isEmpty())
            b.append(": ninguna zona de las capas cargadas.");
        else
            b.append(':');
        for (int i = 0; i < Math.min(3, e.zonas.size()); i++)
            b.append("\n• ").append(Ficha.rotuloSelector(e.zonas.get(i)));
        if (e.zonas.size() > 3)
            b.append("\n• y ").append(e.zonas.size() - 3).append(" zonas más");
        for (int i = 0; i < Math.min(3, e.notam.size()); i++)
            b.append("\n• NOTAM ").append(e.notam.get(i).identificador).append(" (")
                    .append(Grupos.nombre(e.notam.get(i).grupo()).toLowerCase(Locale.ROOT))
                    .append(')');
        if (e.notam.size() > 3)
            b.append("\n• y ").append(e.notam.size() - 3).append(" NOTAM más");
        int frecuencias = 0;
        for (Zona z : e.zonas)
            if (!z.frecuencia.isEmpty() && frecuencias++ < 2)
                b.append("\nFrecuencia: ").append(z.servicio.isEmpty() ? z.titulo() : z.servicio)
                        .append(' ').append(z.frecuencia);
        if (!e.sinMirar.isEmpty())
            b.append("\nSin comprobar: ").append(String.join(", ", e.sinMirar)).append('.');
        return b.toString();
    }

    // ---- geocercas

    public Geocercas geocercas() {
        return geocercas;
    }

    /** Las zonas cargadas, por identificador, para ver si las geocercas siguen valiendo. */
    public Map<String, Zona> zonasCargadas() {
        final Map<String, Zona> m = new HashMap<>();
        for (Capa c : CON_ZONAS)
            m.putAll(((TrabajoZonas) trabajos.get(c)).dibujadas);
        return m;
    }

    public Zona zona(String id) {
        return zonasCargadas().get(id);
    }

    /** Hace una geocerca de una zona. Null si se ha podido; si no, por qué. */
    public String geocerca(Zona z, boolean salir) {
        final double[] p = puntoDeMedida();
        final com.carlosgt.atak.aerozona.modelo.Parte parte = Vigilancia.parte(z,
                p == null ? mapa.getLatitude() : p[0], p == null ? mapa.getLongitude() : p[1]);
        return parte == null ? "la zona no tiene contorno"
                : geocercas.crear(parte.exterior, z.titulo(), salir, Vigilancia.de(z));
    }

    /** Lo que se dice una sola vez al arrancar, o null. */
    public String avisoInicial() {
        final String a = avisoInicial;
        avisoInicial = null;
        return a;
    }

    // ---- datos guardados

    /** Lo que ocupa en disco todo lo guardado, en bytes. */
    public long ocupado() {
        return tamano(raiz);
    }

    private static long tamano(File f) {
        if (f.isFile())
            return f.length();
        long t = 0;
        final File[] l = f.listFiles();
        if (l != null)
            for (File h : l)
                t += tamano(h);
        return t;
    }

    // ---- Meteo

    public interface AlTerminarMeteo {
        void texto(String t);
    }

    /** Pide a AEMET el tiempo del punto de medida. El resultado llega en el hilo principal. */
    public void meteo(AlTerminarMeteo a) {
        final Aemet aemet = new Aemet(ajustes.claveAemet());
        final double[] p = puntoDeMedida();
        if (p == null) {
            a.texto("ATAK no tiene su posición. Puede medir desde el centro del mapa en Ajustes.");
            return;
        }
        try {
            meteo.execute(Hilos.protegida(() -> {
                if (municipios == null)
                    try (InputStream in = contextoPlugin.getAssets().open("municipios.csv")) {
                        municipios = TiempoAemet.municipios(in);
                    } catch (IOException e) {
                        municipios = Collections.emptyList();
                    }
                final String t = TiempoAemet.texto(
                        TiempoAemet.para(aemet, copias, municipios, p[0], p[1]), p[1]);
                principal.post(() -> {
                    if (!parado)
                        a.texto(t);
                });
            }));
        } catch (RejectedExecutionException e) {
            // Parado.
        }
    }

    /** Las zonas UAS cargadas que el filtro por misión no enseña. */
    private int ocultas() {
        final Mision m = planificador.mision();
        int n = 0;
        if (m.activa)
            for (Zona z : ((TrabajoZonas) trabajos.get(Capa.UAS)).dibujadas.values())
                if (m.veredicto(z) == Mision.Veredicto.OCULTA)
                    n++;
        return n;
    }

    public String unidad() {
        final Vista v = vista;
        return v == null ? "km" : v.escala.unidad;
    }

    /** La ficha de un elemento tocado, o null si ya no está. */
    public Ficha ficha(String id) {
        for (Trabajo t : trabajos.values()) {
            final Ficha f = t.ficha(id);
            if (f != null)
                return f;
        }
        return null;
    }

    // ---- capas

    private abstract class Trabajo {
        final Capa capa;
        final ScheduledExecutorService hilo;
        private final AtomicBoolean pendiente = new AtomicBoolean();
        volatile long noAntesDe;
        volatile String estado = "Cargando…";

        Trabajo(Capa capa) {
            this.capa = capa;
            hilo = Hilos.uno(capa.name());
        }

        void encolar(Runnable r) {
            if (parado)
                return;
            try {
                hilo.execute(Hilos.protegida(r));
            } catch (RejectedExecutionException e) {
                // Parado.
            }
        }

        /** Varias peticiones seguidas se quedan en una. */
        void pedir() {
            final Vista v = vista;
            if (v == null || !ajustes.encendida(capa) || !v.escala.dentro(ajustes.umbral(capa), true)
                    || !pendiente.compareAndSet(false, true))
                return;
            encolar(() -> {
                pendiente.set(false);
                final Vista actual = vista;
                if (parado || actual == null)
                    return;
                try {
                    trabajar(actual);
                } catch (IOException e) {
                    fallo(e);
                }
            });
        }

        boolean conRed() {
            return System.currentTimeMillis() >= noAntesDe;
        }

        void esperar(long ms) {
            noAntesDe = System.currentTimeMillis() + ms;
        }

        void fallo(Exception e) {
            if (!(e instanceof ErrorRed)
                    || ((ErrorRed) e).motivo != ErrorRed.Motivo.SIN_DESCARGAR)
                anotar("Sin datos de " + fuente() + ": " + ErrorRed.explicar(e));
            if (conRed())
                esperar(REINTENTO_MS);
        }

        String fuente() {
            return capa == Capa.METAR ? "aviationweather.gov" : "ENAIRE";
        }

        void anotar(String texto) {
            if (texto.equals(estado))
                return;
            estado = texto;
            principal.post(() -> {
                if (oyente != null)
                    oyente.cambio();
            });
        }

        /** «120 · datos del 16/12 09:40», y si no se pudo renovar, por qué. */
        void anotar(String cuantos, long descargado, Exception fallo) {
            if (fallo != null && conRed())
                esperar(REINTENTO_MS);
            anotar(cuantos + " · datos del " + Ficha.fechaLocal(descargado)
                    + (fallo == null ? "" : " · sin renovar: " + ErrorRed.explicar(fallo)));
        }

        void publicar(Map<String, List<Dibujo>> dibujos) {
            if (!parado)
                (capa == Capa.OBSTACULOS ? almacenObstaculos : almacen)
                        .publicar(capa.name() + "|", dibujos);
        }

        abstract void trabajar(Vista v) throws IOException;

        abstract Ficha ficha(String id);

        /** El grupo de cada elemento cargado, para contarlos. */
        List<String> grupos() {
            return Collections.emptyList();
        }
    }

    /** Capas hechas de zonas. */
    private abstract class TrabajoZonas extends Trabajo {
        /** Se sustituye entera; el panel la lee desde otro hilo. */
        volatile Map<String, Zona> dibujadas = new HashMap<>();

        TrabajoZonas(Capa c) {
            super(c);
        }

        void dibujar(Map<String, Zona> zonas) {
            dibujadas = zonas;
            datos = true;
            publicar(Pintor.zonas(capa.name(), zonas.values(), ajustes.volumenes(capa),
                    planificador.mision()));
        }

        @Override
        List<String> grupos() {
            final List<String> l = new ArrayList<>();
            for (Zona z : dibujadas.values())
                l.add(z.grupo());
            return l;
        }

        /** Si lo cargado cubre el punto. Las de todo el país, en cuanto hay datos. */
        boolean cubre(double lat, double lon) {
            return datos;
        }

        /** Si ya hay algo cargado, aunque esté vacío. */
        volatile boolean datos;

        @Override
        Ficha ficha(String id) {
            final Zona z = dibujadas.get(id);
            return z == null ? null : Ficha.de(z, ad218, planificador.mision().gestiones(z));
        }
    }

    /** «Ninguna zona en esta parte del mapa», «1 zona», «12 zonas». */
    static String cuantas(int n, String una, String varias) {
        if (n == 0)
            return (una.endsWith("a") ? "Ninguna " : "Ningún ") + una + " en esta parte del mapa";
        return n + " " + (n == 1 ? una : varias);
    }

    private static Map<String, Zona> vigentes(Collection<Zona> zonas) {
        final Map<String, Zona> m = new LinkedHashMap<>();
        final long ahora = System.currentTimeMillis();
        for (Zona z : zonas)
            if (z.vigente(ahora))
                m.put(z.id, z);
        return m;
    }

    /** Milisegundos hasta que la próxima zona empiece o caduque. */
    static long proximoCambio(Collection<Zona> zonas, long ahora) {
        long falta = Long.MAX_VALUE;
        for (Zona z : zonas) {
            if (z.desde > ahora)
                falta = Math.min(falta, z.desde - ahora);
            if (z.hasta >= ahora && z.hasta != 0) // el último instante aún está vigente
                falta = Math.min(falta, z.hasta - ahora + 1);
        }
        return falta;
    }

    private final class TrabajoUas extends TrabajoZonas {
        private Map<Cuadricula, Copia.Resultado<List<Zona>>> leidas = new HashMap<>();
        private volatile Set<Cuadricula> cubiertas = Collections.emptySet();

        TrabajoUas() {
            super(Capa.UAS);
        }

        @Override
        boolean cubre(double lat, double lon) {
            for (Cuadricula c : cubiertas)
                if (c.contiene(lat, lon))
                    return true;
            return false;
        }

        @Override
        void trabajar(Vista v) {
            final Caja caja = v.caja.ampliada(0.25d, 0.1d);
            final List<Cuadricula> todas = Cuadricula.para(caja, v.lat, v.lon, Integer.MAX_VALUE);
            final List<Cuadricula> cuadriculas =
                    todas.subList(0, Math.min(CUADRICULAS, todas.size()));
            final Map<Cuadricula, Copia.Resultado<List<Zona>>> actuales = new LinkedHashMap<>();
            final List<Cuadricula> faltan = new ArrayList<>();
            // Primero lo que ya está en memoria o en disco.
            for (Cuadricula c : cuadriculas) {
                final ZonasUas fuente = new ZonasUas(copias, c);
                final Copia.Resultado<List<Zona>> enMemoria = leidas.get(c);
                if (enMemoria != null)
                    actuales.put(c, enMemoria);
                else if (fuente.guardada())
                    leer(fuente, c, false, actuales);
                if (!actuales.containsKey(c) || fuente.caducada())
                    faltan.add(c);
            }
            leidas = actuales;
            final boolean recortada = todas.size() > cuadriculas.size();
            mostrar(recortada, conRed() ? faltan.size() : 0, null);
            Exception fallo = null;
            long ultimo = System.currentTimeMillis();
            for (int i = 0; i < faltan.size() && conRed(); i++) {
                // Si el mapa se ha ido a otro sitio, lo que falta ya no es esto.
                if (parado || vista != v)
                    break;
                fallo = leer(new ZonasUas(copias, faltan.get(i)), faltan.get(i), true, actuales);
                if (fallo != null)
                    esperar(REINTENTO_MS);
                if (System.currentTimeMillis() - ultimo > AVANCE_MS) {
                    ultimo = System.currentTimeMillis();
                    mostrar(recortada, faltan.size() - i - 1, fallo);
                }
            }
            if (!faltan.isEmpty())
                mostrar(recortada, 0, fallo);
        }

        private Exception leer(ZonasUas fuente, Cuadricula c, boolean red,
                Map<Cuadricula, Copia.Resultado<List<Zona>>> destino) {
            try {
                final Copia.Resultado<List<Zona>> r = fuente.obtener(red);
                destino.put(c, r);
                return r.fallo;
            } catch (IOException e) {
                return e;
            }
        }

        private void mostrar(boolean recortada, int quedan, Exception fallo) {
            final List<Zona> zonas = new ArrayList<>();
            long masVieja = Long.MAX_VALUE;
            for (Copia.Resultado<List<Zona>> r : leidas.values()) {
                zonas.addAll(r.datos);
                masVieja = Math.min(masVieja, r.descargado);
            }
            final Map<String, Zona> unicas = vigentes(zonas);
            cubiertas = new java.util.HashSet<>(leidas.keySet());
            dibujar(unicas);
            if (leidas.isEmpty() && fallo != null) {
                anotar("Sin datos de ENAIRE: " + ErrorRed.explicar(fallo));
                return;
            }
            final String aviso = recortada ? " · no caben todas: acerque el mapa" : "";
            if (quedan > 0)
                anotar(cuantas(unicas.size(), "zona", "zonas") + " · descargando…" + aviso);
            else if (leidas.isEmpty())
                anotar(conRed() ? "El mapa no está sobre España" : estado);
            else
                anotar(cuantas(unicas.size(), "zona", "zonas") + aviso, masVieja, fallo);
        }
    }

    private final class TrabajoNotam extends TrabajoZonas {
        private Copia.Resultado<List<Zona>> leidos;
        private final Runnable alCambiar = this::pedir;

        TrabajoNotam() {
            super(Capa.NOTAM);
        }

        @Override
        void trabajar(Vista v) throws IOException {
            final Notam fuente = new Notam(copias);
            if (leidos == null || (fuente.caducada() && conRed()))
                leidos = fuente.obtener(conRed());
            // Los que caducan desaparecen y los que empiezan aparecen, a su hora.
            final Map<String, Zona> m = vigentes(leidos.datos);
            final long falta = proximoCambio(leidos.datos, System.currentTimeMillis());
            if (falta < REVISION_MS) {
                principal.removeCallbacks(alCambiar);
                principal.postDelayed(alCambiar, falta);
            }
            dibujar(m);
            anotar(m.isEmpty() ? "Ningún NOTAM vigente"
                    : m.size() + (m.size() == 1 ? " vigente" : " vigentes"),
                    leidos.descargado, leidos.fallo);
        }
    }

    private final class TrabajoAereo extends TrabajoZonas {
        private Copia.Resultado<List<Zona>> leido;

        TrabajoAereo() {
            super(Capa.AEREO);
        }

        @Override
        void trabajar(Vista v) throws IOException {
            final EspacioAereo fuente = new EspacioAereo(copias);
            if (leido == null || (fuente.caducada() && conRed()))
                leido = fuente.obtener(conRed());
            dibujar(vigentes(leido.datos));
            anotar(cuantas(leido.datos.size(), "zona", "zonas"), leido.descargado, leido.fallo);
        }
    }

    private final class TrabajoPuntos extends Trabajo {
        private volatile Copia.Resultado<List<Punto>> leidos;

        TrabajoPuntos() {
            super(Capa.PUNTOS);
        }

        @Override
        void trabajar(Vista v) throws IOException {
            final Emplazamientos fuente = new Emplazamientos(copias);
            if (leidos == null || (fuente.caducada() && conRed()))
                leidos = fuente.obtener(conRed());
            publicar(Pintor.puntos(capa.name(), leidos.datos));
            anotar(cuantas(leidos.datos.size(), "punto", "puntos"), leidos.descargado,
                    leidos.fallo);
        }

        @Override
        List<String> grupos() {
            final List<String> l = new ArrayList<>();
            final Copia.Resultado<List<Punto>> r = leidos;
            if (r != null)
                for (Punto p : r.datos)
                    l.add(p.grupo);
            return l;
        }

        @Override
        Ficha ficha(String id) {
            if (leidos != null)
                for (Punto p : leidos.datos)
                    if (p.id.equals(id))
                        return Ficha.de(p);
            return null;
        }
    }

    private final class TrabajoObstaculos extends Trabajo {
        private Copia.Resultado<Obstaculos> leidos;
        private Tendidos tendidos;
        private Caja dibujada;
        private volatile Map<String, Object> elementos = new HashMap<>();

        TrabajoObstaculos() {
            super(Capa.OBSTACULOS);
        }

        @Override
        void trabajar(Vista v) throws IOException {
            if (tendidos == null)
                tendidos = new Tendidos(() -> contextoPlugin.getAssets().open("tendidos.bin"));
            final FuenteObstaculos fuente = new FuenteObstaculos(copias);
            IOException fallo = null;
            if (leidos == null || (fuente.caducada() && conRed())) {
                if (!fuente.guardada())
                    anotar("Descargando obstáculos de toda España…");
                try {
                    leidos = fuente.obtener(conRed());
                    dibujada = null;
                } catch (IOException e) {
                    fallo = e; // los tendidos van con el plugin y se dibujan igual
                }
            }
            if (dibujada == null || !dibujada.contiene(v.caja)) {
                final Caja c = v.caja.ampliada(0.5d, 0.02d);
                final List<Obstaculos.Uno> cerca = leidos == null
                        ? new ArrayList<>()
                        : leidos.datos.en(c.sur, c.oeste, c.norte, c.este, v.lat, v.lon,
                                OBSTACULOS_A_LA_VEZ);
                final List<Tendido> lineas = tendidos.en(c);
                final Map<String, Object> m = new HashMap<>();
                for (Obstaculos.Uno o : cerca)
                    m.put(o.id(), o);
                for (Tendido t : lineas)
                    m.put(t.id, t);
                elementos = m;
                publicar(Pintor.obstaculos(capa.name(), cerca, lineas));
                dibujada = leidos == null ? null : c;
            }
            if (fallo != null) {
                fallo(fallo);
                anotar("Solo tendidos: faltan los obstáculos de ENAIRE ("
                        + ErrorRed.explicar(fallo) + ")");
            } else if (leidos != null) {
                anotar(elementos.isEmpty() ? "Nada publicado en esta parte del mapa"
                        : elementos.size() + " cerca"
                                + (elementos.size() >= OBSTACULOS_A_LA_VEZ
                                        ? " · no caben todos: acerque el mapa" : ""),
                        leidos.descargado, leidos.fallo);
            }
        }

        @Override
        List<String> grupos() {
            final List<String> l = new ArrayList<>();
            for (Object o : elementos.values())
                l.add(o instanceof Tendido ? ((Tendido) o).grupo() : ((Obstaculos.Uno) o).grupo());
            return l;
        }

        @Override
        Ficha ficha(String id) {
            final Object o = elementos.get(id);
            if (o instanceof Obstaculos.Uno)
                return Ficha.de((Obstaculos.Uno) o);
            return o == null ? null : Ficha.de((Tendido) o);
        }
    }

    private final class TrabajoMetar extends Trabajo {
        private volatile Copia.Resultado<List<Boletin>> leidos;
        private Caja pedida;
        private long ultima;

        TrabajoMetar() {
            super(Capa.METAR);
        }

        @Override
        void trabajar(Vista v) throws IOException {
            final boolean sirve = pedida != null && pedida.contiene(v.caja);
            if (!sirve || new Metar(copias, pedida).caducada()) {
                if (!conRed() && leidos != null)
                    return;
                final long falta = ultima + ENTRE_METAR_MS - System.currentTimeMillis();
                if (falta > 0) {
                    // El servicio es ajeno y gratuito: no se le pide en cada movimiento.
                    principal.postDelayed(this::pedir, falta);
                    return;
                }
                ultima = System.currentTimeMillis();
                final Caja nueva = sirve ? pedida : v.caja.ampliada(0.6d, 0.3d);
                leidos = new Metar(copias, nueva).obtener(true);
                pedida = nueva;
                limpiar();
            }
            if (leidos == null)
                return;
            publicar(Pintor.boletines(capa.name(), leidos.datos));
            anotar(leidos.datos.isEmpty() ? "Ningún aeródromo con METAR en esta parte del mapa"
                    : cuantas(leidos.datos.size(), "aeródromo", "aeródromos"),
                    leidos.descargado, leidos.fallo);
        }

        /** Cada caja deja un fichero; solo sirve el último. */
        private void limpiar() {
            final File[] l = copias.listFiles((d, n) -> n.startsWith("metar_"));
            if (l != null)
                for (File f : l)
                    if (System.currentTimeMillis() - f.lastModified() > REVISION_MS && !f.delete())
                        Log.w(ETIQUETA, "no se puede borrar " + f.getName());
        }

        @Override
        Ficha ficha(String id) {
            if (leidos != null)
                for (Boletin b : leidos.datos)
                    if (Pintor.idMetar(b).equals(id))
                        return Ficha.de(b);
            return null;
        }
    }
}
