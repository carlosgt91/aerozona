package com.carlosgt.atak.aerozona.red;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Servidor fingido: contesta lo que se le dice sin salir a la red. */
public final class Servidor {

    public interface Respuesta {
        String para(String url) throws IOException;
    }

    public static final List<String> pedidas = new ArrayList<>();
    public static int codigo = 200;
    /** Octetos que llegan antes de cortarse; -1, todos. */
    public static int corteEn = -1;
    public static boolean anunciaTamano = true, agotaElTiempo;

    private Servidor() {
    }

    public static void poner(Respuesta r) {
        pedidas.clear();
        codigo = 200;
        corteEn = -1;
        anunciaTamano = true;
        agotaElTiempo = false;
        Red.conector = url -> new Conexion(url, r);
    }

    private static final class Conexion extends HttpURLConnection {
        private final Respuesta r;
        private byte[] cuerpo;

        Conexion(URL u, Respuesta r) {
            super(u);
            this.r = r;
        }

        private byte[] cuerpo() throws IOException {
            if (cuerpo == null)
                cuerpo = r.para(url.toString()).getBytes(StandardCharsets.UTF_8);
            return cuerpo;
        }

        @Override
        public int getResponseCode() throws IOException {
            pedidas.add(url.toString());
            if (agotaElTiempo)
                throw new SocketTimeoutException();
            return codigo;
        }

        @Override
        public int getContentLength() {
            try {
                return anunciaTamano ? cuerpo().length : -1;
            } catch (IOException e) {
                return -1;
            }
        }

        @Override
        public InputStream getInputStream() throws IOException {
            final byte[] b = cuerpo();
            return new ByteArrayInputStream(b, 0, corteEn < 0 ? b.length : corteEn);
        }

        @Override
        public void connect() {
        }

        @Override
        public void disconnect() {
        }

        @Override
        public boolean usingProxy() {
            return false;
        }
    }
}
