package com.carlosgt.atak.aerozona.modelo;

import static com.carlosgt.atak.aerozona.modelo.Textos.linea;
import static com.carlosgt.atak.aerozona.modelo.Textos.unir;

import com.carlosgt.atak.aerozona.fuentes.Ad218;
import com.carlosgt.atak.aerozona.fuentes.Fechas;

import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Todo lo publicado de un elemento, en texto. */
public final class Ficha {

    private static final String FUENTE_ENAIRE = "Fuente: ENAIRE, titular de los datos.";

    public final String titulo, subtitulo, texto;
    public final int color;
    /** La zona de la que sale, para hacer una geocerca; null si no es una zona. */
    public final String zona;

    private Ficha(String titulo, String grupo, String texto) {
        this(titulo, grupo, texto, null);
    }

    private Ficha(String titulo, String grupo, String texto, String zona) {
        this.titulo = titulo;
        this.subtitulo = Grupos.nombre(grupo);
        this.color = Grupos.color(grupo);
        this.texto = texto.trim();
        this.zona = zona;
    }

    public static String fechaLocal(long ms) {
        return Fechas.formato("dd/MM HH:mm", java.util.TimeZone.getDefault().getID())
                .format(new Date(ms));
    }

    private static String utc(long ms, String siFalta) {
        return ms == 0 ? siFalta : Fechas.formato("dd/MM/yyyy HH:mm", "UTC").format(new Date(ms))
                + " UTC";
    }

    public static Ficha de(Zona z, Ad218 tabla) {
        return de(z, tabla, Collections.<String>emptyList());
    }

    /**
     * Texto corrido, como se contaría de palabra.
     *
     * @param gestiones lo que queda por hacer para la misión prevista en esta zona
     */
    public static Ficha de(Zona z, Ad218 tabla, List<String> gestiones) {
        final StringBuilder b = new StringBuilder();
        if (!gestiones.isEmpty()) {
            b.append("Para esta misión:\n");
            for (String g : gestiones)
                b.append("• ").append(g).append('\n');
            b.append('\n');
        }
        final String desde = z.suelo.texto("sin suelo publicado");
        final String hasta = z.techo.presente() || !z.techo.publicado.isEmpty()
                ? z.techo.texto("") : "sin techo publicado";
        switch (z.origen) {
            case AEREO:
                frase(b, Grupos.nombre(z.grupo())
                        + (z.identificador.isEmpty() ? "" : " " + z.identificador)
                        + (z.clase.isEmpty() ? ""
                                : z.tipo.equals("DEPORTE") ? ", actividad " + z.clase
                                        : ", clase " + z.clase));
                frase(b, "Va desde " + desde + " hasta " + hasta);
                vigencia(b, z);
                if (!z.horario.isEmpty())
                    frase(b, "Horario: " + z.horario);
                if (!z.servicio.isEmpty() || !z.frecuencia.isEmpty())
                    frase(b, "Servicio " + (z.servicio.isEmpty() ? "" : z.servicio + " ")
                            + (z.frecuencia.isEmpty() ? "" : "en " + z.frecuencia));
                break;
            case NOTAM:
                frase(b, "NOTAM " + z.identificador
                        + (z.tipo.isEmpty() ? "" : ", código Q" + z.tipo) + " ("
                        + Grupos.nombre(z.grupo()).toLowerCase(Locale.ROOT) + ")");
                frase(b, "Va desde " + desde + " hasta " + hasta);
                vigencia(b, z);
                if (!z.horario.isEmpty())
                    frase(b, "Horario, en UTC: " + z.horario + ". Compruébelo en el texto");
                if (!z.servicio.isEmpty())
                    frase(b, "Lo emite " + z.servicio);
                break;
            default:
                frase(b, Grupos.nombre(z.grupo())
                        + (z.capa.isEmpty() ? "" : " (zona de la capa " + z.capa + " de ENAIRE)"));
                frase(b, "Va desde " + desde + " hasta " + hasta);
                vigencia(b, z);
                if (!z.motivo.isEmpty())
                    frase(b, "Motivo: " + motivos(z.motivo));
                if (!z.horario.isEmpty())
                    frase(b, "Horario: " + z.horario);
                break;
        }
        if (!z.mensaje.isEmpty())
            b.append('\n').append(z.mensaje.trim()).append('\n');
        final String contacto = unir(unir(z.contacto, z.telefono.replace(";", " · ")), z.correo);
        if (!contacto.isEmpty())
            b.append("\nContacto: ").append(contacto).append('\n');
        if (!z.web.isEmpty())
            b.append(z.origen == Zona.Origen.UAS ? "\nDocumento oficial: " : "\nMás información: ")
                    .append(z.web).append('\n');
        // Del espacio aéreo y de las zonas UAS de aeródromo (capa Aero de ENAIRE), que es lo que
        // se toca casi siempre: la ATZ o el CTR salen en las dos capas.
        if (z.origen == Zona.Origen.AEREO
                || z.origen == Zona.Origen.UAS && "Aero".equals(z.capa)) {
            final String oaci = tabla.oaciEn(z.identificador, z.nombre);
            if (oaci != null)
                b.append('\n').append(tabla.bloque(oaci)).append('\n');
        }
        if (z.origen == Zona.Origen.UAS)
            b.append("\nLa responsabilidad del vuelo es del piloto: confirme la zona en ENAIRE"
                    + " Drones antes de volar.\n");
        b.append('\n').append(FUENTE_ENAIRE);
        if (z.origen == Zona.Origen.NOTAM)
            b.append(" La fuente oficial de los NOTAM es Ícaro.");
        return new Ficha(z.titulo(), z.grupo(), b.toString(), z.id);
    }

    /** Añade una frase terminada en punto, salvo si ya termina en signo. */
    private static void frase(StringBuilder b, String texto) {
        final String t = texto.trim();
        if (t.isEmpty())
            return;
        if (b.length() > 0 && b.charAt(b.length() - 1) != '\n')
            b.append(' ');
        b.append(t);
        if (!t.endsWith(".") && !t.endsWith("?"))
            b.append('.');
    }

    private static void vigencia(StringBuilder b, Zona z) {
        if (z.desde != 0 || z.hasta != 0)
            frase(b, "En vigor " + (z.desde == 0 ? "sin fecha de inicio" : "desde el "
                    + utc(z.desde, "")) + (z.hasta == 0 ? ", sin fecha de fin"
                            : " hasta el " + utc(z.hasta, "")));
    }

    /**
     * Para el selector de ATAK: nombre y límites, los dos en la misma unidad. En metros si los dos
     * se publican en metros (o son la superficie); si no, en pies.
     */
    public static String rotuloSelector(Zona z) {
        final boolean metros = (z.suelo.enMetros || !z.suelo.presente()
                || z.suelo.referencia == Limite.Referencia.SUPERFICIE)
                && (z.techo.enMetros || !z.techo.presente());
        return z.titulo() + " (" + Grupos.nombre(z.grupo()) + "): "
                + z.suelo.corto(metros, "SFC") + " – " + z.techo.corto(metros, "sin techo");
    }

    /** Los códigos de motivo de ED-318, uno o varios. El que no se conoce queda como viene. */
    static String motivos(String codigos) {
        final StringBuilder b = new StringBuilder();
        for (String c : codigos.split("[,;|]")) {
            if (b.length() > 0)
                b.append(", ");
            b.append(motivo(c.trim()));
        }
        return b.toString();
    }

    private static String motivo(String codigo) {
        switch (codigo) {
            case "AIR_TRAFFIC":
                return "tráfico aéreo";
            case "SENSITIVE":
                return "instalación sensible";
            case "PRIVACY":
                return "privacidad";
            case "POPULATION":
                return "población";
            case "NATURE":
                return "medio ambiente";
            case "NOISE":
                return "ruido";
            case "EMERGENCY":
                return "emergencia";
            case "FOREIGN_TERRITORY":
                return "territorio extranjero";
            case "OTHER":
                return "otros";
            default:
                return codigo;
        }
    }

    public static Ficha de(Punto p) {
        final StringBuilder b = new StringBuilder();
        if (!p.identificador.equals(p.titulo()))
            linea(b, "Identificador", p.identificador);
        linea(b, "Tipo", p.tipo);
        linea(b, "Uso", p.uso);
        linea(b, "Localidad", p.localidad);
        linea(b, "Elevación", p.elevacion);
        linea(b, "Horario", p.horario);
        linea(b, "Titular", p.titular);
        linea(b, "Teléfono", p.telefono);
        linea(b, "Correo", p.correo);
        linea(b, "Coordinación de drones", unir(unir(p.telefonoUas, p.correoUas), p.webUas));
        linea(b, "Antelación del aviso", antelacion(p.antelacion));
        linea(b, "Notas", p.notas);
        b.append('\n').append(FUENTE_ENAIRE);
        return new Ficha(p.titulo(), p.grupo, b.toString());
    }

    /** P7D, «7 días»; PT48H, «48 horas». Lo demás, tal cual. */
    static String antelacion(String iso) {
        final Matcher m = Pattern.compile("P(?:(\\d+)D|T(\\d+)H)").matcher(iso);
        if (!m.matches())
            return iso;
        final String n = m.group(1) != null ? m.group(1) : m.group(2);
        final String unidad = m.group(1) != null ? " día" : " hora";
        return n + unidad + ("1".equals(n) ? "" : "s");
    }

    public static Ficha de(Boletin b) {
        final StringBuilder t = new StringBuilder();
        linea(t, "Observado", b.observado == 0 ? "hora no informada"
                : fechaLocal(b.observado) + " (hora local)");
        linea(t, "Viento", b.textoViento());
        linea(t, "Visibilidad", b.textoVisibilidad());
        linea(t, "Techo de nubes", b.textoTecho());
        linea(t, "Temperatura", valor(b.temperatura, "%.0f °C"));
        linea(t, "Punto de rocío", valor(b.rocio, "%.0f °C"));
        linea(t, "QNH", valor(b.presion, "%.0f hPa"));
        t.append('\n').append(b.metar).append("\n\n");
        t.append(b.tafNoDisponible ? "TAF no disponible: ha fallado su descarga."
                : b.taf.isEmpty() ? "Este aeródromo no publica TAF."
                        : Boletin.tafPorLineas(b.taf));
        t.append("\n\nFuente: aviationweather.gov (NOAA).");
        return new Ficha(b.nombre.isEmpty() ? b.oaci : b.oaci + " · " + b.nombre, b.grupo(),
                t.toString());
    }

    private static String valor(double v, String formato) {
        return Double.isNaN(v) ? "no informado" : String.format(Locale.ROOT, formato, v);
    }

    private static final String NO_ES_INVENTARIO = "No es un inventario completo: puede haber"
            + " obstáculos y tendidos que no aparecen. Mire siempre el terreno antes de volar.";

    public static Ficha de(Obstaculos.Uno o) {
        final StringBuilder b = new StringBuilder();
        frase(b, Grupos.nombre(o.grupo()) + ": " + Textos.numero(o.altura)
                + " m de altura sobre el terreno");
        frase(b, Double.isNaN(o.cota) ? "La cota de la parte superior no se publica"
                : "La parte superior está a " + Textos.numero(o.cota)
                        + " m sobre el nivel del mar");
        frase(b, String.format(Locale.ROOT, "Posición: %.5f, %.5f", o.lat, o.lon));
        b.append("\n\n").append(NO_ES_INVENTARIO).append("\n\n").append(FUENTE_ENAIRE)
                .append(" Solo los obstáculos que publica el AIP.");
        return new Ficha(Math.round(o.altura) + " m de altura", o.grupo(), b.toString());
    }

    public static Ficha de(Tendido t) {
        return new Ficha("Tendido eléctrico", t.grupo(),
                "ATENCIÓN: LA ALTURA NO ESTÁ PUBLICADA. El dato solo dice por dónde pasa la línea,"
                        + " no la altura de los apoyos ni de los cables, ni si se puede pasar por"
                        + " encima.\n\n" + NO_ES_INVENTARIO + "\n\nFuente: Base Topográfica"
                        + " Nacional, © Instituto Geográfico Nacional. Licencia CC BY 4.0.");
    }
}
