<div align="center">

[**English**](README.md) · [Español](README.es.md)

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

Made with ❤ for Android TV.

</div>
