package com.carlosgt.atak.aerozona.plugin;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import com.atak.plugins.impl.PluginContextProvider;
import com.atakmap.android.maps.MapEvent;
import com.atakmap.android.maps.MapEventDispatcher;
import com.atakmap.android.maps.MapView;
import com.atakmap.app.preferences.ToolsPreferenceFragment;
import com.carlosgt.atak.aerozona.mapa.Almacen;
import com.carlosgt.atak.aerozona.modelo.Ficha;
import com.carlosgt.atak.aerozona.servicio.Servicio;

import gov.tak.api.commons.graphics.Bitmap;
import gov.tak.api.plugin.IPlugin;
import gov.tak.api.plugin.IServiceController;
import gov.tak.api.ui.IHostUIService;
import gov.tak.api.ui.Pane;
import gov.tak.api.ui.PaneBuilder;
import gov.tak.api.ui.ToolbarItem;
import gov.tak.api.ui.ToolbarItemAdapter;
import gov.tak.platform.marshal.MarshalManager;

/** Punto de entrada: pone el botón, arranca las capas y abre el panel. */
public final class PluginAeroZona implements IPlugin {

    /** Antes de esto, el selector de ATAK aún se está cerrando y se lleva el panel. */
    private static final long ESPERA_SELECTOR_MS = 250;

    private final Context contexto;
    private final IHostUIService interfaz;
    private final ToolbarItem boton;
    private final Handler principal = new Handler(Looper.getMainLooper());
    private MapView mapa;
    private Servicio servicio;
    private Panel panel;
    private Pane hueco;

    public PluginAeroZona(IServiceController servicios) {
        contexto = servicios.getService(PluginContextProvider.class).getPluginContext();
        contexto.setTheme(R.style.TemaAeroZona);
        interfaz = servicios.getService(IHostUIService.class);

        final Bitmap icono = MarshalManager.marshal(
                contexto.getDrawable(R.drawable.ic_barra), Drawable.class, Bitmap.class);
        // El identificador es fijo para que ATAK recuerde dónde colocó el usuario el botón.
        boton = new ToolbarItem.Builder(contexto.getString(R.string.app_name), icono)
                .setIdentifier(contexto.getPackageName())
                .setListener(new ToolbarItemAdapter() {
                    @Override
                    public void onClick(ToolbarItem item) {
                        abrir(null);
                    }
                })
                .build();
    }

    @Override
    public void onStart() {
        interfaz.addToolbarItem(boton);
        mapa = MapView.getMapView();
        servicio = new Servicio(contexto, mapa, R.drawable.ic_despegue,
                contexto.getString(R.string.plan_toca));
        servicio.arrancar();
        mapa.getMapEventDispatcher().addMapEventListener(MapEvent.ITEM_CLICK, alTocar);
        ToolsPreferenceFragment.register(new ToolsPreferenceFragment.ToolPreference(
                contexto.getString(R.string.pref_titulo), contexto.getString(R.string.pref_resumen),
                Preferencias.CLAVE, contexto.getDrawable(R.drawable.ic_launcher),
                new Preferencias(contexto)));
        final String aviso = servicio.avisoInicial();
        if (aviso != null)
            principal.postDelayed(() -> Toast.makeText(mapa.getContext(), aviso,
                    Toast.LENGTH_LONG).show(), 3000);
    }

    @Override
    public void onStop() {
        principal.removeCallbacksAndMessages(null);
        ToolsPreferenceFragment.unregister(Preferencias.CLAVE);
        mapa.getMapEventDispatcher().removeMapEventListener(MapEvent.ITEM_CLICK, alTocar);
        servicio.parar();
        if (hueco != null && interfaz.isPaneVisible(hueco))
            interfaz.closePane(hueco);
        hueco = null;
        panel = null;
        interfaz.removeToolbarItem(boton);
    }

    private final MapEventDispatcher.MapEventDispatchListener alTocar = e -> {
        final String id = e.getItem() == null ? null
                : e.getItem().getMetaString(Almacen.META_ID, null);
        if (id == null)
            return;
        principal.postDelayed(() -> {
            final Ficha f = servicio.ficha(id);
            if (f != null)
                abrir(f);
        }, ESPERA_SELECTOR_MS);
    };

    /** Despeja el mapa mientras el usuario toca en él, y vuelve al plan. */
    private final PantallaPlan.Hueco despejar = new PantallaPlan.Hueco() {
        @Override
        public void cerrar() {
            if (hueco != null && interfaz.isPaneVisible(hueco))
                interfaz.closePane(hueco);
        }

        @Override
        public void volver() {
            principal.postDelayed(() -> {
                panel.verPlan();
                if (!interfaz.isPaneVisible(hueco))
                    interfaz.showPane(hueco, null);
            }, ESPERA_SELECTOR_MS);
        }
    };

    /** @param f la ficha que se enseña, o null para la lista de capas */
    private void abrir(Ficha f) {
        if (panel == null) {
            panel = new Panel(contexto, mapa.getContext(), servicio, despejar);
            hueco = new PaneBuilder(panel.vista)
                    .setMetaValue(Pane.RELATIVE_LOCATION, Pane.Location.Default)
                    .setMetaValue(Pane.PREFERRED_WIDTH_RATIO, 0.4d)
                    .setMetaValue(Pane.PREFERRED_HEIGHT_RATIO, 0.5d)
                    .build();
        }
        if (f == null)
            panel.verInicio();
        else
            panel.verFicha(f);
        if (!interfaz.isPaneVisible(hueco))
            interfaz.showPane(hueco, null);
    }
}
