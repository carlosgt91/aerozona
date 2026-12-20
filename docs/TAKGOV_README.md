AeroZona

Airspace awareness and flight planning for drone (UAS) pilots in Spain, inside
ATAK-CIV. Shows the official ENAIRE UAS geographical zones, UAS NOTAMs and
airspace on the map, says which zones apply at the operator's position, and
computes the altitude ceiling to request from air traffic control from the
terrain under the planned area. Interface in Spanish.

User manual: inside ATAK, Settings → Tool Preferences → Specific Tool
Preferences → AeroZona (source: docs/user_manual/).

_________________________________________________________________
PURPOSE AND CAPABILITIES

A drone pilot in Spain has to check, before every flight, the UAS zones and
NOTAMs published by ENAIRE, the controlled airspace and its frequencies, and
the terrain height under the operating area. AeroZona brings all of it onto
the ATAK map, so the check is done where the operation is planned.

- Six map layers, each switched on and off with its own button and options:
  ENAIRE UAS zones, UAS NOTAMs, airspace (CTR, ATZ, P, R, D and others),
  heliports and free-flight sites, obstacles and power lines, and METAR.
  - Filter by zone class or type, with the number of items of each.
  - Per-layer map scale at which the layer is drawn, in ATAK's own units.
  - Per-layer 3D volumes (close range only) and on-map names.
- Header with the zones that apply at the operator's position (or at the map
  centre) and the frequency of the controlling unit.
- Mission filter in the UAS zones layer: hides zones that cannot apply to the
  planned flight (indoor flight, or zones starting above the flight height),
  and paints urban zones as not permitted for category A3.
- Tap any item for a detail card in the panel: vertical limits exactly as
  published, schedule, contact, source and, for aerodromes, the full AIP
  AD 2.18 frequency table.
- Geofences from any zone card ("do not enter" / "do not leave"), using ATAK's
  native geofence; the settings screen lists them with their state (current,
  expired, changed by ENAIRE, unchecked).
- Flight planner: take-off point (own position or a map tap), circle or drawn
  polygon, height above ground. Computes the ceiling to request (highest
  terrain + flight height, rounded up to 100 ft) or, with an assigned ceiling,
  colours the terrain above and below it. Copyable summary and links to
  ENAIRE Drones, ENAIRE Planea and AESA. AeroZona does not file anything.
- AEMET weather (Spanish met office) with the operator's own free API key,
  and METAR/TAF from aviationweather.gov.

_________________________________________________________________
STATUS

Version 2.0.1, a full rewrite of AeroZona 1.x. Verified on ATAK-CIV 5.9.0.3
(SDK developer build) in the Android emulator: all panels, map taps and
cards, flight planner, geofences, and the update from AeroZona 1.4.0 (keeps
the AEMET key and the geofences). Release build tested the same way.
101 unit tests. Prepared for tak.gov third-party submission.

_________________________________________________________________
POINT OF CONTACTS

Carlos G. T.
https://github.com/carlosgt91/aerozona/issues

_________________________________________________________________
PORTS REQUIRED

(This is important for ATO, networking, and other security concerns)

  Outbound HTTPS (TCP 443) only, started by the plugin when a layer needs
  data for the area on the map:

  - servais.enaire.es: UAS zones, UAS NOTAMs, airspace, heliports and
    obstacles (ENAIRE public ArcGIS services). NOTAMs every 30 minutes, the
    rest every 7 days.
  - aviationweather.gov: METAR and TAF, every 60 minutes.
  - opendata.aemet.es: AEMET warnings and forecasts, only when the operator
    has entered an AEMET OpenData key.

  drones.enaire.es, planea.enaire.es and www.seguridadaerea.gob.es are only
  opened in the browser when the operator taps those links.

  No inbound ports, no listening sockets, no traffic to or from the TAK
  server. In airplane mode it keeps working with the data already saved on
  the device.

_________________________________________________________________
EQUIPMENT REQUIRED

  Android device supported by ATAK-CIV 5.9. About 15 MB of storage for the
  saved data. Terrain elevation data (DTED2 or better) loaded in ATAK for the
  flight planner's terrain colouring.

_________________________________________________________________
EQUIPMENT SUPPORTED

  Any Android device supported by ATAK. No additional or external hardware,
  no sensors, no peripherals.

_________________________________________________________________
COMPILATION

  Standard ATAK plugin build. Set sdk.path in local.properties to an unpacked
  ATAK CIV SDK, then:

      ./gradlew assembleCivDebug
      ./gradlew assembleCivRelease

  ext.ATAK_VERSION in app/build.gradle selects the ATAK release to target.

_________________________________________________________________
DEVELOPER NOTES

  - Vertical limits are kept and shown exactly as published (SFC, AGL, AMSL,
    flight level), never converted without saying so.
  - Map items live in an ATAK spatial database inside the plugin folder;
    switching or filtering a layer changes visibility only, without redrawing.
  - Terrain for the planner comes from ATAK's own elevation data, bare earth,
    only from sources of 30 m resolution or better; coarser or mixed data is
    not painted and the reason is shown.
  - Power lines are bundled with the plugin (BTN, IGN, CC BY 4.0). Zone, NOTAM,
    airspace and obstacle data belong to ENAIRE.
  - versionCode is derived from PLUGIN_VERSION and ATAK_VERSION, not from git,
    so the tak.gov build is an update over every earlier release.

_________________________________________________________________
LICENSE

  PolyForm Noncommercial 1.0.0 (LICENSE.md).
