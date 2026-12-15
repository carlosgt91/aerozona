package com.carlosgt.atak.aerozona;

import android.util.JsonReader;

import com.carlosgt.atak.aerozona.net.ArcGisStream;
import com.carlosgt.atak.aerozona.net.Http;

import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.URLEncoder;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * ENAIRE's published points: heliports and free-flight sites (layer 3) and obstacles
 * (layer 43), from INSIGNIA_SRV/Aero_SRV_VIGOR_data_V4.
 *
 * <p>Both are national and small, so each is one download kept for a week and good with no
 * network anywhere in Spain: 238 sites, and 32,637 obstacles in about 3 MB over the wire
 * (2026-12-15). ENAIRE publishes 190,859 obstacles, but most are trees, buildings and
 * lights a few meters high around runways; the query leaves those out.
 */
public final class EnairePointFeed {

    static final String BASE = "https://servais.enaire.es/insigniads/rest/services/"
            + "INSIGNIA_SRV/Aero_SRV_VIGOR_data_V4/MapServer/";
    public static final long MAX_AGE_MS = 7L * 24L * 60L * 60L * 1000L;
    private static final Charset UTF8 = Charset.forName("UTF-8");

    static final String SITES_WHERE = "TYPE_CODE IN ('HP','AH') OR TIPO LIKE '%Paramotor%'"
            + " OR TIPO LIKE '%Planeador%'";
    private static final String SITES_FIELDS = "OBJECTID,IDENT_TXT,NAME_TXT,TYPE_CODE,TIPO,"
            + "CLASS,SERVICINGCITY_TXT,ELEV_VAL,ELEV_UOM,WORKHR_CODE,WORKHRRMK_TXT,"
            + "ADMINNAME_TXT,OPERATOR,REMARKS_TXT,REMARKS_ACTIVITY,PHONE,EMAIL,UAS_PHONE,"
            + "UAS_EMAIL,UAS_URL,IntervalBefore";
    private static final String SITES_FILE = "sites_es.json.gz";

    /** Man-made things at drone heights: anything on a line or a mast from 10 m, the rest from 45. */
    static final String OBSTACLES_WHERE = "(TYPE IN ('Transmission Line','Pole','Catenary',"
            + "'Electrical System','Tower','Antenna','Windmill','Chimney','Crane')"
            + " AND VERTICALEXTENT>=10) OR (VERTICALEXTENT>=45 AND TYPE NOT IN"
            + " ('Tree','Vegetation','Natural Highpoint','Mobile Obstacle'))";
    private static final int PAGE = 10000;
    private static final int MAX_PAGES = 20;
    private static final String OBSTACLES_FILE = "obstacles_es.bin.gz";
    private static final long MAX_BYTES = 32L * 1024 * 1024;

    private EnairePointFeed() {
    }

    private static boolean fresh(File f) {
        return Http.stored(f) && System.currentTimeMillis() - f.lastModified() < MAX_AGE_MS;
    }

    public static boolean sitesStale(File dir) {
        return !fresh(new File(dir, SITES_FILE));
    }

    public static boolean obstaclesStale(File dir) {
        return !fresh(new File(dir, OBSTACLES_FILE));
    }

    /** Network when stale, else disk; disk when the network fails. */
    public static List<Site> sites(File dir) throws IOException {
        final File f = new File(dir, SITES_FILE);
        if (!fresh(f)) {
            final File raw = new File(dir, "sites_es.json.part");
            final File gz = new File(dir, SITES_FILE + ".tmp");
            try {
                prepare(dir, raw);
                Http.toFile(url(3, SITES_WHERE, SITES_FIELDS), raw, MAX_BYTES);
                final List<Site> out;
                try (InputStream in = new FileInputStream(raw)) {
                    out = parseSites(in);
                }
                if (out.isEmpty())
                    throw new IOException("ENAIRE sent no sites");
                try (InputStream in = new FileInputStream(raw);
                        OutputStream o = new GZIPOutputStream(new FileOutputStream(gz))) {
                    final byte[] buf = new byte[16384];
                    for (int n; (n = in.read(buf)) > 0; )
                        o.write(buf, 0, n);
                }
                Http.replace(gz, f);
                return out;
            } catch (IOException e) {
                if (!Http.stored(f))
                    throw e;
            } finally {
                drop(raw);
                drop(gz);
            }
        }
        try (InputStream in = new GZIPInputStream(new FileInputStream(f), 16384)) {
            return parseSites(in);
        }
    }

    public static Obstacles obstacles(File dir) throws IOException {
        final File f = new File(dir, OBSTACLES_FILE);
        if (!fresh(f)) {
            final File raw = new File(dir, "obstacles_es.json.part");
            final File gz = new File(dir, OBSTACLES_FILE + ".tmp");
            try {
                final Obstacles out = new Obstacles();
                int offset = 0;
                for (int page = 0; ; page++) {
                    if (page == MAX_PAGES)
                        throw new IOException("ENAIRE sent too many obstacles");
                    prepare(dir, raw);
                    Http.toFile(url(43, OBSTACLES_WHERE,
                            "OBJECTID,TYPE,VERTICALEXTENT,ELEVATION,UNIT")
                            + "&geometryPrecision=5&orderByFields=OBJECTID"
                            + "&resultRecordCount=" + PAGE + "&resultOffset=" + offset,
                            raw, MAX_BYTES);
                    final int got;
                    try (InputStream in = new FileInputStream(raw)) {
                        got = parseObstacles(in, out);
                    }
                    // Until an empty page: the service may lower its page size.
                    if (got == 0)
                        break;
                    offset += got;
                }
                if (out.size() < 15000)
                    throw new IOException("ENAIRE sent only " + out.size() + " obstacles");
                try (OutputStream o = new BufferedOutputStream(
                        new GZIPOutputStream(new FileOutputStream(gz)))) {
                    out.write(o);
                }
                Http.replace(gz, f);
                return out;
            } catch (IOException e) {
                if (!Http.stored(f))
                    throw e;
            } finally {
                drop(raw);
                drop(gz);
            }
        }
        try (InputStream in = new BufferedInputStream(
                new GZIPInputStream(new FileInputStream(f), 16384), 16384)) {
            return Obstacles.read(in);
        }
    }

    private static void prepare(File dir, File raw) throws IOException {
        if (!dir.isDirectory() && !dir.mkdirs())
            throw new IOException("cannot create " + dir);
        if (raw.isFile() && !raw.delete()) // left by a killed process
            throw new IOException("cannot clear " + raw.getName());
    }

    private static void drop(File f) {
        if (Http.stored(f) && !f.delete())
            f.deleteOnExit();
    }

    static String url(int layer, String where, String fields) throws IOException {
        return BASE + layer + "/query?f=json&outSR=4326&returnGeometry=true&where="
                + URLEncoder.encode(where, "UTF-8") + "&outFields="
                + URLEncoder.encode(fields, "UTF-8");
    }

    private static JsonReader reader(InputStream in) {
        return new JsonReader(new InputStreamReader(new BufferedInputStream(in, 16384), UTF8));
    }

    static List<Site> parseSites(InputStream in) throws IOException {
        final List<Site> out = new ArrayList<>();
        ArcGisStream.answer(reader(in), new ArcGisStream.Visitor() {
            @Override
            public void feature(JSONObject f) {
                final Site s = site(f);
                if (s != null)
                    out.add(s);
            }
        });
        return out;
    }

    /** Adds a page to {@code out}; returns how many features the page had. */
    static int parseObstacles(InputStream in, final Obstacles out) throws IOException {
        final int[] n = { 0 };
        ArcGisStream.answer(reader(in), new ArcGisStream.Visitor() {
            @Override
            public void feature(JSONObject f) {
                n[0]++;
                obstacle(f, out);
            }
        });
        return n[0];
    }

    static void obstacle(JSONObject f, Obstacles out) {
        final JSONObject at = f.optJSONObject("attributes");
        final JSONObject g = f.optJSONObject("geometry");
        if (at == null || g == null)
            return;
        // Every one is in meters today; a foot would otherwise be drawn as a meter.
        final String unit = text(at, "UNIT");
        final double k = unit.equalsIgnoreCase("ft") ? 0.3048d : 1d;
        out.add(g.optDouble("y", Double.NaN), g.optDouble("x", Double.NaN),
                Obstacles.kindOf(text(at, "TYPE")),
                at.optDouble("VERTICALEXTENT", Double.NaN) * k,
                at.optDouble("ELEVATION", Double.NaN) * k);
    }

    static Site site(JSONObject f) {
        final JSONObject at = f.optJSONObject("attributes");
        final JSONObject g = f.optJSONObject("geometry");
        if (at == null || g == null)
            return null;
        final Site s = new Site();
        s.lat = g.optDouble("y", Double.NaN);
        s.lon = g.optDouble("x", Double.NaN);
        if (Double.isNaN(s.lat) || Double.isNaN(s.lon))
            return null;
        final String code = text(at, "TYPE_CODE");
        s.setKey = "HP".equals(code) || "AH".equals(code) ? Site.HELI : Site.FLY;
        s.id = "st" + text(at, "OBJECTID");
        s.ident = text(at, "IDENT_TXT");
        s.name = Html.name(text(at, "NAME_TXT"));
        s.type = text(at, "TIPO").replace("Superficie & ", "");
        s.access = text(at, "CLASS");
        s.place = text(at, "SERVICINGCITY_TXT");
        final double elev = at.optDouble("ELEV_VAL", Double.NaN);
        if (!Double.isNaN(elev))
            s.elevation = Math.round(elev) + " " + text(at, "ELEV_UOM").toLowerCase(java.util.Locale.US);
        s.hours = join(text(at, "WORKHR_CODE"), Html.toText(text(at, "WORKHRRMK_TXT")));
        s.owner = Html.toText(join(text(at, "ADMINNAME_TXT"), text(at, "OPERATOR")));
        s.remarks = Html.toText(join(text(at, "REMARKS_TXT"), text(at, "REMARKS_ACTIVITY")));
        s.phone = text(at, "PHONE");
        s.email = text(at, "EMAIL");
        s.uasPhone = text(at, "UAS_PHONE");
        s.uasEmail = text(at, "UAS_EMAIL");
        s.uasUrl = text(at, "UAS_URL");
        s.notice = text(at, "IntervalBefore");
        return s;
    }

    private static String join(String a, String b) {
        if (a.isEmpty())
            return b;
        return b.isEmpty() ? a : a + " · " + b;
    }

    private static String text(JSONObject at, String key) {
        if (at.isNull(key))
            return "";
        final String s = at.optString(key, "").trim();
        return "null".equals(s) ? "" : s;
    }
}
