package com.carlosgt.atak.aerozona.modelo;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Obstáculos en columnas en vez de objetos: los 33.000 del país ocupan así unos 560 KB, y varios
 * MB como objetos.
 */
public final class Obstaculos {

    /** El orden es el byte guardado: los nuevos, al final. */
    public enum Clase {
        POSTE, TORRE, AEROGENERADOR, OTRO
    }

    public static final class Uno {
        public final double lat, lon;
        public final Clase clase;
        /** Altura sobre el terreno y cota de la parte superior, en metros. La cota puede ser NaN. */
        public final double altura, cota;

        Uno(double lat, double lon, Clase clase, double altura, double cota) {
            this.lat = lat;
            this.lon = lon;
            this.clase = clase;
            this.altura = altura;
            this.cota = cota;
        }

        public String grupo() {
            return "obst:" + clase.name();
        }

        /** Por posición y no por número de orden: la tabla se sustituye entera. */
        public String id() {
            return String.format(Locale.ROOT, "obst:%.5f_%.5f_%.1f", lat, lon, altura);
        }
    }

    private static final int MARCA = 0x415A4F31; // AZO1
    private static final int MAXIMO = 500_000;
    private static final int SIN_COTA = Integer.MIN_VALUE;

    private int n;
    private int[] lat = new int[1024], lon = new int[1024]; // cienmilésimas de grado
    private int[] altura = new int[1024], cota = new int[1024]; // decímetros
    private byte[] clase = new byte[1024];

    public int total() {
        return n;
    }

    /** El TYPE de ENAIRE, o null si no le sirve a quien vuela un dron. */
    public static Clase clase(String tipo) {
        switch (tipo == null ? "" : tipo.trim()) {
            case "Transmission Line":
            case "Pole":
            case "Catenary":
            case "Electrical System":
                return Clase.POSTE;
            case "Tower":
            case "Antenna":
                return Clase.TORRE;
            case "Windmill":
                return Clase.AEROGENERADOR;
            case "":
            case "Tree":
            case "Vegetation":
            case "Natural Highpoint":
            case "Mobile Obstacle":
                return null;
            default:
                return Clase.OTRO;
        }
    }

    /** Descarta lo que no tenga posición o altura razonables. */
    public void poner(double la, double lo, Clase c, double alturaM, double cotaM) {
        if (c == null || !(Math.abs(la) <= 90) || !(Math.abs(lo) <= 180)
                || !(alturaM > 0 && alturaM < 1000))
            return;
        if (n == lat.length)
            reservar(n * 2);
        lat[n] = (int) Math.round(la * 1e5);
        lon[n] = (int) Math.round(lo * 1e5);
        altura[n] = (int) Math.round(alturaM * 10);
        cota[n] = Double.isNaN(cotaM) ? SIN_COTA : (int) Math.round(cotaM * 10);
        clase[n++] = (byte) c.ordinal();
    }

    private void reservar(int sitio) {
        lat = Arrays.copyOf(lat, sitio);
        lon = Arrays.copyOf(lon, sitio);
        altura = Arrays.copyOf(altura, sitio);
        cota = Arrays.copyOf(cota, sitio);
        clase = Arrays.copyOf(clase, sitio);
    }

    public Uno uno(int i) {
        return new Uno(lat[i] / 1e5, lon[i] / 1e5, Clase.values()[clase[i]], altura[i] / 10d,
                cota[i] == SIN_COTA ? Double.NaN : cota[i] / 10d);
    }

    /** Los de la caja; si pasan de {@code max}, los más cercanos al punto. */
    public List<Uno> en(double sur, double oeste, double norte, double este, double cy, double cx,
            int max) {
        final List<Uno> dentro = new ArrayList<>();
        for (int i = 0; i < n; i++)
            if (lat[i] >= sur * 1e5 && lat[i] <= norte * 1e5 && lon[i] >= oeste * 1e5
                    && lon[i] <= este * 1e5)
                dentro.add(uno(i));
        if (dentro.size() <= max)
            return dentro;
        final double k = Math.cos(Math.toRadians(cy));
        Collections.sort(dentro, (a, b) -> Double.compare(
                Math.hypot(a.lat - cy, (a.lon - cx) * k), Math.hypot(b.lat - cy, (b.lon - cx) * k)));
        return new ArrayList<>(dentro.subList(0, max));
    }

    public void escribir(OutputStream salida) throws IOException {
        final DataOutputStream d = new DataOutputStream(salida);
        d.writeInt(MARCA);
        d.writeInt(n);
        for (int i = 0; i < n; i++) {
            d.writeInt(lat[i]);
            d.writeInt(lon[i]);
            d.writeInt(altura[i]);
            d.writeInt(cota[i]);
            d.writeByte(clase[i]);
        }
        d.flush();
    }

    public static Obstaculos leer(InputStream entrada) throws IOException {
        final DataInputStream d = new DataInputStream(entrada);
        final boolean nuestro = d.readInt() == MARCA;
        final int total = nuestro ? d.readInt() : -1;
        if (total < 0 || total > MAXIMO)
            throw new IOException("obstáculos ilegibles");
        final Obstaculos o = new Obstaculos();
        o.reservar(Math.max(1, total));
        for (int i = 0; i < total; i++) {
            o.lat[i] = d.readInt();
            o.lon[i] = d.readInt();
            o.altura[i] = d.readInt();
            o.cota[i] = d.readInt();
            o.clase[i] = d.readByte();
            if (o.clase[i] < 0 || o.clase[i] >= Clase.values().length)
                throw new IOException("obstáculos ilegibles");
        }
        o.n = total;
        return o;
    }
}
