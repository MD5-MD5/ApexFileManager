# Apex File Manager

A private, ad-free Android file manager built with Kotlin & Jetpack Compose. Zero ads, zero trackers, zero cloud dependencies.

## Features

**Browsing**
- Tabs and optional dual-pane browsing
- Breadcrumbs, list/grid views, sorting, hidden files
- Multi-select with copy / cut / paste (incl. paste into the other pane), rename, delete to trash, share, details
- Batch rename (find & replace, numbering) and ZIP compression
- Device-wide search
- Archive browsing and extraction (zip, 7z, tar/gz, apk) with optional password

**Tools**
- Storage analyzer: top folders, large / junk / old files, empty folders, messenger media
- App manager: icons, search, system apps, APK backup, uninstall
- Encrypted vault (AES-256): vault files from the browser, restore to Downloads, secure delete
- Trash with restore (30-day retention)

**Network**
- SMB / FTP / FTPS / SFTP / WebDAV clients with saved profiles, remote browsing and downloads
- Wi-Fi file transfer server with QR code and optional password
- Strict Offline Mode switch to disable all network features

**Other**
- Home dashboard with storage overview, quick access and categories
- Built-in image viewer and text editor; other files open with your apps
- Material 3 themes: light / dark / AMOLED, Material You dynamic color, accent palettes
- PIN app lock
- Home-screen widgets for storage and pinned folders

## Architecture

MVVM: every screen is backed by a `ViewModel` with `StateFlow`. All disk and network I/O runs on background dispatchers — the UI never blocks on storage.

## Build & install the APK (GitHub Actions)

1. Push to this repository (or open a pull request) — the **Build Apex File Manager APK** workflow runs automatically.
2. Open the **Actions** tab and wait for the green checkmark (~2 minutes).
3. Open the completed run → **Artifacts** → download **ApexFileManager-APK**.
4. Unzip and install `ApexFileManager-debug.apk` on your phone.
5. On first launch, grant **All files access** when prompted.
