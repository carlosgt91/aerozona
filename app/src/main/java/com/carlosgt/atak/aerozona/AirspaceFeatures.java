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

/**
 * Airspace shelves on the map, standing up at the heights the FAA published.
 *
 * <p><b>The colors are the sectional chart's, because pilots already know them.</b> Class
 * B and D are blue, Class C and E magenta -- that is what is printed on every VFR
 * sectional, so a shelf reads without a legend. Special use airspace does not follow the
 * chart, which draws Restricted, Prohibited and Warning in the same blue hatching: on a
 * moving map that is a hazard being drawn the same color as ordinary controlled airspace,
 * so those take warning colors instead, Prohibited reddest.
 *
 * <p>Fill is kept very light. Los Angeles Class B is twelve shelves stacked over the same
 * ground, and at the alpha a restriction uses they would stack into an opaque block with
 * no map underneath.
 */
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
    /**
     * Class E is drawn as an outline with nothing inside it.
     *
     * <p>Class E transition areas start at 700 or 1,200 ft above the ground and cover
     * essentially the whole country, so a fill is a tint over the entire map -- which is
     * what it looked like on the phone, the imagery purple from edge to edge. The
     * sectional has the same problem and solves it the same way: the vignette marks where
     * Class E steps down, and the inside of it is left as map.
     */
    private static final int NO_FILL = 0x00;
    /** Left wide open; the gate the operator sets lives in the plugin. See TfrFeatures. */
    private static final double LABEL_MAX_RES = 100000d;

    // Sectional chart colors.
    private static final int CLASS_B = 0xFF1565C0;
    private static final int CLASS_C = 0xFFB5126A;
    private static final int CLASS_D = 0xFF42A5F5;
    private static final int CLASS_E = 0xFFE05297;
    /**
     * Class E that starts at 1,200 ft AGL, which the chart draws blue, not magenta.
     *
     * <p>The sectional uses the vignette's color to say how low Class E comes down: a
     * soft magenta band where it begins at 700 ft AGL, a blue one where it begins at
     * 1,200. Coloring every Class E magenta would tell a pilot the controlled airspace
     * starts 500 feet lower than it does.
     */
    private static final int CLASS_E_1200 = 0xFF5C86C8;
    /** 18,000 ft and up: drawn grey because nothing below it is affected. */
    private static final int CLASS_A = 0xFF78909C;
    private static final int CLASS_OTHER = 0xFF9E9E9E;

    // Special use, by how much it matters to somebody who might be in it.
    private static final int PROHIBITED = 0xFFD32F2F;
    private static final int RESTRICTED = 0xFFF4511E;
    private static final int WARNING = 0xFFFB8C00;
    private static final int ALERT = 0xFFFFB300;
    private static final int MOA = 0xFF8E24AA;

    private AirspaceFeatures() {
    }

    /**
     * The color one shelf draws in.
     *
     * <p>Class E is the only kind whose color depends on more than its class, so the
     * shelf is asked rather than the set key; everything else answers from the key alone
     * and is shared with the map key.
     */
    public static int color(Airspace a) {
        if (a != null && a.isClass() && "E".equalsIgnoreCase(a.classCode == null ? ""
                : a.classCode.trim()) && isAtLeast1200Agl(a.floor))
            return CLASS_E_1200;
        return color(a == null ? null : a.setKey());
    }

    private static boolean isAtLeast1200Agl(TfrArea.Vert floor) {
        return floor != null && floor.present && floor.agl && !floor.surface
                && floor.feet >= 1200;
    }

    /**
     * Class E where it comes down to 1,200 ft above the ground, which draws differently
     * from Class E proper. The map key needs it by name because no set key carries it:
     * it is decided per shelf from the floor.
     */
    public static int classE1200Color() {
        return CLASS_E_1200;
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
            return CLASS_OTHER;
        if (setKey.startsWith("eas:")) {
            final String k = setKey.substring(4);
            if ("CTR".equals(k))
                return CLASS_D;
            if ("ATZ".equals(k) || "FIZ".equals(k))
                return CLASS_B;
            if ("P".equals(k))
                return PROHIBITED;
            if ("R".equals(k))
                return RESTRICTED;
            if ("D".equals(k))
                return WARNING;
            if ("TRA".equals(k) || "TSA".equals(k))
                return MOA;
            if (k.startsWith("SPORT:"))
                return SPORT;
            return CLASS_OTHER;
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
            return CLASS_OTHER;
        }
        if (setKey.startsWith("as:")) {
            final String c = setKey.substring(3);
            if ("B".equals(c))
                return CLASS_B;
            if ("C".equals(c))
                return CLASS_C;
            if ("D".equals(c))
                return CLASS_D;
            if ("E".equals(c))
                return CLASS_E;
            if ("A".equals(c))
                return CLASS_A;
            return CLASS_OTHER;
        }
        if (setKey.startsWith("sua:")) {
            final String t = setKey.substring(4);
            if ("P".equals(t))
                return PROHIBITED;
            if ("R".equals(t))
                return RESTRICTED;
            if ("W".equals(t))
                return WARNING;
            if ("A".equals(t))
                return ALERT;
            if ("MOA".equals(t))
                return MOA;
        }
        return CLASS_OTHER;
    }

    /** How much of the map this kind of shelf is allowed to tint. */
    private static int fillAlpha(Airspace a) {
        // ENAIRE airspace is drawn as outlines so it does not bury the UAS zones under
        // it; only prohibited and restricted areas keep a tint.
        if (a != null && a.isEnaireAirspace())
            return "P".equals(a.typeCode) || "R".equals(a.typeCode) ? FILL_ALPHA : NO_FILL;
        return a != null && a.isClass()
                && "E".equalsIgnoreCase(a.classCode == null ? "" : a.classCode.trim())
                        ? NO_FILL : FILL_ALPHA;
    }

    /**
     * Everything to draw for one shelf: its volume, its footprint and one label.
     *
     * @param solid whether this is drawn with height at all: walls on what has a top,
     *            and a floating floor on what does not. False draws everything flat on
     *            the ground. The caller turns it off when the view is too wide for
     *            height to read -- six hundred shelves standing up across a region is a
     *            wireframe thicket, and the same picture flat is still the whole lateral
     *            story.
     * @param extrudeClasses whether class shelves stand up when {@code solid}. Special
     *            use always does: a restricted area or a MOA is one bounded thing you
     *            route around with a published top, the same question a TFR asks. Class
     *            airspace is a judgement call -- twelve nested shelves over Los Angeles
     *            can merge into a block with no map underneath -- so the operator owns it.
     */
    public static List<TfrOverlay.Drawn> drawn(Airspace a, boolean solid,
            boolean extrudeClasses) {
        return drawn(a, solid, extrudeClasses, true);
    }

    /**
     * The same, with or without the label point. A zone ENAIRE splits into many records
     * labels only one of them; see {@link #labelGroup(Airspace)}.
     */
    public static List<TfrOverlay.Drawn> drawn(Airspace a, boolean solid,
            boolean extrudeClasses, boolean withLabel) {
        return drawn(a, solid, extrudeClasses, withLabel, false);
    }

    /**
     * The same; {@code notAllowed} draws a UAS zone in the prohibited red whatever ENAIRE
     * calls it, because the mission filter found this flight may not enter it.
     */
    public static List<TfrOverlay.Drawn> drawn(Airspace a, boolean solid,
            boolean extrudeClasses, boolean withLabel, boolean notAllowed) {
        final List<TfrOverlay.Drawn> out = new ArrayList<>();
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
            // The volume, for special use only.
            //
            // A restricted area or a MOA is one bounded thing you route around, with a
            // published top -- the same question a TFR asks, so it gets the same answer.
            // Class airspace is not that: Los Angeles Class B is twelve nested shelves
            // over one airport, and stood up they merge into a block with no map
            // underneath, while half of what is around them is Class E with no published
            // ceiling to draw to. Operator, 2026-10-08: "3D is good for TFR i think maybe
            // not for airspace?".
            if (solid && wall > 1 && (extrudeClasses || a.isSpecialUse()))
                out.add(new TfrOverlay.Drawn(id, setKey, setName, name,
                        polygon(part, floorM), volumeStyle(color, WALL_ALPHA), attrs,
                        mode, wall));
            // The footprint.
            //
            // On the ground for anything with a top, so the shelf is there looking
            // straight down. But airspace with no published ceiling is drawn as its
            // FLOOR, lifted to the altitude it really starts at, with nothing above it:
            // Class E at 700 ft AGL becomes a sheet 700 ft over the terrain that you can
            // see sky through. Under the sheet you are in Class G, through it you are in
            // Class E, which is the question somebody flying low is actually asking --
            // and it invents no ceiling. Clamped to the ground it read as airspace
            // starting at your feet, which is the one thing it is not.
            if (floating) {
                // Its own kind's fill, not a special one: filling a Class E sheet is
                // what tinted the whole map purple before, and it would do it again the
                // moment the camera went back to straight down. An outline floating at
                // 700 ft says where the floor is just as well, and the map stays legible.
                out.add(new TfrOverlay.Drawn(id, setKey, setName, name,
                        polygon(part, floorM), flatStyle(color, alpha), attrs,
                        mode, 0d));
            } else {
                // No fill under a shelf that is standing up: the walls already say where
                // it is, and the footprint's tint on top of them turned the imagery
                // magenta from edge to edge the moment the operator was inside one.
                out.add(new TfrOverlay.Drawn(id, setKey, setName, name,
                        polygon(part, Double.NaN),
                        flatStyle(color, solid ? NO_FILL : alpha), attrs,
                        Feature.AltitudeMode.ClampToGround, 0d));
            }
        }

        // One label for the shelf, on the biggest part. Airspace is dense -- forty-four
        // shelves over Los Angeles -- so there is one label per shelf and never one per
        // ring, and it says the floor, because that is what separates a shelf from the
        // one above it.
        final double[] mid = withLabel ? center(a) : null;
        if (mid != null) {
            final TfrOverlay.Drawn lbl = new TfrOverlay.Drawn(id, setKey, setName, name,
                    new Point(mid[1], mid[0]),
                    new LabelPointStyle(label(a), 0xFFFFFFFF, 0x99000000,
                            LabelPointStyle.ScrollMode.OFF, 0f, 0, 0, 0f, false,
                            LABEL_MAX_RES),
                    attrs, Feature.AltitudeMode.ClampToGround, 0d);
            lbl.isLabel = true;
            out.add(lbl);
        }
        if (notAllowed)
            for (TfrOverlay.Drawn d : out)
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
        final TfrArea.Vert governing = a.ceiling.present ? a.ceiling : a.floor;
        return governing.agl ? Feature.AltitudeMode.Relative : Feature.AltitudeMode.Absolute;
    }

    private static double metersOf(TfrArea.Vert v) {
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

    /**
     * What the map says: the kind, then both ends.
     *
     * <p>It said only the floor, and the operator asked the question that exposes why
     * that is not enough -- "how do i know if something has a ceiling or not?". From the
     * floor alone you cannot tell a Class D you can fly over from a Class E that runs up
     * to whatever is above it, and that is the difference the layer exists to show. So
     * the label carries {@link Airspace#heights()}, which ends in "and up" when nothing
     * is published above.
     */
    private static String label(Airspace a) {
        return kind(a) + "  " + a.heights();
    }

    /** "Class B", "Restricted R-2503", "Military operations area". */
    private static String kind(Airspace a) {
        if (a.isEnaireAirspace())
            return Airspace.setName(a.setKey())
                    + (a.frequency.isEmpty() ? "" : "  " + a.service + " " + a.frequency);
        if (a.isNotam())
            return "NOTAM " + a.ident;
        if (a.isUasZone())
            return Airspace.uasTypeName(a.uasType);
        if (a.isClass()) {
            final String c = a.classCode == null ? "" : a.classCode.trim().toUpperCase(Locale.US);
            return c.isEmpty() ? Lang.t("Espacio aéreo", "Airspace") : Lang.t("Clase " + c, "Class " + c);
        }
        final String base = Airspace.setName(a.setKey());
        // Restricted and warning areas carry a number everybody uses -- R-2503, W-289 --
        // and it is in the identifier, not the name.
        final String one = singular(base);
        return a.ident.isEmpty() ? one : one + " " + a.ident;
    }

    private static String singular(String plural) {
        if (plural.endsWith("areas"))
            return plural.substring(0, plural.length() - 1);
        if ("Zonas prohibidas".equals(plural))
            return "Zona prohibida";
        if ("Zonas restringidas".equals(plural))
            return "Zona restringida";
        if ("Zonas de peligro".equals(plural))
            return "Zona de peligro";
        if ("Zonas de alerta".equals(plural))
            return "Zona de alerta";
        if ("Zonas de operaciones militares".equals(plural))
            return "Zona de operaciones militares";
        return plural;
    }

    /**
     * The feature's own name, which is the row the Select Item chooser shows.
     *
     * <p>The heights are part of the name, because the source's name is not unique: a
     * tap near Chino listed "Riverside Class E5" twice, which is correct -- one shelf
     * begins at 700 ft above the ground and the other at 1,200 -- and useless, because
     * the two rows read the same. Never empty either; the chooser lists an unnamed
     * feature as "[Unnamed]".
     */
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

    /**
     * When it is on.
     *
     * <p>{@code NOTAM} is the one that matters and the one a plain reading gets wrong: a
     * restricted area published that way is not hot all the time, it is activated by
     * NOTAM, and over half the shelves around Los Angeles carried it.
     */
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
