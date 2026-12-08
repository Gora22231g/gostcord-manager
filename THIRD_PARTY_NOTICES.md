# Third-party notices — gostcord Manager

The gostcord Manager (`app.gostcord.manager`) is a modified fork of
**Revenge Manager**, licensed under OSL-3.0.

| Component | Source | License | Notes |
|---|---|---|---|
| Revenge Manager | https://github.com/revenge-mod/revenge-manager | OSL-3.0 | Upstream base. `LICENSE` kept byte-for-byte. |
| LSPatch | https://github.com/LSPosed/LSPatch | GPL-3.0 | Patches Discord on-device. `app/libs/lspatch.aar` is upstream-provided. |
| AndroidX / Compose / Koin / Ktor / Voyager / Coil | https://developer.android.com / respective projects | Apache-2.0 / MIT | Dependencies. |
| binary-resources | https://github.com/Aliucord/binary-resources | Apache-2.0 | resources.arsc editing. |
| zip-android | https://github.com/diamondminer88/zip-android | Apache-2.0 | APK zip editing. |
| AboutLibraries | https://github.com/mikepenz/AboutLibraries | Apache-2.0 | Open-source license list. |

## Required notices

- Full OSL-3.0 text: [`LICENSE`](LICENSE), also shipped in the APK at
  `res/raw/gostcord_license.txt`.
- The manager's About screen links to the upstream project and opens an in-app
  Licenses screen with the full OSL-3.0 text and these notices.
- Modified by Gorik, 2026. Copyright (c) 2026 Gorik.

## Separate artifacts

- gostcord loader: GPL-3.0, https://github.com/Gora22231g/gostcord-loader
- gostcord bundle: BSD-3-Clause, https://github.com/Gora22231g/gostcord-bundle

The manager does not redistribute a patched Discord APK. Patching happens
on-device with LSPatch, using the official Discord APK downloaded by the user.
