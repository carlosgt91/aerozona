package com.carlosgt.atak.aerozona.plugin;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Bundle;

import com.atakmap.android.preference.PluginPreferenceFragment;
import com.atakmap.android.util.PdfHelper;
import com.atakmap.coremap.filesystem.FileSystemUtils;

import java.io.File;

/**
 * AeroZona en Preferencias de herramientas: la clave de AEMET, la guía para obtenerla y el manual.
 * Sin esta entrada, el manual iría dentro del APK sin manera de abrirlo.
 */
public final class Preferencias extends PluginPreferenceFragment {

    static final String CLAVE = "aerozonaPreferencias";
    static final String MANUAL = "usermanual.pdf", GUIA_AEMET = "alta_aemet.pdf";

    private static Context plugin;

    /** ATAK la vuelve a crear sin argumentos; antes se ha creado con el contexto. */
    public Preferencias() {
        super(plugin, R.xml.preferencias);
    }

    @SuppressLint("ValidFragment")
    Preferencias(Context contextoPlugin) {
        super(contextoPlugin, R.xml.preferencias);
        plugin = contextoPlugin;
    }

    @Override
    public void onCreate(Bundle guardado) {
        super.onCreate(guardado);
        findPreference("aerozona_guia_aemet").setOnPreferenceClickListener(p -> {
            abrirPdf(plugin, getActivity(), GUIA_AEMET);
            return true;
        });
        findPreference("aerozona_manual").setOnPreferenceClickListener(p -> {
            abrirPdf(plugin, getActivity(), MANUAL);
            return true;
        });
    }

    @Override
    public String getSubTitle() {
        return getSubTitle("Preferencias de herramientas", "AeroZona");
    }

    /** Copia el PDF del APK a la carpeta de ATAK (si ha cambiado) y lo abre. */
    static void abrirPdf(Context plugin, Context atak, String nombre) {
        final String destino = FileSystemUtils.getRoot() + File.separator
                + FileSystemUtils.TOOL_DATA_DIRECTORY + File.separator + "aerozona"
                + File.separator + nombre;
        PdfHelper.extractAndShow(plugin, atak, nombre, destino, true);
    }
}
