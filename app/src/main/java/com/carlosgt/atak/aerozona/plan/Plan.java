package com.carlosgt.atak.aerozona.plan;

import com.carlosgt.atak.aerozona.modelo.Anillo;
import com.carlosgt.atak.aerozona.modelo.Area;

import java.util.Locale;

/** Lo que el usuario ha elegido para su vuelo. Se cambia solo desde el hilo principal. */
public final class Plan {

    /** Tope de la categoría abierta. */
    public static final double ALTURA_ABIERTA = 120d;
    public static final double[] ALTURAS = { 30d, 60d, 90d, 120d };
    private static final Locale ES = new Locale("es", "ES");
    private static final int VERTICES_EN_EL_RESUMEN = 30;

    /** NaN si no hay despegue. */
    public double lat = Double.NaN, lon = Double.NaN;
    public double radio = 1000d;
    /** Manda sobre el círculo. Null si no hay. */
    public Anillo poligono;
    /** El dibujo de ATAK del que sale el polígono. */
    public String dibujo = "";
    /** Altura de vuelo sobre el terreno, en metros. */
    public double altura = 60d;
    /** Si se parte de un techo ya concedido; si no, se calcula el que hay que pedir. */
    public boolean asignado;
    /** Techo concedido, en pies AMSL; 0 si aún no se ha escrito. */
    public int techoPies;

    public boolean hayDespegue() {
        return !Double.isNaN(lat) && !Double.isNaN(lon);
    }

    public Area area() {
        return poligono != null ? Area.poligono(poligono) : Area.circulo(lat, lon, radio);
    }

    /** Null si falta el techo concedido. */
    public Calculo calcular(double cotaMaxima) {
        if (!asignado)
            return Calculo.necesario(cotaMaxima, altura);
        return techoPies <= 0 ? null : Calculo.asignado(techoPies, altura, cotaMaxima);
    }

    /** Las opciones de radio, en la unidad grande del usuario: km, mi o NM. */
    public static double[] radios(String unidad) {
        return "km".equals(unidad) ? new double[] { 1d, 2d, 3d, 5d }
                : new double[] { 0.5d, 1d, 2d, 3d };
    }

    public static double metros(String unidad) {
        return "mi".equals(unidad) ? 1609.344d : "NM".equals(unidad) ? 1852d : 1000d;
    }

    /** «1 km», «0,5 NM». */
    public static String distancia(double metros, String unidad) {
        final String n = String.format(ES, "%.2f", metros / metros(unidad));
        return n.replaceAll(",?0+$", "") + " " + unidad;
    }

    public static String altura(double m) {
        return m == Math.rint(m) ? Long.toString((long) m) + " m" : String.format(ES, "%.1f m", m);
    }

    public static String pies(double ft) {
        return String.format(ES, "%,.0f ft", ft);
    }

    /** Lo que dice el resultado. {@code cotaDespegue} puede ser NaN. */
    public String resultado(double cotaMaxima, double cotaDespegue, int sinDato) {
        final StringBuilder b = new StringBuilder();
        final Calculo c = calcular(cotaMaxima);
        if (c == null) {
            b.append("Escriba el techo asignado para saber qué permite.\n");
        } else if (!asignado) {
            b.append("Techo necesario: ").append(pies(c.techoPies)).append(" AMSL\n");
        } else if (c.faltanPies() > 0) {
            b.append("Faltan ").append(pies(c.faltanPies()))
                    .append(": el techo asignado no cubre todo el terreno.\n");
        } else if (c.hayPorEncima) {
            b.append("Sin margen: el terreno más alto llega justo al límite.\n");
        } else {
            b.append("El techo asignado cubre toda el área. Sobran ")
                    .append(pies(c.sobranPies())).append(".\n");
        }
        // Hacia arriba y hacia abajo, para que el redondeo nunca parezca más margen del que hay.
        b.append("Terreno más alto: ").append((long) Math.ceil(cotaMaxima - 1e-6))
                .append(" m AMSL\n");
        if (c != null) {
            b.append("Terreno operable: hasta ").append((long) Math.floor(c.operable + 1e-6))
                    .append(" m AMSL\n");
            b.append("Techo sobre el despegue: ");
            if (Double.isNaN(cotaDespegue))
                b.append("desconocido, sin cota del despegue\n");
            else
                b.append((long) Math.floor(c.sobreDespegue(cotaDespegue) + 1e-6)).append(" m\n");
        }
        if (sinDato > 0)
            b.append("ATENCIÓN: falta la elevación del ").append(sinDato)
                    .append(" % del área. Ahí puede haber terreno más alto.\n");
        if (altura > ALTURA_ABIERTA)
            b.append("Más de 120 m: fuera de la categoría abierta.\n");
        if (poligono != null && hayDespegue() && !area().contiene(lat, lon))
            b.append("El despegue queda fuera del polígono: el camino hasta él no está incluido.\n");
        return b.toString().trim();
    }

    /**
     * El techo a solicitar, contado paso a paso: terreno más alto, más la altura de vuelo, el valor
     * a pedir redondeado al alza a 100 ft y lo que es sobre el despegue. Null si no hay terreno.
     */
    public String pasos(double cotaMaxima, double cotaDespegue) {
        if (Double.isNaN(cotaMaxima))
            return null;
        final Calculo c = Calculo.necesario(cotaMaxima, altura);
        final double suma = cotaMaxima + altura;
        final StringBuilder b = new StringBuilder();
        b.append("1. Terreno más alto del área: ").append((long) Math.ceil(cotaMaxima - 1e-6))
                .append(" m AMSL.\n");
        b.append("2. Más la altura de vuelo, ").append(altura(altura)).append(": ")
                .append((long) Math.ceil(suma - 1e-6)).append(" m, ")
                .append(pies(Math.ceil(suma / com.carlosgt.atak.aerozona.modelo.Limite.METROS_POR_PIE
                        - 1e-6)))
                .append(" AMSL.\n");
        b.append("3. Redondeado al alza a 100 ft: ").append(pies(c.techoPies))
                .append(" AMSL. Es el valor a pedir.\n");
        b.append("4. Sobre el despegue: ");
        if (Double.isNaN(cotaDespegue)) {
            b.append("no se sabe, falta la cota del despegue.");
        } else {
            final double m = c.sobreDespegue(cotaDespegue);
            b.append(pies(Math.floor(m / com.carlosgt.atak.aerozona.modelo.Limite.METROS_POR_PIE
                    + 1e-6))).append(" (").append((long) Math.floor(m + 1e-6))
                    .append(" m). Es el valor para el controlador.");
        }
        return b.toString();
    }

    /**
     * Para pegar en una solicitud.
     *
     * @param cotaMaxima NaN si no se ha podido leer el terreno; entonces no se da ningún techo
     *            calculado
     */
    public String resumen(double cotaMaxima, int sinDato, String unidad) {
        final StringBuilder b = new StringBuilder("Plan de vuelo UAS\n");
        b.append(String.format(Locale.ROOT, "Despegue: %.5f, %.5f (WGS 84)\n", lat, lon));
        if (poligono == null) {
            b.append("Área: círculo de ").append(distancia(radio, unidad))
                    .append(" de radio alrededor del despegue\n");
        } else {
            b.append(String.format(ES, "Área: polígono de %d vértices, %.2f km²\n",
                    poligono.vertices(), area().km2()));
            if (poligono.vertices() <= VERTICES_EN_EL_RESUMEN)
                for (int i = 0; i < poligono.vertices(); i++)
                    b.append(String.format(Locale.ROOT, "  %.5f, %.5f\n", poligono.lat[i],
                            poligono.lon[i]));
        }
        b.append("Altura de vuelo: ").append(altura(altura)).append(" sobre el terreno\n");
        final Calculo c = Double.isNaN(cotaMaxima) ? null : calcular(cotaMaxima);
        if (asignado && techoPies > 0)
            b.append("Techo asignado: ").append(pies(techoPies)).append(" AMSL\n");
        else if (c != null)
            b.append("Techo: ").append(pies(c.techoPies)).append(" AMSL\n");
        else
            b.append("Techo: sin calcular\n");
        if (c != null && c.hayPorEncima)
            b.append("Hay terreno por encima del que permite ese techo.\n");
        if (sinDato > 0)
            b.append("Sin dato de elevación en el ").append(sinDato).append(" % del área.\n");
        return b.append("Calculado con AeroZona. No es una autorización.").toString();
    }
}
