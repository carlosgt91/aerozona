package com.carlosgt.atak.aerozona;

import com.atakmap.map.layer.feature.AttributeSet;
import com.atakmap.map.layer.feature.Feature;
import com.atakmap.map.layer.feature.geometry.LineString;
import com.atakmap.map.layer.feature.geometry.Point;
import com.atakmap.map.layer.feature.geometry.Polygon;
import com.atakmap.map.layer.feature.style.BasicFillStyle;
import com.atakmap.map.layer.feature.style.BasicStrokeStyle;
import com.atakmap.map.layer.feature.style.CompositeStyle;
import com.atakmap.map.layer.feature.style.LabelPointStyle;
import com.atakmap.map.layer.feature.style.Style;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class AirspaceFeatures {

    private static final float STROKE = 2f;
    /** Twelve shelves over one airport is normal, so each one has to be nearly clear. */
    private static final int FILL_ALPHA = 0x18;
    /**
     * A standing volume carries more fill than its footprint.
     *
     * <p>At the footprint's alpha the walls read as a wireframe model rather than as a
     * block of air you cannot be in, which is the whole point of standing them up. It is
     * affordable now only because height is gated to close-in views, so a handful are on
     * screen rather than six hundred.
     */
    private static final int WALL_ALPHA = 0x30;
    private static final int NO_FILL = 0x00;
    private static final double LABEL_MAX_RES = 100000d;

    private static final int AERODROME = 0xFF1565C0;
    private static final int CONTROL_ZONE = 0xFF42A5F5;
    private static final int OTHER = 0xFF9E9E9E;

    // Airspace areas, by how much they matter to somebody inside.
    private static final int PROHIBITED = 0xFFD32F2F;
    private static final int RESTRICTED = 0xFFF4511E;
    private static final int DANGER = 0xFFFB8C00;
    private static final int RESERVED = 0xFF8E24AA;

    private AirspaceFeatures() {
    }

    /** The color one zone draws in. */
    public static int color(Airspace a) {
        return color(a == null ? null : a.setKey());
    }

    // ENAIRE UAS zones, by what they mean for the flight.
    private static final int UAS_PROHIBITED = 0xFFD32F2F;
    private static final int UAS_AUTH = 0xFFF57C00;
    private static final int UAS_CONDITIONAL = 0xFFFBC02D;
    private static final int UAS_FREE = 0xFF43A047;
    private static final int NOTAM_UAS = 0xFFD81B60;
    private static final int SPORT = 0xFF00897B;
    private static final int NOTAM_OTHER = 0xFF8E24AA;

    /** The color a set key draws in, which is also what the map key shows. */
    public static int color(String setKey) {
        if (setKey == null)
            return OTHER;
        if (Site.owns(setKey))
            return PointFeatures.color(setKey);
        if (setKey.startsWith("eas:")) {
            final String k = setKey.substring(4);
            if ("CTR".equals(k))
                return CONTROL_ZONE;
            if ("ATZ".equals(k) || "FIZ".equals(k))
                return AERODROME;
            if ("P".equals(k))
                return PROHIBITED;
            if ("R".equals(k))
                return RESTRICTED;
            if ("D".equals(k))
                return DANGER;
            if ("TRA".equals(k) || "TSA".equals(k))
                return RESERVED;
            if (k.startsWith("SPORT:"))
                return SPORT;
            return OTHER;
        }
        if (setKey.startsWith("enotam:")) {
            final String k = setKey.substring(7);
            if ("UAS".equals(k))
                return NOTAM_UAS;
            if ("AREA".equals(k))
                return UAS_PROHIBITED;
            return NOTAM_OTHER;
        }
        if (setKey.startsWith("uas:")) {
            final String t = setKey.substring(4);
            if ("PROHIBITED".equals(t))
                return UAS_PROHIBITED;
            if ("REQ_AUTHORIZATION".equals(t))
                return UAS_AUTH;
            if ("CONDITIONAL".equals(t))
                return UAS_CONDITIONAL;
            if ("NO_RESTRICTION".equals(t))
                return UAS_FREE;
            return OTHER;
        }
        return OTHER;
    }

    /** How much of the map this kind of shelf is allowed to tint. */
    private static int fillAlpha(Airspace a) {
        // ENAIRE airspace is drawn as outlines so it does not bury the UAS zones under
        // it; only prohibited and restricted areas keep a tint.
        if (a != null && a.isEnaireAirspace())
            return "P".equals(a.typeCode) || "R".equals(a.typeCode) ? FILL_ALPHA : NO_FILL;
        return FILL_ALPHA;
    }

    /** Everything to draw for one shelf: its volume, its footprint and one label. */
    public static List<ZoneOverlay.Drawn> drawn(Airspace a, boolean solid,
            boolean extrudeClasses) {
        return drawn(a, solid, extrudeClasses, true);
    }

    /**
     * The same, with or without the label point. A zone ENAIRE splits into many records
     * labels only one of them; see {@link #labelGroup(Airspace)}.
     */
    public static List<ZoneOverlay.Drawn> drawn(Airspace a, boolean solid,
            boolean extrudeClasses, boolean withLabel) {
        return drawn(a, solid, extrudeClasses, withLabel, false);
    }

    /**
     * The same; {@code notAllowed} draws a UAS zone in the prohibited red whatever ENAIRE
     * calls it, because the mission filter found this flight may not enter it.
     */
    public static List<ZoneOverlay.Drawn> drawn(Airspace a, boolean solid,
            boolean extrudeClasses, boolean withLabel, boolean notAllowed) {
        final List<ZoneOverlay.Drawn> out = new ArrayList<>();
        final String setKey = a.setKey();
        if (setKey.isEmpty())
            return out;
        final String setName = Airspace.setName(setKey);
        final int color = notAllowed ? UAS_PROHIBITED : color(a);
        final int alpha = fillAlpha(a);
        final String name = featureName(a);
        final AttributeSet attrs = attributes(a);
        final String id = "as" + a.id;

        final double floorM = metersOf(a.floor);
        final double ceilM = metersOf(a.ceiling);
        final double wall = a.ceiling.present ? ceilM - floorM : 0d;
        final Feature.AltitudeMode mode = altitudeMode(a);
        // Nothing published above it, and it starts off the ground: draw where it starts.
        final boolean floating = solid && !a.ceiling.present && a.floor.present
                && !a.floor.surface && a.floor.feet > 0;

        for (Airspace.Part part : a.parts) {
            if (part.outer.size() < 3)
                continue;
            if (solid && wall > 1 && extrudeClasses)
                out.add(new ZoneOverlay.Drawn(id, setKey, setName, name,
                        polygon(part, floorM), volumeStyle(color, WALL_ALPHA), attrs,
                        mode, wall));
            if (floating) {
                out.add(new ZoneOverlay.Drawn(id, setKey, setName, name,
                        polygon(part, floorM), flatStyle(color, alpha), attrs,
                        mode, 0d));
            } else {
                // No fill under a shelf that is standing up: the walls already say where
                // it is, and the footprint's tint on top of them turned the imagery
                // magenta from edge to edge the moment the operator was inside one.
                out.add(new ZoneOverlay.Drawn(id, setKey, setName, name,
                        polygon(part, Double.NaN),
                        flatStyle(color, solid ? NO_FILL : alpha), attrs,
                        Feature.AltitudeMode.ClampToGround, 0d));
            }
        }

        final double[] mid = withLabel ? center(a) : null;
        if (mid != null) {
            final ZoneOverlay.Drawn lbl = new ZoneOverlay.Drawn(id, setKey, setName, name,
                    new Point(mid[1], mid[0]),
                    new LabelPointStyle(label(a), 0xFFFFFFFF, 0x99000000,
                            LabelPointStyle.ScrollMode.OFF, 0f, 0, 0, 0f, false,
                            LABEL_MAX_RES),
                    attrs, Feature.AltitudeMode.ClampToGround, 0d);
            lbl.isLabel = true;
            out.add(lbl);
        }
        if (notAllowed)
            for (ZoneOverlay.Drawn d : out)
                d.variant = 1;
        return out;
    }

    /** The middle of the largest part, for the label and for Go to. {lat, lon} or null. */
    /**
     * Which records are one zone for labelling, or null for a record labelled on its own.
     *
     * <p>ENAIRE publishes some UAS zones as many records under one identifier: INF0224,
     * a protected corridor near Gátova, is eleven pieces with the same type and limits,
     * and each drew "Vuelo con condiciones  superficie a 120 m AGL" -- a column of
     * identical labels on the S21 (16-11). Same layer, identifier, type and heights is
     * one zone; it gets one label, on its largest piece.
     */
    static String labelGroup(Airspace a) {
        if (a.source != Airspace.SOURCE_ENAIRE_UAS || a.ident == null || a.ident.isEmpty())
            return null;
        return a.uasLayer + "|" + a.ident + "|" + a.uasType + "|" + a.heights();
    }

    /** The area of the largest piece, in squared degrees: only to compare pieces. */
    static double largestPart(Airspace a) {
        double best = 0;
        for (Airspace.Part p : a.parts)
            if (p.outer.size() >= 3)
                best = Math.max(best, Math.abs(twiceArea(p.outer)));
        return best;
    }

    /**
     * The records that carry their zone's label: every record outside a group, and the
     * one with the largest piece inside each group.
     */
    public static java.util.Set<Airspace> labelled(List<Airspace> all) {
        final java.util.Map<String, Airspace> owner = new java.util.HashMap<>();
        final java.util.Set<Airspace> out = java.util.Collections.newSetFromMap(
                new java.util.IdentityHashMap<Airspace, Boolean>());
        for (Airspace a : all) {
            final String g = labelGroup(a);
            if (g == null) {
                out.add(a);
                continue;
            }
            final Airspace o = owner.get(g);
            if (o == null || largestPart(a) > largestPart(o))
                owner.put(g, a);
        }
        out.addAll(owner.values());
        return out;
    }

    public static double[] center(Airspace a) {
        double bestArea = -1;
        double[] best = null;
        for (Airspace.Part p : a.parts) {
            if (p.outer.size() < 3)
                continue;
            final double area = Math.abs(twiceArea(p.outer));
            if (area > bestArea) {
                bestArea = area;
                best = centroid(p.outer);
            }
        }
        return best;
    }

    private static Polygon polygon(Airspace.Part part, double baseM) {
        final boolean flat = Double.isNaN(baseM);
        final LineString outer = ring(part.outer, baseM, flat);
        if (part.holes.isEmpty())
            return new Polygon(outer);
        final List<LineString> inner = new ArrayList<>(part.holes.size());
        for (List<double[]> h : part.holes)
            if (h.size() >= 3)
                inner.add(ring(h, baseM, flat));
        return new Polygon(outer, inner);
    }

    /** <b>Longitude first</b>, unlike {@code GeoPoint}, and nothing complains if it is not. */
    private static LineString ring(List<double[]> pts, double baseM, boolean flat) {
        final LineString ls = new LineString(flat ? 2 : 3);
        for (double[] p : pts) {
            if (flat)
                ls.addPoint(p[1], p[0]);
            else
                ls.addPoint(p[1], p[0], baseM);
        }
        final double[] first = pts.get(0);
        final double[] last = pts.get(pts.size() - 1);
        if (first[0] != last[0] || first[1] != last[1]) {
            if (flat)
                ls.addPoint(first[1], first[0]);
            else
                ls.addPoint(first[1], first[0], baseM);
        }
        return ls;
    }

    /**
     * Which frame the shelf is drawn in. Surface floors are drawn from sea level so the
     * top lands exactly on the published ceiling and the part below ground is buried,
     * which is what "surface" means on a mountain -- the same rule the restrictions use.
     */
    private static Feature.AltitudeMode altitudeMode(Airspace a) {
        if (a.floor.present && a.floor.surface)
            return Feature.AltitudeMode.Absolute;
        final ZoneArea.Vert governing = a.ceiling.present ? a.ceiling : a.floor;
        return governing.agl ? Feature.AltitudeMode.Relative : Feature.AltitudeMode.Absolute;
    }

    private static double metersOf(ZoneArea.Vert v) {
        if (!v.present || v.surface)
            return 0d;
        return v.feet * 0.3048d;
    }

    private static Style volumeStyle(int color, int alpha) {
        final BasicStrokeStyle stroke = new BasicStrokeStyle(color, STROKE,
                BasicStrokeStyle.EXTRUDE_VERTEX);
        if (alpha == NO_FILL)
            return stroke;
        return new CompositeStyle(new Style[] {
                new BasicFillStyle((alpha << 24) | (color & 0x00FFFFFF)), stroke });
    }

    private static Style flatStyle(int color, int alpha) {
        final BasicStrokeStyle stroke = new BasicStrokeStyle(color, STROKE);
        if (alpha == NO_FILL)
            return stroke;
        return new CompositeStyle(new Style[] {
                new BasicFillStyle((alpha << 24) | (color & 0x00FFFFFF)), stroke });
    }

    /** What the map says: the kind, then both ends. */
    private static String label(Airspace a) {
        return kind(a) + "  " + a.heights();
    }

    private static String kind(Airspace a) {
        if (a.isEnaireAirspace())
            return Airspace.setName(a.setKey())
                    + (a.frequency.isEmpty() ? "" : "  " + a.service + " " + a.frequency);
        if (a.isNotam())
            return "NOTAM " + a.ident;
        if (a.isUasZone())
            return Airspace.uasTypeName(a.uasType);
        return Airspace.setName(a.setKey());
    }

    /** The feature's own name, which is the row the Select Item chooser shows. */
    private static String featureName(Airspace a) {
        final String t = a.title().isEmpty() ? kind(a) : a.title();
        return t + "   " + a.heights();
    }

    /** The source's own fields, which is what the details pane reads. */
    private static AttributeSet attributes(Airspace a) {
        final AttributeSet s = new AttributeSet();
        s.setAttribute("airspace_id", a.id);
        s.setAttribute("kind", kind(a));
        s.setAttribute("name", a.title());
        s.setAttribute("ident", a.ident);
        s.setAttribute("class", a.classCode);
        s.setAttribute("type", a.typeCode);
        s.setAttribute("local_type", a.localType);
        s.setAttribute("floor", a.floor.present ? a.floor.label() : Lang.t("no especificado", "unstated"));
        s.setAttribute("ceiling", a.ceiling.present ? a.ceiling.label() : Lang.t("no especificado", "unstated"));
        s.setAttribute("hours", hours(a.workHours));
        if (a.isUasZone()) {
            s.setAttribute("uas_type", a.uasType);
            s.setAttribute("uas_layer", a.uasLayer);
            s.setAttribute("reasons", a.reasons);
        }
        return s;
    }

    /** When it is on. */
    public static String hours(String code) {
        final String c = code == null ? "" : code.trim().toUpperCase(Locale.US);
        if (c.isEmpty())
            return Lang.t("no publicado", "not published");
        if ("H24".equals(c))
            return Lang.t("continuo", "continuous");
        if ("NOTAM".equals(c))
            return Lang.t("por NOTAM - comprobar antes de confiar en ello", "by NOTAM - check before you rely on it");
        return c;
    }

    private static double twiceArea(List<double[]> r) {
        double twice = 0;
        for (int i = 0, j = r.size() - 1; i < r.size(); j = i++)
            twice += r.get(j)[1] * r.get(i)[0] - r.get(i)[1] * r.get(j)[0];
        return twice;
    }

    private static double[] centroid(List<double[]> r) {
        if (r.size() < 3)
            return null;
        double twice = 0, lat = 0, lon = 0;
        for (int i = 0, j = r.size() - 1; i < r.size(); j = i++) {
            final double yi = r.get(i)[0], xi = r.get(i)[1];
            final double yj = r.get(j)[0], xj = r.get(j)[1];
            final double cross = xj * yi - xi * yj;
            twice += cross;
            lat += (yi + yj) * cross;
            lon += (xi + xj) * cross;
        }
        if (Math.abs(twice) < 1e-12) {
            double sy = 0, sx = 0;
            for (double[] p : r) {
                sy += p[0];
                sx += p[1];
            }
            return new double[] { sy / r.size(), sx / r.size() };
        }
        return new double[] { lat / (3 * twice), lon / (3 * twice) };
    }
}
