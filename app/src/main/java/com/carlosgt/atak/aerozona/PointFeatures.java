package com.carlosgt.atak.aerozona;

import com.atakmap.map.layer.feature.AttributeSet;
import com.atakmap.map.layer.feature.Feature;
import com.atakmap.map.layer.feature.geometry.LineString;
import com.atakmap.map.layer.feature.geometry.Point;
import com.atakmap.map.layer.feature.style.BasicStrokeStyle;
import com.atakmap.map.layer.feature.style.LabelPointStyle;

import java.util.ArrayList;
import java.util.List;

/** Sites, obstacles and power lines as map features: colored chips, like the METARs. */
public final class PointFeatures {

    private static final double MAX_RES = 100000d;

    private PointFeatures() {
    }

    public static int color(String key) {
        switch (key) {
            case Site.HELI:
                return 0xFF4FC3F7;
            case Site.FLY:
                return 0xFFAED581;
            case "obst:LINE":
                return 0xFFFFD54F;
            case "obst:TOWER":
                return 0xFFFF8A65;
            case "obst:WIND":
                return 0xFFE0E0E0;
            case "obst:OTHER":
                return 0xFFBCAAA4;
            case "ten:4":
                return 0xFFFF1744;
            case "ten:3":
                return 0xFFFF9100;
            case "ten:2":
                return 0xFFFFEA00;
            default:
                return 0xFFF4FF81;
        }
    }

    static String key(Obstacles.Kind k) {
        return "obst:" + k.name();
    }

    private static ZoneOverlay.Drawn chip(String id, String key, String name, String text,
            double lat, double lon) {
        final AttributeSet a = new AttributeSet();
        a.setAttribute("punto_id", id);
        return new ZoneOverlay.Drawn(id, key, Site.setName(key), name, new Point(lon, lat),
                new LabelPointStyle(text, 0xFF000000, color(key),
                        LabelPointStyle.ScrollMode.OFF, 0f, 0, 0, 0f, false, MAX_RES),
                a, Feature.AltitudeMode.ClampToGround, 0d);
    }

    public static List<ZoneOverlay.Drawn> sites(List<Site> sites) {
        final List<ZoneOverlay.Drawn> out = new ArrayList<>(sites.size());
        for (Site s : sites) {
            final boolean heli = Site.HELI.equals(s.setKey);
            out.add(chip(s.id, s.setKey, s.title(),
                    heli ? "H" + (s.ident.isEmpty() ? "" : "  " + s.ident)
                            : Lang.t("Vuelo libre", "Free flight"), s.lat, s.lon));
        }
        return out;
    }

    /** "ob" and its position: the table is replaced whole, so an index would go stale. */
    static String id(Obstacles.One o) {
        return String.format(java.util.Locale.US, "ob%.5f_%.5f_%.1f", o.lat, o.lon, o.heightM);
    }

    static ZoneOverlay.Drawn obstacle(Obstacles.One o) {
        final String key = key(o.kind);
        final String h = PointText.meters(o.heightM);
        return chip(id(o), key, Site.setName(key) + "   " + h, h, o.lat, o.lon);
    }

    static ZoneOverlay.Drawn line(PowerLines.Line l) {
        final String key = "ten:" + l.voltage;
        final LineString g = new LineString(2);
        for (double[] p : l.points)
            g.addPoint(p[1], p[0]);
        final AttributeSet a = new AttributeSet();
        a.setAttribute("punto_id", "ten" + l.voltage + ":" + l.id);
        return new ZoneOverlay.Drawn("ten" + l.voltage + ":" + l.id, key, Site.setName(key),
                Site.setName(key), g,
                new BasicStrokeStyle(color(key), l.voltage >= 3 ? 4f : 2.5f), a,
                Feature.AltitudeMode.ClampToGround, 0d);
    }
}
