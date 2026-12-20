package com.carlosgt.atak.aerozona.servicio;

import android.content.Context;
import android.content.SharedPreferences;
import android.preference.PreferenceManager;

import com.carlosgt.atak.aerozona.mapa.Geocercas;
import com.carlosgt.atak.aerozona.modelo.Vigilancia;

import java.util.Map;

/**
 * La primera vez que arranca la 2.0 encima de una 1.x (§13 de la especificación): se conservan la
 * clave de AEMET y las geocercas creadas; el resto de ajustes vuelve a su valor inicial y se avisa
 * una vez.
 */
final class Migracion {

    /** Dónde apuntaba la 1.x de qué zona salía cada geocerca. */
    static final String GEOCERCAS_1X = "aerozona.zone_fences";
    /**
     * Nombre con el que la 1.4.0 guarda la clave de AEMET en las preferencias de ATAK (visto en
     * las preferencias de un dispositivo con la 1.4.0, 18-12).
     */
    static final String[] CLAVES_AEMET_1X = { "aerozona_aemet_key" };

    private Migracion() {
    }

    /** @return el aviso que hay que dar, o null si no había 1.x */
    static String desde1x(Context atak, Geocercas geocercas) {
        boolean habia = false;
        final SharedPreferences viejas =
                atak.getSharedPreferences(GEOCERCAS_1X, Context.MODE_PRIVATE);
        int traidas = 0;
        for (Map.Entry<String, ?> e : viejas.getAll().entrySet()) {
            habia = true;
            final Vigilancia.Registro r = Vigilancia.de1x(String.valueOf(e.getValue()));
            if (r != null) {
                geocercas.apuntar(e.getKey(), r);
                traidas++;
            }
        }
        // Ya están en el registro nuevo: así no se traen dos veces.
        viejas.edit().clear().apply();

        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(atak);
        boolean clave = !prefs.getString(Ajustes.CLAVE_AEMET, "").trim().isEmpty();
        for (String vieja : CLAVES_AEMET_1X) {
            final String v = prefs.getString(vieja, "").trim();
            if (v.isEmpty())
                continue;
            habia = true;
            if (!clave)
                prefs.edit().putString(Ajustes.CLAVE_AEMET, v).apply();
            clave = true;
        }
        if (!habia)
            return null;
        return "AeroZona 2.0: se han conservado la clave de AEMET y " + traidas
                + (traidas == 1 ? " geocerca" : " geocercas")
                + ". El resto de ajustes vuelve a su valor inicial.";
    }
}
