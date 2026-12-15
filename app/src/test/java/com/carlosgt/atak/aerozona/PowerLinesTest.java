package com.carlosgt.atak.aerozona;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.List;

public class PowerLinesTest {

    /**
     * Written by tools/tendidos.py from two lines: 400 kV (39.60,-0.60) (39.61,-0.51)
     * (39.62,-0.49) -- which crosses a half-degree edge -- and 1 (28.1,-15.5) (28.2,-15.4).
     */
    private static final String HEX = "54454e31000000020038ffe10000000000000012004ffffe000000120000001b78da6364645a308791018881080015e903bc78da6364615e3087b1e123cb05fe0b3d8c17f817c8030038a10695";

    private static PowerLines open(final byte[] b) throws IOException {
        return PowerLines.open(new PowerLines.Source() {
            @Override
            public InputStream open() {
                return new ByteArrayInputStream(b);
            }
        });
    }

    private static byte[] bytes() {
        final byte[] b = new byte[HEX.length() / 2];
        for (int i = 0; i < b.length; i++)
            b[i] = (byte) Integer.parseInt(HEX.substring(2 * i, 2 * i + 2), 16);
        return b;
    }

    @Test
    public void readsWhatTheToolWrites() throws Exception {
        final PowerLines p = open(bytes());
        final List<PowerLines.Line> all = p.inBox(39, -1, 40, 0);
        assertEquals(1, all.size());
        final PowerLines.Line l = all.get(0);
        assertEquals(4, l.voltage);
        assertEquals(3, l.points.size());
        assertEquals(39.60, l.points.get(0)[0], 1e-9);
        assertEquals(-0.60, l.points.get(0)[1], 1e-9);
        assertEquals(39.62, l.points.get(2)[0], 1e-9);
        assertEquals(-0.49, l.points.get(2)[1], 1e-9);
        assertEquals(1, p.inBox(28, -16, 29, -15).get(0).voltage);
        assertEquals(0, p.inBox(41, -4, 42, -3).size());
    }

    @Test
    public void aLineIsFoundFromTheSquareItEndsIn() throws Exception {
        // the box is wholly east of -0.5, where only the last tower is
        assertEquals(1, open(bytes()).inBox(39.6, -0.495, 39.7, -0.4).size());
    }

    @Test
    public void refusesDamage() throws Exception {
        final byte[] b = bytes();
        for (int cut : new int[] { 3, 10, b.length - 5 })
            try {
                open(Arrays.copyOf(b, cut)).inBox(27, -19, 45, 5);
                assertTrue("cut at " + cut, false);
            } catch (IOException expected) {
                // what the layer handles
            }
    }
}
