package com.carlosgt.atak.aerozona.fuentes;

import com.carlosgt.atak.aerozona.modelo.Limite;
import com.carlosgt.atak.aerozona.modelo.Parte;
import com.carlosgt.atak.aerozona.modelo.Zona;
import com.carlosgt.atak.aerozona.red.Copia;
import com.carlosgt.atak.aerozona.red.ErrorRed;
import com.carlosgt.atak.aerozona.red.Json;
import com.carlosgt.atak.aerozona.red.Red;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Zonas geográficas de UAS (RD 517/2024) de una cuadrícula. ENAIRE es titular de los datos y hay
 * que decirlo en cada ficha.
 */
public final class ZonasUas extends Copia<List<Zona>> {

    static final long CADUCIDAD_MS = 7L * 24 * 3600 * 1000;
    private static final String SERVICIO =
            "insigniads/rest/services/NSF_SRV/SRV_UAS_ZG_data_V2";
    private static final int[] CAPAS = { 0, 2, 3 };
    private static final String[] NOMBRES = { "Infraestructuras", "Aero", "Urbano" };
    private static final String CAMPOS = "OBJECTID,identifier,name,type,reasons,message,lower,"
            + "lowerReference,upper,upperReference,uom,contactName,email,phone,siteURL,validFrom,"
            + "validTo";
    /** Páginas pequeñas, para que ninguna pase del tope en memoria. */
    private static final int PAGINA = 500, PAGINAS_MAXIMAS = 40;

    private final Cuadricula cuadricula;

    public ZonasUas(File carpeta, Cuadricula cuadricula) {
        super(new File(carpeta, "uas_" + cuadricula.clave() + ".json.gz"), CADUCIDAD_MS);
        this.cuadricula = cuadricula;
    }

    /** {"Infraestructuras":[respuesta, …],"Aero":[…],"Urbano":[…]}. */
    @Override
    protected void descargar(OutputStream salida) throws IOException {
        for (int i = 0; i < CAPAS.length; i++) {
            escribir(salida, (i == 0 ? "{\"" : "],\"") + NOMBRES[i] + "\":[");
            int desde = 0;
            for (int n = 0; ; n++) {
                if (n == PAGINAS_MAXIMAS)
                    throw new ErrorRed(ErrorRed.Motivo.RESPUESTA, "demasiadas zonas");
                final byte[] cuerpo = Red.leer(url(CAPAS[i], desde));
                final ArcGis.Pagina p = ArcGis.recorrer(new Json(new InputStreamReader(
                        new ByteArrayInputStream(cuerpo), StandardCharsets.UTF_8)), (a, g) -> {
                        });
                if (n > 0)
                    escribir(salida, ",");
                salida.write(cuerpo);
                if (!p.hayMas || p.entidades == 0)
                    break;
                desde += p.entidades;
            }
        }
        escribir(salida, "]}");
    }

    private static void escribir(OutputStream o, String s) throws IOException {
        o.write(s.getBytes(StandardCharsets.UTF_8));
    }

    String url(int capa, int desde) {
        final double s = cuadricula.sur(), o = cuadricula.oeste();
        final StringBuilder u = ArcGis.consulta(SERVICIO, capa, "1=1", CAMPOS);
        ArcGis.mas(u, "geometry", String.format(Locale.ROOT, "%.4f,%.4f,%.4f,%.4f", o, s,
                o + Cuadricula.LADO, s + Cuadricula.LADO));
        ArcGis.mas(u, "geometryType", "esriGeometryEnvelope");
        ArcGis.mas(u, "spatialRel", "esriSpatialRelIntersects");
        ArcGis.mas(u, "inSR", "4326");
        // Unos 10 m: el contorno de una zona es una línea legal y apenas se simplifica.
        ArcGis.mas(u, "maxAllowableOffset", "0.0001");
        ArcGis.mas(u, "orderByFields", "OBJECTID");
        ArcGis.mas(u, "resultRecordCount", Integer.toString(PAGINA));
        ArcGis.mas(u, "resultOffset", Integer.toString(desde));
        return u.toString();
    }

    @Override
    protected List<Zona> interpretar(InputStream entrada) throws IOException {
        final List<Zona> zonas = new ArrayList<>();
        // ENAIRE publica algunas zonas dos veces, iguales en todo salvo el OBJECTID. Llegan
        // ordenadas, así que en todas las cuadrículas queda la misma: la de número menor.
        final Set<String> vistas = new HashSet<>();
        final int[] capas = { 0 };
        final Json json = json(entrada);
        json.objeto((capa, j) -> {
            capas[0]++;
            paginas(j, (a, g) -> {
                final Zona z = zona(capa, a, g);
                if (z != null && vistas.add(firma(capa, a, g)))
                    zonas.add(z);
            });
        });
        json.terminar();
        if (capas[0] != NOMBRES.length)
            throw new ErrorRed(ErrorRed.Motivo.RESPUESTA, "faltan capas");
        return zonas;
    }

    private static void paginas(Json j, ArcGis.Entidad visita) throws IOException {
        j.listaDeObjetos(pagina -> ArcGis.recorrer(pagina, visita));
    }

    private static String firma(String capa, Map<String, Object> a, Map<String, Object> g) {
        final StringBuilder b = new StringBuilder(capa);
        for (String k : new String[] { "identifier", "type", "lower", "lowerReference", "upper",
                "upperReference", "uom", "validFrom", "validTo" })
            b.append('|').append(a.get(k));
        return b.append('|').append(g.get("rings")).toString();
    }

    private static final Pattern NIVEL_INFERIOR =
            Pattern.compile("(?im)^\\s*Nivel inferior\\s*:\\s*(.+?)\\s*$");

    /**
     * El suelo tal como lo publica ENAIRE (Carlos, 18-12-2026). En las zonas de espacio aéreo
     * controlado el campo numérico lleva el escalón de 60 m en el que se puede volar a la vista
     * («desde 60 m AGL»), pero el texto dice «Nivel inferior: SFC»: manda el texto. Si no lo trae
     * o no se entiende, se queda el campo. La nota de los 60 m sigue en el mensaje de la ficha.
     */
    static Limite sueloPublicado(String mensaje, Limite campo) {
        final Matcher m = NIVEL_INFERIOR.matcher(mensaje == null ? "" : mensaje);
        if (!m.find())
            return campo;
        final Limite texto = Limite.leer(m.group(1));
        return texto.presente() ? texto : campo;
    }

    static Zona zona(String capa, Map<String, Object> a, Map<String, Object> g) {
        final List<Parte> partes = Parte.deArcGis(ArcGis.anillos(g));
        if (partes.isEmpty())
            return null;
        // El OBJECTID solo es único dentro de su capa.
        final Zona z = new Zona(Zona.Origen.UAS, "uas:" + capa + ":" + Json.texto(a, "OBJECTID"));
        z.partes = partes;
        z.capa = capa;
        z.identificador = Json.texto(a, "identifier");
        z.nombre = Html.nombre(Json.texto(a, "name"));
        z.tipo = Json.texto(a, "type");
        z.motivo = Json.texto(a, "reasons");
        z.mensaje = Html.texto(Json.texto(a, "message"));
        // ENAIRE publica el entorno urbano en unas pocas zonas enormes sin nombre, con un
        // identificador que no dice nada («NPLONA»). Que el selector y la ficha digan qué es.
        if (z.nombre.isEmpty() && "Urbano".equals(capa))
            z.nombre = "Entorno urbano";
        final String resto = Html.resto(Json.texto(a, "name"));
        if (!resto.isEmpty() && !z.mensaje.contains(resto))
            z.mensaje = z.mensaje.isEmpty() ? resto : resto + "\n\n" + z.mensaje;
        final String unidad = Json.texto(a, "uom");
        z.suelo = sueloPublicado(z.mensaje,
                Limite.de(Json.numero(a, "lower"), unidad, Json.texto(a, "lowerReference")));
        z.techo = Limite.de(Json.numero(a, "upper"), unidad, Json.texto(a, "upperReference"));
        z.desde = ArcGis.fecha(a, "validFrom");
        z.hasta = ArcGis.fecha(a, "validTo");
        z.contacto = Json.texto(a, "contactName");
        z.correo = Json.texto(a, "email");
        z.telefono = Json.texto(a, "phone");
        z.web = Json.texto(a, "siteURL");
        return z;
    }
}
