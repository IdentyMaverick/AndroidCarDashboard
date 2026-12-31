# DriveOS (tablet & phone)

Standalone landscape dashboard for an older Android tablet. No phone connection and no Google Play Services.

## min Android version

**Android 5.0 (API 21).**

Assumption: 1 GB RAM tablets from roughly 2015 onward commonly shipped with Android 5.0–7.0. API 21 still provides `LocationManager`, media key dispatch, `MediaSession`, and a hardware-accelerated map view. Android 4.4 tablets are outside this first build.

`targetSdk` is 34 so the same debug APK can install on newer tablets. Runtime location permission is requested on Android 6.0+.

## What works in this first version

- Full-screen landscape dashboard with large touch targets
- Screen stays on while the app is open
- Clock and date
- Speed and GPS/network location from the tablet itself
- Lightweight OpenStreetMap view (osmdroid) with a current-location marker
- Navigate opens the tablet’s existing maps app with a `geo:` intent, if one is installed
- Music previous / play-pause / next for playback already running on the tablet
- Optional track title/artist after notification access is granted
- Weather from Open-Meteo (no API key). Cached last reading is shown when offline

## What needs the tablet

These cannot be proven on the build machine:

- GPS hardware and a sky view for speed and a precise fix
- Location permission prompt
- Map tiles (need network on first load; cached tiles help later)
- Music controls (need an app already playing on the tablet)
- Track info (Settings → Notification access → Car Dashboard)
- Opening turn-by-turn navigation (needs a maps app installed)
- Live weather (needs network plus a location fix)

## Build

```bash
./gradlew assembleDebug
```

Debug APK: `app/build/outputs/apk/debug/app-debug.apk`
