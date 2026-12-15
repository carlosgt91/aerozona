# Guía de usuario de AeroZona

**Versión 1.4.0**

AeroZona se distribuye solo como APK firmado por tak.gov, por canal oficial. Instálelo y cárguelo en el Administrador de complementos de ATAK.

---

## Índice

- [1. Visión general](#1-visión-general)
- [2. Antes de empezar](#2-antes-de-empezar)
- [3. El mapa y las capas](#3-el-mapa-y-las-capas)
- [4. Zonas UAS (RD 517/2024)](#4-zonas-uas-rd-5172024)
- [5. NOTAM UAS](#5-notam-uas)
- [6. Espacio aéreo](#6-espacio-aéreo)
- [7. Ficha de espacio aéreo](#7-ficha-de-espacio-aéreo)
- [8. Condiciones METAR](#8-condiciones-metar)
- [9. Meteorología AEMET](#9-meteorología-aemet)
- [10. Ajustes del panel](#10-ajustes-del-panel)
- [11. Plan de vuelo UAS](#11-plan-de-vuelo-uas)
- [12. Ajustes del planificador](#12-ajustes-del-planificador)
- [13. ENAIRE, AESA y tramitación](#13-enaire-aesa-y-tramitación)
- [14. Operación sin datos o sin red](#14-operación-sin-datos-o-sin-red)
- [15. Avisos y fuentes oficiales](#15-avisos-y-fuentes-oficiales)

---

## 1. Visión general

![Panel principal de AeroZona](user_manual/az/panel.jpg)

AeroZona muestra en su pantalla la situación aeronáutica sobre el terreno en España: **qué zonas y restricciones coinciden con su posición y qué condiciones aplican a la columna de aire**.

Abra AeroZona desde el menú de herramientas de ATAK. El panel se abre a media anchura. La línea superior **«Está en:»** resume las zonas y NOTAM en su posición GPS o en el punto de referencia designado en el mapa.

Diseñado para pilotos civiles de drones (UAS). Las zonas deportivas se muestran a título de referencia aeronáutica.

---

## 2. Antes de empezar

- **Carácter exclusivamente consultivo.** AeroZona no es una fuente oficial ni constituye una autorización de vuelo. Consulte siempre las fuentes oficiales: AIP España, ENAIRE Drones (`drones.enaire.es`), Ícaro XXI para NOTAM y AESA (`seguridadaerea.gob.es`).
- **Derechos sobre los datos.** La información aeronáutica es titularidad de ENAIRE («ENAIRE es el titular de los derechos de estos datos»); la información meteorológica es © AEMET; los informes METAR y TAF proceden de `aviationweather.gov`.
- **Privacidad.** Nada se transmite a un TAK Server ni a otros usuarios. El teléfono únicamente consulta a ENAIRE, aviationweather.gov y, con su clave personal, a AEMET.
- **Unidades de medida.** Se adoptan las unidades configuradas en ATAK (distancia y altitud). Se recomienda configurar ATAK en sistema métrico.

---

## 3. El mapa y las capas

![Capas cartográficas en ATAK](user_manual/az/mapa.jpg)

Cinco capas cartográficas independientes: **Zonas UAS**, **NOTAM UAS**, **Espacio aéreo**, **Helipuertos y vuelo libre** y **Obstáculos y tendidos**. Cada una dispone de conmutador propio y opciones bajo la flecha.

Los accesos **Todas** y **Ninguna** activan o despejan la cartografía con un solo toque.

**Operación sin cobertura.** Las zonas se descargan por cuadrículas de 0,25° y se conservan 7 días (ciclo AIRAC de 28 días). Una zona visualizada previamente permanece accesible sin conexión a internet.

![Ficha de un helipuerto](user_manual/az/helipuerto.jpg)

**Helipuertos y vuelo libre.** Helipuertos y emplazamientos de parapente, paramotor y vuelo sin motor publicados por ENAIRE en el AIP. Al tocarlos se ven el uso, el horario, el contacto y, cuando se publica, cómo coordinar un vuelo con dron en las inmediaciones. Puede haber helisuperficies eventuales y lugares de vuelo libre que ENAIRE no publica.

![Obstáculos y tendidos en el mapa](user_manual/az/obstaculos.jpg)

**Obstáculos y tendidos.** Apoyos eléctricos, antenas, aerogeneradores, grúas y chimeneas publicados por ENAIRE, con su altura sobre el terreno, y el trazado de las líneas eléctricas de la Base Topográfica Nacional del IGN. Solo se dibujan de cerca (por defecto, con la barra de escala en 2 km o menos); bajo la flecha se eligen los tipos y la escala. Los obstáculos se descargan para todo el país y se renuevan cada 7 días; los tendidos van dentro del complemento.

> **No es un inventario completo.** Que no aparezca nada no significa que no haya obstáculos, y el trazado de los tendidos no incluye la altura de los cables. Compruébelo a la vista antes de volar.

---

## 4. Zonas UAS (RD 517/2024)

Zonas geográficas de UAS publicadas oficialmente por ENAIRE conforme al Real Decreto 517/2024, estructuradas en tres agrupaciones: **Infraestructuras**, **Aero** y **Urbano**.

- **Rojo:** Vuelo prohibido.
- **Naranja:** Requiere autorización o coordinación previa de la autoridad u operador afectado.
- **Amarillo:** Sujeto al cumplimiento de condiciones o requisitos operacionales específicos.
- **Verde:** Sin restricciones específicas para UAS.

Los límites verticales se indican en metros AGL (sobre el terreno) o AMSL (sobre el nivel del mar) según los publica oficialmente ENAIRE. Se descargan por bloques de 0,25° y se conservan 7 días en el dispositivo.

**Geocercas de aviso.** En la ficha de una zona, *Geocerca* crea una geocerca de ATAK: *No entrar* avisa de cualquier elemento que entre; *No salir* pide qué elementos vigilar y avisa cuando uno sale. En *Plan de vuelo UAS → Punto de despegue*, *Geocerca: no salir* usa el círculo o el área dibujada. Avisan solo en este teléfono y a cualquier altura, no frenan al dron (que debe verse en ATAK) y son una copia: *Ajustes → Geocercas* señala las que ya no coinciden con la zona publicada. El contorno tiene un margen de unos 10 a 30 m.

**Filtro por misión.** En la capa *Zonas UAS*, *Filtro por misión* y *Categoría del dron* (A1: < 250 g, C0, C1; A2: C2; A3: C3/C4 hasta 25 kg; específica). La altura es la del planificador (§11). Oculta solo lo que no puede aplicar: vuelo en interior, o zonas cuyo suelo sobre el terreno (AGL) queda por encima de la altura planificada, salvo las aeronáuticas cuyo suelo se mide desde el punto de referencia del aeródromo o no lo aclaran; un suelo sobre el nivel del mar (AMSL) solo la oculta si supera cualquier relieve de España más la altura planificada. A3 en zona urbana sale en rojo (no se permite), salvo operación no EASA (art. 40.5). Las casillas *no EASA*, *titular de la infraestructura* y *permiso del titular del edificio* nunca ocultan nada: cambian la lista *Para esta misión* de la ficha de cada zona (RD 517/2024, arts. 39–43).

---

## 5. NOTAM UAS

Avisos a los navegantes específicos para operaciones de UAS procedentes de ENAIRE, actualizados cada 30 minutos.

- **Magenta:** Actividad de UAS en curso o programada.
- **Rojo:** Restricción de área en vigor.
- **Violeta:** Otros avisos aeronáuticos y operativos.

Se representan en el mapa únicamente durante sus fechas de validez general. El horario diario programado (por ejemplo, LUN-VIE 0600-1400) se indica en el texto informativo, pero no se computa algorítmicamente; verifique siempre el horario concreto antes del vuelo.

---

## 6. Espacio aéreo

![Selección de espacio aéreo bajo el cursor](user_manual/az/seleccion.jpg)

Espacio aéreo oficial publicado por ENAIRE: CTR, ATZ/FIZ, zonas Prohibidas (P), Restringidas (R), Peligrosas (D), TRA/TSA, RMZ/TMZ y zonas deportivas ENR 5.5 (paracaidismo, veleros, aeromodelos, RPAS).

Contorno verde azulado (*teal*); solo P y R van rellenas de color. Se excluyen zonas con suelo en nivel de vuelo (FL) o igual o superior a 5.000 ft. Todo el país se descarga en un único paquete y se guarda 7 días.

Al tocar el mapa, ATAK despliega **«Seleccione un elemento»** con todas las zonas coincidentes bajo el dedo.

---

## 7. Ficha de espacio aéreo

![Ficha detallada de espacio aéreo](user_manual/az/ficha_atz.jpg)

Toque cualquier zona para ver su ficha técnica: clase, límites superior e inferior, servicio ATS y frecuencias de radio.

Cuando se dispone de frecuencia, se detalla la frecuencia de sintonía y su correspondiente canal de 8,33 kHz.

La ficha añade todas las frecuencias del aeródromo según el AIP AD 2.18, con el ciclo AIRAC del que proceden; van dentro del complemento y no necesitan red. **Importante:** compruebe que el ciclo sigue vigente en el AIP. Cada ficha indica la fuente y el titular de los derechos de los datos.

---

## 8. Condiciones METAR

![Observación y boletines METAR/TAF](user_manual/az/metar.jpg)

Distintivo por aeródromo coloreado según la categoría de vuelo aeronáutica estándar de `aviationweather.gov`:
- **Verde:** VFR
- **Azul:** MVFR
- **Rojo:** IFR
- **Magenta:** LIFR

Al tocar la ficha se detalla: visibilidad horizontal en km, techo y capas de nubes, viento, temperatura, QNH en hPa y hora de observación. Incluye los textos íntegros originales de los boletines METAR y TAF para comprobación directa del piloto.

---

## 9. Meteorología AEMET

![Meteorología y predicción AEMET](user_manual/az/meteo.jpg)

El botón **Meteo** conecta directamente con AEMET OpenData. Requiere una clave API personal y gratuita, configurable en **Ajustes de ATAK > Preferencias de herramientas > AeroZona > AEMET** (con guía PDF integrada para obtenerla).

Arriba aparecen los avisos Meteoalerta de AEMET (amarillo, naranja o rojo) que cubren el punto de medida, el más grave primero, con inicio, fin y descripción. El punto es el mismo que el del resto del panel (**Ajustes > Medir desde**): su posición, o el centro del mapa si lo eligió o no hay señal GNSS; la página lo indica arriba.

Muestra la estación AEMET más cercana (hasta 60 km) con viento sostenido, rachas, temperatura y visibilidad, junto con la predicción horaria municipal a 12 horas en hora local (incluidas las Islas Canarias).

Rachas de 10 m/s (36 km/h) o más se marcan con ⚠. Caché: avisos 15 min, observaciones 30 min, predicción 60 min.

---

## 10. Ajustes del panel

![Ajustes generales del complemento](user_manual/az/ajustes.jpg)

Accesible desde el botón **Ajustes** del panel principal:

- **Medir desde:** calcula distancias y la línea «Está en:» desde su posición GPS o desde un punto designado en el mapa.
- **Leyenda del mapa:** relación completa de colores y símbolos activos en cartografía.
- **Actualizaciones:** automáticas: los NOTAM cada 30 minutos; las zonas UAS y el espacio aéreo, cada 7 días. Indica cuánto ocupa lo descargado.

---


## 11. Plan de vuelo UAS

![Planificador de vuelo UAS y análisis de terreno](user_manual/az/plan.jpg)

Pantalla propia abierta desde el botón **Plan de vuelo UAS**. Responde a dos cuestiones esenciales ante la coordinación aeronáutica: **qué techo requiere la misión** y **qué afección causa un techo asignado**.

- **Punto de despegue:** fijado por GPS o tocando el mapa. Se borra con la papelera de su menú radial o con **Borrar todo** (en **Punto de despegue**); ambos limpian el plan entero.
- **Área de operación:** círculo de radio configurable o polígono dibujado a medida.
- **Altura sobre el terreno (AGL):** preajustes de 30, 60, 90 y 120 m (límite de categoría abierta según RD 517/2024; una zona UAS local puede restringir a cotas inferiores).
- **Calcular techo:** suma la cota máxima del relieve en el área y la altura de vuelo, redondeando hacia arriba a los siguientes 100 ft.
- **Techo asignado:** evalúa el margen libre respecto a un límite impuesto.
- **Islas:** colorea en rojo el terreno que excede el techo asignado y en azul el relieve admisible. Requiere datos de elevación (DTED).

---

## 12. Ajustes del planificador

![Ajustes del planificador de vuelo](user_manual/az/plan_ajustes.jpg)

Configuración específica del cálculo de misión:

- **Altura sobre el terreno:** define la cota que se mantendrá sobre el relieve en todo momento.
- **Zona:** radio del círculo de operación en torno al punto de despegue.
- **Leyenda:** simbología cromática de las curvas de análisis de terreno e islas críticas.

Todos los valores configurados se conservan entre sesiones sin necesidad de conexión.

---

## 13. ENAIRE, AESA y tramitación

![Tramitación oficial ENAIRE y AESA](user_manual/az/plan_enaire.jpg)

El botón **ENAIRE / AESA** conecta con las plataformas oficiales:

- **ENAIRE Drones:** mapa interactivo oficial de zonas geográficas de UAS (`drones.enaire.es`).
- **ENAIRE Planea:** plataforma formal para tramitar solicitudes de coordinación de vuelo (`planea.enaire.es`).
- **AESA Drones:** portal de normativa, autorizaciones de operador y requisitos reglamentarios (`seguridadaerea.gob.es`).

**Resumen de la operación:** genera un texto con coordenadas de despegue, superficie del área y alturas listo para copiar y pegar en ENAIRE Planea. No tramita ni concede autorizaciones de vuelo por sí mismo.

---

## 14. Operación sin datos o sin red

- **Sin datos de elevación (DTED).** El planificador lee los modelos de elevación DTED alojados en ATAK. Si faltan datos en la zona, el complemento lo advierte abiertamente y deja el terreno sin pintar, evitando calcular techos irreales sin datos. Cargue la cartografía DTED para habilitar el análisis de relieve.
- **Sin conexión de red.** Las zonas UAS y el espacio aéreo descargados permanecen 7 días en memoria. Si una consulta falla o no hay señal, el mapa no se borra.
- **Información explícita.** La barra de estado indica en texto claro qué fuentes no han podido contactarse. Un mapa despejado no presupone un cielo libre de restricciones.

---

## 15. Avisos y fuentes oficiales

- **Carácter consultivo.** Los datos mostrados reflejan la información pública en el momento de su descarga. No sustituyen los avisos aeronáuticos oficiales, el AIP ni las autorizaciones de coordinación con proveedores ATS o AESA.
- **Fuentes oficiales:** AIP España, ENAIRE Drones (`drones.enaire.es`), Ícaro XXI para NOTAM y portal de AESA (`seguridadaerea.gob.es`).
- **Propiedad intelectual:** Datos aeronáuticos titularidad de ENAIRE («ENAIRE es el titular de los derechos de estos datos»). Meteorología © AEMET. Datos METAR/TAF procedentes de `aviationweather.gov`. Relación de municipios de Wikidata (CC0). Líneas eléctricas: Base Topográfica Nacional, CC-BY 4.0 ign.es.
- **Privacidad.** No se comparten trazas ni ubicaciones con ningún TAK Server ni con terceros.
