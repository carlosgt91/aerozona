package com.carlosgt.atak.aerozona;

import android.content.Context;

import com.atakmap.android.maps.MapView;
import com.atakmap.coremap.log.Log;
import com.atakmap.coremap.maps.coords.GeoBounds;
import com.carlosgt.atak.aerozona.net.Workers;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Obstacles and power lines around the view.
 *
 * <p>In a store and on a thread of its own: there can be a couple of thousand on screen,
 * and every change to the zones' store rewrites all of it.
 */
public final class ObstacleLayer {

    private static final String TAG = "AeroZonaObst";
    public static final long DEFAULT_BAR_M = 2000L;
    /** Drawn at once; past this, the nearest to the middle of the view. */
    static final int MAX_POINTS = 1500, MAX_LINES = 1500;
    private static final String LINES_ASSET = "tendidos.bin";
    private static final long RETRY_MS = 5 * 60 * 1000L;

    private final ZoneOverlay overlay;
    private final Context pluginContext;
    private final File dir;
    private final Runnable onChanged;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(
            new Workers("obstacles"));

    private volatile long barM = DEFAULT_BAR_M;
    private volatile boolean started;
    /** The box last drawn, {s, w, n, e}; main thread only. */
    private double[] box;

    // Worker thread only.
    private Obstacles table;
    private PowerLines lines;
    private boolean linesTried;
    private long retryAtMs;

    private volatile boolean shown, missing, capped, noLines;
    private volatile Map<String, Integer> counts = Collections.emptyMap();
    private volatile Map<String, Obstacles.One> points = Collections.emptyMap();

    ObstacleLayer(MapView mapView, Context pluginContext, File dir, Runnable onChanged) {
        this.pluginContext = pluginContext;
        this.dir = dir;
        this.onChanged = onChanged;
        this.overlay = new ZoneOverlay(mapView, pluginContext,
                new File(dir.getParentFile(), "obstaculos.sqlite"),
                Lang.t("AeroZona: obstáculos", "AeroZona: obstacles"));
    }

    void start(boolean on, Set<String> typesOff) {
        started = true;
        try {
            // Hidden until the first update says the view is close enough.
            overlay.attach(false, typesOff);
        } catch (Exception e) {
            Log.w(TAG, "attaching the obstacle overlay failed", e);
        }
        // The store remembers what the last session had on screen, and as visible: drawn
        // from any height until something is rewritten. It all comes back from disk anyway.
        worker.execute(new Runnable() {
            @Override
            public void run() {
                overlay.rewrite(Collections.<ZoneOverlay.Drawn> emptyList());
            }
        });
    }

    void dispose() {
        started = false;
        worker.shutdownNow();
        overlay.detach();
    }

    void setTypesOff(Set<String> off) {
        overlay.setTypesOff(off);
    }

    public long barMeters() {
        return barM;
    }

    void setBarMeters(long m) {
        barM = m;
    }

    /** The view settled or a switch moved. Main thread. */
    void update(boolean on, double bar, GeoBounds view) {
        if (!started)
            return;
        shown = on && (barM <= 0 || bar <= barM * 1.02);
        overlay.setVisible(shown);
        if (!shown || view == null || Double.isNaN(view.getNorth())
                || Double.isNaN(view.getSouth()))
            return;
        final double s = view.getSouth(), w = view.getWest(), n = view.getNorth(),
                e = view.getEast();
        final boolean covered = box != null && s >= box[0] && w >= box[1] && n <= box[2]
                && e <= box[3] && n - s > (box[2] - box[0]) / 8d;
        if (covered && !missing && !capped)
            return;
        // Half a screen around, so a short pan finds it already drawn.
        final double dy = (n - s) / 2d, dx = (e - w) / 2d;
        final double[] want = { s - dy, w - dx, n + dy, e + dx };
        box = want;
        worker.execute(new Runnable() {
            @Override
            public void run() {
                load(want);
            }
        });
    }

    private void load(double[] b) {
        final long now = System.currentTimeMillis();
        if ((table == null || EnairePointFeed.obstaclesStale(dir)) && now >= retryAtMs) {
            try {
                table = EnairePointFeed.obstacles(dir);
                Log.d(TAG, "ENAIRE: " + table.size() + " obstacles");
            } catch (Exception e) {
                Log.d(TAG, "ENAIRE obstacles not available: " + e);
            }
            if (table == null || EnairePointFeed.obstaclesStale(dir))
                retryAtMs = now + RETRY_MS;
        }
        missing = table == null;
        if (!linesTried) {
            linesTried = true;
            try {
                lines = PowerLines.open(new PowerLines.Source() {
                    @Override
                    public InputStream open() throws IOException {
                        return pluginContext.getAssets().open(LINES_ASSET);
                    }
                });
            } catch (FileNotFoundException e) {
                Log.d(TAG, "this build carries no power lines");
            } catch (Exception e) {
                Log.w(TAG, "power lines not readable", e);
            }
            noLines = lines == null;
        }

        final List<ZoneOverlay.Drawn> drawn = new ArrayList<>();
        final Map<String, Integer> n = new LinkedHashMap<>();
        final Map<String, Obstacles.One> byId = new HashMap<>();
        boolean over = false;
        if (table != null) {
            final List<Obstacles.One> near = table.inBox(b[0], b[1], b[2], b[3], MAX_POINTS + 1);
            over = near.size() > MAX_POINTS;
            for (Obstacles.One o : over ? near.subList(0, MAX_POINTS) : near) {
                if (byId.put(PointFeatures.id(o), o) != null)
                    continue; // published twice
                add(drawn, n, PointFeatures.obstacle(o));
            }
        }
        if (lines != null) {
            try {
                final List<PowerLines.Line> near = lines.inBox(b[0], b[1], b[2], b[3]);
                // The strongest first, so what is dropped is the least of them.
                Collections.sort(near, new java.util.Comparator<PowerLines.Line>() {
                    @Override
                    public int compare(PowerLines.Line x, PowerLines.Line y) {
                        return Integer.compare(y.voltage, x.voltage);
                    }
                });
                over |= near.size() > MAX_LINES;
                for (PowerLines.Line l : near.size() > MAX_LINES ? near.subList(0, MAX_LINES) : near)
                    add(drawn, n, PointFeatures.line(l));
            } catch (Exception e) {
                Log.w(TAG, "reading power lines failed", e);
            }
        }
        capped = over;
        points = byId;
        counts = n;
        overlay.rewrite(drawn);
        onChanged.run();
    }

    private static void add(List<ZoneOverlay.Drawn> drawn, Map<String, Integer> n,
            ZoneOverlay.Drawn d) {
        drawn.add(d);
        final Integer k = n.get(d.setKey);
        n.put(d.setKey, k == null ? 1 : k + 1);
    }

    /** How many of each kind are drawn around the view. */
    Map<String, Integer> counts() {
        return counts;
    }

    public boolean has(String id) {
        return describe(id) != null;
    }

    /** Title and text for the details page, or null for something that is not here. */
    public String[] describe(String id) {
        if (id == null)
            return null;
        final Obstacles.One o = points.get(id);
        if (o != null)
            return new String[] { Site.setName(PointFeatures.key(o.kind)), PointText.obstacle(o) };
        if (id.startsWith("ten") && id.length() > 4 && id.charAt(4) == ':')
            return new String[] { Site.setName("ten:" + id.charAt(3)), PointText.powerLine() };
        return null;
    }

    public String status() {
        if (!shown)
            return Lang.t("Acerque el mapa para verlos.", "Zoom in to see them.");
        int n = 0;
        for (int k : counts.values())
            n += k;
        final StringBuilder b = new StringBuilder();
        if (missing)
            b.append(Lang.t("Los obstáculos de ENAIRE no se han podido descargar. ",
                    "ENAIRE's obstacles could not be downloaded. "));
        b.append(n).append(Lang.t(" en esta zona", " around here"));
        if (capped)
            b.append(Lang.t(" (hay más: acerque el mapa)", " (there are more: zoom in)"));
        if (noLines)
            b.append(Lang.t(". Esta versión no incluye los tendidos del IGN",
                    ". This version does not carry the IGN's power lines"));
        return b.append(Lang.t(". No es un inventario completo.",
                ". Not a complete inventory.")).toString();
    }
}
