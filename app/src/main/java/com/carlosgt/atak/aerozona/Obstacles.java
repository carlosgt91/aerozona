package com.carlosgt.atak.aerozona;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Published obstacles in columns instead of objects: the whole country is some 33,000
 * points, which is about 430 KB this way and several MB as one object each.
 *
 * <p>Plain Java, no ATAK types.
 */
public final class Obstacles {

    /** What a point is, as drawn and switched. The order is the stored byte: append only. */
    public enum Kind {
        LINE, TOWER, WIND, OTHER
    }

    /** One obstacle, made only for what is on screen. */
    public static final class One {
        public final int index;
        public final double lat, lon;
        public final Kind kind;
        /** Height above the ground and elevation of the top above sea level, in meters. */
        public final double heightM, topM;

        One(int index, double lat, double lon, Kind kind, double heightM, double topM) {
            this.index = index;
            this.lat = lat;
            this.lon = lon;
            this.kind = kind;
            this.heightM = heightM;
            this.topM = topM;
        }
    }

    private static final int MAGIC = 0x4F425331; // OBS1
    private static final int MAX = 500_000;
    /** No top elevation published. */
    private static final int NO_TOP = Integer.MIN_VALUE;

    private int n;
    private int[] lat = new int[1024], lon = new int[1024]; // 1e-5 degrees
    private int[] heightDm = new int[1024], topDm = new int[1024];
    private byte[] kind = new byte[1024];

    public int size() {
        return n;
    }

    /** ENAIRE's TYPE, or null for what a drone crew has no use for. */
    public static Kind kindOf(String type) {
        if (type == null)
            return null;
        switch (type.trim()) {
            case "Transmission Line":
            case "Pole":
            case "Catenary":
            case "Electrical System":
                return Kind.LINE;
            case "Tower":
            case "Antenna":
                return Kind.TOWER;
            case "Windmill":
                return Kind.WIND;
            case "Tree":
            case "Vegetation":
            case "Natural Highpoint":
            case "Mobile Obstacle":
                return null;
            default:
                return Kind.OTHER;
        }
    }

    /** Skips anything without a usable position or height. {@code topM} may be NaN. */
    public void add(double la, double lo, Kind k, double heightM, double topM) {
        if (k == null || !(Math.abs(la) <= 90) || !(Math.abs(lo) <= 180)
                || !(heightM > 0 && heightM < 1000))
            return;
        if (n == lat.length) {
            final int size = n * 2;
            lat = Arrays.copyOf(lat, size);
            lon = Arrays.copyOf(lon, size);
            heightDm = Arrays.copyOf(heightDm, size);
            topDm = Arrays.copyOf(topDm, size);
            kind = Arrays.copyOf(kind, size);
        }
        lat[n] = (int) Math.round(la * 1e5);
        lon[n] = (int) Math.round(lo * 1e5);
        heightDm[n] = (int) Math.round(heightM * 10);
        topDm[n] = Double.isNaN(topM) ? NO_TOP : (int) Math.round(topM * 10);
        kind[n] = (byte) k.ordinal();
        n++;
    }

    public One get(int i) {
        if (i < 0 || i >= n)
            return null;
        return new One(i, lat[i] / 1e5, lon[i] / 1e5, Kind.values()[kind[i]],
                heightDm[i] / 10d, topDm[i] == NO_TOP ? Double.NaN : topDm[i] / 10d);
    }

    /** What is inside a box; with more than {@code max}, the nearest to its center. */
    public List<One> inBox(double s, double w, double nth, double e, int max) {
        final List<One> out = new ArrayList<>();
        final double s5 = s * 1e5, n5 = nth * 1e5, w5 = w * 1e5, e5 = e * 1e5;
        for (int i = 0; i < n; i++)
            if (lat[i] >= s5 && lat[i] <= n5 && lon[i] >= w5 && lon[i] <= e5)
                out.add(get(i));
        if (out.size() <= max)
            return out;
        final double cLat = (s + nth) / 2d, cLon = (w + e) / 2d;
        final double k = Math.cos(Math.toRadians(cLat));
        Collections.sort(out, new Comparator<One>() {
            @Override
            public int compare(One x, One y) {
                return Double.compare(d(x), d(y));
            }

            private double d(One o) {
                final double dy = o.lat - cLat, dx = (o.lon - cLon) * k;
                return dy * dy + dx * dx;
            }
        });
        return new ArrayList<>(out.subList(0, max));
    }

    public void write(OutputStream o) throws IOException {
        final DataOutputStream d = new DataOutputStream(o);
        d.writeInt(MAGIC);
        d.writeInt(n);
        for (int i = 0; i < n; i++) {
            d.writeInt(lat[i]);
            d.writeInt(lon[i]);
            d.writeInt(heightDm[i]);
            d.writeInt(topDm[i]);
            d.writeByte(kind[i]);
        }
        d.flush();
    }

    public static Obstacles read(InputStream in) throws IOException {
        final DataInputStream d = new DataInputStream(in);
        if (d.readInt() != MAGIC)
            throw new IOException("stored obstacles not readable");
        final int n = d.readInt();
        if (n < 0 || n > MAX)
            throw new IOException("stored obstacles not readable");
        final Obstacles o = new Obstacles();
        final int size = Math.max(1, n);
        o.lat = new int[size];
        o.lon = new int[size];
        o.heightDm = new int[size];
        o.topDm = new int[size];
        o.kind = new byte[size];
        for (int i = 0; i < n; i++) {
            o.lat[i] = d.readInt();
            o.lon[i] = d.readInt();
            o.heightDm[i] = d.readInt();
            o.topDm[i] = d.readInt();
            o.kind[i] = d.readByte();
            if (o.kind[i] < 0 || o.kind[i] >= Kind.values().length)
                throw new IOException("stored obstacles not readable");
        }
        o.n = n;
        return o;
    }
}
