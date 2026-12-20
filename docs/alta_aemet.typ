#set document(title: "AeroZona: clave de AEMET OpenData")
#set page(paper: "a4", margin: 2cm)
#set text(lang: "es", size: 11pt)
#set heading(numbering: none)
#show heading.where(level: 1): set text(size: 18pt)

= Cómo obtener su clave de AEMET OpenData

La meteorología de AeroZona (predicción por horas, medidas de la estación más cercana y avisos) llega de *AEMET OpenData*, el servicio de datos abiertos de la Agencia Estatal de Meteorología. Es *gratuito*, pero AEMET exige que *cada usuario tenga su propia clave*. Sin clave, AeroZona funciona igual para zonas UAS, NOTAM, espacio aéreo, obstáculos y METAR/TAF; solo falta la parte de AEMET.

== 1. Pedir la clave (5 minutos)

+ Abra #link("https://opendata.aemet.es/centrodedescargas/altaUsuario")[*opendata.aemet.es/centrodedescargas/altaUsuario*] en el móvil o en el ordenador.
+ Escriba su *correo electrónico* y resuelva la comprobación.
+ Pulse *Enviar*.
+ AEMET le envía un correo con un enlace de confirmación: ábralo.
+ Recibirá un segundo correo con la *clave (API key)*: una cadena larga que empieza por `eyJ`.

Si no llega, mire en la carpeta de correo no deseado.

== 2. Ponerla en ATAK

+ En el móvil, abra el correo de AEMET, mantenga pulsada la clave y elija *Copiar*. Cópiela entera.
+ En ATAK: *Ajustes → Preferencias de herramientas → AeroZona → Clave de AEMET OpenData*.
+ Pegue la clave y acepte.

La clave se guarda solo en su dispositivo y solo se envía a AEMET: no va al servidor TAK ni a otros usuarios.

== 3. Buenas prácticas

- La clave es *personal*: no la comparta ni la ponga en paquetes de datos o perfiles de MDM comunes.
- Si cambia de móvil, vuelva a pegarla o pida una nueva con el mismo correo.
- Los datos son de AEMET: al compartir capturas o informes, cite a AEMET como fuente.

== ¿Y AEMET AMA?

*AMA* (Autoservicio Meteorológico Aeronáutico, `ama.aemet.es`) es el portal de meteorología aeronáutica de AEMET. Está restringido a usuarios aeronáuticos con licencia de vuelo y no ofrece acceso para aplicaciones, así que AeroZona no lo usa. Si tiene licencia, úselo aparte para planificar.
