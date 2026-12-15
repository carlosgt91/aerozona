package com.carlosgt.atak.aerozona;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

public class ObstaclesTest {

    private static JSONObject feature(String attrs) throws Exception {
        return new JSONObject("{\"attributes\":" + attrs
                + ",\"geometry\":{\"x\":-0.48278,\"y\":39.52256}}");
    }

    @Test
    public void readsAnEnaireObstacle() throws Exception {
        final Obstacles o = new Obstacles();
        EnairePointFeed.obstacle(feature("{\"TYPE\":\"Transmission Line\","
                + "\"VERTICALEXTENT\":21.6,\"ELEVATION\":1049.252,\"UNIT\":\"m\"}"), o);
        assertEquals(1, o.size());
        final Obstacles.One x = o.get(0);
        assertEquals(Obstacles.Kind.LINE, x.kind);
        assertEquals(39.52256, x.lat, 1e-6);
        assertEquals(-0.48278, x.lon, 1e-6);
        assertEquals(21.6, x.heightM, 1e-6);
        assertEquals(1049.3, x.topM, 1e-6);
    }

    @Test
    public void leavesOutNatureAndNullHeights() throws Exception {
        final Obstacles o = new Obstacles();
        EnairePointFeed.obstacle(feature("{\"TYPE\":\"Tree\",\"VERTICALEXTENT\":20,"
                + "\"ELEVATION\":100,\"UNIT\":\"m\"}"), o);
        EnairePointFeed.obstacle(feature("{\"TYPE\":\"Antenna\",\"VERTICALEXTENT\":null,"
                + "\"ELEVATION\":100,\"UNIT\":\"m\"}"), o);
        assertEquals(0, o.size());
        EnairePointFeed.obstacle(feature("{\"TYPE\":\"Antenna\",\"VERTICALEXTENT\":30,"
                + "\"ELEVATION\":null,\"UNIT\":\"m\"}"), o);
        assertTrue(Double.isNaN(o.get(0).topM));
    }

    @Test
    public void survivesTheDiskAndKeepsTheNearest() throws Exception {
        final Obstacles o = new Obstacles();
        for (int i = 0; i < 3000; i++)
            o.add(40 + i * 1e-4, -3, Obstacles.Kind.WIND, 100, Double.NaN);
        final ByteArrayOutputStream b = new ByteArrayOutputStream();
        o.write(b);
        final Obstacles r = Obstacles.read(new ByteArrayInputStream(b.toByteArray()));
        assertEquals(3000, r.size());
        assertTrue(Double.isNaN(r.get(2999).topM));
        // center of the box is 40.1
        final List<Obstacles.One> near = r.inBox(40, -3.1, 40.2, -2.9, 11);
        assertEquals(11, near.size());
        for (Obstacles.One x : near)
            assertEquals(40.1, x.lat, 6e-4);
        assertNull(r.get(3000));
    }

    @Test(expected = IOException.class)
    public void refusesACutFile() throws Exception {
        final Obstacles o = new Obstacles();
        o.add(40, -3, Obstacles.Kind.WIND, 100, 900);
        final ByteArrayOutputStream b = new ByteArrayOutputStream();
        o.write(b);
        Obstacles.read(new ByteArrayInputStream(b.toByteArray(), 0, b.size() - 3));
    }

    @Test
    public void readsAHeliport() throws Exception {
        final Site s = EnairePointFeed.site(feature("{\"OBJECTID\":27,\"TYPE_CODE\":\"HP\","
                + "\"TIPO\":\"Helipuerto\",\"IDENT_TXT\":\"LENM\",\"NAME_TXT\":"
                + "\"HOSPITAL CAN MISSES\",\"ELEV_VAL\":26.0,\"ELEV_UOM\":\"m\","
                + "\"IntervalBefore\":\"PT48H\",\"CLASS\":\"RESTRINGIDO\"}"));
        assertEquals(Site.HELI, s.setKey);
        assertEquals("26 m", s.elevation);
        assertTrue(PointText.site(s).contains("48 "));
    }

    @Test
    public void readsAFreeFlightSite() throws Exception {
        final Site s = EnairePointFeed.site(feature("{\"OBJECTID\":5,\"TYPE_CODE\":\"LS\","
                + "\"TIPO\":\"Superficie & Paramotor\",\"NAME_TXT\":\"Monte Toro\","
                + "\"OPERATOR\":\"CLUB PARAPENTE DE MENORCA\"}"));
        assertEquals(Site.FLY, s.setKey);
        assertEquals("Paramotor", s.type);
        assertEquals("Monte Toro", s.title());
    }
}
