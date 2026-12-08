# gostcord Manager

`gostcord` Manager is an independent fork of **Revenge Manager** (OSL-3.0).
It downloads the official Discord APK, patches it **on the user's device** with
LSPatch, injects the gostcord loader, and installs the result as
`app.gostcord` next to the original Discord app.

gostcord is an unofficial fork of Revenge. It is not affiliated with, endorsed
by, or supported by the Revenge Team or Discord Inc.

- Application ID: `app.gostcord.manager`
- Patched Discord package: `app.gostcord`
- Upstream: https://github.com/revenge-mod/revenge-manager
- Fork source: https://github.com/Gora22231g/gostcord-manager
- Bundle: https://github.com/Gora22231g/gostcord-bundle
- Loader: https://github.com/Gora22231g/gostcord-loader
- License: OSL-3.0 (see `LICENSE`, unchanged upstream text)

gostcord — неофициальный форк Revenge. Не связан с Revenge Team и Discord, не одобрен ими.

## What this fork changes

- All user-visible branding is `gostcord`; the manager is `gostcord Manager`.
- Update checks point at `Gora22231g/gostcord-manager` and `Gora22231g/gostcord-loader`.
- The loader is downloaded from the gostcord-loader release, with an embedded
  debug-only fallback (`app/src/debug/assets/gostcord-loader.apk`).
- Discord's package name, label and adaptive/legacy launcher icons are patched
  to `app.gostcord` and the gostcord logo.
- About/Licenses screens show the maintainer, upstream attribution and the full
  OSL-3.0, GPL-3.0 and BSD-3-Clause texts, all shipped in `res/raw/`.

The manager never ships or redistributes a patched Discord APK. Patching happens
locally on the device against the official APK downloaded by the manager.

## Build

Requirements: JDK 17, Gradle wrapper 8.9, AGP 8.6.0, compileSdk 34,
build-tools 34.0.0.

```sh
source ../scripts/env.sh
export JAVA_HOME="$JAVA17_HOME"
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

The APK is written to `app/build/outputs/apk/debug/gostcord-manager-<version>.apk`.

## Source availability (OSL-3.0, External Deployment)

OSL-3.0 requires the Corresponding Source to remain available when the software
is used over a network. The complete source of this fork is published at:

https://github.com/Gora22231g/gostcord-manager

The in-app About screen links to the same repository and to the upstream
project. License texts are available in `LICENSE`, `NOTICE`,
`THIRD_PARTY_NOTICES.md` and `app/src/main/res/raw/`.

## License

OSL-3.0. See [LICENSE](LICENSE), [NOTICE](NOTICE) and
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
