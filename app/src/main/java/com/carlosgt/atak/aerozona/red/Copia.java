package com.carlosgt.atak.aerozona.red;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Un dato que se descarga, se guarda comprimido y se vuelve a pedir cuando caduca. La copia solo
 * se sustituye después de leer entera la descarga nueva: una cortada nunca pasa por buena. Si la
 * red falla, sirve la copia anterior y se dice que es la anterior.
 */
public abstract class Copia<T> {

    /** El dato, cuándo se descargó y, si no se pudo renovar, por qué. */
    public static final class Resultado<T> {
        public final T datos;
        public final long descargado;
        public final Exception fallo;

        public Resultado(T datos, long descargado, Exception fallo) {
            this.datos = datos;
            this.descargado = descargado;
            this.fallo = fallo;
        }
    }

    private final File fichero;
    private final long caducidadMs;

    protected Copia(File fichero, long caducidadMs) {
        this.fichero = fichero;
        this.caducidadMs = caducidadMs;
    }

    /** Descarga el dato y lo escribe en {@code salida}, que ya comprime. */
    protected abstract void descargar(OutputStream salida) throws IOException;

    /** Lee el dato guardado. Tiene que fallar si está incompleto. */
    protected abstract T interpretar(InputStream entrada) throws IOException;

    public final boolean guardada() {
        return fichero.isFile() && fichero.length() > 0;
    }

    public final boolean caducada() {
        final long edad = System.currentTimeMillis() - fichero.lastModified();
        // Una fecha futura (reloj cambiado) tampoco vale.
        return !guardada() || edad >= caducidadMs || edad < -60_000L;
    }

    /** @param red si se puede usar la red; sin ella solo se mira el disco */
    public final Resultado<T> obtener(boolean red) throws IOException {
        Exception fallo = null;
        if (red && caducada()) {
            try {
                final T datos = renovar();
                return new Resultado<>(datos, fichero.lastModified(), null);
            } catch (IOException e) {
                if (!guardada())
                    throw e;
                fallo = e;
            }
        }
        if (!guardada())
            throw new ErrorRed(ErrorRed.Motivo.SIN_DESCARGAR, "sin descargar");
        try {
            return new Resultado<>(abrir(fichero), fichero.lastModified(), fallo);
        } catch (IOException e) {
            // Una copia dañada no se arregla sola: fuera, y la próxima vez se descarga.
            borrar(fichero);
            throw e;
        }
    }

    private T renovar() throws IOException {
        final File carpeta = fichero.getParentFile();
        if (!carpeta.isDirectory() && !carpeta.mkdirs())
            throw new IOException("no se puede crear la carpeta de datos");
        final File temporal = new File(carpeta, fichero.getName() + ".tmp");
        try {
            try (FileOutputStream f = new FileOutputStream(temporal)) {
                final GZIPOutputStream gz = new GZIPOutputStream(new BufferedOutputStream(f));
                descargar(gz);
                gz.finish();
                gz.flush();
                f.getFD().sync();
            }
            final T datos = abrir(temporal);
            if (!temporal.renameTo(fichero))
                throw new IOException("no se puede guardar el dato");
            return datos;
        } finally {
            borrar(temporal);
        }
    }

    private T abrir(File f) throws IOException {
        try (InputStream in = new BufferedInputStream(
                new GZIPInputStream(new FileInputStream(f), 16384), 16384)) {
            return interpretar(in);
        } catch (RuntimeException e) {
            throw new ErrorRed(ErrorRed.Motivo.RESPUESTA, "dato ilegible");
        }
    }

    private static void borrar(File f) {
        if (f.exists() && !f.delete())
            f.deleteOnExit();
    }

    protected static Json json(InputStream in) {
        return new Json(new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)));
    }
}
