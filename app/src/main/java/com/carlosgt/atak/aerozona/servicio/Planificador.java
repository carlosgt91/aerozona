package com.carlosgt.atak.aerozona.servicio;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import com.atakmap.android.drawing.mapItems.DrawingShape;
import com.atakmap.android.drawing.tools.ShapeCreationTool;
import com.atakmap.android.ipc.AtakBroadcast;
import com.atakmap.android.maps.MapGroup;
import com.atakmap.android.maps.MapItem;
import com.atakmap.android.maps.MapView;
import com.atakmap.android.maps.Marker;
import com.atakmap.android.maps.Shape;
import com.atakmap.android.toolbar.ToolManagerBroadcastReceiver;
import com.atakmap.coremap.log.Log;
import com.atakmap.coremap.maps.coords.GeoPoint;
import com.atakmap.map.layer.opengl.GLLayerFactory;
import com.carlosgt.atak.aerozona.mapa.CapaTerreno;
import com.carlosgt.atak.aerozona.mapa.Geocercas;
import com.carlosgt.atak.aerozona.mapa.GLCapaTerreno;
import com.carlosgt.atak.aerozona.mapa.HerramientaPunto;
import com.carlosgt.atak.aerozona.mapa.MarcasPlan;
import com.carlosgt.atak.aerozona.modelo.Anillo;
import com.carlosgt.atak.aerozona.modelo.Area;
import com.carlosgt.atak.aerozona.modelo.Vigilancia;
import com.carlosgt.atak.aerozona.plan.Calculo;
import com.carlosgt.atak.aerozona.plan.Mision;
import com.carlosgt.atak.aerozona.plan.Plan;
import com.carlosgt.atak.aerozona.red.Hilos;
import com.carlosgt.atak.aerozona.terreno.Malla;
import com.carlosgt.atak.aerozona.terreno.Relieve;
import com.carlosgt.atak.aerozona.terreno.Sondeo;

import java.util.Arrays;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Lleva el plan de vuelo: lo guarda, lee el terreno en su propio hilo, lo colorea y sigue al
 * polígono de ATAK. Salvo la lectura, todo en el hilo principal.
 */
public final class Planificador {

    public interface Oyente {
        void cambio();

        /** Algo que el usuario tiene que saber aunque no esté mirando el panel. */
        void aviso(String texto);
    }

    private static final String ETIQUETA = "AeroZona";
    private static final String DIBUJADO = "com.carlosgt.atak.aerozona.POLIGONO";
    private static final int ENCIMA = 0xB3E02020, DEBAJO = 0xB30060FF;
    /** ATAK carga sus dibujos después que los plugins. */
    private static final long CARGA_DE_ATAK_MS = 120_000;
    private static final long ASIENTO_MS = 500;
    /** ATAK descarga por su cuenta las elevaciones que no tiene cuando se le piden. */
    private static final long DESCARGA_MS = 5000;
    private static final int RELECTURAS = 6;

    private final MapView mapa;
    private final Ajustes ajustes;
    private final Runnable alCambiarMision;
    private final Handler principal = new Handler(Looper.getMainLooper());
    private final ScheduledExecutorService hilo = Hilos.uno("plan");
    private final CapaTerreno capa = new CapaTerreno();
    private final MarcasPlan marcas;
    private final Geocercas geocercas;
    private final HerramientaPunto herramienta;
    private final long arranque = SystemClock.elapsedRealtime();
    /** Cada lectura nueva deja sin valor las anteriores, y lo mismo cada coloreado. */
    private final AtomicInteger lectura = new AtomicInteger(), color = new AtomicInteger();
    private final Plan plan;
    private volatile Mision mision;
    private Oyente oyente;
    private Runnable alDibujar;
    private DrawingShape dibujo;
    private boolean parado;

    private boolean leyendo;
    private int relecturas;
    private Sondeo.Motivo motivo;
    private Malla malla;
    private double cotaMaxima = Double.NaN, cotaDespegue = Double.NaN;

    Planificador(Context contextoPlugin, MapView mapa, Ajustes ajustes, Geocercas geocercas,
            int icono, String avisoToque, Runnable alCambiarMision) {
        this.mapa = mapa;
        this.ajustes = ajustes;
        this.geocercas = geocercas;
        this.alCambiarMision = alCambiarMision;
        plan = ajustes.plan();
        mision = ajustes.mision(plan.altura);
        marcas = new MarcasPlan(mapa, contextoPlugin, icono,
                () -> principal.postDelayed(this::despegueBorrado, ASIENTO_MS));
        herramienta = new HerramientaPunto(mapa, avisoToque);
    }

    void arrancar() {
        GLLayerFactory.register(GLCapaTerreno.SPI);
        capa.setVisible(ajustes.terreno());
        mapa.addLayer(MapView.RenderStack.MAP_SURFACE_OVERLAYS, capa);
        AtakBroadcast.getInstance().registerReceiver(alTerminarDibujo,
                new AtakBroadcast.DocumentedIntentFilter(DIBUJADO,
                        "AeroZona: polígono del plan terminado"));
        if (plan.hayDespegue() || plan.poligono != null)
            releer();
    }

    void parar() {
        parado = true;
        lectura.incrementAndGet();
        color.incrementAndGet();
        principal.removeCallbacksAndMessages(null);
        hilo.shutdownNow();
        AtakBroadcast.getInstance().unregisterReceiver(alTerminarDibujo);
        herramienta.dispose();
        soltarDibujo();
        marcas.parar();
        capa.poner(null);
        mapa.removeLayer(MapView.RenderStack.MAP_SURFACE_OVERLAYS, capa);
        GLLayerFactory.unregister(GLCapaTerreno.SPI);
        oyente = null;
    }

    // ---- para el panel

    public void oyente(Oyente o) {
        oyente = o;
    }

    /** Solo para leerlo: se cambia con los métodos de aquí. */
    public Plan plan() {
        return plan;
    }

    public Mision mision() {
        return mision;
    }

    /** Pide un toque en el mapa. */
    public void tocarDespegue(Runnable alTerminar) {
        herramienta.pedir(p -> {
            if (p != null && !parado)
                despegue(p.getLatitude(), p.getLongitude());
            alTerminar.run();
        });
    }

    /** Falso si ATAK no conoce la posición propia. */
    public boolean despegueAqui() {
        final Marker yo = mapa.getSelfMarker();
        final GeoPoint p = yo == null || yo.getGroup() == null ? null : yo.getPoint();
        if (p == null || !p.isValid())
            return false;
        despegue(p.getLatitude(), p.getLongitude());
        return true;
    }

    private void despegue(double lat, double lon) {
        plan.lat = lat;
        plan.lon = lon;
        guardar();
        releer();
    }

    public void radio(double metros) {
        plan.radio = metros;
        guardar();
        if (plan.poligono == null)
            releer();
        else
            avisarCambio();
    }

    /** Abre la herramienta de dibujo de ATAK. */
    public void dibujarPoligono(Runnable alTerminar) {
        alDibujar = alTerminar;
        final Bundle b = new Bundle();
        b.putParcelable("callback", new Intent(DIBUJADO));
        ToolManagerBroadcastReceiver.getInstance().startTool(ShapeCreationTool.TOOL_IDENTIFIER, b);
    }

    /** Vuelve al círculo. El dibujo es del usuario y se queda en el mapa. */
    public void quitarPoligono() {
        soltarDibujo();
        plan.poligono = null;
        plan.dibujo = "";
        guardar();
        releer();
    }

    public void altura(double metros) {
        plan.altura = metros;
        guardar();
        final Mision m = mision;
        mision(new Mision(m.activa, m.categoria, metros, m.interior, m.noEasa, m.titular,
                m.permisoEdificio));
        colorear();
    }

    public void asignado(boolean si) {
        plan.asignado = si;
        guardar();
        colorear();
    }

    public void techo(int pies) {
        plan.techoPies = pies;
        guardar();
        colorear();
    }

    public void mision(Mision m) {
        mision = m;
        ajustes.guardar(m);
        avisarCambio();
        alCambiarMision.run();
    }

    /** Olvida el despegue y el polígono. La altura, el radio y la misión se conservan. */
    public void borrar() {
        plan.lat = Double.NaN;
        plan.lon = Double.NaN;
        quitarPoligono();
    }

    /** Al volver al panel: puede haber elevaciones que antes no estaban. */
    public void repasar() {
        if (!leyendo && hayArea() && faltanDatos()) {
            relecturas = 0;
            leer();
        }
    }

    private boolean faltanDatos() {
        return motivo != Sondeo.Motivo.AREA_GRANDE
                && (malla == null || malla.porcentajeSinDato() > 0);
    }

    public boolean hayArea() {
        return plan.hayDespegue() || plan.poligono != null;
    }

    /** El resultado en texto, o por qué no lo hay. */
    public String resultado() {
        if (!hayArea())
            return "Elija el punto de despegue o dibuje la zona a cubrir.";
        if (leyendo)
            return "Leyendo el terreno…";
        if (motivo != null || malla == null)
            return "Terreno sin comprobar. " + (motivo == null ? "" : motivo.texto);
        return plan.resultado(cotaMaxima, cotaDespegue, malla.porcentajeSinDato());
    }

    /** Null si no hay despegue. */
    public String resumen(String unidad) {
        return plan.hayDespegue()
                ? plan.resumen(cotaMaxima, malla == null ? 0 : malla.porcentajeSinDato(), unidad)
                : null;
    }

    /** Geocerca «no salir» con el área del plan. Null si se ha podido; si no, por qué. */
    public String geocerca() {
        if (!hayArea())
            return "Elija antes el despegue o dibuje la zona a cubrir.";
        return geocercas.crear(plan.area().contorno(), "plan de vuelo", true,
                Vigilancia.delPlan());
    }

    /** Si se ve la capa de terreno por encima y por debajo del techo. */
    public boolean terreno() {
        return ajustes.terreno();
    }

    public void terreno(boolean si) {
        ajustes.terreno(si);
        capa.setVisible(si);
        avisarCambio();
    }

    /** Cota del terreno en el despegue, en m AMSL; NaN si no se sabe. */
    public double cotaDespegue() {
        return cotaDespegue;
    }

    /** Cota máxima del área, en m AMSL; NaN si no se ha leído. */
    public double cotaMaxima() {
        return cotaMaxima;
    }

    /** Porcentaje del área sin elevación; 0 si no hay lectura. */
    public int sinDato() {
        return malla == null ? 0 : malla.porcentajeSinDato();
    }

    /** Por qué no hay resultado, o null si lo hay o se está leyendo. */
    public String motivo() {
        if (!hayArea())
            return "Elija el punto de despegue o dibuje la zona a cubrir.";
        if (leyendo)
            return null;
        if (motivo != null)
            return motivo.texto;
        return malla == null ? "Terreno sin comprobar." : null;
    }

    public boolean leyendo() {
        return leyendo;
    }

    // ---- terreno

    private void guardar() {
        ajustes.guardar(plan);
    }

    private void avisarCambio() {
        if (oyente != null)
            oyente.cambio();
    }

    private void avisar(String texto) {
        if (oyente != null)
            oyente.aviso(texto);
    }

    /** Vuelve a leer el terreno. Quita enseguida lo pintado, que ya es de otra área. */
    private void releer() {
        color.incrementAndGet();
        capa.poner(null);
        malla = null;
        motivo = null;
        cotaMaxima = Double.NaN;
        cotaDespegue = Double.NaN;
        relecturas = 0;
        leyendo = hayArea();
        marcas.poner(plan.lat, plan.lon, leyendo ? plan.area().contorno() : null);
        avisarCambio();
        leer();
    }

    private final Runnable leer = this::leer;

    /** Deja a la vista lo anterior hasta que termina. */
    private void leer() {
        principal.removeCallbacks(leer);
        final int t = lectura.incrementAndGet();
        if (!hayArea())
            return;
        final Area area = plan.area();
        final double lat = plan.lat, lon = plan.lon;
        encolar(lectura, t, () -> {
            Malla m = null;
            Sondeo.Motivo por = null;
            double cota = Double.NaN;
            try {
                por = Malla.cabe(area) ? Relieve.sondear(area) : Sondeo.Motivo.AREA_GRANDE;
                if (por == null && lectura.get() == t) {
                    m = new Malla(area);
                    final double[][] c = m.centros();
                    m.rellenar(Relieve.cotas(c[0], c[1]));
                    if (Double.isNaN(m.cotaMaxima()))
                        por = Sondeo.Motivo.SIN_DATOS;
                    if (!Double.isNaN(lat))
                        cota = Relieve.cota(lat, lon);
                }
            } catch (RuntimeException | OutOfMemoryError | LinkageError e) {
                Log.e(ETIQUETA, "no se puede leer el terreno", e);
                por = Sondeo.Motivo.ERROR;
            }
            final Malla leida = por == null ? m : null;
            final Sondeo.Motivo causa = por;
            final double despegue = cota, maxima = leida == null ? Double.NaN : leida.cotaMaxima();
            principal.post(() -> {
                if (parado || lectura.get() != t)
                    return;
                leyendo = false;
                malla = leida;
                motivo = causa;
                cotaMaxima = maxima;
                cotaDespegue = despegue;
                colorear();
                if (faltanDatos() && relecturas++ < RELECTURAS)
                    principal.postDelayed(leer, DESCARGA_MS);
            });
        });
    }

    /** Cambia los colores con el terreno ya leído. */
    private void colorear() {
        avisarCambio();
        final int t = color.incrementAndGet();
        final Calculo c = malla == null ? null : plan.calcular(cotaMaxima);
        final Malla m = malla;
        if (c == null) {
            capa.poner(null);
            return;
        }
        encolar(color, t, () -> {
            final CapaTerreno.Imagen i = new CapaTerreno.Imagen(
                    m.colores(c.operable, ENCIMA, DEBAJO), m.columnas, m.filas, m.area.sur,
                    m.area.oeste, m.area.norte, m.area.este);
            principal.post(() -> {
                if (!parado && color.get() == t)
                    capa.poner(i);
            });
        });
    }

    private void encolar(AtomicInteger turno, int t, Runnable r) {
        try {
            hilo.execute(Hilos.protegida(() -> {
                if (turno.get() == t)
                    r.run();
            }));
        } catch (RejectedExecutionException e) {
            // Parado.
        }
    }

    // ---- lo que el usuario hace desde ATAK

    private void despegueBorrado() {
        if (parado || !plan.hayDespegue())
            return;
        borrar();
        avisar("Plan de vuelo borrado");
    }

    private final BroadcastReceiver alTerminarDibujo = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            final String uid = i.getStringExtra("uid");
            final MapItem m = uid == null ? null : mapa.getRootGroup().deepFindUID(uid);
            if (m instanceof DrawingShape) {
                final DrawingShape d = (DrawingShape) m;
                final Anillo a = d.isClosed() ? anillo(d) : null;
                if (a == null) {
                    d.removeFromGroup();
                    avisar("Zona sin cerrar: se ha eliminado. Para cerrarla, toque el primer punto.");
                } else {
                    soltarDibujo();
                    MarcasPlan.sinRelleno(d); // el relleno taparía los colores del terreno
                    d.persist(mapa.getMapEventDispatcher(), null, Planificador.class);
                    plan.dibujo = uid;
                    plan.poligono = a;
                    seguir(d);
                    guardar();
                    releer();
                }
            }
            final Runnable r = alDibujar;
            alDibujar = null;
            if (r != null)
                r.run();
        }
    };

    private static Anillo anillo(Shape s) {
        final GeoPoint[] p = s.getPoints();
        final double[] lat = new double[p.length], lon = new double[p.length];
        for (int i = 0; i < p.length; i++) {
            lat[i] = p[i].getLatitude();
            lon[i] = p[i].getLongitude();
        }
        return Anillo.de(lat, lon);
    }

    /** Cada minuto: tras reiniciar ATAK, vuelve a encontrar el dibujo del polígono. */
    void revisar() {
        if (motivo != null && SystemClock.elapsedRealtime() - arranque < CARGA_DE_ATAK_MS)
            repasar(); // puede que ATAK aún no haya cargado las elevaciones
        if (plan.poligono == null || dibujo != null)
            return;
        final MapItem m = mapa.getRootGroup().deepFindUID(plan.dibujo);
        if (m instanceof DrawingShape) {
            seguir((DrawingShape) m);
            poligonoMovido();
        } else if (SystemClock.elapsedRealtime() - arranque > CARGA_DE_ATAK_MS) {
            poligonoBorrado();
        }
    }

    private void seguir(DrawingShape d) {
        dibujo = d;
        d.addOnPointsChangedListener(alMoverse);
        d.addOnGroupChangedListener(alSalir);
    }

    private void soltarDibujo() {
        principal.removeCallbacks(moverse);
        if (dibujo != null) {
            dibujo.removeOnPointsChangedListener(alMoverse);
            dibujo.removeOnGroupChangedListener(alSalir);
        }
        dibujo = null;
    }

    private final Runnable moverse = this::poligonoMovido;
    private final Shape.OnPointsChangedListener alMoverse = s -> {
        // Al arrastrar un vértice llegan muchos seguidos.
        principal.removeCallbacks(moverse);
        principal.postDelayed(moverse, ASIENTO_MS);
    };
    private final MapItem.OnGroupChangedListener alSalir = new MapItem.OnGroupChangedListener() {
        @Override
        public void onItemAdded(MapItem m, MapGroup g) {
        }

        @Override
        public void onItemRemoved(MapItem m, MapGroup g) {
            // Con espera: al cerrarse, ATAK también lo retira, y eso no es borrarlo.
            principal.postDelayed(() -> {
                if (!parado && m == dibujo && m.getGroup() == null)
                    poligonoBorrado();
            }, ASIENTO_MS);
        }
    };

    private void poligonoMovido() {
        final Anillo a = dibujo == null ? null : anillo(dibujo);
        if (a == null || (Arrays.equals(a.lat, plan.poligono.lat)
                && Arrays.equals(a.lon, plan.poligono.lon)))
            return;
        plan.poligono = a;
        guardar();
        releer();
    }

    private void poligonoBorrado() {
        quitarPoligono();
        avisar(plan.hayDespegue() ? "Zona dibujada borrada: el plan vuelve al círculo"
                : "Zona dibujada borrada: el plan se queda sin área");
    }
}
