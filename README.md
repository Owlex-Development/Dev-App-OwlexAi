# Owlex AI

Android app (Kotlin, Jetpack Compose).

- Package: `com.owlex.ai`
- Minimum Android version: 8.0 (API 26)
- Screens: **Design System** (every token and component, live) and **Log** (whole app log, copy all)
- Design tokens: `app/src/main/java/com/owlex/ai/ui/theme/Tokens.kt`
- Components: `app/src/main/java/com/owlex/ai/ui/components/Components.kt`

## In-app updates

On every launch the app reads the latest GitHub release of this repository and, when it is
newer, downloads its APK in the background.

- If Android allows it (Android 12+, and this copy was installed by the app itself) and
  "Install automatically" is on, the update installs silently and the app restarts.
- Otherwise the update waits: an "Update ready" card appears, and tapping it shows the
  system install dialog.

A copy installed by hand (from a browser or file manager) always needs that dialog once;
after the first in-app update the app is its own installer and later updates can be silent.

## Build

```bash
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/`.

## Release

Every push to `main` builds a signed APK and publishes the GitHub release `v1.0.<run number>`.

Signing: when these repository secrets are set, the release is signed with that private key:
`ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`.
Without them it is signed with the public key in `app/public-release.keystore`. Anyone can
read that key, so moving to a private key is recommended; doing so later means installed
copies must be reinstalled once, because updates only install over the same key.
