package com.carlosgt.atak.aerozona;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * The ring a geofence is cut from, as plain {lat, lon} arithmetic with no ATAK types.
 */
public final class ZoneRing {

    /** ATAK draws and edits every vertex of a shape: past this the fence is refused. */
    public static final int MAX_POINTS = 1500;

    private ZoneRing() {
    }

    /**
     * The part holding the point, or the largest one when none does. Null without a part
     * of three points.
     */
    public static Airspace.Part pick(Airspace a, double lat, double lon) {
        Airspace.Part best = null;
        double bestArea = -1;
        for (Airspace.Part p : a.parts) {
            if (p.outer.size() < 3)
                continue;
            if (contains(p.outer, lat, lon))
                return p;
            final double area = Math.abs(area(p.outer));
            if (area > bestArea) {
                bestArea = area;
                best = p;
            }
        }
        return best;
    }

    /** The ring without its closing point: DrawingShape closes itself. */
    public static List<double[]> open(List<double[]> ring) {
        final List<double[]> out = new ArrayList<>(ring);
        while (out.size() > 1 && Arrays.equals(out.get(0), out.get(out.size() - 1)))
            out.remove(out.size() - 1);
        return out;
    }

    /**
     * A circle as a ring of 72 points. They sit on the circle, so the ring is inside it
     * and leaving the ring is never later than leaving the circle.
     */
    public static List<double[]> circle(double lat, double lon, double radiusM) {
        final List<double[]> out = new ArrayList<>(72);
        final double d = radiusM / 6371008.8d;
        final double la = Math.toRadians(lat);
        for (int i = 0; i < 72; i++) {
            final double b = Math.toRadians(i * 5d);
            final double la2 = Math.asin(Math.sin(la) * Math.cos(d)
                    + Math.cos(la) * Math.sin(d) * Math.cos(b));
            final double lo2 = Math.toRadians(lon) + Math.atan2(
                    Math.sin(b) * Math.sin(d) * Math.cos(la),
                    Math.cos(d) - Math.sin(la) * Math.sin(la2));
            out.add(new double[] { Math.toDegrees(la2), Math.toDegrees(lo2) });
        }
        return out;
    }

    /** Changes when ENAIRE moves the zone's boundary, limits, type or dates. */
    public static String fingerprint(Airspace a) {
        int h = 17;
        for (Airspace.Part p : a.parts) {
            h = hash(h, p.outer);
            for (List<double[]> r : p.holes)
                h = hash(h, r);
        }
        return h + "|" + a.floor.raw + "|" + a.ceiling.raw + "|" + a.floorText + "|"
                + a.ceilingText + "|" + a.uasType + "|" + a.validFromMs + "|" + a.validToMs;
    }

    private static int hash(int h, List<double[]> ring) {
        for (double[] p : ring)
            h = 31 * h + String.format(Locale.US, "%.5f,%.5f", p[0], p[1]).hashCode();
        return 31 * h + ring.size();
    }

    static boolean contains(List<double[]> r, double lat, double lon) {
        boolean in = false;
        for (int i = 0, j = r.size() - 1; i < r.size(); j = i++) {
            final double yi = r.get(i)[0], xi = r.get(i)[1];
            final double yj = r.get(j)[0], xj = r.get(j)[1];
            if ((yi > lat) != (yj > lat) && lon < (xj - xi) * (lat - yi) / (yj - yi) + xi)
                in = !in;
        }
        return in;
    }

    private static double area(List<double[]> r) {
        double s = 0;
        for (int i = 0, j = r.size() - 1; i < r.size(); j = i++)
            s += r.get(j)[1] * r.get(i)[0] - r.get(i)[1] * r.get(j)[0];
        return s / 2;
    }
}
