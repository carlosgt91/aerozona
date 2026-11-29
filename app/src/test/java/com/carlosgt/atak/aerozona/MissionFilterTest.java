package com.carlosgt.atak.aerozona;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MissionFilterTest {

    private static Airspace zone(String layer, double lower, String ref) {
        final Airspace a = new Airspace();
        a.source = Airspace.SOURCE_ENAIRE_UAS;
        a.uasLayer = layer;
        a.uasType = "REQ_AUTHORIZATION";
        EnaireUasFeed.vert(a.floor, lower, "M", ref);
        EnaireUasFeed.vert(a.ceiling, 120, "M", "AGL");
        return a;
    }

    private static MissionFilter on(int category) {
        final MissionFilter m = new MissionFilter();
        m.on = true;
        m.category = category;
        return m;
    }

    @Test
    public void offShowsEverything() {
        final MissionFilter m = new MissionFilter();
        assertEquals(MissionFilter.Verdict.SHOW, m.verdict(zone("Aero", 60, "AGL"), 30));
        assertTrue(m.checklist(zone("Aero", 60, "AGL"), 30).isEmpty());
    }

    @Test
    public void aglFloorAboveTheFlightHides() {
        final MissionFilter m = on(MissionFilter.CAT_A1);
        // Floor at 60 m AGL: a 30 m flight stays under it, a 90 m one goes in.
        assertEquals(MissionFilter.Verdict.HIDE, m.verdict(zone("Infraestructuras", 60, "AGL"), 30));
        assertEquals(MissionFilter.Verdict.SHOW, m.verdict(zone("Infraestructuras", 60, "AGL"), 90));
        // At exactly the floor it is in the zone.
        assertEquals(MissionFilter.Verdict.SHOW, m.verdict(zone("Infraestructuras", 60, "AGL"), 60));
    }

    @Test
    public void aeroFloorFromTheReferencePointNeverHidesButWarns() {
        // LEDD: 45 m "AGL" measured from the aerodrome reference point.
        final MissionFilter m = on(MissionFilter.CAT_A1);
        final Airspace a = zone("Aero", 45, "AGL");
        a.message = "altura máxima de 45 m medidos desde el Punto de Referencia del aeródromo";
        assertEquals(MissionFilter.Verdict.SHOW, m.verdict(a, 30));
        assertEquals(m.checklist(a, 60).size() + 1, m.checklist(a, 30).size());
    }

    @Test
    public void aeroFloorWithoutTextNeverHides() {
        assertEquals(MissionFilter.Verdict.SHOW,
                on(MissionFilter.CAT_A1).verdict(zone("Aero", 60, "AGL"), 30));
    }

    @Test
    public void aeroFloorAboveTheGroundHides() {
        final MissionFilter m = on(MissionFilter.CAT_A1);
        final Airspace a = zone("Aero", 60, "AGL");
        a.message = "Espacio aéreo controlado CTR VALENCIA. VLOS a una altura máxima de 60 m.";
        assertEquals(MissionFilter.Verdict.HIDE, m.verdict(a, 30));
        assertEquals(MissionFilter.Verdict.SHOW, m.verdict(a, 60));
    }

    @Test
    public void amslFloorAboveEveryMountainHides() {
        final MissionFilter m = on(MissionFilter.CAT_A1);
        assertEquals(MissionFilter.Verdict.HIDE, m.verdict(zone("Aero", 4420, "AMSL"), 120));
        assertEquals(MissionFilter.Verdict.SHOW, m.verdict(zone("Aero", 3800, "AMSL"), 120));
    }

    @Test
    public void plannerPresetsReadBackAsFloatStillReachTheirFloor() {
        // PlanPane stores feet as a float: 60 m comes back as 59.999998 m.
        final MissionFilter m = on(MissionFilter.CAT_A1);
        for (double preset : new double[] { 30, 45, 60, 90, 120 }) {
            final double readBack = ((float) (preset / 0.3048d)) * 0.3048d;
            assertEquals(MissionFilter.Verdict.SHOW,
                    m.verdict(zone("Infraestructuras", preset, "AGL"), readBack));
        }
    }

    @Test
    public void nonEasaA3IsNotStoppedByTheUrbanZone() {
        final MissionFilter m = on(MissionFilter.CAT_A3);
        m.nonEasa = true;
        assertEquals(MissionFilter.Verdict.SHOW, m.verdict(zone("Urbano", 0, "AGL"), 30));
    }

    @Test
    public void surfaceFloorNeverHides() {
        final MissionFilter m = on(MissionFilter.CAT_A1);
        assertEquals(MissionFilter.Verdict.SHOW, m.verdict(zone("Aero", 0, "AGL"), 5));
    }

    @Test
    public void lowAmslFloorNeverHides() {
        // The terrain under every point of the flight is not known: shown, with a warning.
        final MissionFilter m = on(MissionFilter.CAT_A1);
        final Airspace a = zone("Aero", 900, "AMSL");
        assertEquals(MissionFilter.Verdict.SHOW, m.verdict(a, 30));
        assertFalse(m.checklist(a, 30).isEmpty());
    }

    @Test
    public void unknownHeightNeverHides() {
        final MissionFilter m = on(MissionFilter.CAT_A1);
        assertEquals(MissionFilter.Verdict.SHOW,
                m.verdict(zone("Infraestructuras", 60, "AGL"), Double.NaN));
    }

    @Test
    public void indoorHidesAll() {
        final MissionFilter m = on(MissionFilter.CAT_A3);
        m.indoor = true;
        assertEquals(MissionFilter.Verdict.HIDE, m.verdict(zone("Urbano", 0, "AGL"), 30));
        assertEquals(MissionFilter.Verdict.HIDE, m.verdict(zone("Aero", 0, "AGL"), 30));
    }

    @Test
    public void a3InUrbanIsNotAllowedEvenBelowItsFloor() {
        final MissionFilter m = on(MissionFilter.CAT_A3);
        assertEquals(MissionFilter.Verdict.NOT_ALLOWED, m.verdict(zone("Urbano", 0, "AGL"), 30));
        assertEquals(MissionFilter.Verdict.SHOW,
                on(MissionFilter.CAT_A2).verdict(zone("Urbano", 0, "AGL"), 30));
    }

    @Test
    public void contextBoxesNeverHideButChangeTheChecklist() {
        final MissionFilter m = on(MissionFilter.CAT_A2);
        final Airspace infra = zone("Infraestructuras", 0, "AGL");
        final String before = m.checklist(infra, 30).toString();
        m.infraOwner = true;
        m.nonEasa = true;
        m.buildingPermission = true;
        assertEquals(MissionFilter.Verdict.SHOW, m.verdict(infra, 30));
        assertEquals(MissionFilter.Verdict.SHOW, m.verdict(zone("Urbano", 0, "AGL"), 30));
        assertFalse(before.equals(m.checklist(infra, 30).toString()));
    }

    @Test
    public void notUasZonesAreLeftAlone() {
        final MissionFilter m = on(MissionFilter.CAT_A1);
        m.indoor = true;
        final Airspace sua = zone("Aero", 60, "AGL");
        sua.source = "enaire-airspace";
        assertEquals(MissionFilter.Verdict.SHOW, m.verdict(sua, 30));
    }
}
