package com.carlosgt.atak.aerozona;

import com.atakmap.android.maps.MapItem;
import com.atakmap.android.maps.MapView;

import java.util.ArrayList;
import java.util.List;

/**
 * Whether the geofences the operator made from a zone still stand: the zone may have
 * expired or changed since the copy was taken, or ATAK may no longer be watching it.
 */
public final class FenceWatch {

    /**
     * The zone each fence was cut from, by shape uid: id, fingerprint and end, one per line.
     * Not on the shape: ATAK saves a shape as CoT and drops metadata it does not know, so a
     * mark there is gone after a restart.
     */
    private static final String PREFS_ZONES = "aerozona.zone_fences";

    public enum State {
        /** Still as it was. */
        CURRENT,
        /** Past the end ENAIRE published. */
        EXPIRED,
        /** The shape is still drawn, but ATAK no longer watches it. */
        OFF,
        /** Its zone is not among those loaded for this view, so nothing can be said. */
        UNCHECKED,
        /** Still listed, but not the airspace this fence was cut from. */
        CHANGED
    }

    /** One geofence and what has become of the zone behind it. */
    public static class Watched {
        public final String uid;
        public final String title;
        public final String zoneId;
        public final State state;

        Watched(String uid, String title, String zoneId, State state) {
            this.uid = uid;
            this.title = title;
            this.zoneId = zoneId;
            this.state = state;
        }
    }

    private FenceWatch() {
    }

    private static android.content.SharedPreferences zones(MapView mapView) {
        return mapView.getContext().getSharedPreferences(PREFS_ZONES,
                android.content.Context.MODE_PRIVATE);
    }

    /** Prefix of the id stored for a fence made from the flight plan's area. */
    static final String PLAN_ID = "plan:";

    /**
     * A fence made from the flight plan's area. There is no ENAIRE zone behind it to go
     * stale, but it is listed with the others and reported if ATAK stops watching it.
     */
    public static void stampPlan(MapView mapView, MapItem item) {
        zones(mapView).edit().putString(item.getUID(), PLAN_ID + item.getUID() + "\n0\n")
                .apply();
    }

    public static void stamp(MapView mapView, MapItem item, Airspace a) {
        zones(mapView).edit().putString(item.getUID(), a.id + '\n' + a.validToMs + '\n'
                + ZoneRing.fingerprint(a)).apply();
    }

    /**
     * Every geofence made from an ENAIRE zone. Only the zones around the view are loaded,
     * so a zone that is missing is unchecked, never gone.
     */
    public static List<Watched> checkZones(MapView mapView, List<Airspace> loaded, long nowMs) {
        final List<Watched> out = new ArrayList<>();
        if (mapView == null)
            return out;
        for (java.util.Map.Entry<String, ?> e : zones(mapView).getAll().entrySet()) {
            // Deleted from ATAK's own menus, or not loaded yet after a start: kept, unlisted.
            final MapItem item = mapView.getRootGroup().deepFindUID(e.getKey());
            final String[] v = String.valueOf(e.getValue()).split("\n", 3);
            if (item == null || v.length < 3)
                continue;
            final String title = item.getMetaString("callsign", item.getMetaString("title", v[0]));
            final boolean on = watched(item.getUID());
            final State state = !on ? State.OFF
                    : v[0].startsWith(PLAN_ID) ? State.CURRENT
                    : zoneState(v[0], v[2], v[1], loaded, nowMs);
            out.add(new Watched(item.getUID(), title, v[0], state));
        }
        return out;
    }

    /**
     * Whether ATAK still has the fence and it is on. Deleting a fence in ATAK's list, or
     * switching its tracking off, leaves the shape on the map: it must not read as a guard.
     */
    private static boolean watched(String uid) {
        // ATAK loads its fences after the plugin starts: too early to call one off.
        final long now = android.os.SystemClock.elapsedRealtime();
        if (started == 0)
            started = now;
        if (now - started < SETTLE_MS)
            return true;
        try {
            // The manager, not GeoFenceDatabase.getGeoFence: that one SETS the tracking flag.
            return com.atakmap.android.geofence.component.GeoFenceComponent.getInstance()
                    .getManager().isTracking(uid);
        } catch (Exception | LinkageError e) {
            com.atakmap.coremap.log.Log.w("FenceWatch", "could not read ATAK's geofences", e);
            return true; // unknown is not a claim that it is off
        }
    }

    private static long started;
    private static final long SETTLE_MS = 120_000L;

    /**
     * Starts the settle window when the plugin starts. Counting from the first fence
     * checked instead gave every fence made later a two-minute pass, and a reload kept
     * the old start.
     */
    public static void onPluginStart() {
        started = android.os.SystemClock.elapsedRealtime();
    }

    static State zoneState(String id, String print, String until, List<Airspace> loaded,
            long nowMs) {
        long end = 0;
        try {
            end = Long.parseLong(until);
        } catch (NumberFormatException ignored) {
            // No readable end is no end.
        }
        if (end > 0 && nowMs > end)
            return State.EXPIRED;
        for (Airspace a : loaded)
            if (id.equals(a.id))
                return print.equals(ZoneRing.fingerprint(a)) ? State.CURRENT : State.CHANGED;
        return State.UNCHECKED;
    }

    /**
     * Take a geofence off the map and out of ATAK's drawings.
     *
     * <p>The operator's own item, so this only ever runs on their say-so -- the plugin
     * reports a stale fence and offers the removal, it never quietly deletes something
     * somebody made.
     */
    public static boolean remove(MapView mapView, String uid) {
        if (mapView == null || uid == null)
            return false;
        final MapItem item = mapView.getRootGroup().deepFindUID(uid);
        if (item == null)
            return false;
        try {
            com.atakmap.android.geofence.data.GeoFence.clearGeofenceState(mapView, item);
        } catch (Exception ignored) {
            // No fence attached, or ATAK has already forgotten it. The shape still goes.
        }
        item.removeFromGroup();
        zones(mapView).edit().remove(uid).apply();
        return true;
    }

    /** One line for the status, or null when every fence still holds. */
    public static String line(List<Watched> stale) {
        if (stale.isEmpty())
            return null;
        if (stale.size() == 1) {
            final Watched w = stale.get(0);
            return Lang.t("Geocerca ", "Geofence ") + w.title + ": " + words(w.state);
        }
        return Lang.t(stale.size() + " geocercas están desactualizadas. Compruébelas.",
                stale.size() + " geofences are out of date. Check them.");
    }

    public static String words(State s) {
        switch (s) {
            case EXPIRED:
                return Lang.t("la zona ha caducado. Elimínela o no protegerá nada.",
                        "the zone has expired. Remove it or it guards nothing.");
            case OFF:
                return Lang.t("ATAK ya no la vigila: no avisará. Elimínela o créela de nuevo.",
                        "ATAK no longer watches it: it will not warn. Remove it or make it again.");
            case UNCHECKED:
                return Lang.t("sin comprobar: su zona no está cargada en esta vista.",
                        "not checked: its zone is not loaded in this view.");
            case CHANGED:
                return Lang.t("la zona ha cambiado. Créela de nuevo.",
                        "the zone has changed. Make it again.");
            default:
                // Said, not left blank. The Settings fold lists current fences too now,
                // and an empty string there read as "Geofence: SOMEWHERE - " with a
                // dangling dash and no word on how it stands.
                return Lang.t("coincide con la zona publicada.", "still matches the published zone.");
        }
    }
}
