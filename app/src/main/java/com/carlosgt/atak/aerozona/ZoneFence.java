package com.carlosgt.atak.aerozona;

import android.util.SparseArray;

import com.atakmap.android.drawing.DrawingToolsMapComponent;
import com.atakmap.android.drawing.mapItems.DrawingShape;
import com.atakmap.android.geofence.component.GeoFenceComponent;
import com.atakmap.android.geofence.data.GeoFence;
import com.atakmap.android.geofence.data.GeoFenceConstants;
import com.atakmap.android.maps.MapGroup;
import com.atakmap.android.maps.MapView;
import com.atakmap.android.maps.PointMapItem;
import com.atakmap.coremap.log.Log;
import com.atakmap.coremap.maps.coords.GeoPoint;
import com.atakmap.coremap.maps.coords.GeoPointMetaData;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * An ATAK geofence cut from a zone or from the plan's area. It only warns.
 *
 * <p>The shape belongs to the operator and carries no altitude:
 * it warns at any height. ENAIRE may measure an aerodrome floor from its reference point,
 * so a height band could stay silent inside the zone.
 */
public final class ZoneFence {

    private static final String TAG = "ZoneFence";
    /** ATAK re-computes the range itself on its first rescan: furthest vertex + 75 km. */
    private static final int RANGE_KM = 75;

    private ZoneFence() {
    }

    /**
     * @param exit true to warn on leaving, for the items the operator picks; false to warn
     *            on entry, for every item. An exit fence on every item would warn at once
     *            about everyone who is already outside within ATAK's search range.
     * @param from the zone, or null for the plan's area
     * @return false if it could not be made
     */
    public static boolean create(MapView mapView, String name, List<double[]> ring,
            boolean exit, Airspace from) {
        final List<double[]> open = ZoneRing.open(ring);
        if (mapView == null || open.size() < 3 || open.size() > ZoneRing.MAX_POINTS)
            return false;
        final DrawingShape shape;
        try {
            final MapGroup group = DrawingToolsMapComponent.getGroup();
            shape = new DrawingShape(mapView, group, UUID.randomUUID().toString());
            final List<GeoPointMetaData> pts = new ArrayList<>(open.size());
            for (double[] p : open)
                pts.add(GeoPointMetaData.wrap(new GeoPoint(p[0], p[1])));
            shape.setPoints(pts, new SparseArray<PointMapItem>());
            shape.setClosed(true);
            shape.setTitle((exit ? Lang.t("No salir: ", "Stay in: ")
                    : Lang.t("No entrar: ", "Keep out: ")) + name);
            // Dashed and empty, so it does not read as the zone it was cut from.
            shape.setStrokeColor(exit ? 0xFF00E676 : 0xFF00E5FF);
            shape.setFillColor(0x00000000);
            shape.setStrokeWeight(4.0d);
            shape.setLineStyle(com.atakmap.android.maps.Polyline.BASIC_LINE_STYLE_DASHED);
            shape.setAltitudeMode(
                    com.atakmap.map.layer.feature.Feature.AltitudeMode.ClampToGround);
            shape.setMetaBoolean("archive", true);
            if (from != null)
                FenceWatch.stamp(mapView, shape, from);
            else
                FenceWatch.stampPlan(mapView, shape);
            if (shape.getGroup() == null)
                group.addItem(shape);
            shape.persist(mapView.getMapEventDispatcher(), null, ZoneFence.class);
        } catch (Exception e) {
            Log.w(TAG, "could not build the geofence shape", e);
            return false;
        }
        try {
            if (exit)
                // An empty list, not a missing one, is what makes ATAK ask which items.
                shape.setMetaStringArrayList(GeoFenceConstants.MARKER_MONITOR_UIDS,
                        new ArrayList<String>());
            GeoFenceComponent.getInstance().dispatch(new GeoFence(shape, true,
                    exit ? GeoFence.Trigger.Exit : GeoFence.Trigger.Entry,
                    exit ? GeoFence.MonitoredTypes.Custom : GeoFence.MonitoredTypes.All,
                    RANGE_KM), shape);
        } catch (Exception | LinkageError e) {
            // The shape is there: ATAK's own screen can still make the fence.
            Log.w(TAG, "could not start the geofence, opening ATAK's editor", e);
            edit(shape);
        }
        return true;
    }

    /** Open ATAK's own geofence screen on a shape. */
    private static void edit(DrawingShape shape) {
        final android.content.Intent i = new android.content.Intent(
                "com.atakmap.android.geofence.EDIT");
        i.putExtra("uid", shape.getUID());
        com.atakmap.android.ipc.AtakBroadcast.getInstance().sendBroadcast(i);
    }
}
