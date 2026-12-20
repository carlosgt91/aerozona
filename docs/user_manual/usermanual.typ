#import "@preview/polylux:0.4.0": *
#import "formatting.typ": *

#set text(lang: "es")

#show: userguide.with(
   plugin-name: "AeroZona",
   plugin-version: "2.0.1",
   platform: "ATAK",
   platform-version: "5.9.0",
)

#tak-slide[
= Qué es AeroZona
#toolbox.side-by-side(columns: (1fr, 6fr))[
#image("icono.svg", width: 90%)
][
AeroZona reúne en el mapa de ATAK lo que hay que mirar antes de volar un dron en España: zonas UAS y NOTAM de ENAIRE, espacio aéreo, helipuertos y vuelo libre, obstáculos y tendidos eléctricos, METAR y TAF, y el tiempo de AEMET. Además calcula el techo que hay que pedir para un vuelo y pinta el terreno que queda por encima.

*Es solo informativo.* Antes de volar, confirme las zonas en ENAIRE Drones y los NOTAM en Ícaro. La responsabilidad del vuelo es del piloto. AeroZona no tramita nada ni autoriza nada.
]
]

#tak-slide[
= El panel de inicio
Se abre con el botón de AeroZona de la barra de herramientas.

- *Cabecera fija,* de tres líneas como mucho: la zona más restrictiva en el punto de medida (su posición o el centro del mapa, según Ajustes), cuántas más hay y la frecuencia del servicio de control. Si alguna fuente no se ha podido mirar, lo dice: un mapa vacío no es un cielo libre. Tóquela para ver el detalle: hasta tres zonas, los NOTAM y dos frecuencias. Los límites inferiores salen como los publica ENAIRE: «SFC» si el texto oficial dice SFC.
- *Ajustes · Plan de vuelo UAS · Meteo:* las otras pantallas.
- *Capas:* *Todas* y *Ninguna* encienden o apagan las seis a la vez.
]

#tak-slide[
= Las capas
Cada capa es un botón grande con su nombre y *SÍ* (verde) o *NO* (rojo): tocarlo la enciende o la apaga. La flecha de la derecha despliega sus opciones. Debajo, una línea de estado dice cuántos elementos hay, de cuándo son los datos, qué fuente falta, si hay que acercar el mapa y cuántos esconden los filtros.

- *Mostrar en:* la escala de la barra de ATAK a partir de la que se ve la capa (1, 5, 10, 25, 50, 100 o siempre, en su unidad). Zonas UAS y NOTAM, 25 km de partida. Obstáculos y tendidos añaden el 2, que es su valor de partida.
- *Tipos o clases:* casillas con el número de elementos de cada uno.
- *3D* y *Nombres en el mapa* (zonas UAS y espacio aéreo): el volumen solo se ve de cerca, con la barra de escala en 24 km o menos; los nombres se ocultan con el mapa inclinado.

Al empezar están encendidas las zonas UAS y los NOTAM; después, lo último que dejó.
]

#tak-slide[
= Filtro por misión
Está en las opciones de *Zonas UAS*. Se elige la categoría (A1, A2, A3 o específica) y el contexto: vuelo en interior, operación no EASA, titular de la infraestructura o permiso del titular del edificio.

- Oculta solo lo que no puede afectar al vuelo: todo, si es en interior, o las zonas que empiezan por encima de la altura de vuelo del plan. Las de aeródromo nunca se ocultan por la altura.
- Con *A3*, las zonas urbanas salen en rojo como no permitidas, salvo operación no EASA.
- Las casillas de contexto no ocultan nada: cambian la lista «Para esta misión» de la ficha.
- Se guarda y sigue activo al reiniciar ATAK. El botón *Qué hace* lo explica en la propia ventana.
]

#tak-slide[
= Fichas y geocercas
Al tocar un elemento del mapa se abre su ficha en el panel. Si hay varios bajo el dedo, ATAK pregunta, con una entrada por zona y sus límites en una sola unidad.

La ficha cuenta en texto corrido el tipo, los límites, la vigencia, la frecuencia o el documento oficial y la fuente. En obstáculos y tendidos avisa de que *no es un inventario completo*; en los tendidos, además, de que *la altura no está publicada*.

*Geocerca* hace una copia de la zona como geocerca de ATAK: *no salir* (ATAK pregunta a quién vigila) o *no entrar* (avisa a todos). Solo avisa en este teléfono, no frena el dron y no tiene altura. Con huecos solo se ofrece «no entrar», porque también avisaría dentro de ellos.
]

#tak-slide[
= Ajustes
Cuatro apartados plegables:

- *Medir desde:* su ubicación o el centro del mapa.
- *Leyenda del mapa:* los colores de cada capa encendida.
- *Geocercas:* las creadas con AeroZona y su estado: vigente, caducada, cambiada por ENAIRE, sin comprobar (su zona no está cargada), no vigilada por ATAK o traída de la 1.x. De estas últimas no se puede saber si ENAIRE ha cambiado la zona: ATAK las sigue vigilando, pero conviene borrarlas y crearlas de nuevo desde la ficha. AeroZona nunca borra una geocerca sin que usted lo pida.
- *Actualizaciones:* cada cuánto se renueva cada fuente, cuánto ocupa lo guardado y un botón para volver a intentar las descargas.
]

#tak-slide[
= Meteo
La pantalla *Meteo* muestra, para el punto de medida, los avisos de Meteoalerta, la última medida de la estación de AEMET más cercana (viento y racha reales) y la predicción por horas del municipio más cercano. Las rachas de 36 km/h o más se señalan.

Necesita una *clave de AEMET OpenData*, gratuita y personal. Se escribe en *Preferencias de ATAK → Preferencias de herramientas → AeroZona*, donde también están la guía para conseguirla y este manual. Sin clave, el resto de AeroZona funciona igual.
]

#tak-slide[
= Plan de vuelo UAS
Arriba, el resultado. Debajo:

- *Terreno SÍ/NO:* pinta en rojo el terreno por encima del que permite el techo y en azul el de debajo. Solo con elevaciones de 30 m o mejores (DTED2, DTED3, SRTM1); si no, explica por qué no pinta.
- *Ajustes del plan:* altura sobre el terreno (30, 60, 90, 120 m u otra) y radio del círculo, en la unidad de distancias de ATAK.
- *Punto de despegue:* mi posición, tocar en el mapa, dibujar la zona a cubrir (manda sobre el círculo), geocerca «no salir» o borrar la zona.
- *Techo:* escriba el *techo asignado* en ft AMSL para ver si cubre el área, o *calcule el techo*: terreno más alto, más la altura de vuelo, redondeado al alza a 100 ft, y lo que es sobre el despegue (el valor para el controlador).
- *ENAIRE / AESA* abre sus webs; *Resumen de la operación* se puede copiar para la solicitud.
]

#tak-slide[
= Fuentes y licencia
- Zonas UAS, NOTAM, espacio aéreo, helipuertos, vuelo libre y obstáculos: ENAIRE, titular de los datos. Fuente oficial de los NOTAM: Ícaro.
- Tendidos eléctricos: Base Topográfica Nacional, © Instituto Geográfico Nacional (CC BY 4.0).
- METAR y TAF: aviationweather.gov (NOAA).
- Tiempo y avisos: © AEMET.
- Municipios: Wikidata (CC0).

AeroZona se distribuye con la licencia PolyForm Noncommercial 1.0.0.
]
