package com.carlosgt.atak.aerozona.modelo;

import java.util.Map;

/**
 * Lo que se apunta de cada geocerca hecha con AeroZona y en qué estado queda. La geocerca es una
 * copia de la zona en el momento de crearla: si ENAIRE la cambia o caduca, la copia ya no vale.
 * Java sin ATAK.
 */
public final class Vigilancia {

    public enum Estado {
        VIGENTE("vigente"),
        CADUCADA("la zona ha caducado: ya no protege de nada. Bórrela."),
        CAMBIADA("ENAIRE ha cambiado la zona: créela de nuevo."),
        SIN_COMPROBAR("sin comprobar: su zona no está cargada en esta vista."),
        TRAIDA_1X("traída de la 1.x: no se puede comprobar si ENAIRE la ha cambiado; bórrela y "
                + "créela de nuevo desde la ficha."),
        NO_VIGILADA("ATAK ya no la vigila: no avisará. Bórrela o créela de nuevo.");

        public final String texto;

        Estado(String texto) {
            this.texto = texto;
        }
    }

    /** Lo apuntado de una geocerca: de qué zona sale, hasta cuándo vale y su firma. */
    public static final class Registro {
        /** Vacío si sale del plan de vuelo. */
        public final String zona;
        /** Fin de vigencia publicado, en ms UTC; 0 si no tiene. */
        public final long hasta;
        /** Vacía si no se sabe (geocercas que vienen de la 1.x). */
        public final String firma;

        public Registro(String zona, long hasta, String firma) {
            this.zona = zona;
            this.hasta = hasta;
            this.firma = firma;
        }

        public boolean delPlan() {
            return zona.isEmpty();
        }

        /** Sale de una zona pero sin firma: solo las traídas de la 1.x. */
        public boolean de1x() {
            return !delPlan() && firma.isEmpty();
        }

        public String codificar() {
            return "2\n" + zona + "\n" + hasta + "\n" + firma;
        }

        /** Null si no se entiende. */
        public static Registro leer(String texto) {
            final String[] c = texto == null ? new String[0] : texto.split("\n", -1);
            if (c.length != 4 || !"2".equals(c[0]))
                return null;
            try {
                // Las preferencias de Android pueden añadir sangría tras el último salto de
                // línea: una firma vacía vuelve como «    » (visto en el emulador, 18-12).
                return new Registro(c[1], Long.parseLong(c[2]), c[3].trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
    }

    /** Lo que se compara para saber si ENAIRE ha cambiado la zona. */
    public static String firma(Zona z) {
        return z.firma() + "/" + z.desde + "/" + z.hasta;
    }

    public static Registro de(Zona z) {
        return new Registro(z.id, z.hasta, firma(z));
    }

    public static Registro delPlan() {
        return new Registro("", 0L, "");
    }

    /**
     * Las geocercas de la 1.x se apuntaban en tres líneas: identificador de la zona, fin de
     * vigencia y firma; las del plan llevaban «plan:» delante. Se conserva la zona y la vigencia;
     * la firma de la 1.x no se puede comparar con la de ahora y queda vacía. Tampoco el
     * identificador sirve: la 1.4.0 apuntaba «eas:» y un número que no es el OBJECTID actual
     * (ATZ VALENCIA era 1248 y hoy es 1321), así que no se puede saber si ENAIRE la ha cambiado.
     */
    public static Registro de1x(String texto) {
        final String[] c = texto == null ? new String[0] : texto.split("\n", 3);
        if (c.length < 2 || c[0].isEmpty())
            return null;
        if (c[0].startsWith("plan:"))
            return delPlan();
        long hasta = 0L;
        try {
            hasta = Long.parseLong(c[1].trim());
        } catch (NumberFormatException e) {
            // Sin fin legible: sin fin.
        }
        return new Registro(c[0], Math.max(0L, hasta), "");
    }

    /**
     * @param vigilada si ATAK la sigue vigilando
     * @param cargadas las zonas cargadas ahora, por identificador; solo las de alrededor del
     *            mapa, así que una que falta está sin comprobar, no desaparecida
     */
    public static Estado estado(Registro r, boolean vigilada, Map<String, Zona> cargadas,
            long ahora) {
        if (!vigilada)
            return Estado.NO_VIGILADA;
        if (r.delPlan())
            return Estado.VIGENTE;
        if (r.hasta > 0 && ahora > r.hasta)
            return Estado.CADUCADA;
        if (r.de1x())
            return Estado.TRAIDA_1X;
        final Zona z = cargadas.get(r.zona);
        if (z == null)
            return Estado.SIN_COMPROBAR;
        return r.firma.equals(firma(z)) ? Estado.VIGENTE : Estado.CAMBIADA;
    }

    /**
     * La parte de la zona de la que se hace la geocerca: la que contiene el punto o, si ninguna,
     * la mayor. Null si no tiene partes.
     */
    public static Parte parte(Zona z, double lat, double lon) {
        for (Parte p : z.partes)
            if (p.contiene(lat, lon))
                return p;
        return z.mayor();
    }
}
