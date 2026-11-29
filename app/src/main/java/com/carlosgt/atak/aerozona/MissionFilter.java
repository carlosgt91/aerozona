package com.carlosgt.atak.aerozona;

import java.util.ArrayList;
import java.util.List;

/**
 * The mission filter for ENAIRE UAS zones (RD 517/2024): what the planned flight leaves
 * out, and what it still has to arrange.
 *
 * <p><b>Safe when in doubt: it never hides a zone that could apply.</b> A zone is hidden
 * only when its floor is above the ground (AGL) and the planned height stays below it, or
 * when the whole flight is indoors. A floor above sea level (AMSL) hides only when it is
 * above any ground in Spain plus the flight's height. ENAIRE already puts the
 * legal step in the geometry (CTR and ATZ from 60 m AGL, the aerodrome box from the
 * ground), so the AGL rule is what decides in practice. The context boxes (non-EASA,
 * infrastructure owner, building permission) only change the checklist, never the map.
 *
 * <p>No ATAK types here: it runs, and is tested, on a desktop JVM.
 */
public final class MissionFilter {

    /** Category from the drone class (EU 2019/947). */
    public static final int CAT_A1 = 0; // < 250 g, C0, C1
    public static final int CAT_A2 = 1; // C2
    public static final int CAT_A3 = 2; // C3, C4, up to 25 kg
    public static final int CAT_SPECIFIC = 3; // over 25 kg or outside the open category

    public enum Verdict {
        /** Drawn as ENAIRE publishes it; the checklist says what is left to arrange. */
        SHOW,
        /** Left off the map: it cannot apply to this flight. */
        HIDE,
        /** Drawn as prohibited: this flight may not take place in it (A3 in urban). */
        NOT_ALLOWED
    }

    public boolean on;
    public int category = CAT_A1;
    public boolean indoor;
    public boolean nonEasa;
    public boolean infraOwner;
    public boolean buildingPermission;

    public MissionFilter copy() {
        final MissionFilter m = new MissionFilter();
        m.on = on;
        m.category = category;
        m.indoor = indoor;
        m.nonEasa = nonEasa;
        m.infraOwner = infraOwner;
        m.buildingPermission = buildingPermission;
        return m;
    }

    /** What the planned flight, at most {@code heightAglM} above the ground, does with a zone. */
    public Verdict verdict(Airspace a, double heightAglM) {
        if (!on || a == null || !a.isUasZone())
            return Verdict.SHOW;
        if (indoor)
            return Verdict.HIDE;
        // A non-EASA flight is outside the urban zone altogether (art. 40.5).
        if (category == CAT_A3 && isUrban(a) && !nonEasa)
            return Verdict.NOT_ALLOWED;
        // ENAIRE marks aerodrome floors as AGL but may measure them from the aerodrome
        // reference point (LEDD: "45 m medidos desde el punto de referencia"). Over higher
        // ground a low flight is inside such a zone, so its floor never hides it.
        if (!fromReferencePoint(a) && above(a.floor, heightAglM))
            return Verdict.HIDE;
        if (aboveAllTerrain(a.floor, heightAglM))
            return Verdict.HIDE;
        return Verdict.SHOW;
    }

    /**
     * Below this much under a floor the flight counts as reaching it. The planner keeps
     * its height as a float in feet, so its 60 m preset reads back as 59.999998 m: a
     * plain {@code <} hid exactly the CTRs that start at 60 m.
     */
    static final double MARGIN_M = 0.5d;

    /** True only for a floor stated above the ground and clearly higher than the whole flight. */
    static boolean above(ZoneArea.Vert floor, double heightAglM) {
        return floor != null && floor.present && floor.agl && !floor.surface
                && !Double.isNaN(heightAglM) && heightAglM < floor.metres - MARGIN_M;
    }

    static boolean isUrban(Airspace a) {
        return "Urbano".equals(a.uasLayer);
    }

    static boolean isAero(Airspace a) {
        return "Aero".equals(a.uasLayer);
    }

    /**
     * Whether an aerodrome floor may be measured from the aerodrome and not from the ground
     * under the drone: ENAIRE says so in the zone's text. No text says nothing, so it counts.
     */
    static boolean fromReferencePoint(Airspace a) {
        if (!isAero(a))
            return false;
        final String m = a.message == null ? ""
                : a.message.toLowerCase(java.util.Locale.ROOT);
        return m.trim().isEmpty() || m.contains("punto de referencia")
                || m.contains("reference point");
    }

    /** Spain's highest ground (Teide, 3,715 m) and some margin. */
    static final double TOP_TERRAIN_M = 3750d;

    /** True for a floor above sea level that no flight at this height reaches anywhere in Spain. */
    static boolean aboveAllTerrain(ZoneArea.Vert floor, double heightAglM) {
        return floor != null && floor.present && !floor.agl && !floor.surface
                && !Double.isNaN(heightAglM)
                && floor.metres > TOP_TERRAIN_M + heightAglM;
    }

    /** What is left to arrange for a zone the flight is in, one line per item. */
    public List<String> checklist(Airspace a, double heightAglM) {
        final List<String> out = new ArrayList<>();
        if (!on || a == null || !a.isUasZone())
            return out;
        final Verdict v = verdict(a, heightAglM);
        if (v == Verdict.HIDE) {
            out.add(indoor
                    ? Lang.t("Vuelo en interior: fuera del RD 517/2024 (art. 3.2.a); permiso del titular del recinto.",
                            "Indoor flight: outside RD 517/2024 (art. 3.2.a); permission of the venue owner.")
                    : Lang.t("Por debajo de la zona: no aplica a esta altura.",
                            "Below the zone: it does not apply at this height."));
            return out;
        }
        if (v == Verdict.NOT_ALLOWED) {
            out.add(Lang.t("A3 (C3/C4) no se permite en zona urbana.",
                    "A3 (C3/C4) is not allowed in an urban zone."));
            return out;
        }
        final String layer = a.uasLayer == null ? "" : a.uasLayer;
        if ("Infraestructuras".equals(layer)) {
            out.add(infraOwner
                    ? Lang.t("Titular de la infraestructura: exento del permiso (art. 39), con mitigación.",
                            "Infrastructure owner: no permission needed (art. 39), with mitigation.")
                    : nonEasa
                            ? Lang.t("No EASA: según el art. 39 puede estar exento del permiso del titular; comprobar.",
                                    "Non-EASA: art. 39 may exempt it from the owner's permission; check.")
                            : Lang.t("Permiso previo y expreso del titular de la infraestructura (art. 39).",
                                    "Prior express permission of the infrastructure owner (art. 39)."));
        } else if (isAero(a)) {
            if (above(a.floor, heightAglM))
                out.add(Lang.t("Límite inferior por encima de la altura prevista, pero puede estar medido desde el punto de referencia del aeródromo: comprobar el texto de la zona.",
                        "Floor above the planned height, but it may be measured from the aerodrome reference point: check the zone's text."));
            out.add(Lang.t("Coordinación con el aeródromo o el proveedor ATS (art. 43), salvo VLOS a 60 m o menos en CTR/FIZ fuera de la zona de aeródromo (art. 42).",
                    "Coordination with the aerodrome or the ATS provider (art. 43), except VLOS at 60 m or less in a CTR/FIZ outside the aerodrome zone (art. 42)."));
        } else if (isUrban(a)) {
            if (nonEasa) {
                out.add(Lang.t("No EASA: no aplica la zona urbana (art. 40.5).",
                        "Non-EASA: the urban zone does not apply (art. 40.5)."));
            } else {
                out.add(Lang.t("Comunicación al Ministerio del Interior con 5 días naturales (art. 40.3).",
                        "Notify the Ministry of the Interior 5 calendar days ahead (art. 40.3)."));
                out.add(buildingPermission
                        ? Lang.t("Con permiso del titular del edificio: exime del sobrevuelo y las distancias (art. 40.4).",
                                "With the building owner's permission: no overflight or distance limits (art. 40.4).")
                        : Lang.t("No sobrevolar edificios ni domicilios; C1 a 5 m o más, C2 a 30 m o más (5 m en baja velocidad).",
                                "No overflight of buildings or homes; C1 at 5 m or more, C2 at 30 m or more (5 m at low speed)."));
            }
        }
        if (!a.floor.agl && a.floor.present && !a.floor.surface)
            out.add(Lang.t("Límite inferior sobre el nivel del mar: comprobar con el terreno.",
                    "Floor above sea level: check it against the terrain."));
        return out;
    }

    /** "A2, 60 m" style summary for the pane. */
    public static String categoryName(int category) {
        switch (category) {
            case CAT_A2:
                return "A2 (C2)";
            case CAT_A3:
                return "A3 (C3/C4)";
            case CAT_SPECIFIC:
                return Lang.t("Específica", "Specific");
            default:
                return "A1 (C0/C1)";
        }
    }
}
