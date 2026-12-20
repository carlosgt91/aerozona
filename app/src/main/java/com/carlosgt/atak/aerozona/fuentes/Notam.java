package com.carlosgt.atak.aerozona.fuentes;

import com.carlosgt.atak.aerozona.modelo.Limite;
import com.carlosgt.atak.aerozona.modelo.Parte;
import com.carlosgt.atak.aerozona.modelo.Zona;
import com.carlosgt.atak.aerozona.red.Copia;
import com.carlosgt.atak.aerozona.red.Json;
import com.carlosgt.atak.aerozona.red.Red;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Áreas de NOTAM que interesan a los UAS, de todo el país (unas 700 y 1 MB). La fuente oficial de
 * los NOTAM es Ícaro, y la ficha lo dice. Se entregan también los que aún no han empezado: quien
 * los muestra decide por la hora.
 */
public final class Notam extends Copia<List<Zona>> {

    static final long CADUCIDAD_MS = 30L * 60 * 1000;
    private static final String SERVICIO =
            "insigniads/rest/services/DINAMIC/UAS_NOTAM_SRV_DATA_V1";
    private static final String CAMPOS = "OBJECTID,notamId,itemA,itemB,itemC,itemD,itemE,itemF,"
            + "itemG,qcode,areaSactaName";
    private static final long TOPE = 32L * 1024 * 1024;

    public Notam(File carpeta) {
        super(new File(carpeta, "notam.json.gz"), CADUCIDAD_MS);
    }

    @Override
    protected void descargar(OutputStream salida) throws IOException {
        Red.volcar(url(), salida, TOPE);
    }

    static String url() {
        return ArcGis.mas(ArcGis.consulta(SERVICIO, 1, "1=1", CAMPOS), "maxAllowableOffset",
                "0.0001").toString();
    }

    @Override
    protected List<Zona> interpretar(InputStream entrada) throws IOException {
        final List<Zona> zonas = new ArrayList<>();
        final Json j = json(entrada);
        ArcGis.recorrer(j, (a, g) -> {
            final Zona z = zona(a, g);
            if (z != null)
                zonas.add(z);
        });
        j.terminar();
        return zonas;
    }

    static Zona zona(Map<String, Object> a, Map<String, Object> g) {
        final List<Parte> partes = Parte.deArcGis(ArcGis.anillos(g));
        if (partes.isEmpty())
            return null;
        final Zona z = new Zona(Zona.Origen.NOTAM, "notam:" + Json.texto(a, "OBJECTID"));
        z.partes = partes;
        z.identificador = Json.texto(a, "notamId");
        z.nombre = Html.nombre(Json.texto(a, "areaSactaName"));
        z.tipo = Json.texto(a, "qcode");
        z.servicio = Json.texto(a, "itemA");
        z.desde = ArcGis.fecha(a, "itemB");
        z.hasta = ArcGis.fecha(a, "itemC");
        z.horario = Json.texto(a, "itemD");
        z.mensaje = Json.texto(a, "itemE");
        z.suelo = Limite.leer(Json.texto(a, "itemF"));
        z.techo = Limite.leer(Json.texto(a, "itemG"));
        return z;
    }
}
