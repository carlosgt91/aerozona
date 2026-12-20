package com.carlosgt.atak.aerozona.plugin;

import android.app.AlertDialog;
import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.atak.plugins.impl.PluginLayoutInflater;
import com.carlosgt.atak.aerozona.mapa.Escala;
import com.carlosgt.atak.aerozona.modelo.Ficha;
import com.carlosgt.atak.aerozona.modelo.Grupos;
import com.carlosgt.atak.aerozona.modelo.Zona;
import com.carlosgt.atak.aerozona.plan.Mision;
import com.carlosgt.atak.aerozona.servicio.Ajustes;
import com.carlosgt.atak.aerozona.servicio.Capa;
import com.carlosgt.atak.aerozona.servicio.Planificador;
import com.carlosgt.atak.aerozona.servicio.Servicio;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * El panel. Inicio: la cabecera con lo que afecta al punto de medida, Ajustes, Plan de vuelo UAS,
 * Meteo y las seis capas. Al tocar un elemento del mapa, su ficha.
 */
final class Panel {

    final View vista;
    private final Ventanas v;
    private final Servicio servicio;
    private final Ajustes ajustes;
    private final ScrollView inicio, ficha, plan, ajustesVista, meteo;
    private final PantallaPlan pantallaPlan;
    private final PantallaAjustes pantallaAjustes;
    private final Map<Capa, Fila> filas = new EnumMap<>(Capa.class);
    private ScrollView actual;
    /** La zona de la ficha abierta, o null. */
    private String zonaDeLaFicha;

    /** @param atak para las ventanas, que no se pueden abrir con el contexto del plugin */
    Panel(Context contexto, Context atak, Servicio servicio, PantallaPlan.Hueco hueco) {
        v = new Ventanas(contexto, atak);
        this.servicio = servicio;
        ajustes = servicio.ajustes();
        vista = PluginLayoutInflater.inflate(contexto, R.layout.panel, null);
        inicio = vista.findViewById(R.id.inicio);
        ficha = vista.findViewById(R.id.ficha);
        plan = vista.findViewById(R.id.plan);
        ajustesVista = vista.findViewById(R.id.ajustes);
        meteo = vista.findViewById(R.id.meteo);
        pantallaPlan = new PantallaPlan(plan, v, servicio, hueco, this::verInicio);
        pantallaAjustes = new PantallaAjustes(ajustesVista, v, servicio);
        vista.<TextView>findViewById(R.id.version).setText(
                v.texto(R.string.panel_version, v.texto(R.string.version_plugin)));

        boton(R.id.cabecera, () -> v.informar(v.texto(R.string.cabecera_detalle),
                servicio.cabeceraDetalle()));
        boton(R.id.atras, this::verInicio);
        boton(R.id.ficha_atras, this::verInicio);
        boton(R.id.ficha_geocerca, this::geocerca);
        boton(R.id.abrir_ajustes, () -> {
            ver(ajustesVista);
            pantallaAjustes.alVerse();
        });
        boton(R.id.abrir_plan, this::verPlan);
        boton(R.id.abrir_meteo, this::verMeteo);
        boton(R.id.meteo_actualizar, this::pedirMeteo);
        boton(R.id.meteo_guia, () -> Preferencias.abrirPdf(contexto, atak,
                Preferencias.GUIA_AEMET));
        boton(R.id.todas, () -> {
            servicio.todas(true);
            actualizar();
        });
        boton(R.id.ninguna, () -> {
            servicio.todas(false);
            actualizar();
        });

        final ViewGroup lista = vista.findViewById(R.id.lista);
        for (Capa c : Capa.values()) {
            final Fila f = new Fila(contexto, c);
            lista.addView(f.vista);
            filas.put(c, f);
        }
        servicio.oyente(this::actualizar);
        actual = inicio;
        actualizar();
    }

    private void boton(int id, Runnable r) {
        vista.findViewById(id).setOnClickListener(x -> r.run());
    }

    private void actualizar() {
        vista.<TextView>findViewById(R.id.cabecera).setText(servicio.cabecera());
        for (Fila f : filas.values())
            f.actualizar();
        if (actual == ajustesVista)
            pantallaAjustes.actualizar();
    }

    // ---- pantallas

    void verInicio() {
        ver(inicio);
        actualizar();
    }

    void verPlan() {
        ver(plan);
        pantallaPlan.alVerse();
    }

    private void verMeteo() {
        ver(meteo);
        pedirMeteo();
    }

    private void ver(ScrollView cual) {
        actual = cual;
        for (ScrollView s : new ScrollView[] { inicio, ficha, plan, ajustesVista, meteo })
            s.setVisibility(s == cual ? View.VISIBLE : View.GONE);
        vista.findViewById(R.id.atras).setVisibility(cual == inicio ? View.GONE : View.VISIBLE);
        cual.scrollTo(0, 0);
    }

    void verFicha(Ficha f) {
        vista.<TextView>findViewById(R.id.ficha_titulo).setText(f.titulo);
        final TextView tipo = vista.findViewById(R.id.ficha_tipo);
        tipo.setText(f.subtitulo);
        tipo.setTextColor(f.color);
        vista.<TextView>findViewById(R.id.ficha_texto).setText(f.texto);
        zonaDeLaFicha = f.zona;
        vista.findViewById(R.id.ficha_geocerca)
                .setVisibility(f.zona == null ? View.INVISIBLE : View.VISIBLE);
        ver(ficha);
    }

    // ---- Meteo

    private void pedirMeteo() {
        final TextView t = vista.findViewById(R.id.meteo_texto);
        final boolean clave = !ajustes.claveAemet().isEmpty();
        vista.findViewById(R.id.meteo_actualizar).setVisibility(clave ? View.VISIBLE : View.GONE);
        if (!clave) {
            t.setText(R.string.meteo_sin_clave);
            return;
        }
        t.setText(R.string.meteo_cargando);
        servicio.meteo(t::setText);
    }

    // ---- geocerca desde la ficha (§11.1.15)

    private void geocerca() {
        final Zona z = zonaDeLaFicha == null ? null : servicio.zona(zonaDeLaFicha);
        if (z == null) {
            v.aviso(R.string.geocerca_sin_zona);
            return;
        }
        boolean huecos = false;
        for (com.carlosgt.atak.aerozona.modelo.Parte p : z.partes)
            huecos |= !p.huecos.isEmpty();
        final AlertDialog.Builder b = new AlertDialog.Builder(v.atak)
                .setTitle(v.texto(R.string.geocerca_titulo, z.titulo()))
                .setMessage(v.texto(R.string.geocerca_explicacion)
                        + (huecos ? v.texto(R.string.geocerca_huecos) : ""))
                .setNegativeButton(v.texto(R.string.cancelar), null)
                .setPositiveButton(v.texto(R.string.geocerca_entrar),
                        (d, i) -> crearGeocerca(z, false));
        if (!huecos) // con huecos solo «no entrar» (§10)
            b.setNeutralButton(v.texto(R.string.geocerca_salir), (d, i) -> crearGeocerca(z, true));
        b.show();
    }

    private void crearGeocerca(Zona z, boolean salir) {
        final String fallo = servicio.geocerca(z, salir);
        v.aviso(fallo == null ? v.texto(R.string.geocerca_creada)
                : v.texto(R.string.geocerca_fallo, fallo));
    }

    // ---- una capa

    private final class Fila {
        final Capa capa;
        final View vista;
        final Button conmutador, desplegar;
        final TextView estado;
        final LinearLayout opciones;
        Button mision, filtro, escala, volumen, nombres;

        Fila(Context contexto, Capa capa) {
            this.capa = capa;
            vista = PluginLayoutInflater.inflate(contexto, R.layout.fila_capa, null);
            conmutador = vista.findViewById(R.id.conmutador);
            desplegar = vista.findViewById(R.id.desplegar);
            estado = vista.findViewById(R.id.estado);
            opciones = vista.findViewById(R.id.opciones);
            // Todas las filas comparten identificadores: que Android no restaure nada.
            vista.setSaveFromParentEnabled(false);
            conmutador.setOnClickListener(x -> {
                ajustes.encender(capa, !ajustes.encendida(capa));
                servicio.aplicarAjustes();
                Panel.this.actualizar();
            });
            desplegar.setContentDescription(capa.titulo);
            desplegar.setOnClickListener(x -> {
                final boolean abrir = opciones.getVisibility() != View.VISIBLE;
                opciones.setVisibility(abrir ? View.VISIBLE : View.GONE);
                desplegar.setText(abrir ? R.string.plegar : R.string.desplegar);
            });
            if (capa == Capa.UAS)
                mision = opcion(this::ventanaMision);
            if (capa.grupos != null)
                filtro = opcion(this::ventanaFiltro);
            escala = opcion(this::ventanaEscala);
            if (capa.conVolumen) {
                volumen = opcion(() -> {
                    ajustes.volumenes(capa, !ajustes.volumenes(capa));
                    servicio.aplicarAjustes();
                    actualizar();
                });
                nombres = opcion(() -> {
                    ajustes.etiquetas(capa, !ajustes.etiquetas(capa));
                    servicio.aplicarAjustes();
                    actualizar();
                });
            }
        }

        private Button opcion(Runnable r) {
            final Button b = new Button(v.atak, null, android.R.attr.buttonStyle);
            b.setAllCaps(false);
            b.setTextSize(13f);
            b.setGravity(android.view.Gravity.START | android.view.Gravity.CENTER_VERTICAL);
            b.setOnClickListener(x -> r.run());
            opciones.addView(b, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return b;
        }

        void actualizar() {
            conmutador.setText(v.sino(capa.titulo, ajustes.encendida(capa)));
            estado.setText(servicio.estado(capa));
            if (mision != null)
                mision.setText(v.sino(v.texto(R.string.mision),
                        servicio.planificador().mision().activa));
            if (filtro != null)
                filtro.setText(v.texto(R.string.filtro_de, mayuscula(capa.grupos),
                        resumenFiltro()));
            escala.setText(v.texto(R.string.mostrar_en, textoEscala(ajustes.umbral(capa))));
            if (volumen != null) {
                volumen.setText(v.sino(v.texto(R.string.volumen_3d), ajustes.volumenes(capa)));
                nombres.setText(v.sino(v.texto(R.string.nombres), ajustes.etiquetas(capa)));
            }
        }

        /** «todo (16)» o «3 de 4 tipos». */
        private String resumenFiltro() {
            final Map<String, Integer> r = servicio.recuento(capa);
            final Set<String> fuera = ajustes.ocultos(capa);
            int total = 0, vistos = 0, gruposVistos = 0;
            for (Map.Entry<String, Integer> e : r.entrySet()) {
                total += e.getValue();
                if (!fuera.contains(e.getKey())) {
                    vistos += e.getValue();
                    gruposVistos++;
                }
            }
            if (fuera.isEmpty())
                return v.texto(R.string.filtro_todo, total);
            return v.texto(R.string.filtro_parte, gruposVistos, r.size()) + " (" + vistos + ")";
        }

        private void ventanaEscala() {
            final int[] umbrales = capa == Capa.OBSTACULOS ? Escala.UMBRALES_CON_DOS
                    : Escala.UMBRALES;
            final CharSequence[] t = new CharSequence[umbrales.length];
            int marcada = -1;
            for (int i = 0; i < t.length; i++) {
                t[i] = textoEscala(umbrales[i]);
                if (umbrales[i] == ajustes.umbral(capa))
                    marcada = i;
            }
            v.elegirUno(v.texto(R.string.escala_de, capa.titulo), t, marcada, i -> {
                ajustes.umbral(capa, umbrales[i]);
                servicio.aplicarAjustes();
                Panel.this.actualizar();
            });
        }

        /** Casillas con el número de elementos de cada tipo. */
        private void ventanaFiltro() {
            final Map<String, Integer> r = servicio.recuento(capa);
            final Set<String> fuera = new HashSet<>(ajustes.ocultos(capa));
            // Lo que se quitó y ya no está cargado también se puede volver a poner.
            for (String g : fuera)
                if (!r.containsKey(g))
                    r.put(g, 0);
            if (r.isEmpty()) {
                v.informar(v.texto(R.string.filtro_titulo, capa.titulo, capa.grupos),
                        v.texto(R.string.filtro_vacio));
                return;
            }
            final List<String> grupos = new ArrayList<>(r.keySet());
            final CharSequence[] t = new CharSequence[grupos.size()];
            final boolean[] marcadas = new boolean[grupos.size()];
            for (int i = 0; i < t.length; i++) {
                final String g = grupos.get(i);
                t[i] = Ventanas.muestra(Grupos.color(g), Grupos.nombre(g) + " (" + r.get(g) + ")");
                marcadas[i] = !fuera.contains(g);
            }
            new AlertDialog.Builder(v.atak)
                    .setTitle(v.texto(R.string.filtro_titulo, capa.titulo, capa.grupos))
                    .setMultiChoiceItems(t, marcadas, (d, i, si) -> marcadas[i] = si)
                    .setNegativeButton(v.texto(R.string.cancelar), null)
                    .setPositiveButton(v.texto(R.string.aceptar), (d, x) -> {
                        final Set<String> nuevos = new HashSet<>();
                        for (int i = 0; i < marcadas.length; i++)
                            if (!marcadas[i])
                                nuevos.add(grupos.get(i));
                        ajustes.ocultos(capa, nuevos);
                        servicio.aplicarAjustes();
                        Panel.this.actualizar();
                    }).show();
        }

        /** El filtro por misión (§11.1.10): casillas, categoría y «Qué hace». */
        private void ventanaMision() {
            final Planificador p = servicio.planificador();
            final Mision m = p.mision();
            final LinearLayout l = new LinearLayout(v.atak);
            l.setOrientation(LinearLayout.VERTICAL);
            final int margen = (int) (16 * v.atak.getResources().getDisplayMetrics().density);
            l.setPadding(margen, margen / 2, margen, 0);
            final CheckBox activa = casilla(l, R.string.mision_activado, m.activa);
            final CheckBox interior = casilla(l, R.string.mision_interior, m.interior);
            final CheckBox noEasa = casilla(l, R.string.mision_no_easa, m.noEasa);
            final CheckBox titular = casilla(l, R.string.mision_titular, m.titular);
            final CheckBox permiso = casilla(l, R.string.mision_permiso, m.permisoEdificio);
            final Mision.Categoria[] categoria = { m.categoria };
            final Button cat = new Button(v.atak, null, android.R.attr.buttonStyle);
            cat.setAllCaps(false);
            cat.setText(v.texto(R.string.mision_categoria, categoria[0].titulo));
            cat.setOnClickListener(x -> {
                final Mision.Categoria[] todas = Mision.Categoria.values();
                final CharSequence[] t = new CharSequence[todas.length];
                for (int i = 0; i < t.length; i++)
                    t[i] = todas[i].titulo;
                v.elegir(v.texto(R.string.mision), t, i -> {
                    categoria[0] = todas[i];
                    cat.setText(v.texto(R.string.mision_categoria, categoria[0].titulo));
                });
            });
            l.addView(cat);
            final ScrollView s = new ScrollView(v.atak);
            s.addView(l);
            final AlertDialog d = new AlertDialog.Builder(v.atak).setTitle(v.texto(R.string.mision))
                    .setView(s)
                    .setNegativeButton(v.texto(R.string.cancelar), null)
                    .setNeutralButton(v.texto(R.string.mision_que_hace), null)
                    .setPositiveButton(v.texto(R.string.aceptar), (x, i) -> {
                        p.mision(new Mision(activa.isChecked(), categoria[0],
                                p.plan().altura, interior.isChecked(), noEasa.isChecked(),
                                titular.isChecked(), permiso.isChecked()));
                        Panel.this.actualizar();
                    }).create();
            d.show();
            // «Qué hace» explica sin cerrar la ventana.
            d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(x -> v.informar(
                    v.texto(R.string.mision_que_hace), v.texto(R.string.mision_explicacion)));
        }

        private CheckBox casilla(LinearLayout l, int texto, boolean marcada) {
            final CheckBox c = new CheckBox(v.atak);
            c.setText(texto == 0 ? "" : v.texto(texto));
            c.setChecked(marcada);
            c.setSaveEnabled(false);
            l.addView(c);
            return c;
        }
    }

    private String textoEscala(int umbral) {
        return umbral == Escala.SIEMPRE ? v.texto(R.string.siempre)
                : v.texto(R.string.hasta_escala, umbral, servicio.unidad());
    }

    private static String mayuscula(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
