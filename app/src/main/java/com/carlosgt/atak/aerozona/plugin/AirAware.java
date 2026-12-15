package com.carlosgt.atak.aerozona.plugin;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.atak.plugins.impl.PluginContextProvider;
import com.atakmap.android.ipc.AtakBroadcast;
import com.atakmap.android.ipc.AtakBroadcast.DocumentedIntentFilter;
import com.atakmap.android.maps.MapItem;
import com.atakmap.android.maps.MapView;
import com.carlosgt.atak.aerozona.Lang;
import com.carlosgt.atak.aerozona.ZoneManager;
import com.carlosgt.atak.aerozona.ui.ZonePane;
import com.atakmap.coremap.log.Log;

import gov.tak.api.plugin.IPlugin;
import gov.tak.api.plugin.IServiceController;
import android.view.View;
import com.atak.plugins.impl.PluginLayoutInflater;
import gov.tak.api.ui.IHostUIService;
import gov.tak.api.ui.Pane;
import gov.tak.api.ui.PaneBuilder;
import gov.tak.api.ui.ToolbarItem;
import gov.tak.api.ui.ToolbarItemAdapter;
import gov.tak.platform.marshal.MarshalManager;

/**
 * Lifecycle, the toolbar button, and the pane. Everything that lasts is in
 * {@link ZoneManager}; this class is its face and nothing more.
 */
public class AirAware implements IPlugin {

    private static final String TAG = "AeroZona";
    /** What the radial's details button broadcasts. */
    public static final String ACTION_DETAILS = "com.carlosgt.atak.aerozona.TFR_DETAILS";
    /** So a pane can be opened over adb without finding a button. */
    public static final String ACTION_SHOW = "com.carlosgt.atak.aerozona.SHOW";
    /** The key ATAK files this plugin's Tool Preferences entry under. */
    private static final String PREFS_KEY = "aerozonaPreference";

    IServiceController serviceController;
    Context pluginContext;
    IHostUIService uiService;
    private com.carlosgt.atak.aerozona.plan.PlanPane planPane;
    private Pane planTemplate;
    private com.carlosgt.atak.aerozona.plan.IslandOverlay planOverlay;
    ToolbarItem toolbarItem;
    Pane pane;

    private MapView mapView;
    private ZoneManager manager;
    private ZonePane paneUi;
    private BroadcastReceiver receiver;
    private BroadcastReceiver showReceiver;
    private com.atakmap.android.menu.MapMenuEventListener menuListener;

    public AirAware(IServiceController serviceController) {
        this.serviceController = serviceController;
        final PluginContextProvider ctxProvider = serviceController
                .getService(PluginContextProvider.class);
        if (ctxProvider != null) {
            pluginContext = ctxProvider.getPluginContext();
            pluginContext.setTheme(R.style.ATAKPluginTheme);
        }
        uiService = serviceController.getService(IHostUIService.class);

        toolbarItem = new ToolbarItem.Builder(
                pluginContext.getString(R.string.app_name),
                MarshalManager.marshal(
                        pluginContext.getResources().getDrawable(R.drawable.ic_toolbar),
                        android.graphics.drawable.Drawable.class,
                        gov.tak.api.commons.graphics.Bitmap.class))
                .setListener(new ToolbarItemAdapter() {
                    @Override
                    public void onClick(ToolbarItem item) {
                        showPane();
                    }
                }).setIdentifier(pluginContext.getPackageName())
                .build();
    }

    @Override
    public void onStart() {
        if (uiService == null)
            return;
        com.carlosgt.atak.aerozona.FenceWatch.onPluginStart();
        mapView = MapView.getMapView();
        if (mapView != null) {
            manager = new ZoneManager(mapView, pluginContext);
            paneUi = new ZonePane(mapView, pluginContext, manager);
            paneUi.setOnPlan(new Runnable() {
                @Override
                public void run() {
                    showPlanPane();
                }
            });
            manager.setListener(paneUi);
            manager.start();
            registerReceiver();
            registerTap();
        }
        registerPreferences();
        uiService.addToolbarItem(toolbarItem);
    }

    @Override
    public void onStop() {
        unregisterPreferences();
        if (receiver != null) {
            try {
                AtakBroadcast.getInstance().unregisterReceiver(receiver);
            } catch (Exception e) {
                Log.w(TAG, "unregistering failed", e);
            }
            receiver = null;
        }
        if (showReceiver != null) {
            try {
                AtakBroadcast.getInstance().unregisterSystemReceiver(showReceiver);
            } catch (Exception e) {
                Log.w(TAG, "unregistering the show receiver failed", e);
            }
            showReceiver = null;
        }
        if (menuListener != null) {
            final com.atakmap.android.menu.MapMenuReceiver menus =
                    com.atakmap.android.menu.MapMenuReceiver.getInstance();
            if (menus != null)
                menus.removeEventListener(menuListener);
            menuListener = null;
        }
        if (manager != null) {
            // Everything this plugin drew comes off with it, and nothing it downloaded is
            // forgotten: stop takes things off the map, only the operator's own clear
            // forgets.
            manager.dispose();
            manager = null;
        }
        if (planPane != null) {
            // onClosed, not onPaneClosed: the plugin is going away, so the area
            // picker and the take-off marker's map listeners go with it.
            planPane.onClosed();
            planPane = null;
        }
        if (planOverlay != null) {
            planOverlay.stop();
            planOverlay = null;
        }
        planTemplate = null;
        if (uiService != null) {
            // Close and forget the pane, or a reload leaves the old view on screen bound
            // to the manager that was just disposed: it showed "Updated 13 min ago" and
            // "in view (0)" over a map that was drawing a restriction, which reads as the
            // list having lost track rather than as a pane nobody rebuilt.
            if (pane != null) {
                try {
                    uiService.closePane(pane);
                } catch (Exception e) {
                    Log.w(TAG, "closing the pane failed", e);
                }
                pane = null;
            }
            uiService.removeToolbarItem(toolbarItem);
        }
        if (paneUi != null)
            paneUi.dispose();
        paneUi = null;
    }

    /**
     * Puts AirAware under Settings -> Tool Preferences, which is the only route to the
     * user manual. A manual sitting in {@code assets/} with no entry here is a manual
     * nobody can open, and that has shipped before.
     */
    private void registerPreferences() {
        try {
            com.atakmap.app.preferences.ToolsPreferenceFragment.register(
                    new com.atakmap.app.preferences.ToolsPreferenceFragment
                            .ToolPreference(
                                    pluginContext.getString(R.string.app_name),
                                    pluginContext.getString(R.string.prefs_summary),
                                    PREFS_KEY,
                                    // ic_toolbar, not ic_launcher: this row sits on
                                    // ATAK's dark UI and wants the bare glyph.
                                    pluginContext.getResources().getDrawable(
                                            R.drawable.ic_toolbar),
                                    new AirAwarePreferenceFragment(pluginContext)));
        } catch (LinkageError | RuntimeException notThisBuild) {
            Log.w(TAG, "could not register preferences: " + notThisBuild);
        }
    }

    private void unregisterPreferences() {
        try {
            com.atakmap.app.preferences.ToolsPreferenceFragment
                    .unregister(PREFS_KEY);
        } catch (LinkageError | RuntimeException notThisBuild) {
            Log.w(TAG, "could not unregister preferences: " + notThisBuild);
        }
    }

    private void registerReceiver() {
        // A system receiver, not a process-local one, so a session can open the pane with
        // one adb command instead of driving ATAK's Tools list -- where slow swipes
        // register as taps and a stray one lands in another plugin's settings.
        showReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                showPane();
            }
        };
        final DocumentedIntentFilter sf = new DocumentedIntentFilter();
        sf.addAction(ACTION_SHOW, Lang.t("Abrir el panel de AeroZona", "Open the AeroZona pane"));
        AtakBroadcast.getInstance().registerSystemReceiver(showReceiver, sf);
    }

    /** A tap on a restriction opens its details in the pane. */
    private void registerTap() {
        menuListener = new com.atakmap.android.menu.MapMenuEventListener() {
            @Override
            public boolean onShowMenu(final MapItem item) {
                if (item == null || manager == null || paneUi == null)
                    return false;
                if (item.getMetaString("metar_icao", null) == null
                        && item.getMetaString("airspace_id", null) == null
                        && item.getMetaString("punto_id", null) == null)
                    return false;
                // A moment later, not now: a pick from ATAK's Select Item list closes the
                // list and then posts its own show-details, which closed the page opened
                // here. A plain tap does not notice the quarter second.
                mapView.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        openFor(item);
                    }
                }, 250);
                return true;
            }

            @Override
            public void onHideMenu(MapItem item) {
            }
        };
        final com.atakmap.android.menu.MapMenuReceiver menus =
                com.atakmap.android.menu.MapMenuReceiver.getInstance();
        if (menus != null)
            menus.addEventListener(menuListener);
        else
            Log.w(TAG, "no radial menu receiver; taps keep ATAK's own menu");
    }

    /**
     * Take ATAK's own selection off the map: the focus and the callout it pins to the
     * top ("UAS / N 34.02639 W 118.48278 / 117 ft MSL"). A pick from ATAK's Select Item
     * list selects the item itself, before our page opens, and answering the menu
     * question does not reach that path -- so the callout sat there after Back
     * (operator, 2026-10-09). These two are what ATAK's own list items send.
     */
    public static void clearAtakSelection() {
        try {
            AtakBroadcast.getInstance().sendBroadcast(
                    new Intent("com.atakmap.android.maps.UNFOCUS"));
            AtakBroadcast.getInstance().sendBroadcast(
                    new Intent("com.atakmap.android.maps.HIDE_DETAILS"));
        } catch (RuntimeException e) {
            Log.d(TAG, "could not clear ATAK's selection: " + e);
        }
    }

    /** Whatever the tapped item is, on AirAware's own page. */
    private void openFor(MapItem item) {
        clearAtakSelection();
        try {
            final String icao = item.getMetaString("metar_icao", null);
            if (icao != null) {
                final com.carlosgt.atak.aerozona.Metar m = manager.airfield(icao);
                if (m == null)
                    return;
                showPane();
                paneUi.showAirfield(m);
                return;
            }
            final String point = item.getMetaString("punto_id", null);
            if (point != null) {
                if (paneUi.canShowPoint(point)) {
                    showPane();
                    paneUi.showPoint(point);
                }
                return;
            }
            final String shelf = item.getMetaString("airspace_id", null);
            if (shelf != null) {
                final com.carlosgt.atak.aerozona.Airspace a = manager.airspaceById(shelf);
                if (a == null)
                    return;
                showPane();
                paneUi.showAirspace(a);
                return;
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "opening the page for a tap failed", e);
        }
    }

    /** Builds the planner's pane once; it restores the saved plan as it is built. */
    private void ensurePlanPane() {
        if (planTemplate != null)
            return;
        planOverlay = new com.carlosgt.atak.aerozona.plan.IslandOverlay(mapView);
        planOverlay.start();
        final View root = PluginLayoutInflater.inflate(pluginContext,
                R.layout.plan_main, null);
        planPane = new com.carlosgt.atak.aerozona.plan.PlanPane(root, pluginContext,
                mapView, planOverlay);
        planPane.setOnBack(new Runnable() {
            @Override
            public void run() {
                if (uiService != null && planTemplate != null)
                    uiService.closePane(planTemplate);
                showPane();
            }
        });
        planTemplate = new PaneBuilder(root)
                .setMetaValue(Pane.RELATIVE_LOCATION, Pane.Location.Default)
                .setMetaValue(Pane.PREFERRED_WIDTH_RATIO, 0.5D)
                .setMetaValue(Pane.PREFERRED_HEIGHT_RATIO, 0.5D)
                .build();
    }

    private void showPlanPane() {
        if (uiService == null || mapView == null)
            return;
        ensurePlanPane();
        if (uiService.isPaneVisible(planTemplate))
            return;
        // The lifecycle listener is not optional. LaunchPoint takes ATAK's map event
        // listeners exclusively while it waits for the tap; if the pane is closed with
        // the X mid-pick, nothing else ever pops them and the map goes deaf to ATAK's
        // own handlers until the plugin is reloaded.
        uiService.showPane(planTemplate, new IHostUIService.IPaneLifecycleListener() {
            @Override
            public void onPaneVisible(boolean visible) {
                if (visible && planPane != null)
                    planPane.onPaneShown();
            }

            @Override
            public void onPaneClose() {
                if (planPane != null)
                    planPane.onPaneClosed();
            }
        });
    }

    private void showPane() {
        if (pane == null) {
            pane = new PaneBuilder(paneUi.build())
                    .setMetaValue(Pane.RELATIVE_LOCATION, Pane.Location.Default)
                    .setMetaValue(Pane.PREFERRED_WIDTH_RATIO, 0.5D)
                    .setMetaValue(Pane.PREFERRED_HEIGHT_RATIO, 0.5D)
                    .build();
        }
        paneUi.onShown();
        if (!uiService.isPaneVisible(pane))
            uiService.showPane(pane, null);
    }
}
