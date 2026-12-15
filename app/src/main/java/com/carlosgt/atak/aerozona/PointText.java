package com.carlosgt.atak.aerozona;

import java.util.Locale;

/** The details page of a site, an obstacle or a power line. Plain Java. */
public final class PointText {

    private PointText() {
    }

    public static String site(Site s) {
        final StringBuilder b = new StringBuilder();
        b.append(Site.HELI.equals(s.setKey) ? Lang.t("Helipuerto", "Heliport")
                : s.type.isEmpty() ? Site.setName(s.setKey) : s.type);
        if (!s.ident.isEmpty())
            b.append("   ").append(s.ident);
        b.append('\n');
        line(b, Lang.t("Uso: ", "Use: "), access(s.access));
        line(b, Lang.t("Localidad: ", "Town: "), s.place);
        line(b, Lang.t("Elevación: ", "Elevation: "), s.elevation);
        line(b, Lang.t("Horario: ", "Hours: "), s.hours);
        line(b, Lang.t("Titular o usuario: ", "Owner or user: "), s.owner);
        line(b, Lang.t("Teléfono: ", "Phone: "), list(s.phone));
        line(b, Lang.t("Correo: ", "E-mail: "), list(s.email));
        if (!(s.uasPhone + s.uasEmail + s.uasUrl + s.notice).isEmpty()) {
            b.append('\n').append(Lang.t("Coordinación de vuelos con dron",
                    "Coordinating drone flights")).append('\n');
            line(b, Lang.t("Antelación: ", "Notice: "), Site.noticeWords(s.notice));
            line(b, Lang.t("Teléfono: ", "Phone: "), list(s.uasPhone));
            line(b, Lang.t("Correo: ", "E-mail: "), list(s.uasEmail));
            line(b, "Web: ", list(s.uasUrl));
        }
        if (!s.remarks.isEmpty())
            b.append('\n').append(s.remarks).append('\n');
        b.append('\n').append(Site.FLY.equals(s.setKey)
                ? Lang.t("Solo figuran los emplazamientos publicados en el AIP: puede haber"
                        + " vuelo libre en otros lugares.",
                        "Only the sites published in the AIP are listed: there may be free"
                                + " flight elsewhere.")
                : Lang.t("Puede haber helisuperficies eventuales que ENAIRE no publica.",
                        "There may be temporary helipads ENAIRE does not publish."));
        return b.append("\n\n").append(enaire()).toString();
    }

    public static String obstacle(Obstacles.One o) {
        final StringBuilder b = new StringBuilder();
        line(b, Lang.t("Altura sobre el terreno: ", "Height above the ground: "),
                meters(o.heightM));
        if (!Double.isNaN(o.topM))
            line(b, Lang.t("Cota de la parte superior: ", "Elevation of the top: "),
                    meters(o.topM) + " AMSL");
        b.append('\n').append(incomplete());
        return b.append("\n\n").append(enaire()).toString();
    }

    public static String powerLine() {
        return Lang.t("ALTURA NO PUBLICADA. El dato indica por dónde pasa el tendido, no a qué"
                + " altura están los cables ni los apoyos: no sirve para saber si el vuelo los"
                + " libra.",
                "HEIGHT NOT PUBLISHED. The data says where the line runs, not how high the"
                        + " wires or supports are: it cannot tell whether a flight clears them.")
                + "\n\n" + incomplete() + "\n\n"
                + Lang.t("Fuente: Base Topográfica Nacional, CC-BY 4.0 ign.es.",
                        "Source: Base Topográfica Nacional, CC-BY 4.0 ign.es.");
    }

    private static String incomplete() {
        return Lang.t("No es un inventario completo: que no aparezca nada no significa que no"
                + " haya obstáculos. Compruébelo a la vista antes de volar.",
                "This is not a complete inventory: nothing shown does not mean nothing is"
                        + " there. Check by eye before flying.");
    }

    private static String enaire() {
        return Lang.t("Fuente: ENAIRE (AIP), titular de los derechos de estos datos."
                + " Información de consulta: la oficial es el AIP de España.",
                "Source: ENAIRE (AIP), which holds the rights to this data. For reference"
                        + " only: the official source is the AIP of Spain.");
    }

    private static String access(String a) {
        switch (a) {
            case "RESTRINGIDO":
                return Lang.t("restringido", "restricted");
            case "PÚBLICO":
                return Lang.t("público", "public");
            case "TEMPORAL":
                return Lang.t("temporal", "temporary");
            default:
                return a;
        }
    }

    static String meters(double m) {
        return String.format(Locale.getDefault(), "%,d m", Math.round(m));
    }

    private static String list(String s) {
        return s.replaceAll("\\s*;\\s*", "  ·  ").trim();
    }

    private static void line(StringBuilder b, String what, String value) {
        if (!value.isEmpty())
            b.append(what).append(value).append('\n');
    }
}
