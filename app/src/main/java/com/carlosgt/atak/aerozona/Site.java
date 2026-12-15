package com.carlosgt.atak.aerozona;

/**
 * A heliport or a free-flight site (paragliding, paramotor, gliding) as ENAIRE publishes
 * it: a point, not an area.
 */
public final class Site {

    public static final String HELI = "sitio:HELI";
    public static final String FLY = "sitio:VL";

    public String id = "";
    /** {@link #HELI} or {@link #FLY}: the set it draws in. */
    public String setKey = "";
    public double lat, lon;
    public String ident = "", name = "", place = "";
    /** ENAIRE's own words for what it is: "Superficie &amp; Paramotor", "Helipuerto". */
    public String type = "";
    /** PÚBLICO, RESTRINGIDO or TEMPORAL. */
    public String access = "";
    public String elevation = "", hours = "", owner = "", remarks = "";
    public String phone = "", email = "";
    /** Who coordinates drone flights, when published apart from the site's own contact. */
    public String uasPhone = "", uasEmail = "", uasUrl = "";
    /** Notice to give before flying nearby, ISO 8601 as published (P7D, PT48H). */
    public String notice = "";

    public String title() {
        return name.isEmpty() ? (ident.isEmpty() ? setName(setKey) : ident) : name;
    }

    /** "P7D" and "PT48H" in words; anything else as it came. */
    public static String noticeWords(String iso) {
        final String t = iso == null ? "" : iso.replace(";", "").trim();
        final java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("^P(T)?(\\d+)([DH])$").matcher(t);
        if (!m.matches())
            return t;
        return m.group(2) + ("D".equals(m.group(3)) ? Lang.t(" días", " days")
                : Lang.t(" horas", " hours"));
    }

    /** Names of the sets this and the obstacle layer add, for the pickers and the key. */
    public static String setName(String key) {
        switch (key == null ? "" : key) {
            case HELI:
                return Lang.t("Helipuertos", "Heliports");
            case FLY:
                return Lang.t("Parapente, paramotor y vuelo sin motor",
                        "Paragliding, paramotor and gliding");
            case "obst:LINE":
                return Lang.t("Apoyos eléctricos y postes", "Power-line supports and poles");
            case "obst:TOWER":
                return Lang.t("Antenas y torres", "Masts and towers");
            case "obst:WIND":
                return Lang.t("Aerogeneradores", "Wind turbines");
            case "obst:OTHER":
                return Lang.t("Grúas, chimeneas y otros", "Cranes, chimneys and others");
            case "ten:4":
                return Lang.t("Tendido de 400 kV", "400 kV line");
            case "ten:3":
                return Lang.t("Tendido de 220 kV", "220 kV line");
            case "ten:2":
                return Lang.t("Tendido de 100 a 150 kV", "100 to 150 kV line");
            case "ten:1":
                return Lang.t("Tendido de menos de 100 kV", "Line under 100 kV");
            case "ten:0":
                return Lang.t("Tendido sin tensión publicada", "Line of unstated voltage");
            default:
                return key == null ? "" : key;
        }
    }

    public static boolean owns(String key) {
        return key != null && (key.startsWith("sitio:") || key.startsWith("obst:")
                || key.startsWith("ten:"));
    }
}
