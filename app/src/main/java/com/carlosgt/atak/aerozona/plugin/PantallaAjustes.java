package com.carlosgt.atak.aerozona.plugin;

import android.app.AlertDialog;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.TextView;

import com.carlosgt.atak.aerozona.fuentes.AvisosAemet;
import com.carlosgt.atak.aerozona.fuentes.TiempoAemet;
import com.carlosgt.atak.aerozona.mapa.Geocercas;
import com.carlosgt.atak.aerozona.modelo.Grupos;
import com.carlosgt.atak.aerozona.modelo.Vigilancia;
import com.carlosgt.atak.aerozona.servicio.Ajustes;
import com.carlosgt.atak.aerozona.servicio.Capa;
import com.carlosgt.atak.aerozona.servicio.Servicio;

import java.util.Locale;
import java.util.Map;

/** Ajustes (§11.1.16-19): cuatro apartados plegables. */
final class PantallaAjustes {

    private final View vista;
    private final Ventanas v;
    private final Servicio servicio;
    private final Ajustes ajustes;
    private boolean poniendo;

    PantallaAjustes(View vista, Ventanas v, Servicio servicio) {
        this.vista = vista;
        this.v = v;
        this.servicio = servicio;
        ajustes = servicio.ajustes();
        pliegue(R.id.pliegue_medir, R.id.medir);
        pliegue(R.id.pliegue_leyenda, R.id.leyenda);
        pliegue(R.id.pliegue_geocercas, R.id.geocercas);
        pliegue(R.id.pliegue_datos, R.id.datos);
        vista.<RadioGroup>findViewById(R.id.medir).setOnCheckedChangeListener((g, id) -> {
            if (poniendo)
                return;
            ajustes.medirDesdePosicion(id == R.id.medir_posicion);
            servicio.aplicarAjustes();
        });
        vista.findViewById(R.id.reintentar).setOnClickListener(x -> {
            servicio.reintentar();
            v.aviso(v.texto(R.string.reintentar) + "…");
        });
    }

    /** Un botón que abre y cierra su apartado, con ▸ o ▾ delante. */
    private void pliegue(int boton, int contenido) {
        final Button b = vista.findViewById(boton);
        final String titulo = b.getText().toString();
        b.setText("▸  " + titulo);
        b.setOnClickListener(x -> {
            final View c = vista.findViewById(contenido);
            final boolean abrir = c.getVisibility() != View.VISIBLE;
            c.setVisibility(abrir ? View.VISIBLE : View.GONE);
            b.setText((abrir ? "▾  " : "▸  ") + titulo);
            if (abrir)
                actualizar();
        });
    }

    void alVerse() {
        actualizar();
    }

    void actualizar() {
        poniendo = true;
        vista.<RadioGroup>findViewById(R.id.medir).check(
                ajustes.medirDesdePosicion() ? R.id.medir_posicion : R.id.medir_centro);
        poniendo = false;
        leyenda();
        geocercas();
        datos();
    }

    /** Solo lo que está encendido, con los colores del mapa. */
    private void leyenda() {
        final LinearLayout l = vista.findViewById(R.id.leyenda);
        l.removeAllViews();
        boolean alguna = false;
        for (Capa c : Capa.values()) {
            if (!ajustes.encendida(c))
                continue;
            alguna = true;
            final TextView t = texto(l, c.titulo);
            t.setTextSize(14f);
            t.setPadding(0, 12, 0, 0);
            for (String g : grupos(c))
                texto(l, Ventanas.muestra(Grupos.color(g), Grupos.nombre(g)));
        }
        if (!alguna)
            texto(l, v.texto(R.string.ajustes_leyenda_vacia));
    }

    /** Los grupos de cada capa, también los que aún no se han cargado. */
    private static String[] grupos(Capa c) {
        switch (c) {
            case UAS:
                return new String[] { "uas:PROHIBITED", "uas:REQ_AUTHORIZATION",
                        "uas:CONDITIONAL", "uas:NO_RESTRICTION" };
            case NOTAM:
                return new String[] { "notam:WU", "notam:R", "notam:OTRO" };
            case AEREO:
                return new String[] { "aereo:CTR", "aereo:ATZ", "aereo:FIZ", "aereo:RMZ",
                        "aereo:TMZ", "aereo:P", "aereo:R", "aereo:D", "aereo:TRA",
                        "aereo:DEPORTE" };
            case PUNTOS:
                return new String[] { "punto:HELI", "punto:VUELO_LIBRE" };
            case OBSTACULOS:
                return new String[] { "obst:POSTE", "obst:TORRE", "obst:AEROGENERADOR",
                        "obst:OTRO", "tendido:4", "tendido:3", "tendido:2", "tendido:1" };
            default:
                return new String[] { "metar:VFR", "metar:MVFR", "metar:IFR", "metar:LIFR",
                        "metar:?" };
        }
    }

    private void geocercas() {
        final LinearLayout l = vista.findViewById(R.id.geocercas);
        l.removeAllViews();
        final Map<String, com.carlosgt.atak.aerozona.modelo.Zona> cargadas =
                servicio.zonasCargadas();
        final java.util.List<Geocercas.Una> todas = servicio.geocercas().todas(cargadas);
        if (todas.isEmpty()) {
            texto(l, v.texto(R.string.ajustes_geocercas_vacio));
            return;
        }
        for (Geocercas.Una g : todas) {
            final LinearLayout fila = new LinearLayout(v.atak);
            fila.setOrientation(LinearLayout.HORIZONTAL);
            fila.setBaselineAligned(false);
            final TextView t = new TextView(v.atak);
            t.setText(Ventanas.muestra(g.estado == Vigilancia.Estado.VIGENTE ? Ventanas.VERDE
                    : Ventanas.ROJO, g.nombre + ": " + g.estado.texto));
            t.setTextColor(0xFFFFFFFF);
            t.setTextSize(14f);
            fila.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT,
                    1f));
            final Button b = new Button(v.atak, null, android.R.attr.buttonStyle);
            b.setAllCaps(false);
            b.setText(v.texto(R.string.ajustes_geocerca_borrar));
            // Nunca se borra ninguna sin que el usuario lo pida y lo confirme.
            b.setOnClickListener(x -> new AlertDialog.Builder(v.atak)
                    .setMessage(v.texto(R.string.ajustes_geocerca_seguro, g.nombre))
                    .setNegativeButton(v.texto(R.string.cancelar), null)
                    .setPositiveButton(v.texto(R.string.ajustes_geocerca_borrar), (d, i) -> {
                        servicio.geocercas().borrar(g.uid);
                        geocercas();
                    }).show());
            fila.addView(b);
            l.addView(fila);
        }
    }

    private void datos() {
        final StringBuilder b = new StringBuilder("Cada cuánto se renueva cada fuente:\n")
                .append("• Zonas UAS: cada 7 días\n")
                .append("• NOTAM: cada 30 minutos\n")
                .append("• Espacio aéreo, helipuertos y vuelo libre: cada 7 días\n")
                .append("• Obstáculos: cada 7 días; tendidos: van con el plugin\n")
                .append("• METAR y TAF: cada 60 minutos\n")
                .append(String.format(Locale.ROOT, "• AEMET: avisos cada %d min, medidas cada %d,"
                        + " predicción cada %d\n", AvisosAemet.CADUCIDAD_MS / 60_000,
                        TiempoAemet.OBSERVACION_MS / 60_000, TiempoAemet.PREDICCION_MS / 60_000))
                .append("\nTras un fallo se reintenta a los 5 minutos.\n\n")
                .append(String.format(new Locale("es", "ES"), "Datos guardados: %.1f MB",
                        servicio.ocupado() / 1048576d));
        vista.<TextView>findViewById(R.id.datos_texto).setText(b);
    }

    private TextView texto(LinearLayout l, CharSequence s) {
        final TextView t = new TextView(v.atak);
        t.setText(s);
        t.setTextColor(0xFFFFFFFF);
        t.setTextSize(13f);
        l.addView(t);
        return t;
    }
}
