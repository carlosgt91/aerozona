package com.carlosgt.atak.aerozona;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;

/**
 * ArcGIS polygon rings. Every ring comes in one flat list and a hole differs from an
 * outline only by winding, so a ring wound like the first starts a new part and one wound
 * against it is punched out of the part before.
 */
final class ArcGisRings {

    private ArcGisRings() {
    }

    static void read(List<Airspace.Part> parts, JSONArray rings) {
        Boolean outlineSign = null;
        Airspace.Part current = null;
        for (int i = 0; i < rings.length(); i++) {
            final JSONArray ring = rings.optJSONArray(i);
            if (ring == null || ring.length() < 4)
                continue;
            final List<double[]> pts = new ArrayList<>(ring.length());
            double twice = 0;
            for (int j = 0; j < ring.length(); j++) {
                final JSONArray p = ring.optJSONArray(j);
                if (p == null || p.length() < 2)
                    continue;
                final double lon = p.optDouble(0, Double.NaN);
                final double lat = p.optDouble(1, Double.NaN);
                if (Double.isNaN(lat) || Double.isNaN(lon))
                    continue;
                pts.add(new double[] { lat, lon });
            }
            if (pts.size() < 3)
                continue;
            for (int j = 0, k = pts.size() - 1; j < pts.size(); k = j++)
                twice += pts.get(k)[1] * pts.get(j)[0] - pts.get(j)[1] * pts.get(k)[0];
            final boolean positive = twice >= 0;

            if (outlineSign == null) {
                outlineSign = positive;
                current = new Airspace.Part();
                current.outer.addAll(pts);
                parts.add(current);
            } else if (positive == outlineSign.booleanValue()) {
                current = new Airspace.Part();
                current.outer.addAll(pts);
                parts.add(current);
            } else if (current != null) {
                current.holes.add(pts);
            }
        }
    }
}
