<h1>
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/brand/rutaband-logo-on-dark.svg">
    <img src="docs/brand/rutaband-logo-black.svg" width="420" alt="RutaBand">
  </picture>
</h1>

**Indicaciones de Google Maps en la Xiaomi Smart Band 10, pensadas para la moto.**
Fondo negro, contenido horizontal y números grandes para leer de un vistazo.

*Google Maps turn-by-turn directions, live map, speed and road alerts on the Xiaomi Smart Band 10. Android only.*

<img src="docs/images/moto-noche.jpg" width="420" alt="Pulsera en el brazo izquierdo, junto al tablero de la moto, con la indicación de giro a 300 m">

*Foto real, de noche y con la moto detenida. Los nombres de las calles están difuminados.*

| Horizontal | Vertical |
|---|---|
| ![Flecha, distancia, mapa, cámara, límite y velocidad](docs/images/horizontal.png) | <img src="docs/images/vertical.png" width="150" alt="Mapa arriba e indicación abajo"> |

| Solo flecha | Solo mapa |
|---|---|
| ![Flecha grande en naranja con distancia y velocidad](docs/images/solo-flecha.png) | ![Mapa completo con la posición en cian](docs/images/solo-mapa.png) |

<img src="docs/images/app.png" width="760" alt="App del celular: pulsera conectada, personalización y primeros pasos">

*Estas pantallas son ejemplos generados por la app con una posición fija.*

> [!WARNING]
> Proyecto experimental. Prepara la ruta con la moto detenida y no te distraigas con la pantalla. Los límites y
> avisos están incompletos: **manda siempre la señal de la vía**.

## Qué hace

- Flecha, distancia, calle, kilómetros restantes y hora de llegada, leídos de la notificación de Google Maps.
- Mapa que gira con tu rumbo, velocidad y hora.
- Límite de velocidad; el velocímetro se pone rojo si lo superas.
- Avisos de cámaras, resaltos y cruces de tren. Los datos son de Colombia y funcionan sin conexión.
- Vibración antes de girar y al acercarte a una cámara.
- Al iniciar una ruta en Google Maps te ofrece verla en la pulsera, y se detiene sola al llegar.

Todo se ajusta con vista previa: cuatro orientaciones, cinco colores, solo flecha o solo mapa, acercamiento, qué datos se ven
y qué avisos vibran.

## Dispositivos probados

| Equipo | Versión | Resultado |
|---|---|---|
| Xiaomi Smart Band 10 global (`miwear.watch.o66gl`) | – | Instalación, imagen y orientaciones comprobadas |
| Samsung SM-S948U1 | Android 17 | Conexión, lectura de Maps, mapa y GPS comprobados |
| Google Maps | 26.51, en español | Se lee con Live Updates activado |
| Mi Fitness | 3.60.0i | Se reconecta y sincroniza después de usar RutaBand |

La mayoría de las pantallas llegan a la pulsera en unos 0,4 s; las más lentas, en alrededor de 1 s.
La primera, mientras se abre la app de la pulsera, puede tardar unos 5 s.

Probada en un primer recorrido nocturno en moto, con buena lectura de la pantalla.

**Todavía sin comprobar:** lectura a pleno sol, vibración, reconexión tras un corte y gasto de batería.
**No funciona con Waze:** su notificación no incluye las indicaciones.
Otras pulseras, teléfonos e idiomas no se han probado. Si lo intentas, [cuéntanos](CONTRIBUTING.md).

## Cómo funciona

```
Google Maps ──notificación──▶ RutaBand (Android) ──imagen por Bluetooth──▶ app de la pulsera (Vela)
GPS + OpenStreetMap ─────────▶
```

El teléfono dibuja la pantalla completa, ya girada, y la pulsera solo la muestra. La imagen usa 16 colores y pesa unos 6 KB.

| Carpeta | Contenido |
|---|---|
| `android/app` | Interfaz, servicio, mapa y dibujo de la pantalla |
| `android/band` | Conexión Bluetooth y protocolo de la pulsera |
| `android/navigation` | Lectura de Google Maps y aviso de giro |
| `android/roads` | Límites y avisos de Colombia sin conexión |
| `band-app` | App de la pulsera |
| `docs/brand` | Logo y [guía de marca](docs/brand/README.md) |
| `scripts` | Clave de firma y datos de vías |

## Instalación

Aún no hay un instalador: hay que compilarla. Necesitas JDK 17, Android SDK 35, Node.js, `adb` y un teléfono con Android 12 o posterior.

```bash
./scripts/create-signing-key.sh            # guarda una copia de signing/ y no la publiques
(cd band-app && npm ci --ignore-scripts && npm run build)
(cd android && ./gradlew assembleDebug)
adb install android/app/build/outputs/apk/debug/app-debug.apk
```

La pulsera debe estar vinculada a tu cuenta en Mi Fitness. Después:

1. Exporta el registro (`.zip`) de Mi Fitness. Contiene datos privados: no lo compartas.
2. Abre RutaBand y sigue **Primeros pasos**: permisos y el ZIP, del que solo se lee la clave.

Si vuelves a vincular la pulsera, la clave cambia y hay que cargar un ZIP nuevo.

## Uso junto a Mi Fitness

La pulsera admite una sola conexión. No hace falta desvincularla ni desinstalar Mi Fitness, solo quitarle por un rato el
permiso *Dispositivos cercanos*. Cerrarla no basta, porque Android la reabre.

**A mano**

1. Toca **Liberar pulsera** y entra a Permisos → Dispositivos cercanos → No permitir. RutaBand se conecta sola.
2. Inicia la ruta en Google Maps. La primera vez se instala la app en la pulsera.
3. Al terminar, toca **Devolver pulsera** y vuelve a permitirlo.

**Con un toque (opcional)**

Con [Shizuku](https://shizuku.rikka.app/), RutaBand hace ese cambio por ti al empezar y al terminar. Pide activar las opciones de
desarrollador y hay que encenderla de nuevo cada vez que reinicias el celular. RutaBand solo la usa para
[dar o quitar ese permiso a Mi Fitness](android/app/src/main/java/co/rutaband/app/mifitness/BluetoothSwitch.kt).

## Privacidad

- No hay cuentas, anuncios ni analítica.
- Android concede el acceso a todas las notificaciones; el código [descarta las que no son de Google Maps](android/navigation/src/main/java/co/rutaband/navigation/MapsListener.kt).
- La clave de la pulsera se guarda cifrada y no sale del teléfono.
- El mapa se descarga de [OpenFreeMap](https://openfreemap.org), que recibe la zona que estás viendo.

## Inspiración y agradecimientos

- **[WocaNav](https://github.com/AnhWoca/WocaNav)**, de Woca Tech: la referencia principal. Demostró que esto era posible en la Band 10, y de ahí adaptamos el protocolo Bluetooth (licencia MIT).
- **[NConnect](https://nconnectapp.com/)** y **G Navigation**: las fotos de la pulsera montada en una moto fueron el punto de partida. No usamos su código.
- **[Gadgetbridge](https://gadgetbridge.org/)** y **[AstroBox](https://github.com/AstralSightStudios)**: WocaNav documentó el protocolo a partir de sus proyectos.
- **[OpenStreetMap](https://www.openstreetmap.org/copyright)**, **[OpenMapTiles](https://openmaptiles.org/)**, **OpenFreeMap** y **[MapLibre](https://maplibre.org/)**: los mapas.

## Contribuir

Los reportes de otros dispositivos son lo que más ayuda. Lee [CONTRIBUTING.md](CONTRIBUTING.md).

## Licencia

Código bajo [MIT](LICENSE); las partes adaptadas conservan su [aviso original](third_party/README.md).
`android/roads/src/main/assets/roads.bin` deriva de datos © colaboradores de OpenStreetMap y se distribuye bajo
[ODbL 1.0](https://opendatacommons.org/licenses/odbl/1-0/).

Proyecto independiente, sin relación con Google, Xiaomi ni Waze. Sus marcas pertenecen a sus dueños.
