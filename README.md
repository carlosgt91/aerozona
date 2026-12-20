<div align="center">

<img src="app/src/main/res/drawable-xxxhdpi/ic_launcher.png" width="96" alt="Icono de AeroZona">

# AeroZona

[![ATAK-CIV](https://img.shields.io/badge/ATAK--CIV-5.9-blue.svg)](https://tak.gov)
[![Versión](https://img.shields.io/badge/Versión-v2.0.1-brightgreen.svg)](https://github.com/carlosgt91/aerozona/releases/tag/v2.0.1)
[![Firmado](https://img.shields.io/badge/APK-firmado%20por%20tak.gov-success.svg)](#-instalación)
[![Licencia](https://img.shields.io/badge/Licencia-uso%20no%20comercial-lightgrey.svg)](LICENSE.md)

**El espacio aéreo y el plan de vuelo para pilotos de drones en España, dentro de ATAK.**  
*Zonas UAS y NOTAM de ENAIRE, espacio aéreo, helipuertos, obstáculos, tendidos, METAR y AEMET.*

### [⬇️ Descargar el APK](https://github.com/carlosgt91/aerozona/releases/download/v2.0.1/ATAK-Plugin-AeroZona-2.0.1-5.9.0-civ-release.apk) · [📖 Manual (PDF)](https://github.com/carlosgt91/aerozona/releases/download/v2.0.1/AeroZona-2.0.1-manual.pdf)

</div>

---

## 📌 Qué es

**AeroZona** reúne en el mapa de [ATAK](https://tak.gov) lo que hay que mirar antes de volar un dron en España: qué zonas y avisos afectan al punto, qué frecuencia lo controla, qué obstáculos hay y qué techo hay que pedir según el terreno.

La versión 2.0 está **escrita de nuevo**. Se maneja como la 1.4.0 y conserva la clave de AEMET y las geocercas al actualizar.

| Panel de inicio | Zonas bajo el dedo | Plan de vuelo |
| :---: | :---: | :---: |
| <img src="docs/capturas/panel.jpg" width="280" alt="Panel de inicio con la zona en la posición"> | <img src="docs/capturas/zonas.jpg" width="280" alt="Lista de zonas en el punto tocado, con sus límites"> | <img src="docs/capturas/plan.jpg" width="280" alt="Techo necesario según el terreno"> |

---

## 📲 Instalación

| Versión | Fichero | ATAK |
| :--- | :--- | :--- |
| **2.0.1** | [`ATAK-Plugin-AeroZona-2.0.1-5.9.0-civ-release.apk`](https://github.com/carlosgt91/aerozona/releases/download/v2.0.1/ATAK-Plugin-AeroZona-2.0.1-5.9.0-civ-release.apk) | ATAK-CIV 5.9 |

1. Descargue el fichero de **su versión de ATAK**: no carga en otra.
2. Ábralo en el móvil para instalarlo. Se instala encima de la versión anterior, sin desinstalar.
3. Abra ATAK y acepte cargar **AeroZona**.

El APK está **firmado por tak.gov**, requisito para cargar en el ATAK oficial. El manual también está dentro: *Ajustes → Preferencias de herramientas → AeroZona*.

La meteorología de AEMET necesita una [clave gratuita](https://opendata.aemet.es); el resto funciona sin claves.

---

## 🎯 Qué hace

* **Seis capas**, cada una con su botón, filtros y escala: zonas UAS, NOTAM UAS, espacio aéreo (CTR, ATZ, P, R, D…), helipuertos y vuelo libre, obstáculos y tendidos, y METAR.
* **Cabecera con su posición:** las zonas que le afectan y la frecuencia del servicio de control.
* **Ficha de cada elemento:** límites tal como se publican, vigencia, contacto, fuente y, en los aeródromos, las frecuencias del AIP AD 2.18.
* **Filtro por misión:** según la categoría (A1, A2, A3 o específica) y la altura, oculta lo que no puede afectar al vuelo.
* **Plan de vuelo:** despegue y zona en círculo o dibujada; calcula el techo que hay que pedir, pinta el terreno que queda por encima y prepara un resumen para copiar.
* **Geocercas:** «no entrar» y «no salir», con la geocerca de ATAK.
* **Meteorología:** METAR y TAF, y avisos, observación y predicción de AEMET.
* **Sin cobertura** trabaja con lo último descargado e indica su fecha.

---

## ⚠️ Antes de volar

* **Es informativo.** No es una fuente oficial ni una autorización de vuelo, y no tramita nada. Compruebe siempre ENAIRE Drones, Ícaro (NOTAM), el AIP y AESA.
* **Los obstáculos y tendidos no son un inventario completo**, y la altura de los cables no está publicada.
* **Las geocercas solo avisan en su teléfono** y no frenan el dron.
* El cálculo del techo necesita elevaciones de 30 m o mejores en ATAK (DTED2, DTED3 o SRTM1).

---

## 🔒 Privacidad y comunicaciones

Sin telemetría, sin cuentas y sin puertos a la escucha. No envía nada al servidor TAK. Solo hace consultas HTTPS a estos servidores:

| Servidor | Uso |
| :--- | :--- |
| `servais.enaire.es` | Zonas UAS, NOTAM, espacio aéreo, helipuertos y obstáculos |
| `aviationweather.gov` | METAR y TAF |
| `opendata.aemet.es` | AEMET, solo con su clave |

---

## 🗂️ Fuentes de datos

| Datos | Titular y condiciones |
| :--- | :--- |
| Zonas UAS, NOTAM, espacio aéreo, helipuertos, vuelo libre y obstáculos | ENAIRE, titular de los derechos |
| Tendidos eléctricos | Base Topográfica Nacional, © Instituto Geográfico Nacional (CC BY 4.0) |
| METAR y TAF | aviationweather.gov (NOAA) |
| Avisos y tiempo | © AEMET |
| Municipios | Wikidata (CC0) |

Es un proyecto personal, sin relación con estos organismos ni aval suyo.

---

## 🛠️ Desarrollo

Hacen falta Java 17, el SDK de Android y el SDK de ATAK-CIV, que se descarga de [tak.gov](https://tak.gov) y no puede incluirse aquí. Cree `local.properties`:

```properties
sdk.dir=/ruta/a/android-sdk
sdk.path=/ruta/a/ATAK-CIV-5.9.0.3
takdev.plugin=/ruta/a/ATAK-CIV-5.9.0.3/atak-gradle-takdev.jar
```

```bash
./gradlew testCivDebugUnitTest
./gradlew assembleCivDebug
```

La compilación local solo carga en el ATAK de desarrollo del SDK. Las versiones que se distribuyen las compila y firma tak.gov.

---

## 📄 Licencia

**[PolyForm Noncommercial 1.0.0](LICENSE.md): gratuito para uso no comercial.**

No son obra del autor y conservan su licencia: la plantilla del SDK de TAK, Gradle Wrapper (Apache 2.0) y las tipografías del manual (Libre Franklin, SIL OFL 1.1; Latin Modern, GUST).
