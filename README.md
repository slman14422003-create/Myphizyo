# My Phizyo

Android app for physiotherapists: patients, sessions, treatment protocols and programs, and a medical PDF library. Records are stored on the device.

## Features

- Patients: files, session scheduling, recurring sessions, calendar, finance, reports, reminders.
- Protocols and programs: built-in and custom cases, electrotherapy settings, treatment programs, favorites.
- Patient sheets: clinical intake with images and lab results, PDF export.
- Library: PDF reader, shelves, unified index and search, notes and clips, continue reading.
- OCR for scanned PDFs and translation (offline models or online with consent).
- Research: scientific references from Europe PMC, OpenAlex and Semantic Scholar.
- Security: app lock, encrypted records and backups.
- Languages: Arabic, English, Persian, Turkish (RTL and LTR).

## Requirements

- Android 7.0 (API 24) or newer; target API 34, compile API 36.
- Java 17, Gradle 9.6.0, Android Gradle Plugin 9.4.1. The repository has no Gradle wrapper.

## Build types

| | Official (release) | Debug |
|---|---|---|
| Application ID | `com.salman.myphizyo` | `com.salman.myphizyo.debug` |
| App name | My Phizyo | My Phizyo Debug |
| R8 and resource shrinking | yes | no |
| Integrity checks | yes | no |
| Workflow | `build-apk.yml` | `build-debug.yml` |
| Trigger | push to `main`/`master`, or manual | manual only |

Both install side by side and keep separate data. To move data between them, export a backup from one and restore it in the other.

## GitHub Actions

Secrets (Settings > Secrets and variables > Actions):

| Secret | Required |
|---|---|
| `KEYSTORE_BASE64` | yes |
| `KEYSTORE_PASSWORD` | yes |
| `KEY_ALIAS` | yes |
| `KEY_PASSWORD` | no, defaults to `KEYSTORE_PASSWORD` |

The keystore certificate must match the SHA-256 fingerprint in both workflows.

- Official: download `my-phizyo-apk-<run>` and keep `my-phizyo-mapping-<run>` to read crash traces (kept 14 days).
- Debug: Actions > Build debug APK > Run workflow, then download `my-phizyo-debug-apk-<run>`.

APKs are produced for `arm64-v8a`, `armeabi-v7a` and universal.

## Local build

Copy `keystore.properties.example` to `keystore.properties`, fill it in, then run:

```
gradle :app:assembleRelease
gradle :app:assembleDebug
gradle :app:testDebugUnitTest
```

## Project layout

```
app/src/main/java     application code
app/src/main/res      resources (values, values-en, values-fa, values-tr)
app/src/main/assets   user guides, search synonyms, glossary, OCR words
app/src/debug         debug-only resources
app/src/test          unit tests
tools                 16 KB native library alignment check used by CI
```
