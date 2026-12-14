# Calendar

[![GitHub Release](https://img.shields.io/github/v/release/uniqueselect/Calendar?color=F43F5E&style=flat-square)](https://github.com/uniqueselect/Calendar/releases)
[![Android](https://img.shields.io/badge/Android-4.4%E2%80%9317%2B%20(API%2019%E2%80%9337)-F43F5E?style=flat-square)](https://developer.android.com)
[![Offline](https://img.shields.io/badge/Network-100%25%20Offline-1f2937?style=flat-square)](https://github.com/uniqueselect/Calendar)
[![Developer](https://img.shields.io/badge/By-Unique%20Select-111827?style=flat-square)](https://github.com/uniqueselect)

Offline-first Android Calendar & Schedule Planner built by **Unique Select** — zero-scroll one-glance layout, bottom-anchored thumb controls, no internet permission, no ads, and no cloud sync.

---

> [!TIP]
> **Branch & Release Layout**
> * **`main`**: Documentation hub (`README.md` only).
> * **`1.0`**: Complete source code, build script, and offline release assets under `releases/v1.0/` (future versions use dedicated `<version>` branches).
> * **Latest Release**: [Calendar v1.0 APK](https://github.com/uniqueselect/Calendar/releases/download/v1.0/Unique-Select-Calendar-v1.0.apk) · [Source ZIP](https://github.com/uniqueselect/Calendar/releases/download/v1.0/Unique-Select-Calendar-v1.0-source.zip)

---

## Highlights

- **One-Glance Zero-Scroll UI**: Dark slate layout where month navigation (`◀`, `Month`, `▶`, `Today`, `+ New`), filters, search, tabs, and options stay in bottom thumb reach without page scrolling.
- **Private Local Store + Optional Device Sync**: Runs standalone on-device (`SQLite`) with zero required permissions, or optionally syncs system calendars (`CalendarContract`) when granted.
- **Recurring Events & Offline Reminders**: Daily, Weekly, Monthly, and Yearly repeats, All-Day or timed events, categories, Sunday/Monday week start, and local `AlarmManager` notifications.
- **Standard `.ics` Backup**: Export and import `.ics` calendar files directly on your device.
- **Custom HEX Theme**: Default Crimson-Rose (`#F43F5E`) with custom 6-digit `#RRGGBB` accent color support.

## Compatibility & Build

| Layer | Details |
| :--- | :--- |
| **Android Support** | `minSdkVersion 19` (Android 4.4) → `targetSdkVersion 37` (Android 17+) |
| **Permissions** | Optional calendar & notification access only — **zero `INTERNET` permission** |
| **Build (`1.0` branch)** | `bash tools/build-apk.sh` (uses `aapt2`, `d8`, `zipalign`, `apksigner`, SDK 37) |
