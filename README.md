<div align="center">

# ATAK Plugin — AeroZona

[![ATAK-CIV](https://img.shields.io/badge/ATAK--CIV-5.8-blue.svg)](https://tak.gov)
[![Regulation](https://img.shields.io/badge/Regulation-RD%20517%2F2024-success.svg)](#1-uas-geographical-zones-rd-5172024)
[![Sources](https://img.shields.io/badge/Sources-ENAIRE%20%7C%20AEMET%20%7C%20METAR%2FTAF-orange.svg)](#-data-sources)
[![Version](https://img.shields.io/badge/Version-v1.3.0-brightgreen.svg)](https://github.com/carlosgt91/aerozona/releases/tag/v1.3.0)
[![License](https://img.shields.io/badge/License-AGPL--3.0-lightgrey.svg)](LICENSE)

**Airspace awareness for UAS pilots in Spain, inside ATAK.**  
*ENAIRE UAS geographical zones, UAS NOTAMs, airspace with frequencies, METAR/TAF and AEMET weather, with flight planner, mission filter, and geofences.*

---

[English](README.md) • [Español](README.es.md)

</div>

---

## 📌 What It Is

**AeroZona** answers the two questions every UAS pilot asks before takeoff directly on the ATAK map: **what zones and restrictions exist where I am going to fly** and **what conditions apply to that air column**.

Everything is processed on-device: no TAK Server or Data Sync missions required. The **"Está en:"** line instantly summarizes active zones and NOTAMs at the GPS position or selected point.

```
   ENAIRE servAIS        aviationweather.gov        AEMET OpenData
  (UAS zones, NOTAMs,       (METAR / TAF)         (warnings, station,
      airspace)                                     hourly forecast)
         │                       │                        │
         └───────────── Outbound HTTPS (443) ─────────────┘
                                 ▼
                   ┌──────────────────────────┐
                   │     AeroZona Plugin      │ ◄── Position / map center
                   │    7-day local cache     │ ◄── ATAK DTED elevation
                   └──────────────────────────┘
                                 ▼
              ATAK Map · "Está en:" · UAS Flight Plan
```

---

## 📦 Distribution

AeroZona is distributed **only as a tak.gov-signed APK** (third-party plugin signing) via the official channel. It loads on the official ATAK-CIV 5.8 from the Play Store or tak.gov.

| Version | File | ATAK |
| :--- | :--- | :--- |
| **1.3.0** | [`ATAK-Plugin-AeroZona-1.3.0--5.8.0-civ-release.apk`](https://github.com/carlosgt91/aerozona/releases/download/v1.3.0/ATAK-Plugin-AeroZona-1.3.0--5.8.0-civ-release.apk) | ATAK-CIV 5.8 |

All versions: [Releases](https://github.com/carlosgt91/aerozona/releases).

> **ATAK 5.9:** this version does not load on ATAK 5.9. The next release will also be published for ATAK 5.9.

Installation: install the APK and load it in ATAK's **Plugin Manager**. The user manual is included inside the plugin: *Settings → Tool Preferences → AeroZona*.

---

## 🎯 Capabilities

### 1. UAS Geographical Zones (RD 517/2024)
* Zones published by **ENAIRE**, across its three categories: Infrastructure, Aero, and Urban.
* Colors: **red** (prohibited), **orange** (prior authorization or coordination), **yellow** (operational conditions), and **green** (no specific restrictions).
* Vertical limits in meters AGL or AMSL, as published. A single label per zone even when ENAIRE publishes it in multiple segments.

### 2. UAS NOTAMs
* ENAIRE notices for UAS operations, updated every 30 minutes.
* **Magenta** (UAS activity), **red** (area restriction), and **violet** (other notices). Daily schedules are detailed in the notice text.

### 3. Airspace with Frequencies
* CTR, ATZ/FIZ, P, R, and D zones, TRA/TSA, RMZ/TMZ, and ENR 5.5 sporting areas.
* Detail sheet for each zone with class, vertical limits, ATS service, and **radio frequencies** (8.33 kHz channel when available).

### 4. Aviation Weather and AEMET
* **METAR/TAF** with flight category badges: VFR, MVFR, IFR, and LIFR; visibility in km and QNH in hPa.
* **AEMET OpenData** ("Meteo" button, with a free personal API key): **Meteoalerta** warnings for the position, nearest station (up to 60 km), and 12-hour municipal hourly forecast. Gusts of 36 km/h or more are flagged with ⚠.

### 5. UAS Flight Plan
* Takeoff via GPS or on the map, circular or polygonal area, heights of 30, 60, 90, and 120 m AGL.
* **"Calculate ceiling"**: maximum terrain elevation + flight height, rounded up to the next 100 ft. **"Assigned ceiling"**: available margin. **"Islands"**: terrain exceeding the ceiling, shown in red (requires DTED; without elevation data, it notifies and does not calculate).
* Shortcuts to ENAIRE Drones, ENAIRE Planea, and AESA, plus an **operation summary** ready to paste into ENAIRE Planea.

### 6. Mission Filter (RD 517/2024)
* Specify the **drone category** (A1, A2, A3, or Specific) and the planner height.
* Hides only what cannot apply to the operation: indoor flight or zones whose floor is above the planned height. A3 in an urban zone is shown in red, except for non-EASA operations.
* Each zone's detail sheet shows the **"For this mission"** list (Arts. 39–43).

### 7. Alert Geofences
* From a zone's detail sheet or the takeoff point: **"Keep out"** alerts on any item entering; **"Stay in"** alerts when the monitored item (e.g., the drone) exits.
* Alerts are local to the phone only, do not stop the drone, and are a snapshot copy: *Settings → Geofences* flags those that no longer match the published zone.

### 8. Offline Operation
* All downloaded data is retained for **7 days** on the device. Without network access, it operates from the cache and indicates which sources could not be updated.

---

## 🔒 Security and Communications

| Destination | Port | Direction | Purpose |
| :--- | :--- | :--- | :--- |
| `servais.enaire.es` | `443` (HTTPS) | Outbound only | UAS zones, UAS NOTAMs, and airspace |
| `aviationweather.gov` | `443` (HTTPS) | Outbound only | METAR and TAF |
| `opendata.aemet.es` | `443` (HTTPS) | Outbound only | AEMET, only with the user's key |

* **No listening ports** or inbound connections; sends nothing to the TAK Server.
* **No telemetry:** does not transmit device position or identifiers. Only sends the queried map area (ENAIRE, aviationweather.gov) and the nearest municipality code (AEMET).

---

## 🗂️ Data Sources

| Source | Data | Ownership |
| :--- | :--- | :--- |
| **ENAIRE servAIS** | UAS zones, UAS NOTAMs, airspace | ENAIRE holds the rights to this data |
| **aviationweather.gov** | METAR and TAF | NOAA / NWS |
| **AEMET OpenData** | Warnings, observations, and forecasts | Information prepared by the Agencia Estatal de Meteorología (© AEMET) |
| **Wikidata** | Municipalities and geographical codes | CC0 |

> ⚠️ **Advisory use only.** AeroZona is not an official source, does not constitute flight authorization, and does not replace regulatory checks. Before flying, always consult **AIP España**, **ENAIRE Drones**, **Ícaro XXI** (official NOTAMs), and **AESA**.

---

## 🛠️ Development

### Requirements
* Java 17 (OpenJDK / Temurin)
* Android SDK (API 34–36, Build Tools 34.0.0+)
* ATAK-CIV 5.8.0 SDK (from tak.gov; never included in the repository)

### Local Build
1. Set the SDK path in `local.properties` (see `template.local.properties`):
   ```properties
   sdk.path=/path/to/ATAK-CIV-5.8.0.7-SDK
   ```
2. Build:
   ```bash
   ./gradlew assembleCivDebug
   ./gradlew assembleCivRelease -PbuildManual
   ```

Local builds are **for development and testing only**. All distributed releases are built and signed on **tak.gov**.

---

## 📄 License and Credits

* **[AGPL-3.0-or-later](LICENSE)**, with an additional permission for TAK software ([LICENSE-EXCEPTION.md](LICENSE-EXCEPTION.md)).
* Based on [AirAware](https://github.com/takwerx/air-aware) by TAKWERX (Copyright © 2026 Andreas Johansson), retaining its structure (panes, planner, and the "Está en:" line). Everything country-specific has been rebuilt for Spain, and since 1.3.0 all US code and resources (FAA, LAANC, TFR) have been removed. AeroZona is not affiliated with or endorsed by TAKWERX.
* SDK plugintemplate files remain under the TAK Product Center license.
* Aeronautical and meteorological data belong to their respective owning agencies (ENAIRE, AEMET).

---

<div align="center">
  <sub>Maintained by <b><a href="https://github.com/carlosgt91">carlosgt91</a></b> · ATAK-CIV 5.8</sub>
</div>
