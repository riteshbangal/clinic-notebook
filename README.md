# Clinic Notebook

An offline-first Android app for one homeopathy practitioner to keep patient records,
date-wise consultations and prescriptions, and to search them later. Phase 1 (MVP).

- Works fully offline. No server, no account, no subscriptions. The app requests **no
  permissions at all**, not even internet access.
- Runs on Android 10 (API 29) and newer, including budget Samsung and Motorola phones.
- Kotlin, Jetpack Compose (Material 3), MVVM, Room/SQLite, Coroutines and Flow.

> **Use fictional data only for now.** In Phase 1 the database is not encrypted and there is
> no app lock or backup. Real patient data should wait for Phase 2 security controls.

## ⚠️ Build status: read first

This project was written in an environment with **no Android SDK and no access to Google Maven
or Maven Central**, so the Android build has **not been compiled or run yet**.

| Checked | How | Result |
|---|---|---|
| Domain logic, validation, search query builder, sample data, formatting | Compiled with Kotlin 2.0.21; the 27 JUnit tests in `app/src/test` run | ✅ all pass |
| Generated SQL (search, history, date range, patient list, wildcard escaping, cascade delete) | Run against SQLite with the same schema as the Room entities | ✅ correct results |
| Entities, DAOs, repositories, seeder, all ViewModels, routes (30 files) | Type-checked against hand-written stubs of the Room/Lifecycle/Compose-runtime APIs; 23 scenario checks with in-memory fake DAOs (save/edit/validate, medicine rows, draft restore after process death, seeding) | ✅ compile, all pass |
| XML resources | Parsed | ✅ well-formed |
| Room/KSP code generation, Compose screens, Gradle build, APK | — | ❌ **not verified** |
| Instrumented tests (Room, migration, UI navigation) | — | ❌ **not run** |

The first build in Android Studio may surface compile errors that need small fixes. The
included GitHub Actions workflow (`.github/workflows/android.yml`) builds the APK and runs all
tests on an Android 10 emulator, so pushing the project to a GitHub repository also checks it.

## Features (Phase 1)

| Area | What you can do |
|---|---|
| Patients | Add, view, edit, delete. Auto-generated unique ID (`P-00001`), name, age, gender, medical history. The age shown updates automatically each year. |
| Consultations | Multiple dated consultations per patient: symptoms and complaints, clinical observations, diagnosis, any number of medicines (name, potency, dose, frequency, duration), test results, advice, follow-up observations, treatment outcome (fixed scale plus notes), additional notes. |
| History | All consultations, or one patient's, newest or oldest first, filtered by date range. |
| Search | Every word must match somewhere: patient name or ID, symptoms, observations, diagnosis, medicines, potency, tests, advice, follow-up, notes. Combine with a date range, or use a date range alone. |
| Safety nets | Unsaved forms survive the app being closed in the background. Leaving a form with changes asks first. Deleting asks first and says exactly what will be removed. |
| Sample data | On an empty notebook, **Load fictional sample data** adds 6 invented patients with 14 consultations. |

Screens: Dashboard · Patients · New consultation · Consultation history · Search (plus patient
and consultation detail screens).

## Build and run

### Requirements

- Android Studio (current stable). It brings its own JDK, which is fine.
- Android SDK Platform 36 (Android Studio offers to install it on first sync).
- Internet on the build computer for the first Gradle sync, to download dependencies.

### Android Studio

1. **File › Open** and choose the `ClinicNotebook` folder.
2. Wait for Gradle sync. Accept any prompt to install SDK Platform 36.
3. Create an emulator: **Device Manager › Create device › Pixel 6 (or any phone) › API 29 or
   newer › Finish**. API 29 matches the oldest supported phones.
4. Select the `app` run configuration and press **Run ▶**.

If Android Studio offers to upgrade the Android Gradle Plugin, it is safe to accept. The
project uses the stable AGP 8.13 line (Kotlin 2.2.21) on purpose, because it is the most
widely tested combination.

### Command line

```bash
./gradlew assembleDebug            # APK: app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest        # JVM unit tests
./gradlew connectedDebugAndroidTest  # instrumented tests (emulator or phone connected)
```

On Windows use `gradlew.bat`. A JDK 17+ must be on `PATH` or set in `JAVA_HOME`.

## Install the APK on a phone

The debug build installs as **"Clinic Notebook (Test)"** (`com.clinicnotebook.debug`), separate
from any future release build, so test data never mixes with real records.

**USB:** enable *Developer options › USB debugging* on the phone, connect it, then run
`adb install -r app/build/outputs/apk/debug/app-debug.apk` (or press **Run** in Android Studio
with the phone selected).

**Without a cable:** copy `app-debug.apk` to the phone (USB storage, Bluetooth, or a file
manager), open it, and allow *Install unknown apps* for that file manager when asked.
- Samsung: *Settings › Apps › ⋮ › Special access › Install unknown apps*
- Motorola / stock Android: *Settings › Apps › Special app access › Install unknown apps*

Play Protect may warn that the app is from an unknown developer. That is expected for a
self-built debug APK.

**Remove sample data:** *Settings › Apps › Clinic Notebook (Test) › Storage › Clear storage.*

## Privacy and security in Phase 1

- No `INTERNET` or any other permission. Records cannot leave the phone through the app.
- Android cloud backup and device-to-device transfer are disabled
  (`allowBackup="false"` plus `data_extraction_rules.xml`). **Consequence:** data is not
  carried over to a new phone until encrypted backup/restore arrives in Phase 2.
- Release builds set `FLAG_SECURE`, which blocks screenshots, screen recording and the
  recent-apps preview. Debug builds allow screenshots for testing.
- All SQL is parameterised. Search text is never put into SQL directly.
- **Not yet:** database encryption, PIN/biometric lock, encrypted backup. These are Phase 2.

## Project layout

```
ClinicNotebook/
├── app/
│   ├── build.gradle.kts
│   ├── schemas/                 # Room schema JSON (generated on first build; commit it)
│   └── src/
│       ├── main/java/com/clinicnotebook/   # domain, data, di, ui, util
│       ├── test/                # JVM unit tests
│       └── androidTest/         # Room, migration and UI tests
├── docs/DATABASE.md             # schema, relationships, migration policy
├── docs/ARCHITECTURE.md         # layers, screens, how Phase 2/3 plug in
├── gradle/libs.versions.toml    # all dependency versions
└── .github/workflows/android.yml
```

## Dependencies

All are AndroidX or Kotlin. There are no third-party libraries and no DI framework.

| | Version |
|---|---|
| Android Gradle Plugin / Gradle | 8.13.2 / 8.14.3 |
| Kotlin / KSP | 2.2.21 / 2.2.21-2.0.5 |
| Compose BOM / Material 3 | 2025.08.00 |
| Room | 2.7.2 |
| Lifecycle / Navigation / Activity / Core | 2.9.4 / 2.9.5 / 1.11.0 / 1.17.0 |
| compileSdk / targetSdk / minSdk | 36 / 36 / 29 |

## Tests

| Suite | Covers |
|---|---|
| `SearchQueryBuilderTest` (unit) | Word splitting, wildcard escaping, bind-argument order and count, date-range swap, limits, no SQL injection |
| `ValidatorsTest` (unit) | Required name, age range, future dates, empty consultations, medicine rows |
| `DomainRulesTest` (unit) | Patient ID format (locale-safe), age progression, date ranges, enum fallback, date-picker conversion, sample data validity |
| `ClinicDatabaseTest` (device) | ID generation and no reuse, edit, cascade delete, prescription order and replacement, history order and date filter, search across medicines, names and symptoms, wildcard literals, counts, sample seeder |
| `MigrationTest` (device) | The exported v1 schema opens with the current Room database |
| `AppNavigationTest` (device) | App launches; each bottom-bar screen opens |

## Known limitations

- UI text is English only and written directly in the Compose code; it is not yet in string
  resources.
- Lists show up to 500 consultations or 1,000 patients at a time. Search or a date range
  narrows them further.
- Search uses `LIKE` matching: case-insensitive for English letters, and finds words anywhere
  in the text. There is no spelling tolerance or ranking (planned for Phase 3).
- No release signing configuration. Release builds need your own keystore.

## Roadmap

- **Phase 2**: PDF/CSV reports, attachments, encrypted database, PIN/biometric lock,
  encrypted backup and restore.
- **Phase 3**: knowledge base of past cases, similar-case retrieval from symptoms and
  observations, on-device semantic search, optional local AI summaries that cite source
  consultations and require doctor review.

See `docs/ARCHITECTURE.md` for where each one plugs into the current code.
