package com.carlosgt.atak.aerozona;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** One shelf of airspace: a boundary, a floor and a ceiling, and what it is. */
public class Airspace {

    /** The two layers these shelves are switched by, on the front page. */
    public static final String LAYER_CLASSES = "airspace";
    public static final String LAYER_SUA = "sua";

    /** {@code OBJECTID}: stable for the life of a publication cycle, which is all we need. */
    public String id = "";
    /** {@code IDENT_TXT}, usually the airport -- KLAX, KONT. Often empty on en-route airspace. */
    public String ident = "";
    public String name = "";
    /** {@code CLASS_CODE}: A through G, "Other", or empty on things that have no class. */
    public String classCode = "";
    /** {@code TYPE_CODE}: CLASS, R, P, W, MOA, A, ARTCC, MODE-C and others. */
    public String typeCode = "";
    /** {@code LOCALTYPE_TXT}, the source's own words when it has any. */
    public String localType = "";
    /** {@code WORKHR_CODE}: when it is active. Empty means continuous. */
    public String workHours = "";

    public String source = "";
    public static final String SOURCE_ENAIRE_UAS = "enaire-uas";
    /** An ENAIRE UAS NOTAM area: {@link #uasType} holds the Q code, times are items B/C. */
    public static final String SOURCE_ENAIRE_NOTAM = "enaire-notam";
    /** The NOTAM layer key, the same string ZoneManager.LAYER_NOTAMS uses. */
    public static final String LAYER_NOTAMS = "notams";

    /** ENAIRE charted airspace (CTR, ATZ, FIZ, D/P/R, RMZ, TMZ, sport activity zones). */
    public static final String SOURCE_ENAIRE_AIRSPACE = "enaire-airspace";
    /** ENR 5.5 activity for sport zones: AEROMODEL, PARACHUTE, GLIDER, RPAS, PRM. */
    public String activity = "";
    /** ATS service and frequency (TWR 118.300 MHz), when the zone has one. */
    public String service = "", frequency = "";
    /** ENAIRE's own words for the limits ("SFC", "1000ft AGL ; 1650 ft AMSL"). */
    public String floorText = "", ceilingText = "";

    public boolean isEnaireAirspace() {
        return SOURCE_ENAIRE_AIRSPACE.equals(source);
    }

    public boolean isNotam() {
        return SOURCE_ENAIRE_NOTAM.equals(source);
    }

    /** NOTAM kind from the Q code: UAS activity, restricted/danger area, or other. */
    public String notamKind() {
        final String q = uasType == null ? "" : uasType.trim().toUpperCase(Locale.US);
        if (q.startsWith("WU"))
            return "UAS";
        if (q.startsWith("R"))
            return "AREA";
        return "OTHER";
    }

    /** Whether the NOTAM window holds now (the item D schedule is not evaluated). */
    public boolean inWindow(long nowMs) {
        return (validFromMs == 0 || validFromMs <= nowMs) && (validToMs == 0 || nowMs <= validToMs);
    }

    /** ED-318 {@code type}: PROHIBITED, REQ_AUTHORIZATION, CONDITIONAL, NO_RESTRICTION. */
    public String uasType = "";
    /** ED-318 {@code reasons}: AIR_TRAFFIC, SENSITIVE, PRIVACY, POPULATION, NATURE, OTHER... */
    public String reasons = "";
    /** Which ENAIRE layer: Infraestructuras, Aero or Urbano. */
    public String uasLayer = "";
    /** The zone's own message, HTML stripped, as ENAIRE wrote it. */
    public String message = "";
    /** Who to ask: authority name, e-mail, phone and web, when the zone gives them. */
    public String contactName = "", email = "", phone = "", siteUrl = "";
    /** ENAIRE validity window, epoch ms; 0 when open. */
    public long validFromMs, validToMs;

    public boolean isUasZone() {
        return SOURCE_ENAIRE_UAS.equals(source);
    }

    public final ZoneArea.Vert floor = new ZoneArea.Vert();
    public final ZoneArea.Vert ceiling = new ZoneArea.Vert();

    /**
     * The boundary, one entry per disjoint part, each part's first ring the outside and
     * the rest holes. {lat, lon} per vertex, matching {@link ZoneArea#ring}.
     */
    public final List<Part> parts = new ArrayList<>();

    /** One closed area: an outer ring and the holes punched in it. */
    public static class Part {
        public final List<double[]> outer = new ArrayList<>();
        public final List<List<double[]>> holes = new ArrayList<>();
    }

    public boolean drawable() {
        for (Part p : parts)
            if (p.outer.size() >= 3)
                return true;
        return false;
    }

    /** Which front-page layer this shelf belongs to, or empty when we do not draw it. */
    public String layer() {
        if (isNotam())
            return LAYER_NOTAMS;
        if (isEnaireAirspace())
            return LAYER_SUA;
        if (isUasZone())
            return LAYER_CLASSES;
        return "";
    }

    public static java.util.Map<String, Integer> countsFor(Iterable<Airspace> all,
            String layer) {
        final java.util.Map<String, Integer> out = new java.util.LinkedHashMap<>();
        for (Airspace a : all) {
            if (!layer.equals(a.layer()))
                continue;
            final String k = a.setKey();
            final Integer n = out.get(k);
            out.put(k, n == null ? 1 : n + 1);
        }
        return out;
    }

    /**
     * The feature set this lands in. One per class and one per special-use kind, so a
     * single kind can be switched without touching the others -- the same shape the
     * restriction types already use.
     */
    public String setKey() {
        if (isEnaireAirspace()) {
            final String t = typeCode == null ? "" : typeCode.trim().toUpperCase(Locale.US);
            if ("SPORT".equals(t))
                return "eas:SPORT:" + (activity.isEmpty() ? "?" : activity.toUpperCase(Locale.US));
            return "eas:" + (t.isEmpty() ? "?" : t);
        }
        if (isNotam())
            return "enotam:" + notamKind();
        if (isUasZone())
            return "uas:" + (uasType == null || uasType.trim().isEmpty()
                    ? "?" : uasType.trim().toUpperCase(Locale.US));
        return "";
    }

    /** What Overlay Manager and the type picker show for {@link #setKey()}. */
    public static String setName(String key) {
        if (key == null)
            return "";
        if (Site.owns(key))
            return Site.setName(key);
        if (key.startsWith("uas:"))
            return uasTypeName(key.substring(4));
        if (key.startsWith("eas:"))
            return enaireTypeName(key.substring(4));
        if (key.startsWith("enotam:")) {
            final String k = key.substring(7);
            if ("UAS".equals(k))
                return Lang.t("NOTAM: actividad con UAS", "NOTAM: UAS activity");
            if ("AREA".equals(k))
                return Lang.t("NOTAM: zona restringida o peligrosa",
                        "NOTAM: restricted or danger area");
            return Lang.t("NOTAM: otros", "NOTAM: other");
        }
        return key;
    }

    /** ED-318 zone type in words. */
    public static String uasTypeName(String type) {
        final String t = type == null ? "" : type.trim().toUpperCase(Locale.US);
        final boolean es = Lang.es();
        switch (t) {
            case "PROHIBITED":
                return es ? "Vuelo prohibido" : "Flight prohibited";
            case "REQ_AUTHORIZATION":
                return es ? "Requiere autorización" : "Authorization required";
            case "CONDITIONAL":
                return es ? "Vuelo con condiciones" : "Conditions apply";
            case "NO_RESTRICTION":
                return es ? "Sin restricción" : "No restriction";
            default:
                return es ? "Zona UAS" : "UAS zone";
        }
    }

    /** ENAIRE airspace kind in words. */
    public static String enaireTypeName(String t) {
        switch (t) {
            case "CTR":
                return Lang.t("Zona de control (CTR)", "Control zone (CTR)");
            case "ATZ":
                return Lang.t("Zona de tránsito de aeródromo (ATZ)", "Aerodrome traffic zone (ATZ)");
            case "FIZ":
                return Lang.t("Zona de información de vuelo (FIZ)", "Flight information zone (FIZ)");
            case "P":
                return Lang.t("Zona prohibida", "Prohibited area");
            case "R":
                return Lang.t("Zona restringida", "Restricted area");
            case "D":
                return Lang.t("Zona peligrosa", "Danger area");
            case "TRA":
                return Lang.t("Zona temporalmente reservada (TRA)", "Temporary reserved area (TRA)");
            case "TSA":
                return Lang.t("Zona temporalmente segregada (TSA)", "Temporary segregated area (TSA)");
            case "RMZ":
                return Lang.t("Zona de radio obligatoria (RMZ)", "Radio mandatory zone (RMZ)");
            case "TMZ":
                return Lang.t("Zona de transpondedor obligatorio (TMZ)",
                        "Transponder mandatory zone (TMZ)");
            case "SPORT:PARACHUTE":
                return Lang.t("Paracaidismo", "Parachuting");
            case "SPORT:AEROMODEL":
                return Lang.t("Aeromodelismo", "Model aircraft");
            case "SPORT:GLIDER":
                return Lang.t("Vuelo sin motor", "Gliding");
            case "SPORT:RPAS":
                return Lang.t("Zona de vuelo RPAS", "RPAS flying area");
            case "SPORT:PRM":
                // ENAIRE's PRM zones are paraglider and paramotor clubs, not microlights.
                return Lang.t("Parapente y paramotor", "Paragliding and paramotor");
            default:
                return t.startsWith("SPORT:") ? Lang.t("Actividad deportiva", "Sport activity") : t;
        }
    }

    /** ENAIRE layer in words. */
    public static String uasLayerName(String layer) {
        final boolean es = Lang.es();
        if ("Aero".equals(layer))
            return es ? "Zona aeronáutica" : "Aeronautical zone";
        if ("Urbano".equals(layer))
            return es ? "Zona urbana" : "Urban zone";
        if ("Infraestructuras".equals(layer))
            return es ? "Infraestructura protegida" : "Protected infrastructure";
        return layer == null ? "" : layer;
    }

    /** What the operator is told this is, in a few words. */
    public String title() {
        if (isEnaireAirspace()) {
            final String n = name == null ? "" : name.trim();
            return n.isEmpty() ? (ident.isEmpty() ? setName(setKey()) : ident) : n;
        }
        if (isNotam()) {
            final String n = name == null ? "" : name.trim();
            return n.isEmpty() ? ident : n + "  (" + ident + ")";
        }
        if (isUasZone()) {
            final String n = name == null ? "" : name.trim();
            if (!n.isEmpty())
                return n;
            return uasLayerName(uasLayer);
        }
        final String n = titleCase(name);
        if (!n.isEmpty())
            return n;
        if (!ident.isEmpty())
            return ident;
        return setName(setKey());
    }

    /** The one line that answers "what am I under". */
    public String heights() {
        if (isEnaireAirspace() && (!floorText.isEmpty() || !ceilingText.isEmpty()))
            return (floorText.isEmpty() ? "SFC" : floorText) + " – "
                    + (ceilingText.isEmpty() ? "UNL" : ceilingText);
        if (isUasZone() || isNotam()) {
            final boolean es = Lang.es();
            final String lo = !floor.present || floor.surface ? (es ? "superficie" : "surface")
                    : floor.label();
            if (!ceiling.present)
                return lo + (es ? " y por encima" : " and up");
            return lo + (es ? " a " : " to ") + ceiling.label();
        }
        if (!ceiling.present)
            return (floor.present ? floor.label() : Lang.t("superficie", "surface")) + Lang.t(" y por encima", " and up");
        if (!floor.present)
            return Lang.t("hasta ", "up to ") + ceiling.label();
        return floor.label() + Lang.t(" a ", " to ") + ceiling.label();
    }

    /** Whether a height in feet MSL is inside this shelf. Surface floors count as zero. */
    public boolean containsAltitudeFt(double mslFeet, double groundFeetMsl) {
        final double lo = heightFt(floor, groundFeetMsl, 0d);
        final double hi = heightFt(ceiling, groundFeetMsl, Double.MAX_VALUE);
        return mslFeet >= lo && mslFeet <= hi;
    }

    private static double heightFt(ZoneArea.Vert v, double groundFeetMsl, double absent) {
        if (!v.present)
            return absent;
        if (v.surface)
            return groundFeetMsl;
        return v.agl ? groundFeetMsl + v.feet : v.feet;
    }

    static String titleCase(String s) {
        if (s == null)
            return "";
        final String t = s.trim();
        if (t.isEmpty())
            return "";
        final StringBuilder b = new StringBuilder(t.length());
        boolean start = true;
        for (int i = 0; i < t.length(); i++) {
            final char ch = t.charAt(i);
            if (start)
                b.append(Character.toUpperCase(ch));
            else
                b.append(Character.toLowerCase(ch));
            start = ch == ' ' || ch == '-' || ch == '/' || ch == '(';
        }
        // A one-letter class or a four-letter identifier should not come out as "Class b".
        return fixCaps(b.toString());
    }

    private static String fixCaps(String s) {
        final String[] words = s.split(" ");
        final StringBuilder b = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            if (i > 0)
                b.append(' ');
            final String w = words[i];
            if (w.length() == 1 && Character.isLetter(w.charAt(0)))
                b.append(Character.toUpperCase(w.charAt(0)));
            else
                b.append(w);
        }
        return b.toString();
    }
}
