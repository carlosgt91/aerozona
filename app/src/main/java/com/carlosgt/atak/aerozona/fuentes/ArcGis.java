package com.carlosgt.atak.aerozona.fuentes;

import com.carlosgt.atak.aerozona.red.ErrorRed;
import com.carlosgt.atak.aerozona.red.Json;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.List;
import java.util.Map;

/** Lo común a todas las consultas de los servicios ArcGIS de ENAIRE. */
final class ArcGis {

    private static final String RAIZ = "https://servais.enaire.es/";

    interface Entidad {
        void entidad(Map<String, Object> atributos, Map<String, Object> geometria)
                throws IOException;
    }

    /** Lo que hace falta saber de una página para pedir la siguiente. */
    static final class Pagina {
        int entidades;
        boolean hayMas;
    }

    private ArcGis() {
    }

    /** Consulta con geometría en WGS 84. Se completa con {@link #mas}. */
    static StringBuilder consulta(String servicio, int capa, String filtro, String campos) {
        final StringBuilder u = new StringBuilder(RAIZ).append(servicio).append("/MapServer/")
                .append(capa).append("/query?f=json");
        mas(u, "where", filtro);
        mas(u, "outFields", campos);
        mas(u, "outSR", "4326");
        mas(u, "returnGeometry", "true");
        return u;
    }

    static StringBuilder mas(StringBuilder u, String nombre, String valor) {
        try {
            return u.append('&').append(nombre).append('=')
                    .append(URLEncoder.encode(valor, "UTF-8"));
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e); // UTF-8 existe siempre
        }
    }

    /**
     * Recorre una respuesta sin tenerla entera en memoria. Un objeto «error», o la falta de
     * «features», es un fallo aunque el servidor haya contestado 200.
     */
    static Pagina recorrer(Json json, Entidad visita) throws IOException {
        final Pagina p = new Pagina();
        final boolean[] completa = { false };
        json.objeto((clave, j) -> {
            if ("features".equals(clave) && j.esLista()) {
                completa[0] = true;
                j.lista(valor -> {
                    p.entidades++;
                    final Map<String, Object> f = Json.mapa(valor);
                    final Map<String, Object> atributos =
                            f == null ? null : Json.mapa(f.get("attributes"));
                    final Map<String, Object> geometria =
                            f == null ? null : Json.mapa(f.get("geometry"));
                    if (atributos != null && geometria != null)
                        visita.entidad(atributos, geometria);
                });
            } else if ("error".equals(clave) && j.esObjeto()) {
                throw new ErrorRed(ErrorRed.Motivo.RESPUESTA,
                        "ENAIRE: " + Json.texto(Json.mapa(j.valor()), "message"));
            } else if ("exceededTransferLimit".equals(clave)) {
                p.hayMas = Boolean.TRUE.equals(j.valor());
            } else {
                j.saltar();
            }
        });
        if (!completa[0])
            throw new ErrorRed(ErrorRed.Motivo.RESPUESTA, "ENAIRE: respuesta sin datos");
        return p;
    }

    static List<?> anillos(Map<String, Object> geometria) {
        return Json.lista(geometria.get("rings"));
    }

    /** Milisegundos o fecha ISO; 0 si falta o no se entiende. */
    static long fecha(Map<String, Object> atributos, String clave) {
        final double n = Json.numero(atributos, clave);
        return Double.isNaN(n) ? Fechas.iso(Json.texto(atributos, clave)) : (long) n;
    }
}
