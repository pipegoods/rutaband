# Contribuir a RutaBand

Se aceptan reportes, ideas y código, en español o inglés.

## No publiques datos privados

Antes de abrir un *issue* o un *pull request*, quita:

- el registro `.zip` de Mi Fitness y la clave de la pulsera (`encryptKey`);
- la carpeta `signing/`;
- capturas o textos con tu casa, tu ruta o tus notificaciones.

## Reportar un dispositivo

Abre un *issue* con:

- pulsera y versión de su sistema;
- teléfono y versión de Android;
- versiones de Google Maps y Mi Fitness, e idioma del teléfono;
- qué funcionó y qué no: conexión, instalación, imagen, mapa, vibración.

Si Google Maps no se lee bien, incluye el título de su notificación con la calle cambiada, por ejemplo
`60 m · Gira a la izquierda hacia Av. 6 Nte.`.

## Corregir límites, cámaras o resaltos

Los datos vienen de OpenStreetMap: [edítalos allí](https://www.openstreetmap.org/) y servirán a todos. Agrega solo lo que
hayas visto en la vía. Luego se regenera el archivo con `scripts/build-roads.py`, que explica su uso y formato.
Ese mismo script sirve para otro país si le pasas su extracto de [Geofabrik](https://download.geofabrik.de/).

## Enviar código

1. Compila siguiendo el [README](README.md#instalación).
2. Mantén los cambios pequeños y agrega una prueba cuando cambies lógica.
3. Ejecuta las pruebas:

   ```bash
   (cd android && ./gradlew testDebugUnitTest)
   (cd band-app && npm test)
   ```

4. En el *pull request*, di en qué equipo lo probaste. Si cambia la pantalla, agrega una captura.

Criterios del proyecto:

- La pantalla se lee de un vistazo: fondo negro, alto contraste y nada que distraiga.
- Si falta un dato, no se muestra. No se inventan límites.
- Permisos mínimos y ningún rastreo.
- No copies código con licencia incompatible con MIT, como el de Gadgetbridge (AGPL), ni incluyas el SDK de Xiaomi.

## Ideas pendientes

- Cargar la clave desde la app, sin `adb`.
- Línea de la ruta sobre el mapa.
- Lectura de Google Maps en otros idiomas.
- Medir el gasto de batería.
