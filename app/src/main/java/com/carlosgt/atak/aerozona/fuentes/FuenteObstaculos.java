package com.carlosgt.atak.aerozona.fuentes;

import com.carlosgt.atak.aerozona.modelo.Obstaculos;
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
import java.util.Map;

/**
 * Obstáculos del AIP de todo el país. ENAIRE publica unos 190.000, pero la mayoría son árboles y
 * luces bajas junto a las pistas; la consulta deja unos 33.000. Se guardan ya reducidos.
 */
public final class FuenteObstaculos extends Copia<Obstaculos> {

    /** En una línea o un mástil, desde 10 m; el resto, desde 45. */
    private static final String FILTRO = "(TYPE IN ('Transmission Line','Pole','Catenary',"
            + "'Electrical System','Tower','Antenna','Windmill','Chimney','Crane')"
            + " AND VERTICALEXTENT>=10) OR (VERTICALEXTENT>=45 AND TYPE NOT IN"
            + " ('Tree','Vegetation','Natural Highpoint','Mobile Obstacle'))";
    private static final String CAMPOS = "OBJECTID,TYPE,VERTICALEXTENT,ELEVATION,UNIT";
    private static final int PAGINA = 5000, PAGINAS_MAXIMAS = 40;
    /** Muy por debajo de lo habitual: menos es que el servicio ha fallado a medias. */
    private static final int MINIMO = 15_000;

    public FuenteObstaculos(File carpeta) {
        super(new File(carpeta, "obstaculos.bin.gz"), Emplazamientos.CADUCIDAD_MS);
    }

    @Override
    protected void descargar(OutputStream salida) throws IOException {
        final Obstaculos todos = new Obstaculos();
        int desde = 0;
        for (int i = 0; ; i++) {
            if (i == PAGINAS_MAXIMAS)
                throw new ErrorRed(ErrorRed.Motivo.RESPUESTA, "ENAIRE: demasiados obstáculos");
            final byte[] cuerpo = Red.leer(url(desde));
            final int leidos = pagina(new ByteArrayInputStream(cuerpo), todos);
            // Hasta una página vacía: el servicio puede dar menos de las que se piden.
            if (leidos == 0)
                break;
            desde += leidos;
        }
        if (todos.total() < MINIMO)
            throw new ErrorRed(ErrorRed.Motivo.RESPUESTA, "ENAIRE: faltan obstáculos");
        todos.escribir(salida);
    }

    private static String url(int desde) {
        final StringBuilder u = ArcGis.consulta(Emplazamientos.SERVICIO, 43, FILTRO, CAMPOS);
        ArcGis.mas(u, "geometryPrecision", "5");
        ArcGis.mas(u, "orderByFields", "OBJECTID");
        ArcGis.mas(u, "resultRecordCount", Integer.toString(PAGINA));
        ArcGis.mas(u, "resultOffset", Integer.toString(desde));
        return u.toString();
    }

    static int pagina(InputStream in, Obstaculos todos) throws IOException {
        return ArcGis.recorrer(new Json(new InputStreamReader(in, StandardCharsets.UTF_8)),
                (a, g) -> obstaculo(a, g, todos)).entidades;
    }

    static void obstaculo(Map<String, Object> a, Map<String, Object> g, Obstaculos todos) {
        // Hoy todos vienen en metros; uno en pies se dibujaría tres veces más alto.
        final double k = "ft".equalsIgnoreCase(Json.texto(a, "UNIT")) ? 0.3048d : 1d;
        todos.poner(Json.numero(g, "y"), Json.numero(g, "x"),
                Obstaculos.clase(Json.texto(a, "TYPE")),
                Json.numero(a, "VERTICALEXTENT") * k, Json.numero(a, "ELEVATION") * k);
    }

    @Override
    protected Obstaculos interpretar(InputStream entrada) throws IOException {
        return Obstaculos.leer(entrada);
    }
}
