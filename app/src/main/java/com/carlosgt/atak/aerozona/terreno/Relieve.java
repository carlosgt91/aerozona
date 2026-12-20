package com.carlosgt.atak.aerozona.terreno;

import com.atakmap.coremap.maps.conversion.EGM96;
import com.atakmap.map.elevation.ElevationChunk;
import com.atakmap.map.elevation.ElevationData;
import com.atakmap.map.elevation.ElevationSource;
import com.atakmap.map.elevation.ElevationSourceManager;
import com.atakmap.map.layer.feature.geometry.Envelope;
import com.atakmap.map.layer.feature.geometry.GeometryFactory;
import com.carlosgt.atak.aerozona.modelo.Area;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Lee las elevaciones de ATAK: terreno desnudo, sobre el nivel medio del mar.
 *
 * <p>Va fuente por fuente y no con ElevationManager: en ATAK 5.9 la consulta conjunta no respeta
 * la resolución pedida en las fuentes por teselas, y un dato grueso se salta cumbres.
 */
public final class Relieve {

    /** DTED2 son 30 m y las teselas SRTM1 de ATAK se declaran de 38. DTED1 son 90. */
    private static final double FINO_M = 45d;
    /** DTED0 son 900. La batimetría mundial, que está en todas partes, queda fuera. */
    private static final double GRUESO_M = 1000d;

    private Relieve() {
    }

    public static Sondeo.Motivo sondear(Area a) {
        final List<double[]> p = Sondeo.puntos(a);
        final double[] lat = new double[p.size()], lon = new double[p.size()];
        for (int i = 0; i < lat.length; i++) {
            lat[i] = p.get(i)[0];
            lon[i] = p.get(i)[1];
        }
        final double[] fino = leer(lat, lon, FINO_M);
        boolean faltan = false;
        for (double v : fino)
            faltan |= Double.isNaN(v);
        final double[] todo = faltan ? leer(lat, lon, GRUESO_M) : fino;
        final List<Sondeo.Dato> d = new ArrayList<>();
        for (int i = 0; i < lat.length; i++)
            d.add(!Double.isNaN(fino[i]) ? Sondeo.Dato.FINO
                    : !Double.isNaN(todo[i]) ? Sondeo.Dato.GRUESO : Sondeo.Dato.NINGUNO);
        return Sondeo.valorar(d);
    }

    /** NaN donde no haya dato con detalle suficiente. */
    public static double[] cotas(double[] lat, double[] lon) {
        return leer(lat, lon, FINO_M);
    }

    public static double cota(double lat, double lon) {
        return leer(new double[] { lat }, new double[] { lon }, FINO_M)[0];
    }

    /** Cada punto, con el dato más fino que haya, si no es más grueso que {@code resolucion}. */
    private static double[] leer(double[] lat, double[] lon, double resolucion) {
        final double[] cotas = new double[lat.length], deQue = new double[lat.length];
        Arrays.fill(cotas, Double.NaN);
        Arrays.fill(deQue, Double.POSITIVE_INFINITY);
        if (lat.length == 0)
            return cotas;
        final ElevationSource.QueryParameters q = new ElevationSource.QueryParameters();
        // Un polígono, aunque sea para un punto: con un punto ATAK va por otro camino, que falla.
        final double margen = 1e-6;
        double sur = lat[0], norte = lat[0], oeste = lon[0], este = lon[0];
        for (int i = 1; i < lat.length; i++) {
            sur = Math.min(sur, lat[i]);
            norte = Math.max(norte, lat[i]);
            oeste = Math.min(oeste, lon[i]);
            este = Math.max(este, lon[i]);
        }
        q.spatialFilter = GeometryFactory.fromEnvelope(new Envelope(oeste - margen, sur - margen,
                0d, este + margen, norte + margen, 0d));
        q.minResolution = resolucion; // para ATAK, la mínima es la más gruesa que se admite
        q.maxResolution = 0d; // no excluye nada; sin ella, ATAK falla si no hay niveles tan finos
        q.flags = ElevationData.MODEL_TERRAIN;
        final List<ElevationSource> fuentes = new ArrayList<>();
        ElevationSourceManager.getSources(fuentes);
        for (ElevationSource f : fuentes)
            try (ElevationSource.Cursor c = f.query(q)) {
                while (c != null && c.moveToNext()) {
                    final double r = c.getResolution();
                    if (!(r <= resolucion) || (c.getFlags() & ElevationData.MODEL_TERRAIN) == 0)
                        continue;
                    final ElevationChunk trozo = c.get();
                    if (trozo != null) {
                        final Envelope e = trozo.getBounds().getEnvelope();
                        for (int i = 0; i < cotas.length; i++)
                            if (r < deQue[i] && lat[i] >= e.minY && lat[i] <= e.maxY
                                    && lon[i] >= e.minX && lon[i] <= e.maxX) {
                                final double v = trozo.sample(lat[i], lon[i]);
                                if (!Double.isNaN(v)) {
                                    cotas[i] = v;
                                    deQue[i] = r;
                                }
                            }
                    }
                }
            }
        for (int i = 0; i < cotas.length; i++)
            cotas[i] = EGM96.getMSL(lat[i], lon[i], cotas[i]);
        return cotas;
    }
}
