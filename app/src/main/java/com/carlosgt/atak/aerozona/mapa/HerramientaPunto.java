package com.carlosgt.atak.aerozona.mapa;

import android.graphics.PointF;
import android.os.Bundle;

import com.atakmap.android.maps.MapEvent;
import com.atakmap.android.maps.MapEventDispatcher.MapEventDispatchListener;
import com.atakmap.android.maps.MapView;
import com.atakmap.android.maps.PointMapItem;
import com.atakmap.android.toolbar.Tool;
import com.atakmap.android.toolbar.ToolManagerBroadcastReceiver;
import com.atakmap.android.toolbar.widgets.TextContainer;
import com.atakmap.coremap.maps.coords.GeoPoint;
import com.atakmap.coremap.maps.coords.GeoPointMetaData;

/**
 * Pide un toque en el mapa. La de ATAK (MapClickTool) no sirve: sobre una de nuestras zonas
 * devuelve la posición de su etiqueta, no la que se ha tocado. Atrás la cancela.
 */
public final class HerramientaPunto extends Tool {

    /** En el hilo principal. Null si se cancela. */
    public interface AlTerminar {
        void punto(GeoPoint p);
    }

    private static final String ID = "com.carlosgt.atak.aerozona.PUNTO";

    private final String aviso;
    private AlTerminar alTerminar;
    private GeoPoint tocado;

    public HerramientaPunto(MapView mapa, String aviso) {
        super(mapa, ID);
        this.aviso = aviso;
        ToolManagerBroadcastReceiver.getInstance().registerTool(ID, this);
    }

    public void pedir(AlTerminar a) {
        alTerminar = a;
        ToolManagerBroadcastReceiver.getInstance().startTool(ID, new Bundle());
    }

    private final MapEventDispatchListener alTocar = e -> {
        final GeoPointMetaData p;
        final PointF donde = e.getPointF();
        // Un marcador del usuario sí da su posición exacta.
        if (e.getItem() instanceof PointMapItem
                && !e.getItem().hasMetaValue(Almacen.META_ID) || donde == null)
            p = findPoint(e);
        else
            p = _mapView.inverseWithElevation(donde.x, donde.y);
        if (p == null || p.get() == null || !p.get().isValid())
            return; // fuera del globo: sigue esperando
        tocado = p.get();
        requestEndTool();
    };

    @Override
    public boolean onToolBegin(Bundle extras) {
        tocado = null;
        pushMapListeners();
        clearExtraListeners();
        _mapView.getMapEventDispatcher().addMapEventListener(MapEvent.MAP_CLICK, alTocar);
        _mapView.getMapEventDispatcher().addMapEventListener(MapEvent.ITEM_CLICK, alTocar);
        // Sin esto, varios elementos bajo el dedo abrirían el selector de ATAK.
        _mapView.getMapTouchController().skipDeconfliction(true);
        _mapView.getMapTouchController().setToolActive(true);
        TextContainer.getInstance().displayPrompt(aviso);
        return true;
    }

    @Override
    public void onToolEnd() {
        popAllMapListeners();
        _mapView.getMapTouchController().skipDeconfliction(false);
        _mapView.getMapTouchController().setToolActive(false);
        TextContainer.getInstance().closePrompt();
        final AlTerminar a = alTerminar;
        alTerminar = null;
        if (a != null)
            a.punto(tocado);
    }

    @Override
    public void dispose() {
        alTerminar = null;
        // Ya, y no con un aviso: sin registrar, ATAK no sabría terminarla y el mapa se quedaría
        // sin atender toques.
        if (getActive())
            ToolManagerBroadcastReceiver.getInstance().endCurrentTool();
        ToolManagerBroadcastReceiver.getInstance().unregisterTool(ID);
    }
}
