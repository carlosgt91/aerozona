package com.carlosgt.atak.aerozona.fuentes;

import com.carlosgt.atak.aerozona.modelo.Limite;
import com.carlosgt.atak.aerozona.modelo.Parte;
import com.carlosgt.atak.aerozona.modelo.Textos;
import com.carlosgt.atak.aerozona.modelo.Zona;
import com.carlosgt.atak.aerozona.red.Copia;
import com.carlosgt.atak.aerozona.red.ErrorRed;
import com.carlosgt.atak.aerozona.red.Json;
import com.carlosgt.atak.aerozona.red.Red;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Espacio aéreo de todo el país que está a alturas de dron, con su frecuencia: CTR, ATZ, FIZ,
 * RMZ, TMZ, zonas P, R, D, TRA y TSA, y actividades deportivas (ENR 5.5). Casi todos
 * los TMA se quedan fuera porque su suelo está muy por encima.
 */
public final class EspacioAereo extends Copia<List<Zona>> {

    static final long CADUCIDAD_MS = 7L * 24 * 3600 * 1000;
    private static final String SERVICIO =
            "insignias/rest/services/INSIGNIA_VIGOR/Aero_APP_VIGOR_Airspace_V_5";
    private static final int DEPORTE = 22;
    /** CTR, ATZ y FIZ, zonas P/R/D, deportes, RMZ y TMZ. */
    private static final int[] CAPAS = { 6, 5, 4, DEPORTE, 2, 3 };
    private static final String CAMPOS = "OBJECTID,IDENT_TXT,NAME_TXT,TYPE_CODE,CLASS,NIVEL_INF,"
            + "NIVEL_SUP,TYPE_CODE_SERVICE,FREQTRANS_VAL,FREQ_UOM,WORKHR_CODE,WORKHRRMK_TXT,"
            + "REMARKS_TXT,TYPE_CODE_ACTIVITY,OPERATOR_ACTIVITY,IDENT_TXT_ACTIVITY";
    private static final long TOPE_POR_CAPA = 32L * 1024 * 1024;
    /** Un suelo publicado más alto que esto no le importa a un dron. */
    private static final double SUELO_MAXIMO_FT = 5000d;

    public EspacioAereo(File carpeta) {
        super(new File(carpeta, "espacio_aereo.json.gz"), CADUCIDAD_MS);
    }

    /** {"6":respuesta,"5":respuesta,…}. */
    @Override
    protected void descargar(OutputStream salida) throws IOException {
        char separador = '{';
        for (int capa : CAPAS) {
            salida.write((separador + "\"" + capa + "\":").getBytes(StandardCharsets.UTF_8));
            Red.volcar(url(capa), salida, TOPE_POR_CAPA);
            separador = ',';
        }
        salida.write('}');
    }

    static String url(int capa) {
        return ArcGis.mas(ArcGis.consulta(SERVICIO, capa, "1=1", CAMPOS), "maxAllowableOffset",
                "0.0003").toString();
    }

    @Override
    protected List<Zona> interpretar(InputStream entrada) throws IOException {
        final List<Zona> zonas = new ArrayList<>();
        // La misma zona sale en más de una capa (una FIZ que además es RMZ): cuenta una vez.
        final Set<String> vistas = new HashSet<>();
        final int[] capas = { 0 };
        final Json json = json(entrada);
        json.objeto((capa, j) -> {
            capas[0]++;
            final boolean deporte = Integer.toString(DEPORTE).equals(capa);
            ArcGis.recorrer(j, (a, g) -> {
                final Zona z = zona(deporte, a, g);
                if (z != null && alcanzable(z) && vistas.add(z.id))
                    zonas.add(z);
            });
        });
        json.terminar();
        if (capas[0] != CAPAS.length)
            throw new ErrorRed(ErrorRed.Motivo.RESPUESTA, "faltan capas");
        return zonas;
    }

    static Zona zona(boolean deporte, Map<String, Object> a, Map<String, Object> g) {
        final List<Parte> partes = Parte.deArcGis(ArcGis.anillos(g));
        if (partes.isEmpty())
            return null;
        final Zona z = new Zona(Zona.Origen.AEREO,
                (deporte ? "deporte:" : "aereo:") + Json.texto(a, "OBJECTID"));
        z.partes = partes;
        z.identificador = Json.texto(a, deporte ? "IDENT_TXT_ACTIVITY" : "IDENT_TXT");
        z.nombre = Html.nombre(Json.texto(a, deporte ? "OPERATOR_ACTIVITY" : "NAME_TXT"));
        z.tipo = deporte ? "DEPORTE" : Json.texto(a, "TYPE_CODE");
        z.clase = Json.texto(a, deporte ? "TYPE_CODE_ACTIVITY" : "CLASS");
        z.servicio = Json.texto(a, "TYPE_CODE_SERVICE");
        z.frecuencia = frecuencia(Json.texto(a, "FREQTRANS_VAL"), Json.texto(a, "FREQ_UOM"));
        z.horario = Textos.unir(Json.texto(a, "WORKHR_CODE"),
                Html.texto(Json.texto(a, "WORKHRRMK_TXT")));
        z.mensaje = Html.texto(Json.texto(a, "REMARKS_TXT"));
        z.suelo = Limite.leer(Json.texto(a, "NIVEL_INF"));
        z.techo = Limite.leer(Json.texto(a, "NIVEL_SUP"));
        return z;
    }

    static boolean alcanzable(Zona z) {
        return z.suelo.referencia != Limite.Referencia.NIVEL_DE_VUELO
                && !(z.suelo.pies() > SUELO_MAXIMO_FT);
    }

    /**
     * ENAIRE marca con «C» los canales de 8,33 kHz, cuyo nombre no es la portadora: el 128.955
     * emite en 128.950. Se dan los dos, porque hay equipos que piden uno y equipos que piden otro.
     */
    static String frecuencia(String valor, String unidad) {
        if (valor.isEmpty())
            return "";
        if (!"C".equalsIgnoreCase(unidad))
            return valor + " MHz";
        final long khz;
        try {
            khz = Math.round(Double.parseDouble(valor.replace(',', '.')) * 1000d);
        } catch (NumberFormatException e) {
            return valor;
        }
        final long resto = khz % 25L;
        // Nombres x05, x10 y x15: portadoras en el primer, segundo y tercer tercio de 25 kHz.
        if (resto != 5L && resto != 10L && resto != 15L)
            return valor + (resto == 0L ? " MHz" : " (canal de 8,33)");
        final double portadora = (khz - resto + (resto / 5L - 1L) * 25d / 3d) / 1000d;
        return String.format(Locale.ROOT, "%s (canal de 8,33 → %.4f MHz)", valor, portadora);
    }
}
