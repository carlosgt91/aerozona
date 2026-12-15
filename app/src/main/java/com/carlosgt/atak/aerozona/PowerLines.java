package com.carlosgt.atak.aerozona;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.zip.InflaterInputStream;

/**
 * Overhead power lines of the IGN's Base Topográfica Nacional (layer 0710L, CC-BY 4.0),
 * from {@code assets/tendidos.bin}, written by {@code tools/tendidos.py}: a "TEN1" header,
 * an index of half-degree squares, and one zlib block per square. Only the squares on
 * screen are ever inflated.
 *
 * <p>The source has no height for the towers or the wires: this says where a line is,
 * never whether a flight clears it.
 *
 * <p>Plain Java, no ATAK types.
 */
public final class PowerLines {

    static final double SQUARE_DEG = 0.5d;
    private static final int MAGIC = 0x54454E31; // TEN1
    private static final int MAX_SQUARES = 5000;
    private static final int MAX_BLOCK = 8 * 1024 * 1024;

    /** Opens the file from its start, as many times as asked. */
    public interface Source {
        InputStream open() throws IOException;
    }

    public static final class Line {
        /** Stable: the square and the position in it. */
        public final String id;
        /** 1 under 100 kV, 2 100-150 kV, 3 220 kV, 4 400 kV, 0 unknown. */
        public final int voltage;
        /** {lat, lon} per vertex: one per tower, as the IGN captures them. */
        public final List<double[]> points;

        Line(String id, int voltage, List<double[]> points) {
            this.id = id;
            this.voltage = voltage;
            this.points = points;
        }
    }

    private final Source source;
    private final int[] la, lo, pos, len;
    private final long dataStart;

    private PowerLines(Source source, int n) {
        this.source = source;
        la = new int[n];
        lo = new int[n];
        pos = new int[n];
        len = new int[n];
        dataStart = 8L + 12L * n;
    }

    public static PowerLines open(Source source) throws IOException {
        try (InputStream in = source.open()) {
            final DataInputStream d = new DataInputStream(new java.io.BufferedInputStream(in));
            if (d.readInt() != MAGIC)
                throw new IOException("power lines not readable");
            final int n = d.readInt();
            if (n < 0 || n > MAX_SQUARES)
                throw new IOException("power lines not readable");
            final PowerLines p = new PowerLines(source, n);
            for (int i = 0; i < n; i++) {
                p.la[i] = d.readShort();
                p.lo[i] = d.readShort();
                p.pos[i] = d.readInt();
                p.len[i] = d.readInt();
                if (p.pos[i] < 0 || p.len[i] < 0 || p.len[i] > MAX_BLOCK)
                    throw new IOException("power lines not readable");
            }
            return p;
        }
    }

    /** Every line whose own box touches this one. */
    public List<Line> inBox(double s, double w, double n, double e) throws IOException {
        final List<Line> out = new ArrayList<>();
        for (int i = 0; i < la.length; i++) {
            // A segment is filed under the square it starts in, so its end may lie in the
            // next one: a square's margin (a span is never that long) catches those.
            if (la[i] * SQUARE_DEG > n + 0.1 || (la[i] + 1) * SQUARE_DEG < s - 0.1
                    || lo[i] * SQUARE_DEG > e + 0.1 || (lo[i] + 1) * SQUARE_DEG < w - 0.1)
                continue;
            for (Line l : square(i))
                if (touches(l, s, w, n, e))
                    out.add(l);
        }
        return out;
    }

    private static boolean touches(Line l, double s, double w, double n, double e) {
        double ls = 90, ln = -90, lw = 180, le = -180;
        for (double[] p : l.points) {
            ls = Math.min(ls, p[0]);
            ln = Math.max(ln, p[0]);
            lw = Math.min(lw, p[1]);
            le = Math.max(le, p[1]);
        }
        return ls <= n && ln >= s && lw <= e && le >= w;
    }

    private List<Line> square(int i) throws IOException {
        final byte[] z = new byte[len[i]];
        try (InputStream in = source.open()) {
            long skip = dataStart + pos[i];
            while (skip > 0) {
                final long k = in.skip(skip);
                if (k <= 0) {
                    if (in.read() < 0)
                        throw new EOFException("power lines cut short");
                    skip--;
                } else {
                    skip -= k;
                }
            }
            new DataInputStream(in).readFully(z);
        }
        final byte[] b = inflate(z);
        final int[] at = { 0 };
        final int count = varint(b, at);
        final List<Line> out = new ArrayList<>(Math.min(count, 10000));
        for (int k = 0; k < count; k++) {
            final int kv = b[at[0]++];
            final int m = varint(b, at);
            final List<double[]> pts = new ArrayList<>(Math.min(m, 1000));
            long y = la[i] * 50000L, x = lo[i] * 50000L;
            for (int j = 0; j < m; j++) {
                y += zigzag(varint(b, at));
                x += zigzag(varint(b, at));
                pts.add(new double[] { y / 1e5, x / 1e5 });
            }
            if (pts.size() > 1)
                out.add(new Line(la[i] + "_" + lo[i] + "_" + k, kv >= 0 && kv <= 4 ? kv : 0,
                        Collections.unmodifiableList(pts)));
        }
        return out;
    }

    private static byte[] inflate(byte[] z) throws IOException {
        final ByteArrayOutputStream o = new ByteArrayOutputStream(z.length * 3);
        try (InputStream in = new InflaterInputStream(new ByteArrayInputStream(z))) {
            final byte[] buf = new byte[16384];
            for (int n; (n = in.read(buf)) > 0; ) {
                if (o.size() + n > MAX_BLOCK)
                    throw new IOException("power lines not readable");
                o.write(buf, 0, n);
            }
        }
        // past the end reads as zeros, never as an index error
        o.write(new byte[16], 0, 16);
        return o.toByteArray();
    }

    private static int varint(byte[] b, int[] at) throws IOException {
        int v = 0;
        for (int shift = 0; shift < 32; shift += 7) {
            if (at[0] >= b.length)
                throw new IOException("power lines cut short");
            final int c = b[at[0]++];
            v |= (c & 127) << shift;
            if (c >= 0) {
                if (v < 0)
                    throw new IOException("power lines not readable");
                return v;
            }
        }
        throw new IOException("power lines not readable");
    }

    private static int zigzag(int n) {
        return (n >>> 1) ^ -(n & 1);
    }
}
