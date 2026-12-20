package com.carlosgt.atak.aerozona.mapa;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;

import com.atakmap.android.drawing.DrawingToolsMapComponent;
import com.atakmap.android.drawing.mapItems.DrawingShape;
import com.atakmap.android.geofence.component.GeoFenceComponent;
import com.atakmap.android.geofence.data.GeoFence;
import com.atakmap.android.geofence.data.GeoFenceConstants;
import com.atakmap.android.maps.MapGroup;
import com.atakmap.android.maps.MapItem;
import com.atakmap.android.maps.MapView;
import com.atakmap.android.maps.Shape;
import com.atakmap.coremap.log.Log;
import com.atakmap.coremap.maps.coords.GeoPoint;
import com.atakmap.coremap.maps.coords.GeoPointMetaData;
import com.carlosgt.atak.aerozona.modelo.Anillo;
import com.carlosgt.atak.aerozona.modelo.Vigilancia;
import com.carlosgt.atak.aerozona.modelo.Zona;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Las geocercas de ATAK hechas con AeroZona. Son formas del usuario: se guardan con sus dibujos
 * y solo se borran cuando él lo pide. Solo avisan en este teléfono y no llevan altura. En el hilo
 * principal.
 */
public final class Geocercas {

    /** Una geocerca y en qué queda. */
    public static final class Una {
        public final String uid, nombre;
        public final Vigilancia.Estado estado;

        Una(String uid, String nombre, Vigilancia.Estado estado) {
            this.uid = uid;
            this.nombre = nombre;
            this.estado = estado;
        }
    }

    public static final int VERTICES_MIN = 3, VERTICES_MAX = 1500;
    private static final String ETIQUETA = "AeroZona";
    /** ATAK lo recalcula: el vértice más alejado y 75 km. */
    private static final int ALCANCE_KM = 75;
    /** ATAK carga sus geocercas después que los plugins: antes, no se sabe si vigila. */
    private static final long CARGA_DE_ATAK_MS = 120_000;
    private static final int SALIR = 0xFF00E676, ENTRAR = 0xFF00E5FF;

    private final MapView mapa;
    private final SharedPreferences registro;
    private final long arranque = SystemClock.elapsedRealtime();

    public Geocercas(MapView mapa) {
        this.mapa = mapa;
        registro = mapa.getContext().getSharedPreferences("aerozona2_geocercas",
                Context.MODE_PRIVATE);
    }

    /** Para traer las de la 1.x. */
    public void apuntar(String uid, Vigilancia.Registro r) {
        registro.edit().putString(uid, r.codificar()).apply();
    }

    /**
     * @param salir true: avisa al salir y ATAK pregunta a quién vigila. false: avisa a todos al
     *            entrar (una de salida para todos avisaría enseguida de todo lo que ya está fuera)
     * @return null si se ha podido; si no, por qué
     */
    public String crear(Anillo contorno, String nombre, boolean salir, Vigilancia.Registro r) {
        final MapGroup dibujos = DrawingToolsMapComponent.getGroup();
        if (contorno == null || contorno.vertices() < VERTICES_MIN)
            return "la zona no tiene un contorno válido";
        if (contorno.vertices() > VERTICES_MAX)
            return "la zona tiene " + contorno.vertices() + " vértices y ATAK admite "
                    + VERTICES_MAX;
        if (dibujos == null)
            return "ATAK aún no ha cargado sus dibujos";
        final DrawingShape f;
        try {
            f = new DrawingShape(mapa, dibujos, UUID.randomUUID().toString());
            final List<GeoPointMetaData> l = new ArrayList<>(contorno.vertices() + 1);
            for (int i = 0; i < contorno.vertices(); i++)
                l.add(GeoPointMetaData.wrap(new GeoPoint(contorno.lat[i], contorno.lon[i])));
            l.add(l.get(0));
            f.setPoints(l.toArray(new GeoPointMetaData[0]));
            f.setClosed(true);
            f.setTitle((salir ? "No salir: " : "No entrar: ") + nombre);
            f.setMetaString("entry", "user");
            f.setStrokeColor(salir ? SALIR : ENTRAR);
            f.setStrokeWeight(3d);
            // Discontinua y vacía: que no se confunda con la zona de la que sale.
            f.setBasicLineStyle(Shape.BASIC_LINE_STYLE_DASHED);
            MarcasPlan.sinRelleno(f);
            if (salir) // una lista vacía, y no su falta, es lo que hace que ATAK pregunte
                f.setMetaStringArrayList(GeoFenceConstants.MARKER_MONITOR_UIDS,
                        new ArrayList<>());
            dibujos.addItem(f);
            f.persist(mapa.getMapEventDispatcher(), null, getClass());
        } catch (RuntimeException e) {
            Log.e(ETIQUETA, "no se puede dibujar la geocerca", e);
            return "ATAK no ha podido dibujarla";
        }
        apuntar(f.getUID(), r);
        try {
            GeoFenceComponent.getInstance().dispatch(new GeoFence(f, true,
                    salir ? GeoFence.Trigger.Exit : GeoFence.Trigger.Entry,
                    salir ? GeoFence.MonitoredTypes.Custom : GeoFence.MonitoredTypes.All,
                    ALCANCE_KM), f);
        } catch (RuntimeException | LinkageError e) {
            Log.e(ETIQUETA, "no se puede activar la geocerca", e);
            return "la forma está dibujada, pero ATAK no la vigila: actívela en su menú";
        }
        return null;
    }

    /** Las apuntadas que siguen en el mapa, con su estado. */
    public List<Una> todas(Map<String, Zona> cargadas) {
        final List<Una> l = new ArrayList<>();
        final long ahora = System.currentTimeMillis();
        for (Map.Entry<String, ?> e : registro.getAll().entrySet()) {
            final Vigilancia.Registro r = Vigilancia.Registro.leer(String.valueOf(e.getValue()));
            // Borrada desde ATAK, o aún sin cargar: se queda apuntada, pero no se lista.
            final MapItem m = mapa.getRootGroup().deepFindUID(e.getKey());
            if (r == null || m == null)
                continue;
            final Vigilancia.Estado s =
                    Vigilancia.estado(r, vigilada(e.getKey()), cargadas, ahora);
            l.add(new Una(e.getKey(), m.getTitle() == null ? r.zona : m.getTitle(), s));
        }
        return l;
    }

    private boolean vigilada(String uid) {
        if (SystemClock.elapsedRealtime() - arranque < CARGA_DE_ATAK_MS)
            return true;
        try {
            // El gestor, no la base de ATAK: leerla activa la vigilancia.
            return GeoFenceComponent.getInstance().getManager().isTracking(uid);
        } catch (RuntimeException | LinkageError e) {
            return true; // no saberlo no es decir que no vigila
        }
    }

    /** Solo cuando el usuario lo pide. */
    public void borrar(String uid) {
        final MapItem m = mapa.getRootGroup().deepFindUID(uid);
        try {
            GeoFenceComponent.getInstance().getManager().deleteMonitor(uid);
        } catch (RuntimeException | LinkageError e) {
            // Sin vigilancia: la forma se quita igual.
        }
        if (m != null)
            m.removeFromGroup();
        registro.edit().remove(uid).apply();
    }
}
