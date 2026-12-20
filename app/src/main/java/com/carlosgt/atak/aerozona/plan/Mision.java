package com.carlosgt.atak.aerozona.plan;

import com.carlosgt.atak.aerozona.modelo.Limite;
import com.carlosgt.atak.aerozona.modelo.Zona;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * El filtro por misión de las zonas UAS (RD 517/2024): qué no puede afectar al vuelo previsto y
 * qué queda por gestionar.
 *
 * <p><b>Ante la duda, la zona se ve.</b> Solo se quita la que empieza claramente por encima de
 * todo el vuelo, o todas si el vuelo es en interior. El suelo es el que publica ENAIRE: un CTR o
 * una ATZ «desde SFC» se ve a cualquier altura, y lo de volar a la vista hasta 60 m queda como
 * gestión en la ficha. Las
 * casillas de contexto (no EASA, titular, permiso del edificio) cambian la lista de gestiones,
 * nunca quitan zonas.
 *
 * <p>No cambia una vez creada: la leen varios hilos.
 */
public final class Mision {

    /** Según la clase del dron (Reglamento (UE) 2019/947). */
    public enum Categoria {
        A1("A1 (menos de 250 g, C0 o C1)"),
        A2("A2 (C2)"),
        A3("A3 (C3 o C4, hasta 25 kg)"),
        ESPECIFICA("Específica o más de 25 kg");

        public final String titulo;

        Categoria(String titulo) {
            this.titulo = titulo;
        }
    }

    public enum Veredicto {
        /** Como la publica ENAIRE. */
        SE_VE,
        /** No puede afectar a este vuelo. */
        OCULTA,
        /** Este vuelo no se puede hacer en ella: se pinta como prohibida. */
        NO_PERMITIDA
    }

    /** El vuelo que se queda a menos de esto del suelo de una zona cuenta como que lo alcanza. */
    private static final double MARGEN_M = 0.5d;
    /** El Teide, 3.715 m, y algo más. */
    private static final double TERRENO_MAS_ALTO_M = 3750d;
    private static final double SIEMPRE = Double.NEGATIVE_INFINITY;

    public final boolean activa, interior, noEasa, titular, permisoEdificio;
    public final Categoria categoria;
    /** Altura máxima prevista sobre el terreno, en metros. */
    public final double altura;

    public Mision(boolean activa, Categoria categoria, double altura, boolean interior,
            boolean noEasa, boolean titular, boolean permisoEdificio) {
        this.activa = activa;
        this.categoria = categoria;
        this.altura = altura;
        this.interior = interior;
        this.noEasa = noEasa;
        this.titular = titular;
        this.permisoEdificio = permisoEdificio;
    }

    public Veredicto veredicto(Zona z) {
        return z.origen == Zona.Origen.UAS ? veredicto(clase(z)) : Veredicto.SE_VE;
    }

    /**
     * Lo único de una zona UAS de lo que depende el filtro, en texto: «u» si es urbana y la altura
     * por debajo de la que no afecta. Las zonas se guardan en el mapa agrupadas por esto, y así
     * filtrar es solo encender y apagar grupos.
     */
    public static String clase(Zona z) {
        if (z.origen != Zona.Origen.UAS)
            return "";
        final double desde = alturaDesde(z);
        return (urbana(z) ? "u" : "") + (desde > 0 ? Double.toString(desde) : "");
    }

    public Veredicto veredicto(String clase) {
        if (!activa)
            return Veredicto.SE_VE;
        if (interior)
            return Veredicto.OCULTA;
        final boolean urbana = clase.startsWith("u");
        // El vuelo no EASA queda fuera de la zona urbana (art. 40.5).
        if (urbana && categoria == Categoria.A3 && !noEasa)
            return Veredicto.NO_PERMITIDA;
        final String desde = urbana ? clase.substring(1) : clase;
        // Con la altura desconocida (NaN) la comparación es falsa y la zona se ve.
        return !desde.isEmpty() && altura < Double.parseDouble(desde) ? Veredicto.OCULTA
                : Veredicto.SE_VE;
    }

    /** El vuelo que no llega a esta altura sobre el terreno no puede tocar la zona. */
    private static double alturaDesde(Zona z) {
        final Limite s = z.suelo;
        if (s.dudoso)
            return SIEMPRE;
        if (s.referencia == Limite.Referencia.AGL)
            return desdeElAerodromo(z) ? SIEMPRE : s.metros() - MARGEN_M;
        // Sobre el nivel del mar solo se descarta lo que no alcanza ni desde el punto más alto.
        if (s.referencia == Limite.Referencia.AMSL)
            return s.metros() - TERRENO_MAS_ALTO_M;
        return SIEMPRE;
    }

    /**
     * ENAIRE da como AGL el suelo de algunas zonas de aeródromo que en realidad mide desde el
     * punto de referencia («45 m medidos desde el punto de referencia»). Sobre terreno más alto,
     * un vuelo bajo ya está dentro. Si la zona no trae texto, no se sabe: cuenta como si lo fuera.
     */
    private static boolean desdeElAerodromo(Zona z) {
        if (!"Aero".equals(z.capa))
            return false;
        final String m = z.mensaje.toLowerCase(Locale.ROOT);
        return m.trim().isEmpty() || m.contains("punto de referencia")
                || m.contains("reference point");
    }

    private static boolean urbana(Zona z) {
        return "Urbano".equals(z.capa);
    }

    /** Lo que queda por hacer en una zona, una línea por gestión. Vacía si no hay filtro. */
    public List<String> gestiones(Zona z) {
        final List<String> l = new ArrayList<>();
        if (!activa || z.origen != Zona.Origen.UAS)
            return l;
        switch (veredicto(z)) {
            case OCULTA:
                l.add(interior
                        ? "Vuelo en interior: fuera del RD 517/2024 (art. 3.2.a). Hace falta permiso"
                                + " del titular del recinto."
                        : "El vuelo queda por debajo de la zona: a esta altura no afecta.");
                return l;
            case NO_PERMITIDA:
                l.add("No permitido: con A3 (C3 o C4) no se puede volar en zona urbana.");
                return l;
            default:
                break;
        }
        if ("Infraestructuras".equals(z.capa)) {
            l.add(titular
                    ? "Titular de la infraestructura: no necesita el permiso (art. 39), pero sí"
                            + " medidas de mitigación."
                    : noEasa
                            ? "No EASA: puede estar exento del permiso del titular (art. 39)."
                                    + " Compruébelo."
                            : "Permiso previo y expreso del titular de la infraestructura (art. 39).");
        } else if ("Aero".equals(z.capa)) {
            if (z.suelo.referencia == Limite.Referencia.AGL
                    && altura < z.suelo.metros() - MARGEN_M)
                l.add("La zona empieza por encima de la altura prevista, pero puede estar medida"
                        + " desde el punto de referencia del aeródromo. Lea su texto.");
            l.add("Coordinación con el aeródromo o el proveedor ATS (art. 43), salvo VLOS a 60 m o"
                    + " menos en CTR o FIZ fuera de la zona de aeródromo (art. 42).");
        } else if (urbana(z) && noEasa) {
            l.add("No EASA: no se aplica la zona urbana (art. 40.5).");
        } else if (urbana(z)) {
            l.add("Comunicación al Ministerio del Interior con 5 días naturales (art. 40.3).");
            l.add(permisoEdificio
                    ? "Con permiso del titular del edificio no se aplican las limitaciones de"
                            + " sobrevuelo y distancia (art. 40.4)."
                    : "Sin sobrevolar edificios ni domicilios. C1 a 5 m o más; C2 a 30 m o más (5 m en"
                            + " baja velocidad).");
        }
        if (z.suelo.referencia == Limite.Referencia.AMSL)
            l.add("Empieza a una altitud sobre el nivel del mar: compárala con el terreno.");
        return l;
    }
}
