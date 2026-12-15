package com.carlosgt.atak.aerozona.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import com.atak.plugins.impl.PluginLayoutInflater;
import com.atakmap.android.maps.MapView;
import com.carlosgt.atak.aerozona.Lang;
import com.carlosgt.atak.aerozona.MissionFilter;
import com.carlosgt.atak.aerozona.Airspace;
import com.carlosgt.atak.aerozona.AirspaceFeatures;
import com.carlosgt.atak.aerozona.Metar;
import com.carlosgt.atak.aerozona.MetarFeed;
import com.carlosgt.atak.aerozona.MetarFeatures;
import com.carlosgt.atak.aerozona.PointText;
import com.carlosgt.atak.aerozona.Site;
import com.carlosgt.atak.aerozona.FenceWatch;
import com.carlosgt.atak.aerozona.ZoneFence;
import com.carlosgt.atak.aerozona.ZoneRing;
import com.carlosgt.atak.aerozona.ZoneManager;
import com.carlosgt.atak.aerozona.plugin.R;
import com.atakmap.coremap.maps.coords.GeoPoint;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * The pane: a status line, three buttons, the list, and a settings page in place of the
 * list. The takwerx shape, so an operator moving between plugins already knows where
 * everything is.
 */
public class ZonePane implements ZoneManager.Listener {


    private final MapView mapView;
    private final Context pluginContext;
    private final ZoneManager manager;
    private final SharedPreferences prefs;

    private View root;
    private ListView list;
    private View header, settingsPage, detailsPage;
    private TextView detailsTitle, detailsBody;
    private Button detailsBack, detailsGeofence;
    /** The zone on the details page, when that is what it shows. */
    private Airspace showingZone;
    private Button settingsButton, refreshButton, backButton, planButton;
    /** What the Flight Plan button does; the plugin supplies it. */
    private Runnable onPlan;
    private TextView statusText, headingText;
    private LinearLayout settingsContainer, keyBody;
    private TextView downloadedNote;
    private Fold fromFold, keyFold, updatesFold, fencesFold;
    private LinearLayout fencesContainer, fromContainer, layerList;

    private final SimpleDateFormat local = new SimpleDateFormat("EEE d MMM HH:mm", Locale.getDefault());

    public ZonePane(MapView mapView, Context pluginContext, ZoneManager manager) {
        this.mapView = mapView;
        this.pluginContext = pluginContext;
        this.manager = manager;
        this.prefs = mapView.getContext().getSharedPreferences("aerozona", Context.MODE_PRIVATE);
    }

    public View build() {
        root = PluginLayoutInflater.inflate(pluginContext, R.layout.main_layout, null);
        statusText = root.findViewById(R.id.status);
        list = root.findViewById(R.id.tfr_list);
        settingsPage = root.findViewById(R.id.settings_page);
        settingsContainer = root.findViewById(R.id.settings_container);
        detailsPage = root.findViewById(R.id.details_page);
        detailsTitle = root.findViewById(R.id.details_title);
        detailsBody = root.findViewById(R.id.details_body);
        detailsBack = root.findViewById(R.id.btn_details_back);
        detailsGeofence = root.findViewById(R.id.btn_details_geofence);

        header = PluginLayoutInflater.inflate(pluginContext, R.layout.controls_header, null);
        list.addHeaderView(header, null, false);
        list.setAdapter(new android.widget.ArrayAdapter<String>(pluginContext, 0));

        settingsButton = header.findViewById(R.id.btn_settings);
        refreshButton = header.findViewById(R.id.btn_refresh);
        planButton = header.findViewById(R.id.btn_plan);
        headingText = header.findViewById(R.id.list_heading);
        layerList = header.findViewById(R.id.layer_list);
        header.findViewById(R.id.layers_all_on).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                manager.setAllLayersOn(true);
                render();
            }
        });
        header.findViewById(R.id.layers_all_off).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                manager.setAllLayersOn(false);
                render();
            }
        });

        final View settings = PluginLayoutInflater.inflate(pluginContext,
                R.layout.settings_controls, null);
        settingsContainer.addView(settings);
        backButton = root.findViewById(R.id.btn_settings_back);
        keyBody = settings.findViewById(R.id.fold_key_body);
        downloadedNote = settings.findViewById(R.id.downloaded_note);

        fromContainer = settings.findViewById(R.id.from_container);

        fencesContainer = settings.findViewById(R.id.fences_container);
        fencesFold = new Fold(settings, R.id.fold_fences_head, R.id.fold_fences_chev,
                R.id.fold_fences_body, "fold.fences");
        fromFold = new Fold(settings, R.id.fold_from_head, R.id.fold_from_chev,
                R.id.fold_from_body, "fold.from");
        keyFold = new Fold(settings, R.id.fold_key_head, R.id.fold_key_chev,
                R.id.fold_key_body, "fold.key");
        updatesFold = new Fold(settings, R.id.fold_updates_head, R.id.fold_updates_chev,
                R.id.fold_updates_body, "fold.updates");

        wire();
        render();
        return root;
    }

    /** The pane opens on the main screen every time; a reused one would reopen on Settings. */
    public void onShown() {
        if (!isShowingDetails())
            showList();
    }

    private void wire() {
        settingsButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showSettings(true);
            }
        });
        // The planner is UAS Flight Plan's own pane, carried over whole, and it opens
        // as its own pane rather than a page in here: that is the screen the operator
        // already knows and nothing about it should change.
        planButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (onPlan != null)
                    onPlan.run();
            }
        });
        backButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showSettings(false);
            }
        });
        detailsBack.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // Back takes ATAK's pinned callout with it, whichever way the item was picked.
                com.carlosgt.atak.aerozona.plugin.AirAware.clearAtakSelection();
                showList();
            }
        });
        detailsGeofence.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (showingZone != null)
                    geofence(showingZone);
            }
        });
        refreshButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showWeather();
            }
        });
        // The row's own listener, not the list's: a row holding a focusable Button stops
        // firing OnItemClickListener altogether, so the tap would simply die.
        list.setOnItemClickListener(null);
    }

    private void showSettings(boolean on) {
        settingsPage.setVisibility(on ? View.VISIBLE : View.GONE);
        detailsPage.setVisibility(View.GONE);
        list.setVisibility(on ? View.GONE : View.VISIBLE);
        if (on)
            render();
    }

    /** Back to the list from wherever. */
    public void showList() {
        showingZone = null;
        settingsPage.setVisibility(View.GONE);
        detailsPage.setVisibility(View.GONE);
        list.setVisibility(View.VISIBLE);
        render();
    }

    public void setOnPlan(Runnable r) {
        this.onPlan = r;
    }

    public boolean isShowingDetails() {
        return detailsPage != null && detailsPage.getVisibility() == View.VISIBLE;
    }

    @Override
    public void onChanged() {
        render();
    }

    // ---- drawing the pane ----

    public void render() {
        if (root == null)
            return;
        // Refresh is the restrictions' download, so it follows that layer and not the
        // plugin: there is no plugin-wide on any more.
        refreshButton.setEnabled(!weatherLoading);
        statusText.setText(manager.status());

        buildLayerRows();
        rebuildList();
        renderSettings();
    }

    private void rebuildList() {
        headingText.setVisibility(View.GONE);
    }

    /** Settings now holds only what is not a layer's own: see the layer rows for those. */
    private void renderSettings() {
        fromFold.label(Lang.t("Medir desde", "Measure from"), manager.measureFromLabel());
        buildFrom();

        keyFold.label(Lang.t("Leyenda del mapa", "Map key"), null);
        buildKey();

        // buildFences labels its own fold, so leaving it out of the render left the
        // Geofences row on the Settings page blank: a button with a chevron and no
        // words on it. In layout order, between Map key and Updates.
        buildFences();

        updatesFold.label(Lang.t("Actualizaciones", "Updates"), Lang.t("automáticas", "automatic"));
        downloadedNote.setText(Lang.t("Los NOTAM se renuevan cada 30 minutos; las zonas UAS y el espacio aéreo, cada 7 días. ",
                "NOTAMs refresh every 30 minutes; UAS zones and airspace, every 7 days. ")
                + manager.describeCacheForDisplay());
    }

    /**
     * The operator's own geofences, and a way to clear the ones guarding nothing.
     *
     * <p>Never removed on the plugin's own initiative: it is their shape, so the plugin
     * reports what has become of the restriction and offers the removal.
     */
    private void buildFences() {
        final List<FenceWatch.Watched> fences = manager.allFences();
        final List<FenceWatch.Watched> stale = manager.staleFences();
        fencesFold.label(Lang.t("Geocercas", "Geofences"), fences.isEmpty()
                ? Lang.t("ninguna creada", "none made")
                : stale.isEmpty() ? Lang.t(fences.size() + ", ninguna desactualizada", fences.size() + ", none out of date")
                        : Lang.t(stale.size() + " de " + fences.size() + " desactualizadas",
                                stale.size() + " of " + fences.size() + " out of date"));
        fencesContainer.removeAllViews();
        if (fences.isEmpty()) {
            final TextView t = new TextView(pluginContext);
            t.setText(Lang.t("No ha creado ninguna. Toque Geocerca en la ficha de una zona para crear una.",
                    "You have not made any. Geofence on a zone's page makes one."));
            t.setTextSize(13f);
            t.setTextColor(pluginContext.getResources().getColor(R.color.dim_text));
            fencesContainer.addView(t);
            return;
        }
        // Every one, not only the ones that have gone out of date. Listing just the
        // stale ones meant a fence that was perfectly fine never appeared, so after
        // making one the page still read as though nothing was there.
        for (final FenceWatch.Watched w : fences) {
            final boolean ok = w.state == FenceWatch.State.CURRENT
                    || w.state == FenceWatch.State.UNCHECKED;
            final TextView t = new TextView(pluginContext);
            t.setText(w.title + " - " + FenceWatch.words(w.state));
            t.setTextSize(13f);
            t.setPadding(0, 6, 0, 2);
            t.setTextColor(pluginContext.getResources().getColor(
                    ok ? R.color.dim_text : R.color.white));
            fencesContainer.addView(t);

            // Only the stale ones offer removal. A live one is removed from the map the
            // way the operator made it, and a button here would invite clearing a fence
            // that is still guarding something.
            if (ok)
                continue;

            final Button b = new Button(pluginContext, null, 0, R.style.TakwerxButton);
            final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = 4;
            b.setLayoutParams(lp);
            b.setText(Lang.t("Eliminar esta geocerca", "Remove this geofence"));
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    manager.removeFence(w.uid);
                    render();
                }
            });
            fencesContainer.addView(b);
        }
        if (stale.size() > 1) {
            final Button all = new Button(pluginContext, null, 0, R.style.TakwerxButton);
            final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = 6;
            all.setLayoutParams(lp);
            all.setText(Lang.t("Eliminar todas (" + stale.size() + ")", "Remove all " + stale.size()));
            all.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    for (FenceWatch.Watched w2 : manager.staleFences())
                        manager.removeFence(w2.uid);
                    render();
                }
            });
            fencesContainer.addView(all);
        }
    }

    private void pickAirfieldGate() {
        pickBarGate(Lang.t("Mostrar aeródromos cuando la barra de escala indique",
                "Show airfields when the scale bar reads"),
                manager.airfieldBarMeters(), new OnGate() {
                    @Override
                    public void set(long meters) {
                        manager.setAirfieldBarMeters(meters);
                    }
                });
    }

    private interface OnGate {
        void set(long meters);
    }

    /** One scale-bar picker, since three gates now want the same list. */
    private void pickBarGate(String title, long current, final OnGate onGate) {
        final String unit = Units.bigLabel();
        final double[] presets = { 1, 5, 10, 25, 50, 100 };
        final String[] labels = new String[presets.length + 1];
        final double[] meters = new double[presets.length + 1];
        for (int i = 0; i < presets.length; i++) {
            labels[i] = trim(presets[i]) + " " + unit + Lang.t(" o más cerca", " or closer");
            meters[i] = Units.bigToMeters(presets[i]);
        }
        labels[presets.length] = Lang.t("Siempre", "Always");
        meters[presets.length] = -1;
        int checked = presets.length;
        for (int i = 0; i < meters.length - 1; i++)
            if (Math.abs(meters[i] - current) < 1)
                checked = i;
        final AlertDialog d = new AlertDialog.Builder(mapView.getContext())
                .setTitle(title)
                .setSingleChoiceItems(labels, checked, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dlg, int which) {
                        onGate.set((long) Math.round(meters[which]));
                        dlg.dismiss();
                        render();
                    }
                })
                .setNegativeButton(Lang.t("Cancelar", "Cancel"), null)
                .show();
        fromTop(d);
    }

    /** What the distances and the ordering are measured from. */
    private void buildFrom() {
        fromContainer.removeAllViews();
        addChoice(fromContainer, Lang.t("Mi ubicación", "My location"), manager.measureFrom() == ZoneManager.FROM_ME,
                new Runnable() {
                    @Override
                    public void run() {
                        manager.setMeasureFrom(ZoneManager.FROM_ME);
                    }
                });
        addChoice(fromContainer, Lang.t("Centro del mapa", "Map center"),
                manager.measureFrom() == ZoneManager.FROM_MAP_CENTER, new Runnable() {
                    @Override
                    public void run() {
                        manager.setMeasureFrom(ZoneManager.FROM_MAP_CENTER);
                    }
                });
    }

    private void addChoice(LinearLayout into, String text, boolean chosen, final Runnable act) {
        final Button b = new Button(pluginContext, null, 0, R.style.TakwerxButton);
        final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = 4;
        b.setLayoutParams(lp);
        b.setText(text);
        b.setTextColor(pluginContext.getResources().getColor(
                chosen ? R.color.state_on : R.color.white));
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                act.run();
                render();
            }
        });
        into.addView(b);
    }

    /**
     * The layer rows on the front page: each a switch that says its state, with that
     * layer's own controls under its arrow.
     */
    private void buildLayerRows() {
        if (layerList == null)
            return;
        layerList.removeAllViews();
        for (String[] layer : manager.layers())
            addLayerRow(layer[1], layer[0], layerStatus(layer[0]));
    }

    private String layerStatus(String key) {
        if (ZoneManager.LAYER_NOTAMS.equals(key))
            return notamStatus();
        if (ZoneManager.LAYER_AIRSPACE.equals(key))
            return airspaceStatus(false);
        if (ZoneManager.LAYER_SUA.equals(key))
            return airspaceStatus(true);
        if (ZoneManager.LAYER_SITES.equals(key) || ZoneManager.LAYER_OBSTACLES.equals(key))
            return pointStatus(key);
        return airfieldsStatus();
    }

    private String airspaceStatus(boolean specialUse) {
        final String layer = specialUse ? ZoneManager.LAYER_SUA : ZoneManager.LAYER_AIRSPACE;
        if (!manager.isLayerOn(layer))
            return Lang.t("Desactivado. No se dibuja nada.", "Off. Nothing drawn.");
        if (manager.isAirspaceBusy())
            return Lang.t("Aún no descargado para esta zona. Mostrando lo ya guardado en este teléfono.",
                    "Not downloaded for here yet. Showing what is already on this phone.");
        int n = 0;
        for (String[] row : manager.airspaceCounts(layer))
            if (manager.isClassOn(row[0]))
                n += Integer.parseInt(row[1]);
        if (n == 0)
            return Lang.t("Nada aquí todavía", "Nothing here yet");
        final String what = specialUse ? Lang.t(" zonas de espacio aéreo", " airspace areas")
                : Lang.t(" zonas UAS", " UAS zones");
        final int hidden = specialUse ? 0 : manager.missionHidden();
        return n + what + (hidden == 0 ? "" : ", " + hidden
                + Lang.t(" sin dibujar por el filtro", " left out by the filter"))
                + (manager.isAirspaceCapped()
                ? Lang.t(" (más de las que caben, acerque el mapa)", " (more than fit, zoom in)") : "");
    }

    private String pointStatus(String layer) {
        if (!manager.isLayerOn(layer))
            return Lang.t("Desactivado. No se dibuja nada.", "Off. Nothing drawn.");
        if (ZoneManager.LAYER_SITES.equals(layer)) {
            if (manager.isSitesMissing())
                return Lang.t("No se ha podido descargar. Se reintenta en unos minutos.",
                        "Could not be downloaded. Trying again in a few minutes.");
            int n = 0;
            for (String[] row : manager.airspaceCounts(layer))
                if (manager.isClassOn(row[0]))
                    n += Integer.parseInt(row[1]);
            return n == 0 ? Lang.t("Nada todavía", "Nothing yet")
                    : n + Lang.t(" en toda España", " in all of Spain");
        }
        return manager.obstacles().status();
    }

    /** What belongs to the heliports and the obstacles: which kinds, and from how far. */
    private void fillPointControls(LinearLayout body, final String layer) {
        addValueButton(body, Lang.t("Tipos", "Kinds"), airspaceKindsSummary(layer), new Runnable() {
            @Override
            public void run() {
                pickAirspaceKinds(layer);
            }
        });
        if (ZoneManager.LAYER_SITES.equals(layer)) {
            // Drawn and gated with the ENAIRE zones.
            addValueButton(body, Lang.t("Mostrar en", "Show at"),
                    ScaleBar.gate(manager.airspaceBarMeters()), new Runnable() {
                        @Override
                        public void run() {
                            pickAirspaceGate();
                        }
                    });
            return;
        }
        addValueButton(body, Lang.t("Mostrar en", "Show at"),
                ScaleBar.gate(manager.obstacles().barMeters()), new Runnable() {
                    @Override
                    public void run() {
                        pickBarGate(Lang.t("Mostrar obstáculos cuando la barra de escala indique",
                                "Show obstacles when the scale bar reads"),
                                manager.obstacles().barMeters(), new OnGate() {
                                    @Override
                                    public void set(long meters) {
                                        manager.setObstacleBarMeters(meters);
                                    }
                                });
                    }
                });
    }

    private String airfieldsStatus() {
        final int n = manager.airfields().size();
        if (!manager.isLayerOn(ZoneManager.LAYER_AIRFIELDS))
            return Lang.t("Desactivado. No se dibuja nada.", "Off. Nothing drawn.");
        return n == 0 ? Lang.t("Sin estaciones todavía", "No stations yet")
                : n + Lang.t(" estaciones a la vista", " stations in view");
    }

    private void addLayerRow(final String name, final String key, String status) {
        final Resources res = pluginContext.getResources();
        final View row = PluginLayoutInflater.inflate(pluginContext, R.layout.layer_row, null);
        final Button head = row.findViewById(R.id.layer_toggle);
        final ImageButton chev = row.findViewById(R.id.layer_expand);
        final TextView statusView = row.findViewById(R.id.layer_status);
        final LinearLayout body = row.findViewById(R.id.layer_body);

        setState(res, head, name, manager.isLayerOn(key));
        head.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                manager.setLayerOn(key, !manager.isLayerOn(key));
                render();
            }
        });

        final String pref = "layerfold." + key;
        final boolean open = prefs.getBoolean(pref, false);
        statusView.setText(status);
        statusView.setVisibility(open ? View.VISIBLE : View.GONE);
        body.setVisibility(open ? View.VISIBLE : View.GONE);
        chev.setRotation(open ? 180f : 0f);
        chev.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                prefs.edit().putBoolean(pref, !open).apply();
                render();
            }
        });

        if (open) {
            if (ZoneManager.LAYER_AIRSPACE.equals(key))
                fillAirspaceControls(body, false);
            else if (ZoneManager.LAYER_SUA.equals(key))
                fillAirspaceControls(body, true);
            else if (ZoneManager.LAYER_NOTAMS.equals(key))
                fillNotamControls(body);
            else if (ZoneManager.LAYER_SITES.equals(key)
                    || ZoneManager.LAYER_OBSTACLES.equals(key))
                fillPointControls(body, key);
            else
                fillAirfieldControls(body);
        }
        layerList.addView(row);
    }

    private void fillAirspaceControls(LinearLayout body, final boolean specialUse) {
        final String layer = specialUse ? ZoneManager.LAYER_SUA : ZoneManager.LAYER_AIRSPACE;
        if (!specialUse) {
            addValueButton(body, Lang.t("Filtro por misión", "Mission filter"), missionSummary(),
                    new Runnable() {
                        @Override
                        public void run() {
                            pickMission();
                        }
                    });
            if (manager.mission().on)
                addValueButton(body, Lang.t("Categoría del dron", "Drone category"),
                        MissionFilter.categoryName(manager.mission().category), new Runnable() {
                            @Override
                            public void run() {
                                pickMissionCategory();
                            }
                        });
        }
        addValueButton(body, specialUse ? Lang.t("Tipos", "Kinds") : Lang.t("Clases", "Classes"),
                airspaceKindsSummary(layer), new Runnable() {
                    @Override
                    public void run() {
                        pickAirspaceKinds(layer);
                    }
                });
        addValueButton(body, Lang.t("Mostrar en", "Show at"), ScaleBar.gate(manager.airspaceBarMeters()),
                new Runnable() {
                    @Override
                    public void run() {
                        pickAirspaceGate();
                    }
                });
        addValueButton(body, "3D", manager.airspace3dOn() ? Lang.t("Activado", "On") : Lang.t("Desactivado", "Off"), new Runnable() {
            @Override
            public void run() {
                manager.setAirspace3dOn(!manager.airspace3dOn());
                render();
            }
        });
        addValueButton(body, Lang.t("Nombres en el mapa", "Names on the map"),
                manager.airspaceLabelsOn() ? Lang.t("Activado", "On") : Lang.t("Desactivado", "Off"), new Runnable() {
                    @Override
                    public void run() {
                        manager.setAirspaceLabelsOn(!manager.airspaceLabelsOn());
                        render();
                    }
                });
    }

    private String airspaceKindsSummary(String layer) {
        final List<String[]> counts = manager.airspaceCounts(layer);
        if (counts.isEmpty())
            return Lang.t("nada aquí todavía", "nothing here yet");
        int on = 0;
        for (String[] row : counts)
            if (manager.isClassOn(row[0]))
                on++;
        if (on == counts.size())
            return Lang.t("todo (" + counts.size() + ")", "all " + counts.size());
        if (on == 0)
            return Lang.t("ninguna", "none");
        return on + Lang.t(" de ", " of ") + counts.size();
    }

    /** "A2 (C2), 60 m" or "Off"; the height is the planner's. */
    private String missionSummary() {
        final MissionFilter m = manager.mission();
        if (!m.on)
            return Lang.t("Desactivado", "Off");
        if (m.indoor)
            return Lang.t("vuelo en interior", "indoor flight");
        return MissionFilter.categoryName(m.category) + ", "
                + com.carlosgt.atak.aerozona.plan.PlanUnits.height(manager.missionHeightM());
    }

    private void pickMission() {
        pickMission(manager.mission());
    }

    /** {@code m} carries the boxes across the "What it does" page and back. */
    private void pickMission(final MissionFilter m) {
        final String[] labels = {
                Lang.t("Activado", "On"),
                Lang.t("Vuelo en interior (oculta todas las zonas)",
                        "Indoor flight (hides every zone)"),
                Lang.t("Operación no EASA", "Non-EASA operation"),
                Lang.t("Soy el titular de la infraestructura", "I own the infrastructure"),
                Lang.t("Con permiso del titular del edificio", "With the building owner's permission"),
        };
        final boolean[] checked = { m.on, m.indoor, m.nonEasa, m.infraOwner,
                m.buildingPermission };
        // No setMessage here: a message hides the list of boxes in an AlertDialog.
        final String help = Lang.t("Oculta solo las zonas que no pueden aplicar: interior, o "
                        + "suelo sobre el terreno por encima de la altura del planificador ("
                        + com.carlosgt.atak.aerozona.plan.PlanUnits.height(manager.missionHeightM())
                        + "), salvo las aeronáuticas. A3 en zona urbana sale en rojo. Las casillas de contexto solo "
                        + "cambian la lista de comprobación de cada zona.",
                        "Hides only the zones that cannot apply: indoors, or a floor above the "
                        + "ground higher than the planner's height ("
                        + com.carlosgt.atak.aerozona.plan.PlanUnits.height(manager.missionHeightM())
                        + "), except aeronautical zones. A3 in an urban zone shows red. The context boxes only change "
                        + "each zone's checklist.");
        final AlertDialog d = new AlertDialog.Builder(mapView.getContext())
                .setTitle(Lang.t("Filtro por misión", "Mission filter"))
                .setNeutralButton(Lang.t("Qué hace", "What it does"),
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dlg, int w) {
                                m.on = checked[0];
                                m.indoor = checked[1];
                                m.nonEasa = checked[2];
                                m.infraOwner = checked[3];
                                m.buildingPermission = checked[4];
                                fromTop(new AlertDialog.Builder(mapView.getContext())
                                        .setTitle(Lang.t("Filtro por misión", "Mission filter"))
                                        .setMessage(help)
                                        .setPositiveButton(Lang.t("Volver", "Back"),
                                                new DialogInterface.OnClickListener() {
                                                    @Override
                                                    public void onClick(DialogInterface h, int x) {
                                                        pickMission(m);
                                                    }
                                                })
                                        .show());
                            }
                        })
                .setMultiChoiceItems(labels, checked,
                        new DialogInterface.OnMultiChoiceClickListener() {
                            @Override
                            public void onClick(DialogInterface dlg, int which, boolean on) {
                                checked[which] = on;
                            }
                        })
                .setNegativeButton(Lang.t("Cancelar", "Cancel"), null)
                .setPositiveButton(Lang.t("Listo", "Done"), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dlg, int w) {
                        m.on = checked[0];
                        m.indoor = checked[1];
                        m.nonEasa = checked[2];
                        m.infraOwner = checked[3];
                        m.buildingPermission = checked[4];
                        manager.setMission(m);
                        render();
                    }
                })
                .show();
        fromTop(d);
    }

    private void pickMissionCategory() {
        final MissionFilter m = manager.mission();
        final String[] labels = {
                Lang.t("A1: menos de 250 g, C0 o C1", "A1: under 250 g, C0 or C1"),
                Lang.t("A2: C2", "A2: C2"),
                Lang.t("A3: C3 o C4, hasta 25 kg", "A3: C3 or C4, up to 25 kg"),
                Lang.t("Específica: más de 25 kg o fuera de la abierta",
                        "Specific: over 25 kg or outside the open category"),
        };
        final AlertDialog d = new AlertDialog.Builder(mapView.getContext())
                .setTitle(Lang.t("Categoría del dron", "Drone category"))
                .setSingleChoiceItems(labels, m.category, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dlg, int which) {
                        m.category = which;
                        manager.setMission(m);
                        dlg.dismiss();
                        render();
                    }
                })
                .setNegativeButton(Lang.t("Cancelar", "Cancel"), null)
                .show();
        fromTop(d);
    }

    private void pickAirspaceKinds(final String layer) {
        final List<String[]> counts = manager.airspaceCounts(layer);
        if (counts.isEmpty()) {
            new AlertDialog.Builder(mapView.getContext())
                    .setMessage(Lang.t("Aún no hay nada descargado aquí, no hay nada para elegir.",
                            "Nothing is downloaded here yet, so there is nothing to choose."))
                    .setPositiveButton(Lang.t("Aceptar", "OK"), null).show();
            return;
        }
        final String[] labels = new String[counts.size()];
        final boolean[] checked = new boolean[counts.size()];
        for (int i = 0; i < counts.size(); i++) {
            labels[i] = Airspace.setName(counts.get(i)[0]) + "  (" + counts.get(i)[1] + ")";
            checked[i] = manager.isClassOn(counts.get(i)[0]);
        }
        final AlertDialog d = new AlertDialog.Builder(mapView.getContext())
                .setTitle(ZoneManager.LAYER_NOTAMS.equals(layer)
                        ? Lang.t("Qué tipos de NOTAM", "Which kinds of NOTAM")
                        : ZoneManager.LAYER_SITES.equals(layer)
                                || ZoneManager.LAYER_OBSTACLES.equals(layer)
                                ? Lang.t("Qué mostrar", "What to show")
                        : ZoneManager.LAYER_SUA.equals(layer)
                                ? Lang.t("Qué espacio aéreo", "Which airspace")
                                : Lang.t("Qué clases", "Which classes"))
                .setMultiChoiceItems(labels, checked,
                        new DialogInterface.OnMultiChoiceClickListener() {
                            @Override
                            public void onClick(DialogInterface dlg, int which, boolean on) {
                                manager.setClassOn(counts.get(which)[0], on);
                            }
                        })
                .setPositiveButton(Lang.t("Listo", "Done"), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dlg, int w) {
                        render();
                    }
                })
                .show();
        fromTop(d);
    }

    private void pickAirspaceGate() {
        pickBarGate(Lang.t("Mostrar espacio aéreo cuando la barra de escala indique",
                "Show airspace when the scale bar reads"),
                manager.airspaceBarMeters(), new OnGate() {
                    @Override
                    public void set(long meters) {
                        manager.setAirspaceBarMeters(meters);
                    }
                });
    }

    private String notamStatus() {
        if (!manager.isLayerOn(ZoneManager.LAYER_NOTAMS))
            return Lang.t("Desactivado. No se dibuja nada.", "Off. Nothing drawn.");
        if (manager.isAirspaceBusy())
            return Lang.t("Aún no descargado para esta zona. Mostrando lo ya guardado en este teléfono.",
                    "Not downloaded for here yet. Showing what is already on this phone.");
        int n = 0, off = 0;
        for (String[] row : manager.airspaceCounts(ZoneManager.LAYER_NOTAMS)) {
            if (manager.isClassOn(row[0]))
                n += Integer.parseInt(row[1]);
            else
                off += Integer.parseInt(row[1]);
        }
        final String rest = off == 0 ? ""
                : Lang.t(", " + off + " de tipos desactivados", ", " + off + " in kinds switched off");
        return n == 0 && off == 0 ? Lang.t("Ninguno en esta zona", "None around here")
                : n + (n == 1 ? " NOTAM" : Lang.t(" NOTAM", " NOTAMs")) + rest;
    }

    /** What belongs to the NOTAMs and nothing else. */
    private void fillNotamControls(LinearLayout body) {
        addValueButton(body, Lang.t("Tipos", "Kinds"),
                airspaceKindsSummary(ZoneManager.LAYER_NOTAMS), new Runnable() {
                    @Override
                    public void run() {
                        pickAirspaceKinds(ZoneManager.LAYER_NOTAMS);
                    }
                });
        // Drawn and gated with the ENAIRE zones.
        addValueButton(body, Lang.t("Mostrar en", "Show at"),
                ScaleBar.gate(manager.airspaceBarMeters()), new Runnable() {
                    @Override
                    public void run() {
                        pickAirspaceGate();
                    }
                });
    }

    /** What belongs to the airfield chips and nothing else. */
    private void fillAirfieldControls(LinearLayout body) {
        addValueButton(body, Lang.t("Mostrar con", "Show at"), ScaleBar.gate(manager.airfieldBarMeters()),
                new Runnable() {
                    @Override
                    public void run() {
                        pickAirfieldGate();
                    }
                });
    }

    private void addValueButton(LinearLayout into, String name, String value,
            final Runnable act) {
        final Button b = new Button(pluginContext, null, 0, R.style.TakwerxButton);
        final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = 4;
        b.setLayoutParams(lp);
        b.setGravity(android.view.Gravity.LEFT | android.view.Gravity.CENTER_VERTICAL);
        b.setText(value == null || value.isEmpty() ? name : name + ": " + value);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                act.run();
            }
        });
        into.addView(b);
    }

    private void buildKey() {
        keyBody.removeAllViews();
        boolean any = false;

        any |= addAirspaceKey(ZoneManager.LAYER_AIRSPACE, Lang.t("Zonas UAS", "UAS zones"));
        any |= addAirspaceKey(ZoneManager.LAYER_SUA, Lang.t("Espacio aéreo", "Airspace"));
        any |= addAirspaceKey(ZoneManager.LAYER_NOTAMS, "NOTAM UAS");
        any |= addAirspaceKey(ZoneManager.LAYER_SITES,
                Lang.t("Helipuertos y vuelo libre", "Heliports and free flight"));
        any |= addAirspaceKey(ZoneManager.LAYER_OBSTACLES,
                Lang.t("Obstáculos y tendidos", "Obstacles and power lines"));

        if (manager.isLayerOn(ZoneManager.LAYER_AIRFIELDS)) {
            addKeyHeading("METARs");
            addKeyLine("VFR", MetarFeatures.VFR);
            addKeyLine("MVFR", MetarFeatures.MVFR);
            addKeyLine("IFR", MetarFeatures.IFR);
            addKeyLine("LIFR", MetarFeatures.LIFR);
            any = true;
        }

        if (!any)
            addKeyLine(Lang.t("No hay ninguna capa activada, por lo que no se muestra nada.",
                    "No layer is switched on, so nothing is drawn."), 0x00000000);
    }

    /**
     * One airspace block, listing only the classes or kinds that are switched on.
     *
     * @return whether anything was added
     */
    private boolean addAirspaceKey(String layer, String heading) {
        if (!manager.isLayerOn(layer))
            return false;
        final List<String[]> counts = manager.airspaceCounts(layer);
        boolean added = false;
        for (String[] row : counts) {
            if (!manager.isClassOn(row[0]))
                continue;
            if (!added) {
                addKeyHeading(heading);
                added = true;
            }
            addKeyLine(Airspace.setName(row[0]), AirspaceFeatures.color(row[0]));
        }
        if (!added) {
            addKeyHeading(heading);
            addKeyLine(Lang.t("Nada por aquí todavía.", "Nothing here yet."), 0x00000000);
        }
        return true;
    }

    private void addKeyHeading(String text) {
        final TextView t = new TextView(pluginContext);
        t.setText(text);
        t.setTextSize(10f);
        t.setAllCaps(true);
        t.setAlpha(0.6f);
        t.setPadding(0, keyBody.getChildCount() == 0 ? 2 : 12, 0, 2);
        t.setTextColor(pluginContext.getResources().getColor(R.color.dim_text));
        keyBody.addView(t);
    }

    private void addKeyLine(String text, int color) {
        addKeyLine(keyBody, text, color);
    }

    private void addKeyLine(LinearLayout into, String text, int color) {
        final TextView t = new TextView(pluginContext);
        t.setText(text);
        t.setTextSize(13f);
        t.setPadding(0, 4, 0, 4);
        t.setTextColor(color == 0 ? pluginContext.getResources().getColor(R.color.dim_text) : color);
        into.addView(t);
    }

    private static void fromTop(AlertDialog d) {
        final ListView lv = d.getListView();
        if (lv == null)
            return;
        lv.post(new Runnable() {
            @Override
            public void run() {
                lv.setSelection(0);
            }
        });
    }

    private static String trim(double v) {
        return v == Math.rint(v) ? Integer.toString((int) v) : Double.toString(v);
    }

    // ---- details ----

    private com.carlosgt.atak.aerozona.Ad218 ad218;

    /** AD 2.18 from the assets, read once (about 30 KB); empty if it cannot be read. */
    private com.carlosgt.atak.aerozona.Ad218 ad218() {
        if (ad218 == null) {
            java.io.InputStream in = null;
            try {
                in = pluginContext.getAssets().open("ad218.csv");
                ad218 = com.carlosgt.atak.aerozona.Ad218.read(in);
            } catch (Exception e) {
                android.util.Log.w("ZonePane", "AD 2.18 table not readable", e);
                ad218 = com.carlosgt.atak.aerozona.Ad218.empty();
            } finally {
                if (in != null)
                    try {
                        in.close();
                    } catch (java.io.IOException ignored) {
                    }
            }
        }
        return ad218;
    }

    /** A station's observation, on the same details page a restriction uses. */
    public void showAirfield(final Metar m) {
        if (root == null || m == null)
            return;
        showingZone = null;
        detailsGeofence.setVisibility(View.GONE);
        detailsTitle.setText(m.icao);
        final StringBuilder b = new StringBuilder();
        b.append(m.name).append("\n\n");
        b.append(m.categoryLabel());
        if (!m.visibility.isEmpty())
            b.append("   ").append(Lang.t("visibilidad ", "visibility "))
                    .append(visibilityKm(m.visibility));
        b.append('\n').append(Lang.t("Techo: ", "Ceiling: ")).append(m.ceilingLabel());
        if (!m.layers.isEmpty())
            b.append(Lang.t("\nNubes: ", "\nCloud: "))
                    .append(android.text.TextUtils.join(", ", m.layers));
        b.append(Lang.t("\nViento: ", "\nWind: ")).append(m.windLabel());
        final String temp = m.tempLabel();
        if (!temp.isEmpty())
            b.append(Lang.t("\nTemperatura: ", "\nTemperature: ")).append(temp);
        final String alt = m.altimeterLabel();
        if (!alt.isEmpty())
            b.append("\nQNH: ").append(alt);
        if (m.obsMs > 0)
            b.append(Lang.t("\n\nObservado ", "\n\nObserved ")).append(local.format(new Date(m.obsMs)));
        if (!m.raw.isEmpty())
            b.append("\n\n").append(m.raw);
        b.append("\n\n").append(m.taf.isEmpty()
                ? Lang.t("Sin TAF para este aeródromo.", "No TAF for this aerodrome.")
                : MetarFeed.tafLines(m.taf));
        final String freqs = ad218().block(m.icao);
        if (!freqs.isEmpty())
            b.append("\n\n").append(freqs).append(Lang.t(
                    "\nFuente: ENAIRE (AIP), titular de los derechos. Consulta: la oficial es el AIP.",
                    "\nSource: ENAIRE (AIP), the rights holder. For reference: the AIP is official."));
        b.append("\n\n").append(Lang.t(
                "Fuente: aviationweather.gov (NOAA), con datos de AEMET. Consulta: la"
                        + " información oficial para el vuelo es la de AEMET.",
                "Source: aviationweather.gov (NOAA), with AEMET data. For reference: the"
                        + " official flight information is AEMET's."));
        detailsBody.setText(b.toString());
        settingsPage.setVisibility(View.GONE);
        list.setVisibility(View.GONE);
        detailsPage.setVisibility(View.VISIBLE);
    }

    /**
     * A shelf of airspace, on the same details page.
     */
    public void showAirspace(final Airspace a) {
        if (root == null || a == null)
            return;
        showingZone = a;
        detailsTitle.setText(a.title());
        detailsBody.setText(a.isNotam() ? notamText(a)
                : a.isEnaireAirspace() ? airspaceText(a) : uasZoneText(a));
        detailsGeofence.setVisibility(a.drawable() ? View.VISIBLE : View.GONE);
        settingsPage.setVisibility(View.GONE);
        list.setVisibility(View.GONE);
        detailsPage.setVisibility(View.VISIBLE);
    }

    /** Whether a tapped point still has something behind it. */
    public boolean canShowPoint(String id) {
        return manager.siteById(id) != null || manager.obstacles().has(id);
    }

    /** A heliport, a free-flight site, an obstacle or a power line, on the same page. */
    public void showPoint(String id) {
        if (root == null)
            return;
        final Site s = manager.siteById(id);
        final String[] text = s != null ? new String[] { s.title(), PointText.site(s) }
                : manager.obstacles().describe(id);
        if (text != null)
            showText(text[0], text[1]);
    }

    private volatile boolean weatherLoading;
    private final java.util.concurrent.ExecutorService weatherWorker =
            java.util.concurrent.Executors.newSingleThreadExecutor(
                    new com.carlosgt.atak.aerozona.net.Workers("weather"));

    /** The plugin is stopping: no weather request outlives it. */
    public void dispose() {
        weatherWorker.shutdownNow();
    }

    /**
     * AEMET weather for the point the pane measures from, on the details page.
     *
     * <p>The same point as the list ({@link ZoneManager#self()}): the operator's position,
     * or the map center when they asked for it or have no fix. The self marker alone was
     * wrong without GNSS: ATAK parks it at 0,0, which is "valid", and the forecast came
     * from Tuineje, 3,486 km away.
     */
    private void showWeather() {
        final GeoPoint me = manager.self();
        if (me == null || !me.isValid()) {
            showText(Lang.t("Meteo AEMET", "AEMET weather"),
                    Lang.t("Sin posición todavía.", "No position yet."));
            return;
        }
        final String from = Lang.t("Medido desde: ", "Measured from: ")
                + manager.measureFromLabel() + "\n\n";
        final String key = com.carlosgt.atak.aerozona.plugin.AirAwarePreferenceFragment
                .aemetKey(mapView.getContext());
        if (key == null || key.trim().isEmpty()) {
            showText(Lang.t("Meteo AEMET", "AEMET weather"), Lang.t(
                    "Falta tu clave de AEMET OpenData.\n\nEs gratuita y personal: Ajustes →"
                            + " Preferencias de herramientas → AeroZona → «Cómo obtener la"
                            + " clave de AEMET».\n\nSin ella siguen funcionando zonas UAS,"
                            + " NOTAM, espacio aéreo y METAR/TAF.",
                    "Your AEMET OpenData key is missing.\n\nIt is free and personal:"
                            + " Settings → Tool Preferences → AeroZona → \"How to get the AEMET"
                            + " key\".\n\nUAS zones, NOTAMs, airspace and METAR/TAF work"
                            + " without it."));
            return;
        }
        weatherLoading = true;
        showText(Lang.t("Meteo AEMET", "AEMET weather"), Lang.t("Consultando AEMET…",
                "Asking AEMET…"));
        render();
        final double lat = me.getLatitude(), lon = me.getLongitude();
        weatherWorker.execute(new Runnable() {
            @Override
            public void run() {
                String text;
                try {
                    com.carlosgt.atak.aerozona.aemet.AemetWeather.loadMunicipios(
                            pluginContext.getAssets().open("municipios.csv"));
                    final java.io.File dir = new java.io.File(
                            com.atakmap.coremap.filesystem.FileSystemUtils.getItem("tools/aerozona"),
                            "aemet");
                    text = com.carlosgt.atak.aerozona.aemet.AemetWeather.text(
                            com.carlosgt.atak.aerozona.aemet.AemetWeather.forPoint(
                                    new com.carlosgt.atak.aerozona.aemet.AemetClient(key),
                                    dir, lat, lon));
                } catch (Throwable e) { // an Error too, or the page stays on "asking AEMET"
                    text = Lang.t("Error consultando AEMET: ", "Error asking AEMET: ") + e;
                }
                final String body = from + text;
                mapView.post(new Runnable() {
                    @Override
                    public void run() {
                        weatherLoading = false;
                        showText(Lang.t("Meteo AEMET", "AEMET weather"), body);
                        render();
                    }
                });
            }
        });
    }

    /** Any text on the details page. */
    private void showText(String title, String body) {
        if (root == null)
            return;
        showingZone = null;
        detailsGeofence.setVisibility(View.GONE);
        detailsTitle.setText(title);
        detailsBody.setText(body);
        settingsPage.setVisibility(View.GONE);
        list.setVisibility(View.GONE);
        detailsPage.setVisibility(View.VISIBLE);
    }

    /** One ENAIRE airspace zone: kind, class, limits, service and frequency. */
    private String airspaceText(Airspace a) {
        final StringBuilder b = new StringBuilder();
        b.append(Airspace.setName(a.setKey()));
        if (!a.ident.isEmpty())
            b.append("   ").append(a.ident);
        b.append('\n');
        if (!a.classCode.isEmpty())
            b.append(Lang.t("Clase: ", "Class: ")).append(a.classCode).append('\n');
        b.append('\n').append(a.heights()).append('\n');
        if (!a.frequency.isEmpty())
            b.append('\n').append(Lang.t("Frecuencia: ", "Frequency: ")).append(a.service)
                    .append(' ').append(a.frequency).append('\n');
        if (!a.workHours.isEmpty())
            b.append(Lang.t("Horario: ", "Hours: ")).append(a.workHours).append('\n');
        final String icao = ad218().icaoIn(a.ident, a.name);
        if (icao != null)
            b.append('\n').append(ad218().block(icao)).append('\n');
        if (!a.message.isEmpty())
            b.append('\n').append(a.message).append('\n');
        b.append('\n').append(Lang.t(
                "Fuente: ENAIRE (AIP), titular de los derechos de estos datos. Información de"
                        + " consulta: la oficial es el AIP de España.",
                "Source: ENAIRE (AIP), which holds the rights to this data. For reference"
                        + " only: the official source is the AIP of Spain."));
        return b.toString();
    }

    /** One ENAIRE NOTAM area: window, schedule, limits and the NOTAM text as issued. */
    private String notamText(Airspace a) {
        final java.text.SimpleDateFormat f = new java.text.SimpleDateFormat(
                "dd/MM/yyyy HH:mm 'UTC'", java.util.Locale.US);
        f.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
        final long now = System.currentTimeMillis();
        final StringBuilder b = new StringBuilder();
        b.append(Airspace.setName(a.setKey())).append('\n');
        b.append(a.inWindow(now)
                ? (a.workHours.isEmpty() ? Lang.t("EN VIGOR", "IN FORCE")
                        : Lang.t("EN SU PERIODO: compruebe el horario",
                                "WITHIN ITS DATES: check the schedule"))
                : Lang.t("PROGRAMADO", "SCHEDULED")).append('\n');
        b.append('\n').append(a.heights()).append('\n');
        if (a.validFromMs > 0)
            b.append(Lang.t("Desde: ", "From: ")).append(f.format(new java.util.Date(a.validFromMs)))
                    .append('\n');
        if (a.validToMs > 0)
            b.append(Lang.t("Hasta: ", "Until: ")).append(f.format(new java.util.Date(a.validToMs)))
                    .append('\n');
        if (!a.workHours.isEmpty())
            b.append(Lang.t("Horario: ", "Schedule: ")).append(a.workHours).append('\n');
        if (!a.localType.isEmpty())
            b.append("FIR/AD: ").append(a.localType).append('\n');
        if (!a.message.isEmpty())
            b.append('\n').append(a.message).append('\n');
        b.append('\n').append(Lang.t(
                "Fuente: ENAIRE. La fuente oficial de NOTAM es Ícaro XXI: compruébelo antes"
                        + " de volar. El piloto es responsable del vuelo.",
                "Source: ENAIRE. The official NOTAM source is Ícaro XXI: check it before"
                        + " flying. The pilot is responsible for the flight."));
        return b.toString();
    }

    /** One ENAIRE UAS zone: what it means, its limits, who to ask, and ENAIRE's words. */
    private String uasZoneText(Airspace a) {
        final StringBuilder b = new StringBuilder();
        b.append(Airspace.uasTypeName(a.uasType)).append("   ·   ")
                .append(Airspace.uasLayerName(a.uasLayer)).append('\n');
        b.append('\n').append(a.heights()).append('\n');
        if (!a.contactName.isEmpty() || !a.email.isEmpty() || !a.phone.isEmpty()) {
            b.append('\n').append(Lang.t("Contacto", "Contact")).append(":\n");
            if (!a.contactName.isEmpty())
                b.append(a.contactName).append('\n');
            if (!a.phone.isEmpty())
                b.append(a.phone.replace(";", "  ·  ")).append('\n');
            if (!a.email.isEmpty())
                b.append(a.email.replace(";", "  ·  ")).append('\n');
        }
        if (!a.siteUrl.isEmpty())
            b.append(a.siteUrl).append('\n');
        if (!a.message.isEmpty())
            b.append('\n').append(a.message).append('\n');
        final MissionFilter m = manager.mission();
        final List<String> todo = m.checklist(a, manager.missionHeightM());
        if (!todo.isEmpty()) {
            b.append('\n').append(Lang.t("Para esta misión", "For this mission")).append(" (")
                    .append(missionSummary()).append("):\n");
            for (String t : todo)
                b.append("•  ").append(t).append('\n');
        }
        b.append('\n').append(Lang.t(
                "Fuente: ENAIRE, titular de los derechos de propiedad intelectual e industrial"
                        + " de estos datos. Información de consulta: no sustituye a la oficial"
                        + " (drones.enaire.es). El piloto es responsable del vuelo.",
                "Source: ENAIRE, which holds the intellectual and industrial property rights"
                        + " to this data. For reference only: it does not replace the official"
                        + " information (drones.enaire.es). The pilot is responsible for the"
                        + " flight."));
        return b.toString();
    }

    /** aviationweather.gov reports visibility in statute miles ("6+", "4.97"). */
    private static String visibilityKm(String sm) {
        final boolean plus = sm.endsWith("+");
        try {
            final double km = Double.parseDouble(plus ? sm.substring(0, sm.length() - 1) : sm)
                    * 1.609344d;
            if (plus && km >= 9.5)
                return "≥ 10 km";
            return String.format(java.util.Locale.getDefault(), "%.1f km%s", km,
                    plus ? "+" : "");
        } catch (NumberFormatException e) {
            return sm + " sm";
        }
    }


    /** Keep out or stay in, then ATAK's own geofence engine does the warning. */
    private void geofence(final Airspace a) {
        final GeoPoint c = mapView.getCenterPoint() == null ? null
                : mapView.getCenterPoint().get();
        final Airspace.Part part = ZoneRing.pick(a, c == null ? Double.NaN : c.getLatitude(),
                c == null ? Double.NaN : c.getLongitude());
        if (part == null || ZoneRing.open(part.outer).size() > ZoneRing.MAX_POINTS) {
            fenceMessage(a.title(), Lang.t("El contorno de esta zona es demasiado grande para una geocerca de ATAK. Dibuje su propia área en Plan de vuelo UAS y cree la geocerca desde allí.",
                    "This zone's boundary is too large for an ATAK geofence. Draw your own area in UAS Flight Plan and make the geofence there."));
            return;
        }
        final StringBuilder m = new StringBuilder(Lang.t(
                "Solo avisa en este teléfono, a cualquier altura y con un margen de unos 10 a 30 m en el contorno. No frena al dron, que además debe verse en ATAK. Es una copia: si la zona cambia, la geocerca no.\n\nNo entrar: avisa de cualquier elemento que entre.\nNo salir: ATAK le pide qué elementos vigilar y avisa cuando uno sale; si cancela la selección, no vigila nada.",
                "It only warns on this phone, at any height and within about 10 to 30 m of the boundary. It does not stop the drone, which must also show in ATAK. It is a copy: if the zone changes, the geofence does not.\n\nKeep out: warns of anything that enters.\nStay in: ATAK asks which items to watch and warns when one leaves; if you cancel the selection it watches nothing."));
        if (a.parts.size() > 1)
            m.append(Lang.t("\n\nLa zona tiene " + a.parts.size() + " partes: se usa la del centro del mapa, o la mayor.",
                    "\n\nThe zone has " + a.parts.size() + " parts: the one at the map center is used, or the largest."));
        final boolean holes = !part.holes.isEmpty();
        if (holes)
            m.append(Lang.t("\n\nTiene huecos, que una geocerca no admite: solo se ofrece No entrar, y avisará también dentro de ellos.",
                    "\n\nIt has holes, which a geofence cannot carry: only Keep out is offered, and it warns inside them too."));
        final AlertDialog.Builder b = new AlertDialog.Builder(mapView.getContext())
                .setTitle(Lang.t("Geocerca: ", "Geofence: ") + a.title())
                .setMessage(m.toString())
                .setNegativeButton(Lang.t("Cancelar", "Cancel"), null)
                .setPositiveButton(Lang.t("No entrar", "Keep out"),
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int which) {
                                makeFence(a, part, false);
                            }
                        });
        if (!holes)
            b.setNeutralButton(Lang.t("No salir", "Stay in"),
                    new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface d, int which) {
                            makeFence(a, part, true);
                        }
                    });
        fromTop(b.show());
    }


    private void makeFence(Airspace a, Airspace.Part part, boolean exit) {
        if (!ZoneFence.create(mapView, a.title(), part.outer, exit, a)) {
            fenceMessage(a.title(), Lang.t("No se pudo crear la geocerca.",
                    "The geofence could not be made."));
            return;
        }
        manager.recheckFences();
        render();
    }


    private void fenceMessage(String title, String text) {
        new AlertDialog.Builder(mapView.getContext()).setTitle(title).setMessage(text)
                .setPositiveButton(Lang.t("Aceptar", "OK"), null).show();
    }

    // ---- helpers ----

    static void setState(Resources res, Button b, String thing, boolean on) {
        b.setText(thing + (on ? Lang.t(" SÍ", " ON") : Lang.t(" NO", " OFF")));
        b.setTextColor(res.getColor(on ? R.color.state_on : R.color.state_off));
    }

    /** One Settings row: a head naming the setting and its value, an arrow, a body. */
    private final class Fold {
        final Button head;
        final ImageButton chevron;
        final View body;
        final String pref;
        boolean open;

        Fold(View page, int headId, int chevronId, int bodyId, String pref) {
            head = page.findViewById(headId);
            chevron = page.findViewById(chevronId);
            body = page.findViewById(bodyId);
            this.pref = pref;
            open = prefs.getBoolean(pref, false);
            final View.OnClickListener flip = new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    open = !open;
                    prefs.edit().putBoolean(Fold.this.pref, open).apply();
                    show();
                }
            };
            head.setOnClickListener(flip);
            chevron.setOnClickListener(flip);
            show();
        }

        void label(String name, String value) {
            head.setText(value == null ? name : name + ": " + value);
        }

        void show() {
            chevron.setRotation(open ? 180f : 0f);
            body.setVisibility(open ? View.VISIBLE : View.GONE);
        }
    }
}
