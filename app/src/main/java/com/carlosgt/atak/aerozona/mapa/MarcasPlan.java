package com.carlosgt.atak.aerozona.mapa;

import android.content.Context;

import com.atakmap.android.drawing.mapItems.DrawingShape;
import com.atakmap.android.maps.DefaultMapGroup;
import com.atakmap.android.maps.MapGroup;
import com.atakmap.android.maps.MapItem;
import com.atakmap.android.maps.MapView;
import com.atakmap.android.maps.Marker;
import com.atakmap.android.maps.Polyline;
import com.atakmap.android.maps.Shape;
import com.atakmap.coremap.maps.assets.Icon;
import com.atakmap.coremap.maps.coords.GeoPoint;
import com.carlosgt.atak.aerozona.modelo.Anillo;

import java.util.UUID;

/**
 * El despegue y el borde del área. Son locales: ni se envían ni se guardan en la base de ATAK. En
 * el hilo principal.
 */
public final class MarcasPlan {

    private static final int BORDE = 0xFFF5F5F5;

    private final MapView mapa;
    private final MapGroup grupo = new DefaultMapGroup("AeroZona: plan de vuelo");
    private final Icon icono;
    private final Runnable alBorrar;
    private Marker despegue;
    private Polyline borde;

    /** @param alBorrar cuando el usuario borra el despegue desde el mapa */
    public MarcasPlan(MapView mapa, Context contextoPlugin, int icono, Runnable alBorrar) {
        this.mapa = mapa;
        this.alBorrar = alBorrar;
        this.icono = new Icon.Builder().setImageUri(Icon.STATE_DEFAULT,
                "android.resource://" + contextoPlugin.getPackageName() + "/" + icono).build();
        grupo.setMetaBoolean("addToObjList", false);
        mapa.getRootGroup().addGroup(grupo);
    }

    public void parar() {
        quitar();
        mapa.getRootGroup().removeGroup(grupo);
    }

    private static void local(MapItem m) {
        m.setMetaBoolean("nevercot", true);
        m.setMetaBoolean("addToObjList", false);
        m.setMovable(false);
    }

    public void poner(double lat, double lon, Anillo contorno) {
        quitar();
        if (contorno != null) {
            borde = new Polyline(UUID.randomUUID().toString());
            borde.setType("aerozona-area");
            local(borde);
            borde.setClickable(false);
            borde.setStrokeColor(BORDE);
            borde.setStrokeWeight(2d);
            borde.setPoints(puntos(contorno));
            borde.setStyle(Shape.STYLE_STROKE_MASK | Polyline.STYLE_CLOSED_MASK);
            grupo.addItem(borde);
        }
        if (Double.isNaN(lat) || Double.isNaN(lon))
            return;
        despegue = new Marker(new GeoPoint(lat, lon), UUID.randomUUID().toString());
        despegue.setType("aerozona-despegue");
        local(despegue);
        despegue.setTitle("Despegue");
        despegue.setMetaString("callsign", "Despegue");
        despegue.setMetaBoolean("removable", true);
        despegue.setMetaBoolean("adapt_marker_icon", false); // si no, ATAK pone el suyo
        despegue.setIcon(icono);
        despegue.setRadialMenu("menus/default_item.xml");
        despegue.addOnGroupChangedListener(vigilante);
        grupo.addItem(despegue);
    }

    private void quitar() {
        if (despegue != null) {
            despegue.removeOnGroupChangedListener(vigilante);
            despegue.removeFromGroup();
            despegue = null;
        }
        if (borde != null)
            borde.removeFromGroup();
        borde = null;
    }

    private final MapItem.OnGroupChangedListener vigilante = new MapItem.OnGroupChangedListener() {
        @Override
        public void onItemAdded(MapItem m, MapGroup g) {
        }

        @Override
        public void onItemRemoved(MapItem m, MapGroup g) {
            alBorrar.run();
        }
    };

    private static GeoPoint[] puntos(Anillo a) {
        final GeoPoint[] p = new GeoPoint[a.vertices()];
        for (int i = 0; i < p.length; i++)
            p[i] = new GeoPoint(a.lat[i], a.lon[i]);
        return p;
    }

    /**
     * ATAK no recuerda que una forma iba sin relleno: al reiniciar la rellena con su color, que de
     * fábrica es blanco opaco y taparía las zonas. Por eso el color también va transparente.
     */
    public static void sinRelleno(DrawingShape f) {
        f.setFillColor(0x00FFFFFF);
        f.setFilled(false);
    }
}
