package com.carlosgt.atak.aerozona.fuentes;

import com.carlosgt.atak.aerozona.modelo.Tendido;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.InflaterInputStream;

/**
 * Tendidos eléctricos de la Base Topográfica Nacional del IGN (CC-BY 4.0), del fichero que genera
 * {@code tools/tendidos.py}: cabecera «TEN1», índice de cuadrados de medio grado y un bloque zlib
 * por cuadrado. Solo se descomprimen los que hacen falta.
 *
 * <p>La fuente no da la altura de apoyos ni cables: dice por dónde pasan, no si se libran.
 */
public final class Tendidos {

    private static final double LADO = 0.5d;
    private static final int MARCA = 0x54454E31; // TEN1
    private static final int CUADRADOS_MAXIMOS = 5000;
    private static final int BLOQUE_MAXIMO = 8 * 1024 * 1024;

    /** Abre el fichero desde el principio, cuantas veces se pida. */
    public interface Origen {
        InputStream abrir() throws IOException;
    }

    private final Origen origen;
    private final int[] fila, columna, posicion, longitud;

    public Tendidos(Origen origen) throws IOException {
        this.origen = origen;
        try (DataInputStream d = new DataInputStream(new BufferedInputStream(origen.abrir()))) {
            final boolean nuestro = d.readInt() == MARCA;
            final int n = nuestro ? d.readInt() : -1;
            if (n < 0 || n > CUADRADOS_MAXIMOS)
                throw ilegible();
            fila = new int[n];
            columna = new int[n];
            posicion = new int[n];
            longitud = new int[n];
            for (int i = 0; i < n; i++) {
                fila[i] = d.readShort();
                columna[i] = d.readShort();
                posicion[i] = d.readInt();
                longitud[i] = d.readInt();
                if (posicion[i] < 0 || longitud[i] < 0 || longitud[i] > BLOQUE_MAXIMO)
                    throw ilegible();
            }
        }
    }

    /** Los que tocan la caja. */
    public List<Tendido> en(Caja c) throws IOException {
        final List<Tendido> dentro = new ArrayList<>();
        // Un tramo se guarda en el cuadrado donde empieza y puede acabar en el de al lado.
        final Caja margen = c.ampliada(0d, 0.1d);
        for (int i = 0; i < fila.length; i++) {
            final double sur = fila[i] * LADO, oeste = columna[i] * LADO;
            if (sur > margen.norte || sur + LADO < margen.sur || oeste > margen.este
                    || oeste + LADO < margen.oeste)
                continue;
            for (Tendido t : cuadrado(i))
                if (t.toca(c.sur, c.oeste, c.norte, c.este))
                    dentro.add(t);
        }
        return dentro;
    }

    private List<Tendido> cuadrado(int i) throws IOException {
        final byte[] b = descomprimir(bloque(i));
        final Cursor cur = new Cursor(b);
        final int lineas = cur.entero();
        final List<Tendido> salida = new ArrayList<>(Math.min(lineas, 10_000));
        for (int k = 0; k < lineas; k++) {
            final int tension = cur.octeto();
            final int n = cur.entero();
            if (n > b.length) // cada vértice ocupa al menos dos octetos
                throw ilegible();
            final double[] lat = new double[n], lon = new double[n];
            long y = fila[i] * 50_000L, x = columna[i] * 50_000L;
            for (int j = 0; j < n; j++) {
                y += cur.conSigno();
                x += cur.conSigno();
                lat[j] = y / 1e5;
                lon[j] = x / 1e5;
            }
            if (n > 1)
                salida.add(new Tendido("tendido:" + fila[i] + "_" + columna[i] + "_" + k,
                        tension >= 0 && tension <= 4 ? tension : 0, lat, lon));
        }
        return salida;
    }

    private byte[] bloque(int i) throws IOException {
        final byte[] z = new byte[longitud[i]];
        try (DataInputStream d = new DataInputStream(origen.abrir())) {
            long quedan = 8L + 12L * fila.length + posicion[i];
            while (quedan > 0) {
                final long n = d.skip(quedan);
                if (n > 0)
                    quedan -= n;
                else if (d.read() >= 0)
                    quedan--;
                else
                    throw new EOFException("tendidos cortados");
            }
            d.readFully(z);
        }
        return z;
    }

    private static byte[] descomprimir(byte[] z) throws IOException {
        final ByteArrayOutputStream b = new ByteArrayOutputStream(z.length * 3);
        try (InputStream in = new InflaterInputStream(new ByteArrayInputStream(z))) {
            final byte[] trozo = new byte[8192];
            for (int n = in.read(trozo); n > 0; n = in.read(trozo)) {
                if (b.size() + n > BLOQUE_MAXIMO)
                    throw ilegible();
                b.write(trozo, 0, n);
            }
        }
        return b.toByteArray();
    }

    private static IOException ilegible() {
        return new IOException("tendidos ilegibles");
    }

    /** Enteros de longitud variable, siete bits por octeto. */
    private static final class Cursor {
        private final byte[] b;
        private int pos;

        Cursor(byte[] b) {
            this.b = b;
        }

        int octeto() throws IOException {
            if (pos >= b.length)
                throw ilegible();
            return b[pos++];
        }

        int entero() throws IOException {
            int v = 0;
            for (int bits = 0; bits < 32; bits += 7) {
                final int o = octeto();
                v |= (o & 0x7F) << bits;
                if (o >= 0) {
                    if (v < 0)
                        throw ilegible();
                    return v;
                }
            }
            throw ilegible();
        }

        int conSigno() throws IOException {
            final int v = entero();
            return (v & 1) == 0 ? v >> 1 : -(v >> 1) - 1;
        }
    }
}
