package com.carlosgt.atak.aerozona.fuentes;

import com.carlosgt.atak.aerozona.modelo.Boletin;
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
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** METAR y TAF de una caja, de la API pública de aviationweather.gov. */
public final class Metar extends Copia<List<Boletin>> {

    static final long CADUCIDAD_MS = 60L * 60 * 1000;
    private static final String RAIZ = "https://aviationweather.gov/api/data/";

    private final Caja caja;

    /** Un fichero por caja; quien llama borra los que ya no usa. */
    public Metar(File carpeta, Caja caja) {
        super(new File(carpeta, "metar_" + lados(caja, "_") + ".json.gz"), CADUCIDAD_MS);
        this.caja = caja;
    }

    private static String lados(Caja c, String separador) {
        return String.format(Locale.ROOT, "%.2f%s%.2f%s%.2f%s%.2f", c.sur, separador, c.oeste,
                separador, c.norte, separador, c.este);
    }

    @Override
    protected void descargar(OutputStream salida) throws IOException {
        final byte[] metar = pedir("metar");
        byte[] taf;
        try {
            taf = pedir("taf");
            Json.leer(new String(taf, StandardCharsets.UTF_8));
        } catch (ErrorRed e) {
            taf = "null".getBytes(StandardCharsets.UTF_8); // el METAR vale igual sin TAF
        }
        salida.write("{\"metar\":".getBytes(StandardCharsets.UTF_8));
        salida.write(metar);
        salida.write(",\"taf\":".getBytes(StandardCharsets.UTF_8));
        salida.write(taf);
        salida.write('}');
    }

    private byte[] pedir(String tipo) throws IOException {
        try {
            return Red.leer(RAIZ + tipo + "?format=json&bbox=" + lados(caja, ","));
        } catch (ErrorRed e) {
            if (e.codigo == 204) // así contesta cuando no hay ninguna estación en la caja
                return "[]".getBytes(StandardCharsets.UTF_8);
            throw e;
        }
    }

    @Override
    protected List<Boletin> interpretar(InputStream entrada) throws IOException {
        final List<Boletin> boletines = new ArrayList<>();
        final Map<String, Map<String, Object>> tafs = new HashMap<>();
        final boolean[] sinTaf = { false };
        final Json json = json(entrada);
        json.objeto((clave, j) -> {
            if (!j.esLista()) {
                sinTaf[0] |= "taf".equals(clave);
                j.saltar();
                return;
            }
            j.lista(valor -> {
                final Map<String, Object> m = Json.mapa(valor);
                final String oaci = Json.texto(m, "icaoId");
                if ("taf".equals(clave)) {
                    if (!tafs.containsKey(oaci))
                        tafs.put(oaci, m);
                    return;
                }
                final Boletin b = boletin(m);
                if (b != null)
                    boletines.add(b);
            });
        });
        json.terminar();
        for (Boletin b : boletines) {
            b.tafNoDisponible = sinTaf[0];
            b.taf = Json.texto(tafs.get(b.oaci), "rawTAF");
        }
        return boletines;
    }

    /** Null sin indicativo o sin coordenadas. */
    static Boletin boletin(Map<String, Object> m) {
        final String oaci = Json.texto(m, "icaoId");
        final double lat = Json.numero(m, "lat"), lon = Json.numero(m, "lon");
        if (oaci.isEmpty() || Double.isNaN(lat) || Double.isNaN(lon))
            return null;
        final Boletin b = new Boletin(oaci, lat, lon);
        b.nombre = Json.texto(m, "name");
        b.categoria = Json.texto(m, "fltCat").toUpperCase(Locale.ROOT);
        final double hora = Json.numero(m, "obsTime");
        b.observado = Double.isNaN(hora) ? 0L : (long) hora * 1000L;
        b.temperatura = Json.numero(m, "temp");
        b.rocio = Json.numero(m, "dewp");
        b.presion = Json.numero(m, "altim");
        b.vientoVariable = "VRB".equalsIgnoreCase(Json.texto(m, "wdir"));
        b.viento = Json.numero(m, "wdir");
        b.velocidad = Json.numero(m, "wspd");
        b.racha = Json.numero(m, "wgst");
        final String visibilidad = Json.texto(m, "visib");
        b.visibilidadOMas = visibilidad.endsWith("+");
        try {
            b.visibilidadKm = Double.parseDouble(visibilidad.replace("+", "")) * 1.609344d;
        } catch (NumberFormatException e) {
            b.visibilidadKm = Double.NaN;
        }
        b.techoPies = techo(Json.lista(m.get("clouds")));
        b.metar = Json.texto(m, "rawOb");
        return b;
    }

    /** La base más baja de las capas que cierran el cielo; NaN si no hay ninguna. */
    static double techo(List<?> nubes) {
        double techo = Double.NaN;
        if (nubes == null)
            return techo;
        for (Object o : nubes) {
            final Map<String, Object> capa = Json.mapa(o);
            final String cubierta = Json.texto(capa, "cover");
            final double base = Json.numero(capa, "base");
            final boolean cierra = "BKN".equals(cubierta) || "OVC".equals(cubierta)
                    || "OVX".equals(cubierta);
            if (cierra && !Double.isNaN(base) && !(base >= techo))
                techo = base;
        }
        return techo;
    }
}
