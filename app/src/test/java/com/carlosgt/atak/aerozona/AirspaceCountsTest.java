package com.carlosgt.atak.aerozona;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.Test;

public class AirspaceCountsTest {

    private static Airspace of(String source, String typeCode, String uasType) {
        final Airspace a = new Airspace();
        a.source = source;
        a.typeCode = typeCode;
        a.uasType = uasType;
        return a;
    }

    private final List<Airspace> all = Arrays.asList(
            of(Airspace.SOURCE_ENAIRE_UAS, "", "CONDITIONAL"),
            of(Airspace.SOURCE_ENAIRE_UAS, "", "CONDITIONAL"),
            of(Airspace.SOURCE_ENAIRE_UAS, "", "REQ_AUTHORISATION"),
            of(Airspace.SOURCE_ENAIRE_AIRSPACE, "CTR", ""),
            of(Airspace.SOURCE_ENAIRE_AIRSPACE, "ATZ", ""),
            of(Airspace.SOURCE_ENAIRE_AIRSPACE, "D", ""),
            of(Airspace.SOURCE_ENAIRE_AIRSPACE, "P", ""),
            of(Airspace.SOURCE_ENAIRE_NOTAM, "", "QRDCA"));

    private static int total(Map<String, Integer> m) {
        int n = 0;
        for (int v : m.values())
            n += v;
        return n;
    }

    @Test
    public void uasRowHoldsOnlyUasZones() {
        final Map<String, Integer> m = Airspace.countsFor(all, Airspace.LAYER_CLASSES);
        assertEquals(3, total(m));
        assertEquals(2, (int) m.get("uas:CONDITIONAL"));
    }

    @Test
    public void airspaceRowHoldsControlledDangerAndProhibited() {
        final Map<String, Integer> m = Airspace.countsFor(all, Airspace.LAYER_SUA);
        assertEquals(4, total(m));
        assertEquals(1, (int) m.get("eas:CTR"));
    }

    @Test
    public void everyAreaIsInExactlyOneRow() {
        assertEquals(all.size(), total(Airspace.countsFor(all, Airspace.LAYER_CLASSES))
                + total(Airspace.countsFor(all, Airspace.LAYER_SUA))
                + total(Airspace.countsFor(all, Airspace.LAYER_NOTAMS)));
    }

    @Test
    public void htmlNamesAndHoursAreText() {
        assertEquals("Hospital", Html.name("Hospital <br><b>Datos NO AIP.</b>Fuente"));
        assertEquals("Datos NO AIP.Fuente", Html.nameRest("Hospital <br><b>Datos NO AIP.</b>Fuente"));
        assertEquals("MON-FRI:\n\nV: 06:00 .\nI: 07:00",
                Html.toText("<p>MON-FRI:</p><p>V: 06:00&nbsp;.<br>I: 07:00</p>"));
    }
}
