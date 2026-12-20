package com.carlosgt.atak.aerozona.servicio;

import android.content.Context;
import android.content.SharedPreferences;
import android.preference.PreferenceManager;

import com.carlosgt.atak.aerozona.modelo.Anillo;
import com.carlosgt.atak.aerozona.plan.Mision;
import com.carlosgt.atak.aerozona.plan.Plan;

import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lo que el usuario elige en el panel, en un fichero propio. La clave de AEMET y las unidades van
 * en las preferencias de ATAK, que es donde se escriben.
 */
public final class Ajustes {

    /** Clave de AEMET OpenData en las preferencias de ATAK (Preferencias de herramientas). */
    public static final String CLAVE_AEMET = "aerozona_aemet_clave";
    private static final int UMBRAL_ETIQUETAS = 10;

    private final SharedPreferences p, atak;

    /** @param contexto el de ATAK */
    public Ajustes(Context contexto) {
        p = contexto.getSharedPreferences("aerozona2", Context.MODE_PRIVATE);
        atak = PreferenceManager.getDefaultSharedPreferences(contexto);
    }

    /** Si es la primera vez que arranca la 2.0. Solo una vez da cierto. */
    public boolean primeraVez() {
        if (p.getBoolean("arrancado", false))
            return false;
        p.edit().putBoolean("arrancado", true).apply();
        return true;
    }

    public String claveAemet() {
        return atak.getString(CLAVE_AEMET, "").trim();
    }

    /**
     * La unidad de distancias que el usuario ha puesto en ATAK: «km», «mi» o «NM». Se guarda como
     * texto: 0, millas; 1, métrico; 2, millas náuticas.
     */
    public String unidad() {
        final String v = atak.getString("rab_rng_units_pref", "1");
        return "0".equals(v) ? "mi" : "2".equals(v) ? "NM" : "km";
    }

    /** Medir desde la posición propia (true) o desde el centro del mapa. */
    public boolean medirDesdePosicion() {
        return p.getBoolean("medir_posicion", true);
    }

    public void medirDesdePosicion(boolean si) {
        p.edit().putBoolean("medir_posicion", si).apply();
    }

    /** La capa de terreno del plan a la vista. */
    public boolean terreno() {
        return p.getBoolean("terreno", true);
    }

    public void terreno(boolean si) {
        p.edit().putBoolean("terreno", si).apply();
    }

    public boolean encendida(Capa c) {
        return p.getBoolean("capa_" + c.name(), c.encendida);
    }

    public void encender(Capa c, boolean si) {
        p.edit().putBoolean("capa_" + c.name(), si).apply();
    }

    public int umbral(Capa c) {
        return p.getInt("umbral_" + c.name(), c.umbral);
    }

    public void umbral(Capa c, int valor) {
        p.edit().putInt("umbral_" + c.name(), valor).apply();
    }

    public int umbralEtiquetas() {
        return UMBRAL_ETIQUETAS;
    }

    /** Volumen 3D de una capa. */
    public boolean volumenes(Capa c) {
        return c.conVolumen && p.getBoolean("volumen_" + c.name(), false);
    }

    public void volumenes(Capa c, boolean si) {
        p.edit().putBoolean("volumen_" + c.name(), si).apply();
    }

    /** Nombres en el mapa de una capa. */
    public boolean etiquetas(Capa c) {
        return p.getBoolean("etiquetas_" + c.name(), true);
    }

    public void etiquetas(Capa c, boolean si) {
        p.edit().putBoolean("etiquetas_" + c.name(), si).apply();
    }

    /** Los grupos (tipos o clases) que el usuario ha quitado de una capa. */
    public Set<String> ocultos(Capa c) {
        Set<String> s = ocultos.get(c);
        if (s == null) {
            s = Collections.unmodifiableSet(new HashSet<>(p.getStringSet("ocultos_" + c.name(),
                    Collections.<String>emptySet())));
            ocultos.put(c, s);
        }
        return s;
    }

    public void ocultos(Capa c, Set<String> grupos) {
        ocultos.remove(c);
        p.edit().putStringSet("ocultos_" + c.name(), new HashSet<>(grupos)).apply();
    }

    /** Se consulta en cada revisión del mapa, desde varios hilos. */
    private final Map<Capa, Set<String>> ocultos = new ConcurrentHashMap<>();

    // ---- plan de vuelo

    /** Los números van como texto, para no perder precisión. */
    public void guardar(Plan q) {
        final StringBuilder vertices = new StringBuilder();
        if (q.poligono != null)
            for (int i = 0; i < q.poligono.vertices(); i++)
                vertices.append(q.poligono.lat[i]).append(',').append(q.poligono.lon[i])
                        .append(' ');
        p.edit().putString("plan_lat", Double.toString(q.lat))
                .putString("plan_lon", Double.toString(q.lon))
                .putString("plan_radio", Double.toString(q.radio))
                .putString("plan_altura", Double.toString(q.altura))
                .putBoolean("plan_asignado", q.asignado)
                .putInt("plan_techo", q.techoPies)
                .putString("plan_poligono", vertices.toString().trim())
                .putString("plan_dibujo", q.dibujo)
                .apply();
    }

    public Plan plan() {
        final Plan q = new Plan();
        q.lat = numero("plan_lat", q.lat);
        q.lon = numero("plan_lon", q.lon);
        q.radio = numero("plan_radio", q.radio);
        q.altura = numero("plan_altura", q.altura);
        q.asignado = p.getBoolean("plan_asignado", false);
        q.techoPies = p.getInt("plan_techo", 0);
        final String v = p.getString("plan_poligono", "");
        if (!v.isEmpty()) {
            final String[] puntos = v.split(" ");
            final double[] lat = new double[puntos.length], lon = new double[puntos.length];
            for (int i = 0; i < puntos.length; i++) {
                final String[] par = puntos[i].split(",");
                lat[i] = Double.parseDouble(par[0]);
                lon[i] = Double.parseDouble(par[1]);
            }
            q.poligono = Anillo.de(lat, lon);
            q.dibujo = p.getString("plan_dibujo", "");
        }
        return q;
    }

    private double numero(String clave, double siFalta) {
        final String s = p.getString(clave, null);
        return s == null ? siFalta : Double.parseDouble(s);
    }

    /** Entero, también si está activo: no se apaga al reiniciar ATAK. */
    public void guardar(Mision m) {
        p.edit().putBoolean("mision_activa", m.activa)
                .putString("mision_categoria", m.categoria.name())
                .putBoolean("mision_interior", m.interior)
                .putBoolean("mision_no_easa", m.noEasa)
                .putBoolean("mision_titular", m.titular)
                .putBoolean("mision_permiso", m.permisoEdificio)
                .apply();
    }

    public Mision mision(double altura) {
        Mision.Categoria c;
        try {
            c = Mision.Categoria.valueOf(
                    p.getString("mision_categoria", Mision.Categoria.A1.name()));
        } catch (IllegalArgumentException e) {
            c = Mision.Categoria.A1;
        }
        return new Mision(p.getBoolean("mision_activa", false), c,
                altura, p.getBoolean("mision_interior", false),
                p.getBoolean("mision_no_easa", false), p.getBoolean("mision_titular", false),
                p.getBoolean("mision_permiso", false));
    }
}
