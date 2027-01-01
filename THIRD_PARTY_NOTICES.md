# Third-Party Notices — Omni Gallery

Omni Gallery runs **100% offline / on-device**. No Firebase AI, cloud inference APIs, or remote uploads are used. The app manifest intentionally omits `android.permission.INTERNET` and sets `android:allowBackup="false"`.

## Core Libraries

- Kotlin / Jetpack Compose / Material 3 / AndroidX Room / DataStore / Navigation / Biometric / ExifInterface / Media3 ExoPlayer — **Apache License 2.0**
- Jellyfin Media3 FFmpeg Decoder (`org.jellyfin.media3:media3-ffmpeg-decoder`) — **GPL v3 / FFmpeg LGPL v2.1+** (software audio fallback for AC-3, E-AC-3, DTS, TrueHD, etc.)
- Coil (`coil-compose`, `coil-video`) — **Apache License 2.0**
- Robolectric / JUnit / Coroutines Test — **MIT / EPL / Apache 2.0**
