package com.carlosgt.atak.aerozona;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

public class ZoneRingTest {

    private static Airspace.Part square(double lat, double lon, double half) {
        final Airspace.Part p = new Airspace.Part();
        p.outer.add(new double[] { lat - half, lon - half });
        p.outer.add(new double[] { lat - half, lon + half });
        p.outer.add(new double[] { lat + half, lon + half });
        p.outer.add(new double[] { lat + half, lon - half });
        p.outer.add(new double[] { lat - half, lon - half });
        return p;
    }

    @Test
    public void picksThePartUnderThePointElseTheLargest() {
        final Airspace a = new Airspace();
        assertNull(ZoneRing.pick(a, 0, 0));
        final Airspace.Part small = square(40, -3, 0.1), big = square(42, -8, 1);
        a.parts.add(small);
        a.parts.add(big);
        assertSame(small, ZoneRing.pick(a, 40, -3));
        assertSame(big, ZoneRing.pick(a, 10, 10));
    }

    @Test
    public void closingPointIsDropped() {
        assertEquals(4, ZoneRing.open(square(40, -3, 0.1).outer).size());
    }

    @Test
    public void circleStaysOnItsRadius() {
        final List<double[]> c = ZoneRing.circle(40, -3, 1600);
        assertEquals(72, c.size());
        for (double[] p : c) {
            final double n = Math.toRadians(p[0] - 40) * 6371008.8;
            final double e = Math.toRadians(p[1] + 3) * 6371008.8 * Math.cos(Math.toRadians(40));
            assertEquals(1600, Math.hypot(n, e), 1.0);
        }
        assertTrue(ZoneRing.contains(c, 40, -3));
    }

    @Test
    public void fingerprintFollowsBoundaryAndLimits() {
        final Airspace a = new Airspace();
        a.parts.add(square(40, -3, 0.1));
        final String was = ZoneRing.fingerprint(a);
        assertEquals(was, ZoneRing.fingerprint(a));
        EnaireUasFeed.vert(a.ceiling, 120, "M", "AGL");
        final String limits = ZoneRing.fingerprint(a);
        assertNotEquals(was, limits);
        a.parts.get(0).outer.get(1)[1] += 0.001;
        assertNotEquals(limits, ZoneRing.fingerprint(a));
    }

    @Test
    public void zoneStateSaysCurrentChangedExpiredOrUnchecked() {
        final Airspace a = new Airspace();
        a.id = "Aero:1";
        a.parts.add(square(40, -3, 0.1));
        final List<Airspace> loaded = java.util.Collections.singletonList(a);
        final String print = ZoneRing.fingerprint(a);
        assertEquals(FenceWatch.State.CURRENT, FenceWatch.zoneState("Aero:1", print, "0", loaded, 5));
        assertEquals(FenceWatch.State.EXPIRED, FenceWatch.zoneState("Aero:1", print, "4", loaded, 5));
        assertEquals(FenceWatch.State.UNCHECKED, FenceWatch.zoneState("Aero:2", print, "0", loaded, 5));
        a.parts.get(0).outer.get(1)[1] += 0.001;
        assertEquals(FenceWatch.State.CHANGED, FenceWatch.zoneState("Aero:1", print, "0", loaded, 5));
    }
}
