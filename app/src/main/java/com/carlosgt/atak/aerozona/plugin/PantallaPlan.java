package com.carlosgt.atak.aerozona.plugin;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import com.carlosgt.atak.aerozona.plan.Plan;
import com.carlosgt.atak.aerozona.servicio.Planificador;
import com.carlosgt.atak.aerozona.servicio.Servicio;

import java.util.Locale;

/** El plan de vuelo UAS: resultado arriba, terreno, ajustes del plan, despegue y techo. */
final class PantallaPlan implements Planificador.Oyente {

    /** El sitio del panel en ATAK. */
    interface Hueco {
        void cerrar();

        void volver();
    }

    private static final int ALTURA_MAXIMA = 5000, TECHO_MAXIMO = 60_000;
    private static final Locale ES = new Locale("es", "ES");

    private final View vista;
    private final Ventanas v;
    private final Servicio servicio;
    private final Planificador planificador;
    private final Plan plan;
    private final Hueco hueco;

    PantallaPlan(View vista, Ventanas v, Servicio servicio, Hueco hueco, Runnable aCapas) {
        this.vista = vista;
        this.v = v;
        this.servicio = servicio;
        this.hueco = hueco;
        planificador = servicio.planificador();
        plan = planificador.plan();

        boton(R.id.a_capas, aCapas);
        boton(R.id.terreno, () -> {
            if (!planificador.hayArea() && !planificador.terreno())
                v.aviso(R.string.plan_terreno_sin_despegue);
            planificador.terreno(!planificador.terreno());
        });
        boton(R.id.pliegue_plan, () -> {
            final View a = vista.findViewById(R.id.ajustes_plan);
            a.setVisibility(a.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
        });
        boton(R.id.despegue, this::menuDespegue);
        boton(R.id.altura, this::elegirAltura);
        boton(R.id.radio, this::elegirRadio);
        boton(R.id.asignado, this::escribirTecho);
        boton(R.id.calcular, () -> planificador.asignado(false));
        boton(R.id.tramites, this::tramites);
        boton(R.id.resumen, this::resumen);
        planificador.oyente(this);
        cambio();
    }

    void alVerse() {
        planificador.repasar();
        cambio();
    }

    @Override
    public void aviso(String texto) {
        v.aviso(texto);
    }

    @Override
    public void cambio() {
        final String unidad = servicio.ajustes().unidad();
        final String r = planificador.resultado();
        final double maxima = planificador.cotaMaxima();
        texto(R.id.resultado, r);
        vista.<Button>findViewById(R.id.terreno)
                .setText(v.sino(v.texto(R.string.plan_terreno), planificador.terreno()));
        texto(R.id.altura, v.texto(R.string.plan_altura_boton, Plan.altura(plan.altura)));
        final Button radio = vista.findViewById(R.id.radio);
        radio.setEnabled(plan.poligono == null);
        radio.setText(v.texto(R.string.plan_radio_boton, Plan.distancia(plan.radio, unidad)));
        texto(R.id.area, plan.poligono == null
                ? v.texto(R.string.plan_circulo, Plan.distancia(plan.radio, unidad))
                : v.texto(R.string.plan_es_poligono,
                        String.format(ES, "%.2f", plan.area().km2())));
        final double cota = planificador.cotaDespegue();
        texto(R.id.cota_despegue, !plan.hayDespegue() ? v.texto(R.string.plan_sin_despegue)
                : Double.isNaN(cota) ? (planificador.leyendo() ? "Leyendo…"
                        : "Sin dato de elevación en el despegue.")
                        : String.format(ES, "%.0f m (%s) AMSL, en %.5f, %.5f", cota,
                                Plan.pies(cota / 0.3048d), plan.lat, plan.lon));
        // El modo elegido lleva la marca.
        vista.<Button>findViewById(R.id.asignado).setText(marca(plan.asignado,
                plan.techoPies > 0 ? v.texto(R.string.plan_asignado) + ": "
                        + Plan.pies(plan.techoPies) : v.texto(R.string.plan_asignado)));
        vista.<Button>findViewById(R.id.calcular)
                .setText(marca(!plan.asignado, v.texto(R.string.plan_calcular)));
        final String pasos = plan.pasos(maxima, cota);
        final int ver = !plan.asignado && pasos != null ? View.VISIBLE : View.GONE;
        vista.findViewById(R.id.pasos_titulo).setVisibility(ver);
        vista.findViewById(R.id.pasos).setVisibility(ver);
        if (pasos != null)
            texto(R.id.pasos, pasos);
    }

    private static String marca(boolean si, String texto) {
        return (si ? "✓ " : "") + texto;
    }

    // ---- punto de despegue

    private void menuDespegue() {
        final CharSequence[] t = {
                v.texto(R.string.plan_aqui),
                v.texto(R.string.plan_tocar),
                v.texto(plan.poligono == null ? R.string.plan_dibujar : R.string.plan_quitar_dibujo),
                v.texto(R.string.plan_geocerca),
                v.texto(R.string.plan_borrar) };
        // «Cancelar» es el botón de la ventana.
        v.elegir(v.texto(R.string.plan_despegue), t, i -> {
            switch (i) {
                case 0:
                    if (!planificador.despegueAqui())
                        v.aviso(R.string.plan_sin_posicion);
                    break;
                case 1:
                    hueco.cerrar();
                    planificador.tocarDespegue(hueco::volver);
                    break;
                case 2:
                    if (plan.poligono != null) {
                        planificador.quitarPoligono();
                    } else {
                        hueco.cerrar();
                        planificador.dibujarPoligono(hueco::volver);
                    }
                    break;
                case 3:
                    final String fallo = planificador.geocerca();
                    v.aviso(fallo == null ? v.texto(R.string.geocerca_creada)
                            : v.texto(R.string.geocerca_fallo, fallo));
                    break;
                default:
                    planificador.borrar();
                    break;
            }
        });
    }

    // ---- ajustes del plan

    private void elegirRadio() {
        final String unidad = servicio.ajustes().unidad();
        final double[] r = Plan.radios(unidad);
        final CharSequence[] t = new CharSequence[r.length];
        for (int i = 0; i < r.length; i++)
            t[i] = Plan.distancia(r[i] * Plan.metros(unidad), unidad);
        v.elegir(v.texto(R.string.plan_radio), t,
                i -> planificador.radio(r[i] * Plan.metros(unidad)));
    }

    private void elegirAltura() {
        final int n = Plan.ALTURAS.length;
        final CharSequence[] t = new CharSequence[n + 1];
        for (int i = 0; i < n; i++)
            t[i] = Plan.altura(Plan.ALTURAS[i])
                    + (Plan.ALTURAS[i] == Plan.ALTURA_ABIERTA ? " (límite de la categoría abierta)"
                            : "");
        t[n] = v.texto(R.string.plan_otra);
        v.elegir(v.texto(R.string.plan_altura), t, i -> {
            if (i < n)
                planificador.altura(Plan.ALTURAS[i]);
            else
                v.escribir(v.texto(R.string.plan_altura_metros), (int) Math.round(plan.altura),
                        ALTURA_MAXIMA, planificador::altura);
        });
    }

    private void escribirTecho() {
        v.escribir(v.texto(R.string.plan_techo_pies), plan.techoPies, TECHO_MAXIMO, pies -> {
            planificador.techo(pies);
            planificador.asignado(true);
        });
    }

    // ---- salidas

    private void tramites() {
        final CharSequence[] t = { v.texto(R.string.enlace_drones),
                v.texto(R.string.enlace_planea), v.texto(R.string.enlace_aesa) };
        final String[] url = { "https://drones.enaire.es/", "https://planea.enaire.es/",
                "https://www.seguridadaerea.gob.es/es/ambitos/drones" };
        v.elegir(v.texto(R.string.plan_tramites_nota), t, i -> v.abrir(url[i]));
    }

    private void resumen() {
        final String r = planificador.resumen(servicio.ajustes().unidad());
        if (r == null) {
            v.aviso(R.string.plan_falta_despegue);
            return;
        }
        final TextView t = new TextView(v.atak);
        t.setText(r + v.texto(R.string.plan_resumen_aviso));
        t.setTextIsSelectable(true);
        final int m = (int) (16 * v.atak.getResources().getDisplayMetrics().density);
        t.setPadding(m, m, m, 0);
        final android.widget.ScrollView s = new android.widget.ScrollView(v.atak);
        s.addView(t);
        new AlertDialog.Builder(v.atak).setTitle(v.texto(R.string.plan_resumen)).setView(s)
                .setNegativeButton(v.texto(R.string.cancelar), null)
                .setPositiveButton(v.texto(R.string.plan_copiar), (d, i) -> {
                    ((ClipboardManager) v.atak.getSystemService(Context.CLIPBOARD_SERVICE))
                            .setPrimaryClip(ClipData.newPlainText("AeroZona", r));
                    v.aviso(R.string.plan_copiado);
                }).show();
    }

    // ---- ayudas

    private void boton(int id, Runnable r) {
        vista.findViewById(id).setOnClickListener(x -> r.run());
    }

    private void texto(int id, String t) {
        vista.<TextView>findViewById(id).setText(t);
    }
}
