# Colaborar en AeroZona

AeroZona es software libre con licencia [AGPL-3.0-or-later](LICENSE) y un
[permiso adicional](LICENSE-EXCEPTION.md) para el software TAK.

## Avisar de un fallo o proponer algo

Abra una [incidencia](https://github.com/carlosgt91/aerozona/issues). Lo más útil es un
informe preciso: modelo de teléfono, versión de Android y de ATAK, pasos, qué ocurrió y,
si puede, el `logcat`. Para cambios grandes, coméntelos antes de programarlos.

**Fallos de seguridad:** no abra una incidencia pública. Use **Security → Report a
vulnerability** en este repositorio.

## Normas para el código

- Use las clases estables `gov.tak.api.*` cuando exista equivalente: las internas de ATAK
  cambian de nombre entre versiones.
- Los diálogos y avisos van con el contexto de `MapView`; con el del plugin, ATAK se cierra.
  Por lo mismo, no use `Spinner`.
- Las distancias siguen las unidades elegidas en ATAK (`rab_rng_units_pref`).
- Las descargas y tareas largas no van dentro de una `Tool`: ATAK la termina en cuanto se
  abre otra.
- Pruebe también `assembleCivRelease`: ProGuard rompe cosas que en depuración funcionan.
- Todo fichero nuevo lleva la cabecera SPDX `AGPL-3.0-or-later`, como los existentes. No la
  añada a los ficheros de la plantilla del SDK que enumera [LICENSE-EXCEPTION.md](LICENSE-EXCEPTION.md).
- Las bibliotecas de terceros deben ser compatibles con AGPL-3.0-or-later, con versión fija.
- Las fuentes de datos deben ser públicas, oficiales y citadas. Nunca incorpore datos
  clasificados o restringidos.

## Licencia de las aportaciones

Las aportaciones se aceptan con la misma licencia del proyecto: AGPL-3.0-or-later y el
permiso adicional. Cada autor conserva sus derechos y, al enviar un cambio, declara que
puede aportarlo en esas condiciones.
