package com.carlosgt.atak.aerozona.fuentes;

import com.carlosgt.atak.aerozona.red.ErrorRed;
import com.carlosgt.atak.aerozona.red.Json;
import com.carlosgt.atak.aerozona.red.Red;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * AEMET OpenData. Cada consulta va en dos pasos: con la clave personal del usuario se pide la
 * ruta y AEMET contesta con la dirección temporal donde está el dato. La clave solo se envía a
 * opendata.aemet.es y nunca aparece en un mensaje de error.
 */
public final class Aemet {

    static final String BASE = "https://opendata.aemet.es/opendata/api/";

    /** Falta la clave o AEMET no la acepta. */
    public static final class SinClave extends IOException {
        SinClave(String detalle) {
            super(detalle);
        }
    }

    private final String clave;

    public Aemet(String clave) {
        this.clave = clave == null ? "" : clave.trim();
    }

    public boolean tieneClave() {
        return !clave.isEmpty();
    }

    /** Escribe en {@code salida} el dato de una ruta. En un hilo de trabajo. */
    public void volcar(String ruta, OutputStream salida, long tope) throws IOException {
        Red.volcar(datos(ruta), salida, tope);
    }

    /** La dirección del dato, que AEMET da en la primera respuesta. */
    private String datos(String ruta) throws IOException {
        if (!tieneClave())
            throw new SinClave("sin clave");
        final byte[] primera;
        try {
            primera = Red.leer(BASE + ruta + (ruta.contains("?") ? "&" : "?") + "api_key="
                    + codificar(clave));
        } catch (ErrorRed e) {
            if (e.codigo == 401 || e.codigo == 403)
                throw new SinClave("clave rechazada");
            throw e;
        }
        final Map<String, Object> m = Json.mapa(Json.leer(texto(primera)));
        if (m == null)
            throw new ErrorRed(ErrorRed.Motivo.RESPUESTA, "AEMET: respuesta ilegible");
        final String estado = Json.texto(m, "estado");
        if ("401".equals(estado) || "403".equals(estado))
            throw new SinClave("clave rechazada");
        final String url = Json.texto(m, "datos");
        if (!"200".equals(estado) || url.isEmpty())
            throw new ErrorRed(ErrorRed.Motivo.RESPUESTA, "AEMET: " + estado + " "
                    + Json.texto(m, "descripcion"));
        return url;
    }

    private static String codificar(String s) throws UnsupportedEncodingException {
        return URLEncoder.encode(s, "UTF-8");
    }

    /**
     * AEMET dice servir sus datos en ISO-8859-15, pero algunas rutas ya van en UTF-8. Lo que es
     * UTF-8 válido se lee como tal; lo demás, como ISO-8859-15.
     */
    public static String texto(byte[] b) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(b)).toString();
        } catch (CharacterCodingException e) {
            return new String(b, Charset.forName("ISO-8859-15"));
        }
    }

    /** Lo que se dice en el panel cuando algo de AEMET falla. */
    public static String explicar(Exception e) {
        if (e instanceof SinClave)
            return "falta la clave de AEMET o no es válida (Preferencias de herramientas →"
                    + " AeroZona)";
        return ErrorRed.explicar(e);
    }
}
