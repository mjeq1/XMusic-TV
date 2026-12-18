<div align="center">

<sub>Click a language to open it. The other language closes.<br>Haz clic en un idioma para abrirlo. El otro idioma se cierra.</sub>

</div>

<details name="lang">
<summary><strong>Español</strong></summary>

<div align="center">

<img src="assets/logo-black.png" alt="XMusic logo" width="140" />

# XMusic TV

### YouTube Music para Android TV

Un cliente de música moderno, rápido y pensado para el mando a distancia.  
Interfaz Compose for TV, búsqueda por voz, letras sincronizadas y reproducción de alta calidad.

<br/>

[![Latest release](https://img.shields.io/github/v/release/mjeq1/XMusic-TV?style=for-the-badge&labelColor=0d1117&color=fa2f47)](https://github.com/mjeq1/XMusic-TV/releases)
[![License](https://img.shields.io/github/license/mjeq1/XMusic-TV?style=for-the-badge&labelColor=0d1117&color=fa2f47)](https://github.com/mjeq1/XMusic-TV/blob/main/LICENSE)
[![Platform](https://img.shields.io/badge/Android%20TV-API%2026%2B-3ddc84?style=for-the-badge&labelColor=0d1117)](https://developer.android.com/tv)
[![Kotlin](https://img.shields.io/badge/Kotlin-Compose-7f52ff?style=for-the-badge&labelColor=0d1117)](https://kotlinlang.org)

<br/>

<img src="assets/banner-black-es.png" alt="XMusic TV banner" width="100%" />

</div>

---

## Descripción

**XMusic TV** lleva la experiencia de YouTube Music a tu televisor con una interfaz diseñada para pantallas grandes y controles remotos. Navega con el D-pad, busca por voz desde el mando, reproduce tus listas y disfruta de letras sincronizadas, portadas animadas y audio de alta calidad.

El proyecto incluye la app de Android TV, la app de Android, la app de Wear OS, la versión web y el servidor de Listen Together. Todo el código fuente está disponible bajo licencia GPLv3.

> [!IMPORTANT]
> XMusic no está afiliado, respaldado ni conectado con YouTube, Google ni sus empresas relacionadas. Usa el proyecto bajo tu propia responsabilidad.

---

## Demo

<div align="center">

<img src="assets/demo.gif" alt="Demo de XMusic TV reproduciendo Mary Jane Holland de Lady Gaga" width="80%" />

<br/>

<img src="assets/now-playing.webp" alt="Reproductor de XMusic TV con Mary Jane Holland de Lady Gaga" width="80%" />

</div>

---

## Características

<table>
<tr>
<td width="50%" valign="top">

### Android TV
- Interfaz **Compose for TV** con navegación por D-pad.
- **Búsqueda por voz** integrada con Whisper en el dispositivo.
- Menú de acciones con el botón **OK** del mando.
- Pantalla de reproducción a pantalla completa con portada, letras y cola.
- Inicio, Explorar, Biblioteca, Búsqueda y Ajustes adaptados a TV.
- Ajustes de rendimiento y memoria para televisores con poca RAM.
- Instalación independiente con el paquete `com.xmusic.tv`.

</td>
<td width="50%" valign="top">

### Música y reproducción
- Búsqueda y reproducción de contenido de YouTube Music.
- Audio de alta calidad con fuentes de módulos y fallback a YouTube Music.
- **Letras sincronizadas** palabra por palabra.
- Portadas animadas y temas dinámicos basados en el arte.
- Cola de reproducción, radio, mezcla y reproducción sin cortes.
- Descargas sin conexión y biblioteca local.
- Integración con Last.fm, ListenBrainz, Discord y Spotify.

</td>
</tr>
</table>

### Más funciones
- **Listen Together**: escucha en grupo con invitaciones y cola compartida.
- **Wear OS**: controla la reproducción desde tu reloj.
- **Web y escritorio**: reproductor web, extensión de navegador y app de escritorio.
- **Backend propio**: servidor Go para invitaciones y sincronización.
- **Código nativo**: análisis de audio, mezcla de bucles y salida USB bit-perfect.

---

## Descarga

La última versión está en la página de **[Releases](https://github.com/mjeq1/XMusic-TV/releases)**.

| Archivo | Dispositivo |
| --- | --- |
| `XMusicTV-v1.0.1-armeabi-v7a.apk` | Android TV con CPU ARM de 32 bits (recomendado para TV boxes) |
| `XMusicTV-v1.0.1-arm64-v8a.apk` | Android TV con CPU ARM de 64 bits |
| `XMusicTV-v1.0.1-x86_64.apk` | Emuladores y dispositivos x86_64 |
| `XMusicTV-v1.0.1-universal.apk` | Un solo APK para todas las arquitecturas |

> La release principal incluye el APK **armeabi-v7a**, probado en un televisor FUSE 4K.

### Instalar en Android TV

1. Activa **Opciones de desarrollador** y **Depuración USB/ADB** en tu televisor.
2. Conecta el televisor a la misma red que tu PC.
3. Instala el APK por ADB:

```bash
adb connect 192.168.1.100:5555
adb install -r XMusicTV-v1.0.1-armeabi-v7a.apk
```

También puedes copiar el APK a un USB o usar una app como **Downloader** para instalarlo desde el televisor.

---

## Compilar desde el código

### Requisitos
- JDK 17
- Android SDK con las plataformas y build-tools necesarios
- Gradle Wrapper incluido en el repositorio

### Android TV

```bash
export ANDROID_HOME="$HOME/Android/Sdk"
./gradlew :tv:assembleProdRelease
```

El APK se genera en:

```text
tv/build/outputs/apk/prod/release/tv-prod-armeabi-v7a-release.apk
```

### Android (teléfono)

```bash
./gradlew :app:assembleProdRelease
```

### Wear OS

```bash
./gradlew :wearos:assembleProdRelease
```

### Web

```bash
cd web
pnpm install
pnpm build
```

> Si no existe `keystore.properties`, la compilación de release usa la firma de depuración para que el APK se pueda instalar directamente. Para publicar una release firmada, crea tu propio keystore y configura `keystore.properties` (ver `keystore.properties.example`).

---

## Estructura del proyecto

```text
.
├── app/          App Android (teléfono) y recursos compartidos
├── tv/           App Android TV con Compose for TV
├── shared/       Lógica compartida: reproducción, datos, red y modelos
├── sharedUi/     Componentes de interfaz compartidos
├── wearos/       App para Wear OS y protocolo con el teléfono
├── web/          Reproductor web, escritorio y extensión de navegador
├── native/       Código C/C++ para análisis de audio y audio USB
├── backend/      Servidor Go de Listen Together
├── assets/       Logo y banner del proyecto
└── docs/         Documentación adicional
```

---

## Tecnología

- **Kotlin** + **Jetpack Compose** / **Compose for TV**
- **Media3 / ExoPlayer** para reproducción y efectos
- **Ktor** y **kotlinx.serialization** para red y datos
- **Coil 3** para imágenes y **Haze** para efectos de cristal
- **Whisper** para reconocimiento de voz en el dispositivo
- **C/C++** con CMake para análisis de audio y salida USB
- **Go** para el backend de Listen Together
- **TypeScript / React / Vite** para la versión web

---

## Contribuir

Las contribuciones son bienvenidas. Abre un **issue** para reportar errores o proponer mejoras, y envía un **pull request** con cambios pequeños y enfocados.

Antes de enviar un PR:
- Compila el módulo que modificaste.
- Prueba el cambio en un dispositivo o emulador cuando sea posible.
- Mantén el estilo y las convenciones del proyecto.

---

## Licencia

Este proyecto se distribuye bajo la **GNU General Public License v3.0 (GPLv3)**. Consulta el archivo [LICENSE](LICENSE) para más detalles.

XMusic está basado en código abierto bajo GPLv3. Los avisos de copyright originales se conservan en los encabezados de los archivos fuente.

---

<div align="center">

Hecho con ❤ para Android TV, Jeremias Quintero. ;-)

</div>

</details>

<details name="lang" open>
<summary><strong>English</strong></summary>

<div align="center">

<img src="assets/logo-black.png" alt="XMusic logo" width="140" />

# XMusic TV

### YouTube Music for Android TV

A modern, fast music client built for the TV remote.  
Compose for TV interface, voice search, synced lyrics and high-quality playback.

<br/>

[![Latest release](https://img.shields.io/github/v/release/mjeq1/XMusic-TV?style=for-the-badge&labelColor=0d1117&color=fa2f47)](https://github.com/mjeq1/XMusic-TV/releases)
[![License](https://img.shields.io/github/license/mjeq1/XMusic-TV?style=for-the-badge&labelColor=0d1117&color=fa2f47)](https://github.com/mjeq1/XMusic-TV/blob/main/LICENSE)
[![Platform](https://img.shields.io/badge/Android%20TV-API%2026%2B-3ddc84?style=for-the-badge&labelColor=0d1117)](https://developer.android.com/tv)
[![Kotlin](https://img.shields.io/badge/Kotlin-Compose-7f52ff?style=for-the-badge&labelColor=0d1117)](https://kotlinlang.org)

<br/>

<img src="assets/banner-black.png" alt="XMusic TV banner" width="100%" />

</div>

---

## Overview

**XMusic TV** brings the YouTube Music experience to your television with an interface designed for large screens and remote controls. Navigate with the D-pad, search by voice from the remote, play your playlists and enjoy synced lyrics, animated artwork and high-quality audio.

The project includes the Android TV app, the Android app, the Wear OS app, the web version and the Listen Together server. All source code is available under the GPLv3 license.

> [!IMPORTANT]
> XMusic is not affiliated with, endorsed by, or connected to YouTube, Google or their related companies. Use the project at your own risk.

---

## Demo

<div align="center">

<img src="assets/demo.gif" alt="XMusic TV demo playing Mary Jane Holland by Lady Gaga" width="80%" />

<br/>

<img src="assets/now-playing.webp" alt="XMusic TV player with Mary Jane Holland by Lady Gaga" width="80%" />

</div>

---

## Features

<table>
<tr>
<td width="50%" valign="top">

### Android TV
- **Compose for TV** interface with D-pad navigation.
- **Voice search** powered by on-device Whisper.
- Action menu with the remote **OK** button.
- Full-screen player with artwork, lyrics and queue.
- Home, Explore, Library, Search and Settings built for TV.
- Performance and memory settings for TVs with low RAM.
- Separate install with the `com.xmusic.tv` package.

</td>
<td width="50%" valign="top">

### Music and playback
- Search and play content from YouTube Music.
- High-quality audio with module sources and YouTube Music fallback.
- **Word-synced lyrics**.
- Animated artwork and dynamic themes based on album art.
- Queue, radio, mix and gapless playback.
- Offline downloads and local library.
- Last.fm, ListenBrainz, Discord and Spotify integration.

</td>
</tr>
</table>

### More features
- **Listen Together**: group listening with invites and a shared queue.
- **Wear OS**: control playback from your watch.
- **Web and desktop**: web player, browser extension and desktop app.
- **Own backend**: Go server for invites and sync.
- **Native code**: audio analysis, loop mixing and bit-perfect USB output.

---

## Download

The latest version is on the **[Releases](https://github.com/mjeq1/XMusic-TV/releases)** page.

| File | Device |
| --- | --- |
| `XMusicTV-v1.0.1-armeabi-v7a.apk` | Android TV with a 32-bit ARM CPU (recommended for TV boxes) |
| `XMusicTV-v1.0.1-arm64-v8a.apk` | Android TV with a 64-bit ARM CPU |
| `XMusicTV-v1.0.1-x86_64.apk` | Emulators and x86_64 devices |
| `XMusicTV-v1.0.1-universal.apk` | One APK for all architectures |

> The main release includes the **armeabi-v7a** APK, tested on a FUSE 4K TV.

### Install on Android TV

1. Enable **Developer options** and **USB/ADB debugging** on your TV.
2. Connect the TV to the same network as your PC.
3. Install the APK over ADB:

```bash
adb connect 192.168.1.100:5555
adb install -r XMusicTV-v1.0.1-armeabi-v7a.apk
```

You can also copy the APK to a USB drive or use an app like **Downloader** to install it from the TV.

---

## Build from source

### Requirements
- JDK 17
- Android SDK with the required platforms and build-tools
- Gradle Wrapper included in the repository

### Android TV

```bash
export ANDROID_HOME="$HOME/Android/Sdk"
./gradlew :tv:assembleProdRelease
```

The APK is written to:

```text
tv/build/outputs/apk/prod/release/tv-prod-armeabi-v7a-release.apk
```

### Android (phone)

```bash
./gradlew :app:assembleProdRelease
```

### Wear OS

```bash
./gradlew :wearos:assembleProdRelease
```

### Web

```bash
cd web
pnpm install
pnpm build
```

> If `keystore.properties` does not exist, the release build uses debug signing so the APK can be installed directly. To publish a signed release, create your own keystore and configure `keystore.properties` (see `keystore.properties.example`).

---

## Project structure

```text
.
├── app/          Android phone app and shared resources
├── tv/           Android TV app with Compose for TV
├── shared/       Shared logic: playback, data, network and models
├── sharedUi/     Shared interface components
├── wearos/       Wear OS app and phone protocol
├── web/          Web player, desktop app and browser extension
├── native/       C/C++ code for audio analysis and USB audio
├── backend/      Listen Together Go server
├── assets/       Project logo and banners
└── docs/         Additional documentation
```

---

## Technology

- **Kotlin** + **Jetpack Compose** / **Compose for TV**
- **Media3 / ExoPlayer** for playback and effects
- **Ktor** and **kotlinx.serialization** for network and data
- **Coil 3** for images and **Haze** for glass effects
- **Whisper** for on-device speech recognition
- **C/C++** with CMake for audio analysis and USB output
- **Go** for the Listen Together backend
- **TypeScript / React / Vite** for the web version

---

## Contributing

Contributions are welcome. Open an **issue** to report bugs or suggest improvements, and send a **pull request** with small, focused changes.

Before sending a PR:
- Build the module you changed.
- Test the change on a device or emulator when possible.
- Follow the project style and conventions.

---

## License

This project is distributed under the **GNU General Public License v3.0 (GPLv3)**. See the [LICENSE](LICENSE) file for details.

XMusic is based on open-source code under GPLv3. Original copyright notices are kept in the source file headers.

---

<div align="center">

Made with ❤ for Android TV,
Jeremias Quintero. ;-)

</div>

</details>
