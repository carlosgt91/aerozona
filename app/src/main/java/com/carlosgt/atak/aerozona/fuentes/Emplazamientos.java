package com.carlosgt.atak.aerozona.fuentes;

import com.carlosgt.atak.aerozona.modelo.Punto;
import com.carlosgt.atak.aerozona.modelo.Textos;
import com.carlosgt.atak.aerozona.red.Copia;
import com.carlosgt.atak.aerozona.red.ErrorRed;
import com.carlosgt.atak.aerozona.red.Json;
import com.carlosgt.atak.aerozona.red.Red;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Helipuertos y vuelo libre de todo el país (unos 240). */
public final class Emplazamientos extends Copia<List<Punto>> {

    static final String SERVICIO =
            "insigniads/rest/services/INSIGNIA_SRV/Aero_SRV_VIGOR_data_V4";
    static final long CADUCIDAD_MS = 7L * 24 * 3600 * 1000;
    private static final String FILTRO = "TYPE_CODE IN ('HP','AH') OR TIPO LIKE '%Paramotor%'"
            + " OR TIPO LIKE '%Planeador%'";
    private static final String CAMPOS = "OBJECTID,IDENT_TXT,NAME_TXT,TYPE_CODE,TIPO,CLASS,"
            + "SERVICINGCITY_TXT,ELEV_VAL,ELEV_UOM,WORKHR_CODE,WORKHRRMK_TXT,ADMINNAME_TXT,"
            + "OPERATOR,REMARKS_TXT,REMARKS_ACTIVITY,PHONE,EMAIL,UAS_PHONE,UAS_EMAIL,UAS_URL,"
            + "IntervalBefore";

    public Emplazamientos(File carpeta) {
        super(new File(carpeta, "emplazamientos.json.gz"), CADUCIDAD_MS);
    }

    @Override
    protected void descargar(OutputStream salida) throws IOException {
        Red.volcar(ArcGis.consulta(SERVICIO, 3, FILTRO, CAMPOS).toString(), salida,
                16L * 1024 * 1024);
    }

    @Override
    protected List<Punto> interpretar(InputStream entrada) throws IOException {
        final List<Punto> puntos = new ArrayList<>();
        final Json j = json(entrada);
        ArcGis.recorrer(j, (a, g) -> {
            final Punto p = punto(a, g);
            if (p != null)
                puntos.add(p);
        });
        j.terminar();
        // España siempre tiene helipuertos: vacío es que el servicio falla.
        if (puntos.isEmpty())
            throw new ErrorRed(ErrorRed.Motivo.RESPUESTA, "ENAIRE: ningún emplazamiento");
        return puntos;
    }

    static Punto punto(Map<String, Object> a, Map<String, Object> g) {
        final double lat = Json.numero(g, "y"), lon = Json.numero(g, "x");
        if (Double.isNaN(lat) || Double.isNaN(lon))
            return null;
        final String codigo = Json.texto(a, "TYPE_CODE");
        final Punto p = new Punto("punto:" + Json.texto(a, "OBJECTID"),
                "HP".equals(codigo) || "AH".equals(codigo) ? Punto.HELI : Punto.VUELO_LIBRE,
                lat, lon);
        p.identificador = Json.texto(a, "IDENT_TXT");
        p.nombre = Html.nombre(Json.texto(a, "NAME_TXT"));
        p.tipo = Json.texto(a, "TIPO").replace("Superficie & ", "");
        p.uso = Json.texto(a, "CLASS").toLowerCase(Locale.ROOT);
        p.localidad = Json.texto(a, "SERVICINGCITY_TXT");
        final double elevacion = Json.numero(a, "ELEV_VAL");
        if (!Double.isNaN(elevacion))
            p.elevacion = Math.round(elevacion) + " "
                    + Json.texto(a, "ELEV_UOM").toLowerCase(Locale.ROOT);
        p.horario = Textos.unir(Json.texto(a, "WORKHR_CODE"),
                Html.texto(Json.texto(a, "WORKHRRMK_TXT")));
        p.titular = Html.texto(Textos.unir(Json.texto(a, "ADMINNAME_TXT"),
                Json.texto(a, "OPERATOR")));
        p.notas = Html.texto(Textos.unir(Json.texto(a, "REMARKS_TXT"),
                Json.texto(a, "REMARKS_ACTIVITY")));
        p.telefono = Json.texto(a, "PHONE");
        p.correo = Json.texto(a, "EMAIL");
        p.telefonoUas = Json.texto(a, "UAS_PHONE");
        p.correoUas = Json.texto(a, "UAS_EMAIL");
        p.webUas = Json.texto(a, "UAS_URL");
        p.antelacion = Json.texto(a, "IntervalBefore");
        return p;
    }
}
