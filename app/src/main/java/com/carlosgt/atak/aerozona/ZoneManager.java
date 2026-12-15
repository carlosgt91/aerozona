package com.carlosgt.atak.aerozona;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.preference.PreferenceManager;

import com.atakmap.android.maps.MapView;
import com.carlosgt.atak.aerozona.ui.ScaleBar;
import com.atakmap.coremap.filesystem.FileSystemUtils;
import com.atakmap.coremap.log.Log;
import com.atakmap.coremap.maps.coords.GeoBounds;
import com.atakmap.coremap.maps.coords.GeoPoint;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The switch, the filters, and everything the plugin knows about the national
 * picture. One rule behind the list, the map and the counts.
 */
public class ZoneManager {

    private static final String TAG = "ZoneManager";

    private static final String PREFS = "aerozona";
    static final String PREF_LAYERS_OFF = "layersOff";

    /** The layers an operator turns on and off as wholes. */
    public static final String LAYER_AIRFIELDS = MetarFeatures.SET_KEY;
    public static final String LAYER_AIRSPACE = Airspace.LAYER_CLASSES;
    public static final String LAYER_SUA = Airspace.LAYER_SUA;
    public static final String LAYER_NOTAMS = "notams";
    /** Heliports and free-flight sites. */
    public static final String LAYER_SITES = "sitios";
    /** Obstacles and power lines. */
    public static final String LAYER_OBSTACLES = "obstaculos";

    static final String PREF_OBSTACLE_BAR_M = "obstacleBarM";
    static final String PREF_AIRSPACE_BAR_M = "airspaceBarM";
    static final String PREF_AIRSPACE_LABELS = "airspaceLabels";
    static final String PREF_AIRSPACE_3D = "airspace3d";
    static final String PREF_MISSION_ON = "mission.on";
    static final String PREF_MISSION_CATEGORY = "mission.category";
    static final String PREF_MISSION_INDOOR = "mission.indoor";
    static final String PREF_MISSION_NON_EASA = "mission.nonEasa";
    static final String PREF_MISSION_INFRA_OWNER = "mission.infraOwner";
    static final String PREF_MISSION_BUILDING = "mission.building";
    /** The planner's height above the ground, in feet (PlanPane owns it). */
    static final String PREF_PLAN_AGL_FT = "uasflightplan.flightAglFt";
    private static final double DEFAULT_PLAN_AGL_FT = 60d / 0.3048d;
    static final String PREF_CLASSES_OFF = "classesOff";
    static final String PREF_LABEL_BAR_M = "labelBarM";
    static final String PREF_AIRFIELD_BAR_M = "airfieldBarM";
    static final String PREF_MEASURE_FROM = "measureFrom";

    /** What distances and the radius are measured from. */
    public static final int FROM_ME = 0;
    public static final int FROM_MAP_CENTER = 1;

    /** How the operator is saying where they care about. */

    /** How much of it the list covers. */

    /** Tool Preferences, shared with ATAK's own settings screen. */

    public static final int DEFAULT_ACTIVE = Color.rgb(0xE0, 0x1B, 0x24);
    public static final int DEFAULT_UPCOMING = Color.rgb(0xFF, 0xB3, 0x00);

    private static final Set<String> DEFAULT_CLASSES_OFF = new HashSet<>(
            java.util.Arrays.asList("as:A", "as:G", "as:?"));

    private static final long TICK_MS = 60 * 1000L;
    private static final long METAR_MIN_GAP_MS = 20 * 1000L;
    private static final long VOLUME_BAR_M = 24140L;
    private static final int MAX_UAS_TILES = 48;

    public interface Listener {
        /** Anything the pane shows has changed. Main thread. */
        void onChanged();
    }

    private final MapView mapView;
    private final Context pluginContext;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor(
            new com.carlosgt.atak.aerozona.net.Workers("sync"));
    private final ZoneOverlay overlay;
    private final ObstacleLayer obstacles;
    private volatile List<Site> sites = Collections.emptyList();
    private volatile boolean sitesMissing;

    private Listener listener;
    private boolean started;
    private final Set<String> layersOff = new java.util.concurrent.CopyOnWriteArraySet<>(); // read by the loader thread

    private volatile long labelBarM = 10000L;
    private volatile boolean labelsHidden;
    private volatile long airfieldBarM = 50000L;
    private volatile boolean airfieldsHidden;

    private volatile int measureFrom = FROM_ME;

    private volatile List<Metar> metars = Collections.emptyList();
    private volatile double[] metarBox;
    private volatile long metarFetchedMs;

    private volatile List<Airspace> airspaces = Collections.emptyList();
    private volatile long airspaceFetchedMs;
    private volatile Set<String> airspaceKeys = Collections.emptySet();
    private volatile boolean airspaceMissing;
    private volatile boolean airspaceLabels;
    private volatile List<FenceWatch.Watched> allFences = Collections.emptyList();
    private volatile List<FenceWatch.Watched> staleFences = Collections.emptyList();
    private volatile boolean airspace3d;
    /** The mission filter for the UAS zones; replaced whole, never changed in place. */
    private volatile MissionFilter mission = new MissionFilter();
    private SharedPreferences.OnSharedPreferenceChangeListener planHeightListener;
    /** True while the view is too wide for height to read. */
    private volatile boolean volumesGated;
    private volatile boolean airspaceCapped;
    private volatile long airspaceBarM = 100000L;
    private volatile boolean airspaceHidden;
    private final Set<String> classesOff = new java.util.concurrent.CopyOnWriteArraySet<>(); // read by the loader thread

    public ZoneManager(MapView mapView, Context pluginContext) {
        this.mapView = mapView;
        this.pluginContext = pluginContext;
        this.overlay = new ZoneOverlay(mapView, pluginContext,
                new File(FileSystemUtils.getItem("tools/aerozona"), "aerozona.sqlite"), "AeroZona");
        final SharedPreferences p = prefs();
        this.obstacles = new ObstacleLayer(mapView, pluginContext, dataDir(), new Runnable() {
            @Override
            public void run() {
                post();
            }
        });
        obstacles.setBarMeters(p.getLong(PREF_OBSTACLE_BAR_M, ObstacleLayer.DEFAULT_BAR_M));
        labelBarM = p.getLong(PREF_LABEL_BAR_M, 10000L);
        airfieldBarM = p.getLong(PREF_AIRFIELD_BAR_M, 50000L);
        airspaceBarM = p.getLong(PREF_AIRSPACE_BAR_M, 100000L);
        airspaceLabels = p.getBoolean(PREF_AIRSPACE_LABELS, false);
        airspace3d = p.getBoolean(PREF_AIRSPACE_3D, true);
        final MissionFilter m = new MissionFilter();
        m.on = p.getBoolean(PREF_MISSION_ON, false);
        m.category = p.getInt(PREF_MISSION_CATEGORY, MissionFilter.CAT_A1);
        m.indoor = p.getBoolean(PREF_MISSION_INDOOR, false);
        m.nonEasa = p.getBoolean(PREF_MISSION_NON_EASA, false);
        m.infraOwner = p.getBoolean(PREF_MISSION_INFRA_OWNER, false);
        m.buildingPermission = p.getBoolean(PREF_MISSION_BUILDING, false);
        mission = m;
        // The height is the planner's: a change there redraws the zones it hides.
        planHeightListener = new SharedPreferences.OnSharedPreferenceChangeListener() {
            @Override
            public void onSharedPreferenceChanged(SharedPreferences sp, String key) {
                if (PREF_PLAN_AGL_FT.equals(key) && mission.on)
                    redrawAirspace();
            }
        };
        atakPrefs().registerOnSharedPreferenceChangeListener(planHeightListener);
        classesOff.addAll(p.getStringSet(PREF_CLASSES_OFF, DEFAULT_CLASSES_OFF));
        measureFrom = p.getInt(PREF_MEASURE_FROM, FROM_ME);

        final Set<String> firstRunOff = allLayerKeys();
        firstRunOff.remove(LAYER_AIRSPACE);
        firstRunOff.remove(LAYER_AIRFIELDS);
        firstRunOff.remove(LAYER_NOTAMS);
        firstRunOff.remove(LAYER_SUA);
        firstRunOff.remove(LAYER_SITES);
        firstRunOff.remove(LAYER_OBSTACLES);
        layersOff.addAll(p.getStringSet(PREF_LAYERS_OFF, firstRunOff));
    }

    public void setListener(Listener l) {
        this.listener = l;
    }

    public void start() {
        if (started)
            return;
        started = true;
        try {
            overlay.attach(isAnyLayerOn(), hiddenSets());
            if (overlay.storeWasReset())
                Log.i(TAG, "the feature store was rebuilt; reading tiles from disk");
        } catch (Exception e) {
            Log.w(TAG, "attaching the overlay failed", e);
        }
        obstacles.start(isLayerOn(LAYER_OBSTACLES), new HashSet<>(classesOff));
        mapView.addOnMapMovedListener(moved);
        main.postDelayed(tick, TICK_MS);
        main.postDelayed(new Runnable() {
            private int tries = 0;

            @Override
            public void run() {
                if (!started)
                    return;
                final GeoBounds b = viewBounds();
                final boolean ready = b != null && !Double.isNaN(b.getNorth())
                        && !Double.isNaN(b.getSouth());
                if (ready) {
                    applyGate(); // the obstacles wait for it, and nobody may have panned
                    maybeFetchAirspace();
                    return;
                }
                if (++tries < 20)
                    main.postDelayed(this, 500L);
                else
                    Log.w(TAG, "the map never reported bounds; waiting for a pan");
            }
        }, 1500L);
    }

    public void dispose() {
        started = false;
        main.removeCallbacks(tick);
        main.removeCallbacks(settled);
        mapView.removeOnMapMovedListener(moved);
        if (planHeightListener != null)
            atakPrefs().unregisterOnSharedPreferenceChangeListener(planHeightListener);
        // Each reinstall otherwise pins this generation's threads through its own static
        // pools, and ATAK runs out of memory after enough reloads.
        worker.shutdownNow();
        overlay.detach();
        obstacles.dispose();
    }

    public boolean isOn() {
        return isAnyLayerOn();
    }

    private boolean isAnyLayerOn() {
        for (String[] layer : layers())
            if (!layersOff.contains(layer[0]))
                return true;
        return false;
    }

    public Metar airfield(String icao) {
        if (icao == null)
            return null;
        for (Metar m : metars)
            if (icao.equals(m.icao))
                return m;
        return null;
    }


    public List<FenceWatch.Watched> staleFences() {
        return staleFences;
    }

    /** Every geofence made from a zone, whatever state it is in. */
    public List<FenceWatch.Watched> allFences() {
        return allFences;
    }

    /** Take one of the operator's geofences off the map, on their say-so only. */
    public void removeFence(String uid) {
        if (FenceWatch.remove(mapView, uid))
            recheckFences();
    }

    /** Re-judge every geofence: expiry, a changed zone, or one ATAK no longer watches. */
    public void recheckFences() {
        try {
            allFences = FenceWatch.checkZones(mapView, airspaces, System.currentTimeMillis());
            final List<FenceWatch.Watched> stale = new ArrayList<>();
            for (FenceWatch.Watched w : allFences)
                if (w.state != FenceWatch.State.CURRENT && w.state != FenceWatch.State.UNCHECKED)
                    stale.add(w);
            staleFences = stale;
        } catch (Exception e) {
            Log.w(TAG, "checking geofences failed", e);
        }
    }


    public List<String[]> layers() {
        final List<String[]> all = new ArrayList<>();
        all.add(new String[] { LAYER_AIRSPACE, Lang.t("Zonas UAS", "UAS zones") });
        all.add(new String[] { LAYER_NOTAMS, Lang.t("NOTAM UAS", "UAS NOTAMs") });
        all.add(new String[] { LAYER_SUA, Lang.t("Espacio aéreo", "Airspace") });
        all.add(new String[] { LAYER_SITES, Lang.t("Helipuertos y vuelo libre",
                "Heliports and free flight") });
        all.add(new String[] { LAYER_OBSTACLES, Lang.t("Obstáculos y tendidos",
                "Obstacles and power lines") });
        all.add(new String[] { LAYER_AIRFIELDS, "METAR" });
        return all;
    }

    private Set<String> allLayerKeys() {
        final Set<String> keys = new LinkedHashSet<>();
        for (String[] layer : layers())
            keys.add(layer[0]);
        return keys;
    }

    public void setAllLayersOn(boolean value) {
        if (value)
            layersOff.clear();
        else
            layersOff.addAll(allLayerKeys());
        afterLayerChange();
    }

    private void afterLayerChange() {
        prefs().edit().putStringSet(PREF_LAYERS_OFF, new HashSet<>(layersOff)).apply();
        applyGate();
        overlay.setTypesOff(hiddenSets());
        maybeFetchMetars();
        maybeFetchAirspace();
        changed();
    }

    public boolean isLayerOn(String layer) {
        return !layersOff.contains(layer);
    }

    public void setLayerOn(String layer, boolean value) {
        if (value)
            layersOff.remove(layer);
        else
            layersOff.add(layer);
        afterLayerChange();
    }

    private Set<String> hiddenSets() {
        final Set<String> off = new HashSet<>();
        if (layersOff.contains(LAYER_AIRFIELDS) || airfieldsHidden)
            off.add(LAYER_AIRFIELDS);
        off.addAll(classesOff);
        if (airspaceHidden || !isLayerOn(LAYER_SITES)) {
            off.add(Site.HELI);
            off.add(Site.FLY);
        }
        if (!airspaceLabels)
            for (Airspace a : airspaces)
                off.add(a.setKey() + ZoneOverlay.LABEL_SUFFIX);
        for (Airspace a : airspaces) {
            final String layer = a.layer();
            if (airspaceHidden || layer.isEmpty() || !isLayerOn(layer))
                off.add(a.setKey());
        }
        return off;
    }

    /**
     * Every airspace kind on the device with how many shelves carry it, for the pickers.
     * Keyed by set key so the label and the switch agree with what the map draws.
     */
    public List<String[]> airspaceCounts(String layer) {
        final Map<String, Integer> counts;
        if (LAYER_OBSTACLES.equals(layer)) {
            counts = obstacles.counts();
        } else if (LAYER_SITES.equals(layer)) {
            counts = new LinkedHashMap<>();
            for (Site s : sites) {
                final Integer n = counts.get(s.setKey);
                counts.put(s.setKey, n == null ? 1 : n + 1);
            }
        } else {
            counts = Airspace.countsFor(airspaces, layer);
        }
        final List<String[]> out = new ArrayList<>();
        for (Map.Entry<String, Integer> e : counts.entrySet())
            out.add(new String[] { e.getKey(), Integer.toString(e.getValue()) });
        return out;
    }

    /** How many zones of the classes switched on the mission filter leaves off the map. */
    public int missionHidden() {
        final MissionFilter m = mission;
        if (!m.on)
            return 0;
        final double heightM = missionHeightM();
        int n = 0;
        for (Airspace a : airspaces)
            if (isClassOn(a.setKey()) && m.verdict(a, heightM) == MissionFilter.Verdict.HIDE)
                n++;
        return n;
    }

    public boolean airspace3dOn() {
        return airspace3d;
    }

    /** Changing this changes which features exist, so the store is rewritten. */
    public MissionFilter mission() {
        return mission.copy();
    }

    /** Planned height above the ground, in metres, as the planner holds it. */
    public double missionHeightM() {
        return atakPrefs().getFloat(PREF_PLAN_AGL_FT, (float) DEFAULT_PLAN_AGL_FT) * 0.3048d;
    }

    public void setMission(MissionFilter m) {
        mission = m.copy();
        prefs().edit().putBoolean(PREF_MISSION_ON, m.on)
                .putInt(PREF_MISSION_CATEGORY, m.category)
                .putBoolean(PREF_MISSION_INDOOR, m.indoor)
                .putBoolean(PREF_MISSION_NON_EASA, m.nonEasa)
                .putBoolean(PREF_MISSION_INFRA_OWNER, m.infraOwner)
                .putBoolean(PREF_MISSION_BUILDING, m.buildingPermission)
                .apply();
        redrawAirspace();
    }

    private void redrawAirspace() {
        worker.execute(new Runnable() {
            @Override
            public void run() {
                rewriteOverlay();
                post();
            }
        });
        changed();
    }

    public void setAirspace3dOn(boolean value) {
        if (airspace3d == value)
            return;
        airspace3d = value;
        prefs().edit().putBoolean(PREF_AIRSPACE_3D, value).apply();
        worker.execute(new Runnable() {
            @Override
            public void run() {
                rewriteOverlay();
                post();
            }
        });
        changed();
    }

    public boolean airspaceLabelsOn() {
        return airspaceLabels;
    }

    public void setAirspaceLabelsOn(boolean value) {
        if (airspaceLabels == value)
            return;
        airspaceLabels = value;
        prefs().edit().putBoolean(PREF_AIRSPACE_LABELS, value).apply();
        overlay.setTypesOff(hiddenSets());
        changed();
    }

    public boolean isClassOn(String setKey) {
        return !classesOff.contains(setKey);
    }

    public void setClassOn(String setKey, boolean value) {
        if (value)
            classesOff.remove(setKey);
        else
            classesOff.add(setKey);
        prefs().edit().putStringSet(PREF_CLASSES_OFF, new HashSet<>(classesOff)).apply();
        overlay.setTypesOff(hiddenSets());
        obstacles.setTypesOff(new HashSet<>(classesOff));
        changed();
    }

    public long airspaceBarMeters() {
        return airspaceBarM;
    }

    public void setAirspaceBarMeters(long m) {
        airspaceBarM = m;
        prefs().edit().putLong(PREF_AIRSPACE_BAR_M, m).apply();
        applyGate();
        changed();
    }

    public ObstacleLayer obstacles() {
        return obstacles;
    }

    public void setObstacleBarMeters(long m) {
        prefs().edit().putLong(PREF_OBSTACLE_BAR_M, m).apply();
        obstacles.setBarMeters(m);
        applyGate();
        changed();
    }

    public Site siteById(String id) {
        for (Site s : sites)
            if (s.id.equals(id))
                return s;
        return null;
    }

    /** The sites could not be downloaded and none are stored. */
    public boolean isSitesMissing() {
        return sitesMissing && sites.isEmpty();
    }

    private static File dataDir() {
        return new File(FileSystemUtils.getItem("tools/aerozona"), "zguas");
    }

    public List<Airspace> airspace() {
        return airspaces;
    }

    public Airspace airspaceById(String id) {
        if (id == null)
            return null;
        for (Airspace a : airspaces)
            if (id.equals(a.id))
                return a;
        return null;
    }

    public List<Airspace> airspaceAtMe() {
        final GeoPoint me = mapView.getSelfMarker() == null ? null
                : mapView.getSelfMarker().getPoint();
        if (me == null || !hasFix())
            return Collections.emptyList();
        final double groundFt = Vertical.myFeetMsl(me);
        final List<Airspace> out = new ArrayList<>();
        for (Airspace a : airspaces) {
            if (classesOff.contains(a.setKey()))
                continue;
            if (!isLayerOn(a.layer()))
                continue;
            if (a.isNotam() && !a.inWindow(System.currentTimeMillis()))
                continue;
            if (!containsPoint(a, me.getLatitude(), me.getLongitude()))
                continue;
            if (a.containsAltitudeFt(groundFt, groundFt))
                out.add(a);
        }
        Collections.sort(out, new java.util.Comparator<Airspace>() {
            @Override
            public int compare(Airspace x, Airspace y) {
                return Integer.compare(floorOf(x), floorOf(y));
            }
        });
        return out;
    }

    private static int floorOf(Airspace a) {
        return a.floor.present && !a.floor.surface ? a.floor.feet : 0;
    }

    private static boolean containsPoint(Airspace a, double lat, double lon) {
        for (Airspace.Part p : a.parts) {
            if (!Vertical.inside(p.outer, lat, lon))
                continue;
            boolean inHole = false;
            for (List<double[]> h : p.holes)
                if (Vertical.inside(h, lat, lon)) {
                    inHole = true;
                    break;
                }
            if (!inHole)
                return true;
        }
        return false;
    }

    public boolean isAirspaceBusy() {
        return airspaceMissing || airspaceFetchedMs == 0;
    }

    public boolean isAirspaceCapped() {
        return airspaceCapped;
    }

    public int measureFrom() {
        return measureFrom;
    }

    public void setMeasureFrom(int mode) {
        measureFrom = mode;
        prefs().edit().putInt(PREF_MEASURE_FROM, mode).apply();
        changed();
    }

    public String measureFromLabel() {
        if (measureFrom == FROM_MAP_CENTER)
            return Lang.t("Centro del mapa", "Map center");
        return hasFix() ? Lang.t("Mi ubicación", "My location")
                : Lang.t("Mi ubicación (sin señal, usando el centro del mapa)", "My location (no fix, using the map center)");
    }

    public GeoPoint self() {
        if (measureFrom == FROM_ME) {
            final com.atakmap.android.maps.Marker m = mapView.getSelfMarker();
            if (m != null) {
                final GeoPoint p = m.getPoint();
                if (p != null && p.isValid() && (p.getLatitude() != 0 || p.getLongitude() != 0))
                    return p;
            }
        }
        return mapView.getPoint().get();
    }

    public boolean hasFix() {
        final com.atakmap.android.maps.Marker m = mapView.getSelfMarker();
        if (m == null)
            return false;
        final GeoPoint p = m.getPoint();
        return p != null && p.isValid() && (p.getLatitude() != 0 || p.getLongitude() != 0);
    }

    public long airfieldBarMeters() {
        return airfieldBarM;
    }

    public void setAirfieldBarMeters(long meters) {
        airfieldBarM = meters;
        prefs().edit().putLong(PREF_AIRFIELD_BAR_M, meters).apply();
        applyGate();
        changed();
    }

    public boolean areLabelsHidden() {
        return labelsHidden;
    }

    public double barMeters() {
        return ScaleBar.meters(mapView);
    }

    private void applyGate() {
        final double bar = barMeters();
        overlay.setVisible(isAnyLayerOn());
        obstacles.update(isLayerOn(LAYER_OBSTACLES), bar, viewBounds());

        airfieldsHidden = airfieldBarM > 0 && bar > airfieldBarM * 1.02;
        airspaceHidden = airspaceBarM > 0 && bar > airspaceBarM * 1.02;

        final boolean gateVolumes = bar > VOLUME_BAR_M * 1.02;
        if (gateVolumes != volumesGated) {
            volumesGated = gateVolumes;
            worker.execute(new Runnable() {
                @Override
                public void run() {
                    rewriteOverlay();
                    post();
                }
            });
        }

        final boolean tilted = Math.abs(mapView.getMapTilt()) > 2d;
        final boolean hideLabels = tilted || (labelBarM > 0 && bar > labelBarM * 1.02);
        final boolean wasLabels = labelsHidden;
        labelsHidden = hideLabels;
        overlay.setLabelsVisible(!hideLabels);
        overlay.setTypesOff(hiddenSets());

        if (wasLabels != hideLabels)
            changed();
    }

    public String status() {
        final StringBuilder b = new StringBuilder();
        if (!isAnyLayerOn())
            return Lang.t("No hay ninguna capa activada. Active una para descargarla y mostrarla.",
                    "Nothing is switched on. Turn a layer on to download and show it.");
        final String where = airspaceHereLine();
        if (where != null)
            b.append(where).append(' ');
        if (airspaceMissing && (isLayerOn(LAYER_AIRSPACE) || isLayerOn(LAYER_SUA) || isLayerOn(LAYER_NOTAMS)))
            b.append(airspaces.isEmpty()
                    ? Lang.t("El espacio aéreo de esta zona aún no se ha descargado.",
                            "Airspace for here is not downloaded yet.")
                    : Lang.t("Parte del espacio aéreo de esta zona aún no se ha descargado.",
                            "Some airspace here is not downloaded yet."));
        final String fences = FenceWatch.line(staleFences);
        if (fences != null)
            b.append(' ').append(fences);
        return b.toString().trim();
    }

    private String airspaceHereLine() {
        // Each zone answers for its own layer in airspaceAtMe.
        if (airspaces.isEmpty())
            return null;
        final List<Airspace> here = airspaceAtMe();
        final String uas = uasHereLine(here);
        if (uas != null)
            return uas;
        return null;
    }

    private void rewriteOverlay() {
        final List<ZoneOverlay.Drawn> drawn = new ArrayList<>();
        drawn.addAll(MetarFeatures.drawn(metars));
        drawn.addAll(PointFeatures.sites(sites));
        final boolean solid = !volumesGated;
        final boolean in3d = airspace3d;
        final List<Airspace> shelves = airspaces; // one snapshot: the field is volatile
        // The mission filter leaves out the zones the planned flight cannot touch and draws
        // the ones it may not enter as prohibited. Unlike the layer and class switches it
        // does not write and hide: a zone it leaves out is simply not drawn this pass.
        final MissionFilter m = mission;
        final double heightM = m.on ? missionHeightM() : Double.NaN;
        final List<Airspace> kept = new ArrayList<>(shelves.size());
        for (Airspace a : shelves)
            if (m.verdict(a, heightM) != MissionFilter.Verdict.HIDE)
                kept.add(a);
        final java.util.Set<Airspace> labelled = AirspaceFeatures.labelled(kept);
        for (Airspace a : kept)
            drawn.addAll(AirspaceFeatures.drawn(a, solid, in3d, labelled.contains(a),
                    m.verdict(a, heightM) == MissionFilter.Verdict.NOT_ALLOWED));
        overlay.rewrite(drawn);
        overlay.setTypesOff(hiddenSets());
    }

    private void post() {
        main.post(new Runnable() {
            @Override
            public void run() {
                if (started)
                    changed();
            }
        });
    }

    private int color(String key, int fallback) {
        try {
            final String v = atakPrefs().getString(key, null);
            if (v == null || v.trim().isEmpty())
                return fallback;
            return Color.parseColor(v.trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!started)
                return;
            main.postDelayed(this, TICK_MS);
            recheckFences();
            if (!isAnyLayerOn())
                return;
            maybeFetchAirspace();
            changed();
        }
    };

    private final com.atakmap.map.AtakMapView.OnMapMovedListener moved =
            new com.atakmap.map.AtakMapView.OnMapMovedListener() {
                @Override
                public void onMapMoved(com.atakmap.map.AtakMapView v, boolean animate) {
                    main.removeCallbacks(settled);
                    main.postDelayed(settled, 400);
                }
            };

    private final Runnable settled = new Runnable() {
        @Override
        public void run() {
            if (!started)
                return;
            applyGate();
            maybeFetchMetars();
            maybeFetchAirspace();
            changed();
        }
    };

    private void maybeFetchMetars() {
        if (!isLayerOn(LAYER_AIRFIELDS))
            return;
        final GeoBounds b = viewBounds();
        if (b == null || Double.isNaN(b.getNorth()) || Double.isNaN(b.getSouth()))
            return;
        final double[] box = metarBox;
        final boolean stale = System.currentTimeMillis() - metarFetchedMs > 60 * 60 * 1000L;
        if (!stale && box != null
                && b.getSouth() >= box[0] && b.getWest() >= box[1]
                && b.getNorth() <= box[2] && b.getEast() <= box[3])
            return;
        if (System.currentTimeMillis() - metarFetchedMs < METAR_MIN_GAP_MS)
            return;
        final double padLat = Math.max(0.3, (b.getNorth() - b.getSouth()) * 0.6);
        final double padLon = Math.max(0.3, (b.getEast() - b.getWest()) * 0.6);
        final double[] want = {
                b.getSouth() - padLat, b.getWest() - padLon,
                b.getNorth() + padLat, b.getEast() + padLon
        };
        worker.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final List<Metar> got = MetarFeed.inBox(want[0], want[1], want[2], want[3]);
                    metars = Collections.unmodifiableList(got);
                    metarBox = want;
                    metarFetchedMs = System.currentTimeMillis();
                    Log.d(TAG, "airfields: " + got.size() + " stations in view");
                    rewriteOverlay();
                    post();
                } catch (Exception e) {
                    Log.w(TAG, "fetching airfield observations failed", e);
                }
            }
        });
    }

    public List<Metar> airfields() {
        return metars;
    }

    /** National and small, so it is loaded whole: once per run, and again when a week old. */
    private void loadSitesOnWorker() {
        if (!isLayerOn(LAYER_SITES) || (!sites.isEmpty() && !EnairePointFeed.sitesStale(dataDir())))
            return;
        if (System.currentTimeMillis() < sitesRetryMs)
            return;
        try {
            sites = Collections.unmodifiableList(EnairePointFeed.sites(dataDir()));
            sitesMissing = false;
            Log.d(TAG, "ENAIRE: " + sites.size() + " heliports and free-flight sites");
        } catch (Exception e) {
            sitesMissing = true;
            Log.d(TAG, "ENAIRE sites not available: " + e);
        }
        // a stale copy kept because the network failed must not be asked again on every pan
        if (sitesMissing || EnairePointFeed.sitesStale(dataDir()))
            sitesRetryMs = System.currentTimeMillis() + 5 * 60 * 1000L;
    }

    private volatile long sitesRetryMs;

    private void maybeFetchAirspace() {
        final boolean zones = isLayerOn(LAYER_AIRSPACE) || isLayerOn(LAYER_SUA)
                || isLayerOn(LAYER_NOTAMS);
        if (!zones && !isLayerOn(LAYER_SITES))
            return;
        final GeoBounds b = viewBounds();
        if (b == null || Double.isNaN(b.getNorth()) || Double.isNaN(b.getSouth()))
            return;
        final double padLat = Math.max(0.1, Math.abs(b.getNorth() - b.getSouth()) * 0.25);
        final double padLon = Math.max(0.1, Math.abs(b.getEast() - b.getWest()) * 0.25);
        final double south = b.getSouth() - padLat;
        final double west = b.getWest() - padLon;
        final double north = b.getNorth() + padLat;
        final double east = b.getEast() + padLon;
        worker.execute(new Runnable() {
            @Override
            public void run() {
                loadSitesOnWorker();
                if (zones)
                    loadTilesOnWorker(south, west, north, east);
                rewriteOverlay();
                post();
            }
        });
    }

    private void loadTilesOnWorker(double south, double west, double north, double east) {
        final double cLat = (south + north) / 2d, cLon = (west + east) / 2d;
        List<String> keys = new ArrayList<>(EnaireUasFeed.keysFor(south, west, north, east,
                4 * MAX_UAS_TILES));
        Collections.sort(keys, new java.util.Comparator<String>() {
            @Override
            public int compare(String x, String y) {
                return Double.compare(dist(x), dist(y));
            }

            private double dist(String k) {
                final String[] p = k.split("_");
                final double la = Double.parseDouble(p[0]) + EnaireUasFeed.TILE_DEG / 2d;
                final double lo = Double.parseDouble(p[1]) + EnaireUasFeed.TILE_DEG / 2d;
                return (la - cLat) * (la - cLat) + (lo - cLon) * (lo - cLon);
            }
        });
        final boolean capped = keys.size() > MAX_UAS_TILES;
        if (capped)
            keys = keys.subList(0, MAX_UAS_TILES);
        final Set<String> want = new LinkedHashSet<>(keys);
        final java.io.File dir = new java.io.File(FileSystemUtils.getItem("tools/aerozona"),
                "zguas");
        final Set<String> have = new LinkedHashSet<>(airspaceKeys);
        if (have.containsAll(want) && !airspaces.isEmpty() && !EnaireNotamFeed.stale(dir)
                && !EnaireAirspaceFeed.stale(dir))
            return;
        if (have.size() + want.size() <= MAX_UAS_TILES)
            want.addAll(have);

        final Map<String, Airspace> merged = new LinkedHashMap<>();
        boolean missed = false;
        for (String key : want) {
            try {
                for (Airspace a : EnaireUasFeed.tile(dir, key, true))
                    merged.put(a.id, a);
            } catch (Exception e) {
                missed = true;
                Log.d(TAG, "ENAIRE square " + key + " not available: " + e);
            }
        }
        int notams = 0;
        try {
            for (Airspace a : EnaireNotamFeed.load(dir, true)) {
                if (touches(a, south, west, north, east)) {
                    merged.put(a.id, a);
                    notams++;
                }
            }
        } catch (Exception e) {
            missed = true;
            Log.d(TAG, "ENAIRE NOTAMs not available: " + e);
        }
        try {
            for (Airspace a : EnaireAirspaceFeed.load(dir, true))
                if (touches(a, south, west, north, east))
                    merged.put(a.id, a);
        } catch (Exception e) {
            missed = true;
            Log.d(TAG, "ENAIRE airspace not available: " + e);
        }
        airspaceKeys = want;
        airspaceCapped = capped;
        airspaceMissing = missed;
        airspaces = Collections.unmodifiableList(new ArrayList<>(merged.values()));
        airspaceFetchedMs = System.currentTimeMillis();
        Log.d(TAG, "ENAIRE: " + notams + " NOTAMs, " + (airspaces.size() - notams)
                + " UAS zones from " + want.size()
                + " squares" + (missed ? " (some not downloaded)" : ""));
    }

    private static boolean touches(Airspace a, double s, double w, double n, double e) {
        for (Airspace.Part p : a.parts) {
            double ps = 90, pn = -90, pw = 180, pe = -180;
            for (double[] v : p.outer) {
                ps = Math.min(ps, v[0]);
                pn = Math.max(pn, v[0]);
                pw = Math.min(pw, v[1]);
                pe = Math.max(pe, v[1]);
            }
            if (ps <= n && pn >= s && pw <= e && pe >= w)
                return true;
        }
        return false;
    }

    private static String uasHereLine(List<Airspace> here) {
        final List<Airspace> z = new ArrayList<>();
        final List<Airspace> nt = new ArrayList<>();
        for (Airspace a : here) {
            if (a.isUasZone())
                z.add(a);
            else if (a.isNotam())
                nt.add(a);
        }
        final String freq = frequencyLine(here);
        if (z.isEmpty() && nt.isEmpty())
            return freq;
        if (z.isEmpty())
            return notamLine(nt) + (freq == null ? "" : " " + freq);
        Collections.sort(z, new java.util.Comparator<Airspace>() {
            @Override
            public int compare(Airspace x, Airspace y) {
                return Integer.compare(rank(x.uasType), rank(y.uasType));
            }
        });
        final StringBuilder b = new StringBuilder(Lang.t("Está en: ", "You are in: "));
        final List<String> seen = new ArrayList<>();
        for (Airspace a : z) {
            final String s = Airspace.uasTypeName(a.uasType) + " (" + a.title() + ")";
            if (seen.contains(s))
                continue;
            if (!seen.isEmpty())
                b.append(", ");
            seen.add(s);
            b.append(s);
            if (seen.size() == 3)
                break;
        }
        b.append('.');
        if (!nt.isEmpty())
            b.append(' ').append(notamLine(nt));
        if (freq != null)
            b.append(' ').append(freq);
        return b.toString();
    }

    private static String frequencyLine(List<Airspace> here) {
        final List<String> f = new ArrayList<>();
        for (Airspace a : here) {
            if (!a.isEnaireAirspace() || a.frequency.isEmpty())
                continue;
            final String s = a.title() + " " + a.service + " " + a.frequency;
            if (!f.contains(s))
                f.add(s);
        }
        if (f.isEmpty())
            return null;
        final StringBuilder b = new StringBuilder(Lang.t("Frecuencia: ", "Frequency: "));
        for (int i = 0; i < f.size() && i < 2; i++)
            b.append(i > 0 ? "; " : "").append(f.get(i));
        return b.append('.').toString();
    }

    private static String notamLine(List<Airspace> nt) {
        final StringBuilder b = new StringBuilder(Lang.t(
                "NOTAM aquí (compruebe el horario): ", "NOTAM here (check its schedule): "));
        for (int i = 0; i < nt.size() && i < 3; i++) {
            if (i > 0)
                b.append(", ");
            b.append(nt.get(i).ident);
        }
        if (nt.size() > 3)
            b.append(" (+").append(nt.size() - 3).append(')');
        return b.append('.').toString();
    }

    private static int rank(String uasType) {
        if ("PROHIBITED".equals(uasType))
            return 0;
        if ("REQ_AUTHORIZATION".equals(uasType))
            return 1;
        if ("CONDITIONAL".equals(uasType))
            return 2;
        return 3;
    }

    private GeoBounds viewBounds() {
        final GeoBounds b = mapView.getBounds();
        if (b != null && !Double.isNaN(b.getNorth()) && !Double.isNaN(b.getSouth())
                && !Double.isNaN(b.getEast()) && !Double.isNaN(b.getWest()))
            return b;
        GeoPoint c = mapView.getSelfMarker() == null ? null
                : mapView.getSelfMarker().getPoint();
        if (c == null || !c.isValid())
            c = mapView.getCenterPoint() == null ? null : mapView.getCenterPoint().get();
        final double res = mapView.getMapResolution();
        if (c == null || Double.isNaN(c.getLatitude()) || !(res > 0))
            return b;
        final double halfW = res * Math.max(1, mapView.getWidth()) / 2d;
        final double halfH = res * Math.max(1, mapView.getHeight()) / 2d;
        final double dLat = Math.min(1.4, halfH / 111320d);
        final double dLon = Math.min(2.0, halfW
                / (111320d * Math.max(0.2, Math.cos(Math.toRadians(c.getLatitude())))));
        return new GeoBounds(c.getLatitude() + dLat, c.getLongitude() - dLon,
                c.getLatitude() - dLat, c.getLongitude() + dLon);
    }

    private void changed() {
        if (listener != null)
            listener.onChanged();
    }

    private SharedPreferences prefs() {
        return mapView.getContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private SharedPreferences atakPrefs() {
        return PreferenceManager.getDefaultSharedPreferences(mapView.getContext());
    }

    public String describeCacheForDisplay() {
        long bytes = 0;
        final java.io.File[] files = new java.io.File(
                FileSystemUtils.getItem("tools/aerozona"), "zguas").listFiles();
        if (files != null)
            for (java.io.File f : files)
                bytes += f.length();
        final double mb = bytes / (1024.0 * 1024.0);
        if (bytes == 0)
            return Lang.t("Nada descargado todavía.", "Nothing downloaded yet.");
        return String.format(Locale.US, Lang.t("%.1f MB guardados en este teléfono.", "%.1f MB saved on this phone."), mb);
    }

}
