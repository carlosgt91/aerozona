package com.carlosgt.atak.aerozona.mapa;

import com.atakmap.android.features.FeatureDataStoreDeepMapItemQuery;
import com.atakmap.android.features.FeatureDataStoreMapOverlay;
import com.atakmap.android.maps.MapItem;
import com.atakmap.android.maps.MapView;
import com.atakmap.android.maps.Polyline;
import com.atakmap.android.toolbar.Tool;
import com.atakmap.android.toolbar.ToolManagerBroadcastReceiver;
import com.atakmap.coremap.log.Log;
import com.atakmap.coremap.maps.coords.GeoPoint;
import com.atakmap.coremap.maps.coords.GeoPointMetaData;
import com.atakmap.map.hittest.HitTestControl;
import com.atakmap.map.hittest.HitTestQueryParameters;
import com.atakmap.map.layer.Layer2;
import com.atakmap.map.layer.feature.DataStoreException;
import com.atakmap.map.layer.feature.Feature;
import com.atakmap.map.layer.feature.FeatureDataStore2;
import com.atakmap.map.layer.feature.FeatureDataStore2.FeatureSetQueryParameters;
import com.atakmap.map.layer.feature.FeatureLayer3;
import com.atakmap.map.layer.feature.FeatureSet;
import com.atakmap.map.layer.feature.datastore.FeatureSetDatabase2;
import com.carlosgt.atak.aerozona.modelo.Grupos;
import com.carlosgt.atak.aerozona.red.Hilos;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;

/**
 * Una capa del mapa con su base espacial. Guarda los elementos en conjuntos con clave
 * («capa|grupo|clase»); encender, apagar o limitar por escala solo cambia su visibilidad.
 *
 * <p>Todo lo que toca la base va en un hilo propio.
 */
public final class Almacen {

    /** En los elementos que ATAK crea al tocar: el identificador del elemento. */
    public static final String META_ID = "aerozona_id";

    /** Decide si un conjunto se ve. Se llama desde el hilo del almacén. */
    public interface Visibilidad {
        boolean visible(String clave, boolean ahora);
    }

    private static final String ETIQUETA = "AeroZona";
    /** Herramientas que siguen activas sin esperar un toque. */
    private static final Set<String> CONVIVEN = new HashSet<>(Arrays.asList(
            "com.atakmap.android.toolbars.BloodHoundButtonTool", "PAIRING_LINE_TOOL"));
    private static final int TANDA = 250;
    /** Entre tandas se deja sitio al que dibuja. */
    private static final long RESPIRO_MS = 15;

    private static final class Conjunto {
        long id;
        long firma;
        boolean visible;
        final List<Long> elementos = new ArrayList<>();
    }

    private final MapView mapa;
    private final FeatureDataStore2 base;
    private final FeatureLayer3 capa;
    private final FeatureDataStoreMapOverlay superposicion;
    private final ScheduledExecutorService hilo;
    private final Map<String, Conjunto> conjuntos = new HashMap<>();
    /** Qué elemento nuestro es cada elemento de la base. Lo lee el hilo de OpenGL. */
    private final Map<Long, String> identificadores = new ConcurrentHashMap<>();
    private final Visibilidad visibilidad;
    private volatile boolean parado;

    /**
     * Empieza siempre con un fichero nuevo, que se rellena desde las copias; así la base no crece
     * de una vez para otra. Los anteriores se borran.
     */
    public Almacen(MapView mapa, File carpeta, String nombre, String titulo,
            Visibilidad visibilidad) {
        this.mapa = mapa;
        this.visibilidad = visibilidad;
        final File[] viejos = carpeta.listFiles((d, n) -> n.startsWith(nombre + "-"));
        if (viejos != null)
            for (File f : viejos)
                if (!f.delete())
                    Log.w(ETIQUETA, "no se puede borrar " + f.getName());
        base = new FeatureSetDatabase2(
                new File(carpeta, nombre + "-" + System.currentTimeMillis() + ".sqlite"));
        capa = new FeatureLayer3(titulo, base);
        superposicion = new FeatureDataStoreMapOverlay(mapa.getContext(), base, null, titulo, null,
                new Toques(), null, null);
        hilo = Hilos.uno("mapa-" + nombre);
    }

    /** En el hilo principal. */
    public void arrancar() {
        mapa.addLayer(MapView.RenderStack.MAP_SURFACE_OVERLAYS, capa);
        mapa.getMapOverlayManager().addOverlay(superposicion);
    }

    /**
     * En el hilo principal. Retira la capa pero no cierra la base: el mapa puede estar leyéndola
     * y ATAK se cerraría. El fichero se borra en el arranque siguiente.
     */
    public void parar() {
        parado = true;
        mapa.getMapOverlayManager().removeOverlay(superposicion);
        mapa.removeLayer(MapView.RenderStack.MAP_SURFACE_OVERLAYS, capa);
        hilo.shutdown();
    }

    /**
     * Sustituye los conjuntos cuya clave empieza por {@code prefijo}. Los que no han cambiado ni
     * se tocan y los que ya no vienen se quitan.
     */
    public void publicar(String prefijo, Map<String, List<Dibujo>> nuevos) {
        encolar(() -> {
            for (Map.Entry<String, List<Dibujo>> e : nuevos.entrySet())
                if (!parado)
                    sustituir(e.getKey(), e.getValue());
            for (String clave : new ArrayList<>(conjuntos.keySet()))
                if (!parado && clave.startsWith(prefijo) && !nuevos.containsKey(clave))
                    sustituir(clave, Collections.<Dibujo>emptyList());
        });
    }

    /** Vuelve a preguntar qué conjuntos se ven y cambia solo los que hayan cambiado. */
    public void revisarVisibilidad() {
        encolar(() -> {
            final Set<Long> mostrar = new HashSet<>(), ocultar = new HashSet<>();
            for (Map.Entry<String, Conjunto> e : conjuntos.entrySet()) {
                final Conjunto c = e.getValue();
                final boolean ver = visibilidad.visible(e.getKey(), c.visible);
                if (ver == c.visible)
                    continue;
                c.visible = ver;
                (ver ? mostrar : ocultar).add(c.id);
            }
            if (mostrar.isEmpty() && ocultar.isEmpty())
                return;
            try {
                enBloque(() -> {
                    ver(mostrar, true);
                    ver(ocultar, false);
                });
            } catch (DataStoreException | InterruptedException e) {
                Log.e(ETIQUETA, "no se puede cambiar la visibilidad", e);
            }
        });
    }

    private void encolar(Runnable tarea) {
        try {
            hilo.execute(Hilos.protegida(tarea));
        } catch (RejectedExecutionException e) {
            // Ya se ha parado: no queda nada que dibujar.
        }
    }

    private interface Cambio {
        void hacer() throws DataStoreException;
    }

    private void enBloque(Cambio c) throws DataStoreException, InterruptedException {
        base.acquireModifyLock(true);
        try {
            c.hacer();
        } finally {
            base.releaseModifyLock();
        }
    }

    /**
     * Siempre por lista de identificadores: la orden de ATAK para un solo conjunto los cambia
     * todos.
     */
    private void ver(Collection<Long> ids, boolean visible) throws DataStoreException {
        if (ids.isEmpty())
            return;
        final FeatureSetQueryParameters p = new FeatureSetQueryParameters();
        p.ids = new HashSet<>(ids);
        base.setFeatureSetsVisible(p, visible);
    }

    private void sustituir(String clave, List<Dibujo> dibujos) {
        final Conjunto viejo = conjuntos.get(clave);
        final long firma = firma(dibujos);
        if (viejo == null ? dibujos.isEmpty() : viejo.firma == firma)
            return;
        final Conjunto nuevo = dibujos.isEmpty() ? null : new Conjunto();
        try {
            if (nuevo != null) {
                nuevo.firma = firma;
                escribir(clave, nuevo, dibujos);
                nuevo.visible = visibilidad.visible(clave, viejo != null && viejo.visible);
            }
            enBloque(() -> {
                if (nuevo != null && nuevo.visible)
                    ver(Collections.singleton(nuevo.id), true);
                if (viejo != null)
                    ver(Collections.singleton(viejo.id), false);
            });
        } catch (DataStoreException | InterruptedException | RuntimeException e) {
            Log.e(ETIQUETA, "no se puede escribir " + clave + "; se queda lo anterior", e);
            borrar(nuevo);
            return;
        }
        if (nuevo == null)
            conjuntos.remove(clave);
        else
            conjuntos.put(clave, nuevo);
        borrar(viejo);
    }

    private static long firma(List<Dibujo> dibujos) {
        long f = dibujos.size();
        for (Dibujo d : dibujos)
            f = f * 1_000_003L + d.firma;
        return f;
    }

    /** Lo escribe oculto, por tandas. */
    private void escribir(String clave, Conjunto c, List<Dibujo> dibujos)
            throws DataStoreException, InterruptedException {
        final String grupo = clave.split("\\|")[1];
        enBloque(() -> {
            // Se ve a cualquier escala: un mínimo de 0 lo ocultaría siempre.
            c.id = base.insertFeatureSet(new FeatureSet("AeroZona", "AeroZona",
                    Grupos.nombre(grupo), Double.MAX_VALUE, 0d));
            ver(Collections.singleton(c.id), false);
        });
        for (int i = 0; i < dibujos.size() && !parado; i += TANDA) {
            final List<Dibujo> tanda = dibujos.subList(i, Math.min(i + TANDA, dibujos.size()));
            enBloque(() -> {
                for (Dibujo d : tanda) {
                    final Dibujo.Forma f = d.montaje.montar();
                    if (f == null)
                        continue;
                    final long id = base.insertFeature(new Feature(c.id, d.nombre, f.geometria,
                            f.estilo, null, f.modo, f.extrusion));
                    c.elementos.add(id);
                    identificadores.put(id, d.id);
                }
            });
            Thread.sleep(RESPIRO_MS);
        }
    }

    private void borrar(Conjunto c) {
        if (c == null || c.id == 0)
            return;
        for (Long id : c.elementos)
            identificadores.remove(id);
        try {
            final FeatureSetQueryParameters p = new FeatureSetQueryParameters();
            p.ids = Collections.singleton(c.id);
            enBloque(() -> base.deleteFeatureSets(p));
        } catch (DataStoreException | InterruptedException e) {
            Log.w(ETIQUETA, "no se puede borrar un conjunto antiguo", e);
        }
    }

    /**
     * Con una herramienta de ATAK en marcha el toque es suyo. Con una zona bajo el dedo, ATAK no
     * reconoce el primer vértice y no deja cerrar ninguna forma. La línea de rumbo se queda
     * activa mientras se navega y no usa los toques: con ella las zonas siguen respondiendo.
     */
    private static boolean herramientaOcupada() {
        final Tool t = ToolManagerBroadcastReceiver.getInstance().getActiveTool();
        return t != null && !CONVIVEN.contains(t.getIdentifier());
    }

    /** Las llamadas llegan en el hilo de OpenGL. */
    private final class Toques extends FeatureDataStoreDeepMapItemQuery {

        Toques() {
            super(capa);
        }

        /** Dónde ha tocado el usuario, mientras dura una búsqueda de toque; si no, null. */
        private volatile GeoPoint toque;

        @Override
        protected MapItem featureToMapItem(Feature f) {
            MapItem m = super.featureToMapItem(f);
            final String id = identificadores.get(f.getId());
            if (m != null && id != null) {
                final GeoPoint donde = toque;
                if (m instanceof Polyline && donde != null)
                    m = new Entrada((Polyline) m, f.getId(), donde);
                m.setMetaString(META_ID, id);
                m.setMetaBoolean("ignoreMenu", true); // ficha en el panel, no menú circular
            }
            return m;
        }

        /** Una zona en varios trozos, o su borde y su etiqueta, es una sola entrada. */
        @Override
        public SortedSet<MapItem> deepHitTest(MapView vista, HitTestQueryParameters donde,
                Map<Layer2, Collection<HitTestControl>> controles) {
            if (parado || herramientaOcupada())
                return null;
            final SortedSet<MapItem> todos;
            toque = donde.geo == null || !donde.geo.isValid() ? null : new GeoPoint(donde.geo);
            try {
                todos = super.deepHitTest(vista, donde, controles);
            } finally {
                toque = null;
            }
            if (todos == null || todos.size() < 2)
                return todos;
            final SortedSet<MapItem> unicos = new TreeSet<>(todos);
            final Set<String> vistos = new HashSet<>();
            for (Iterator<MapItem> i = unicos.iterator(); i.hasNext();) {
                final String id = i.next().getMetaString(META_ID, null);
                if (id != null && !vistos.add(id))
                    i.remove();
            }
            return unicos;
        }
    }

    /**
     * Una zona en el selector de ATAK. ATAK pone como punto de cada entrada el centro del
     * recuadro del contorno, que en una zona grande cae lejos: la zona urbana genérica de ENAIRE
     * del este peninsular lo tiene en el mar, frente a Valencia (§11.2, punto 5). Aquí el punto es
     * el del toque, que está en la zona o en su borde.
     */
    static final class Entrada extends Polyline {

        private final GeoPoint punto;

        Entrada(Polyline original, long fid, GeoPoint toque) {
            super(original.getUID());
            punto = toque;
            setPoints(original.getMetaDataPoints());
            setTitle(original.getTitle());
            setStyle(original.getStyle());
            setStrokeColor(original.getStrokeColor());
            setStrokeWeight(original.getStrokeWeight());
            setFillColor(original.getFillColor());
            setType(original.getType());
            setMetaLong("fid", fid);
        }

        @Override
        public GeoPointMetaData getCenter() {
            return GeoPointMetaData.wrap(punto, GeoPointMetaData.USER, GeoPointMetaData.USER);
        }
    }
}
