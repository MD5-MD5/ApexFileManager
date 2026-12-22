# Apex File Manager

A private, ad-free Android file manager built with Kotlin & Jetpack Compose. Zero ads, zero trackers, zero cloud dependencies.

## Apex v2 — professional rewrite

The UI and architecture have been rebuilt from the ground up:

- **MVVM architecture** — every screen is backed by a `ViewModel` with `StateFlow` state; no more monolithic composables
- **All disk I/O on background threads** — browsing large folders no longer freezes the UI
- **Material 3 design** — proper light/dark/AMOLED themes, Material You dynamic color, accent palettes
- **Professional file browser** — breadcrumbs, list/grid views, sorting, multi-select with contextual actions, copy/cut/paste with live transfer progress, search, details
- **Home dashboard** — storage overview, quick access, categories
- **Trash** — deleted items can be restored within 30 days
- **Built-in viewers** — zoomable image viewer, text editor; other files open with your preferred apps
- **Settings** — theme, dynamic color, accent, default view, hidden files

Advanced tools (storage analyzer, app manager, vault, network browsers, Wi-Fi server) will return in follow-up updates, rebuilt on the new architecture.

## Build & install the APK (GitHub Actions)

1. Push to this repository (or open a pull request) — the **Build Apex File Manager APK** workflow runs automatically.
2. Open the **Actions** tab and wait for the green checkmark (~2 minutes).
3. Open the completed run → **Artifacts** → download **ApexFileManager-APK**.
4. Unzip and install `ApexFileManager-debug.apk` on your phone.
5. On first launch, grant **All files access** when prompted.
