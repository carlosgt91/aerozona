package com.carlosgt.atak.aerozona.red;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;

import javax.net.ssl.SSLException;

/**
 * Descargas. Solo HTTPS, solo la respuesta 200 y siempre con tope de tamaño. Los mensajes de
 * error nunca llevan la dirección, que puede contener la clave de AEMET.
 */
public final class Red {

    public static final int TOPE_EN_MEMORIA = 4 * 1024 * 1024;
    private static final int ESPERA_CONEXION_MS = 10_000;
    private static final int ESPERA_LECTURA_MS = 20_000;

    /** Las pruebas la sustituyen para no salir a Internet. */
    interface Conector {
        HttpURLConnection abrir(URL url) throws IOException;
    }

    static volatile Conector conector = url -> (HttpURLConnection) url.openConnection();

    private Red() {
    }

    public static byte[] leer(String url) throws IOException {
        final ByteArrayOutputStream b = new ByteArrayOutputStream(16384);
        volcar(url, b, TOPE_EN_MEMORIA);
        return b.toByteArray();
    }

    /** Escribe el cuerpo en {@code salida}, que no se cierra. Falla si llega incompleto. */
    public static void volcar(String url, OutputStream salida, long tope) throws IOException {
        if (!url.startsWith("https://"))
            throw new ErrorRed(ErrorRed.Motivo.RESPUESTA, "dirección sin cifrar");
        HttpURLConnection c = null;
        try {
            c = conector.abrir(new URL(url));
            c.setConnectTimeout(ESPERA_CONEXION_MS);
            c.setReadTimeout(ESPERA_LECTURA_MS);
            c.setInstanceFollowRedirects(false);
            c.setRequestProperty("Accept", "application/json, */*");
            c.setRequestProperty("User-Agent", "AeroZona-ATAK");
            final int codigo = c.getResponseCode();
            if (codigo != HttpURLConnection.HTTP_OK)
                throw new ErrorRed(ErrorRed.Motivo.RESPUESTA, "respuesta " + codigo, codigo);
            // -1 cuando Android descomprime por su cuenta: entonces corta él.
            final int anunciado = c.getContentLength();
            long total = 0;
            try (InputStream in = c.getInputStream()) {
                final byte[] bloque = new byte[16384];
                for (int n = in.read(bloque); n >= 0; n = in.read(bloque)) {
                    total += n;
                    if (total > tope)
                        throw new ErrorRed(ErrorRed.Motivo.RESPUESTA, "respuesta demasiado grande");
                    salida.write(bloque, 0, n);
                }
            }
            if (anunciado >= 0 && total != anunciado)
                throw new ErrorRed(ErrorRed.Motivo.SIN_RED, "descarga cortada");
        } catch (ErrorRed e) {
            throw e;
        } catch (SocketTimeoutException e) {
            throw new ErrorRed(ErrorRed.Motivo.TIEMPO, "tiempo agotado");
        } catch (SSLException e) {
            throw new ErrorRed(ErrorRed.Motivo.CERTIFICADO, "fallo de TLS");
        } catch (IOException e) {
            throw new ErrorRed(ErrorRed.Motivo.SIN_RED, e.getClass().getSimpleName());
        } finally {
            if (c != null)
                c.disconnect();
        }
    }
}
