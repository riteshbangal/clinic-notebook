# Clinic Notebook

An offline-first Android app for one homeopathy practitioner to keep patient records,
date-wise consultations and prescriptions, and to search them later. Version 0.2 adds an
on-device AI assistant you can type or speak to.

- Works offline. No server, no account, no subscriptions. Internet is used once, to download
  the AI model; the microphone is used only when you tap it. Records never leave the phone.
- Runs on Android 10 (API 29) and newer, including budget Samsung and Motorola phones.
- Kotlin, Jetpack Compose (Material 3), MVVM, Room/SQLite, Coroutines and Flow.

> **Use fictional data only for now.** In Phase 1 the database is not encrypted and there is
> no app lock or backup. Real patient data should wait for Phase 2 security controls.

## ⚠️ Build status: read first

Version 0.1 (the record-keeping app) builds and runs: it was tested by installing the debug
APK. Version 0.2 (the AI assistant) was written in an environment with **no Android SDK and no
access to Google Maven**, so **it has not been compiled or run yet**.

| Checked | How | Result |
|---|---|---|
| Domain logic, validation, search query builder, sample data, formatting | Compiled with Kotlin 2.0.21; the 27 JUnit tests in `app/src/test` run | ✅ all pass |
| Generated SQL (search, history, date range, patient list, wildcard escaping, cascade delete) | Run against SQLite with the same schema as the Room entities | ✅ correct results |
| Entities, DAOs, repositories, seeder, all ViewModels, routes (30 files) | Type-checked against hand-written stubs of the Room/Lifecycle/Compose-runtime APIs; 23 scenario checks with in-memory fake DAOs (save/edit/validate, medicine rows, draft restore after process death, seeding) | ✅ compile, all pass |
| XML resources | Parsed | ✅ well-formed |
| AI assistant logic: JSON parsing, action handling, patient matching, draft cards, record answers, WAV encoding | 30 more JUnit tests (57 in total), using a scripted fake model | ✅ all pass |
| AI engine code (model loading, GPU→CPU fallback, constrained JSON, audio input) | Type-checked against Google's real LiteRT-LM 0.16.1 Kotlin source | ✅ compiles |
| AI drafts opening in the patient/consultation forms | 11 scenario checks, including restore after the app is killed | ✅ all pass |
| Compose screens (incl. the new Assistant screen), Gradle build of v0.2 | — | ❌ **not verified** |
| The model actually running on a phone: speed, answer quality, voice transcription | — | ❌ **not tested** (needs a real phone) |
| Instrumented tests (Room, migration, UI navigation) | — | ❌ **not run** |

The first build of v0.2 may surface compile errors that need small fixes. The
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
| AI assistant (v0.2) | Type or speak, in English, Bengali or a mix: register patients, record consultations, ask about past records. See below. |

Screens: Dashboard · Patients · Assistant · New consultation · Consultation history · Search
(plus patient and consultation detail screens).

## AI assistant (v0.2)

Open the **Assistant** tab (or **Assistant: type or speak** on the dashboard).

| You say | What happens |
|---|---|
| "New patient Rina Das, 34, female, asthma since childhood" | A **New patient** card with the details. Tap **Save**, or **Edit in form** to adjust first. |
| "Asha Verma came today with headache for 3 days. Gave Belladonna 30C, 4 pills three times a day for 5 days." | The app finds Asha Verma and shows a **New consultation** card. Several Ashas: it asks which one. Unknown name: it offers to create the patient. No name: it asks. |
| "What did I prescribe Rahul last time?" / "আশা ভার্মাকে শেষবার কী ওষুধ দিয়েছিলাম?" | The app searches the records, the AI answers from them, and the matching consultations are listed as tappable sources. |

**How it works**
- **Model:** Google's **Gemma 4 E2B** (open, Apache 2.0) runs on the phone with Google's
  **LiteRT-LM** runtime. The app's own code finds patients, checks required fields and saves
  records; the AI only turns your words into structured fields or writes the answer.
- **Nothing is saved until you tap Save.** Cards show exactly what will be stored.
- **Voice:** tap the mic, speak (up to 30 seconds), tap stop. Gemma turns the speech into text
  in the input box, so you can correct it before sending. Audio is not stored.
- **Language:** record fields are written in English so search keeps working; medicine names
  and potencies are kept as spoken. Replies come in the language you used.

**First-time setup on the phone**
1. Open the Assistant tab. It shows the phone's RAM and offers **Download on Wi-Fi**. The model
   is **2.6 GB**, downloaded once; it continues in the background and appears in notifications.
2. When it finishes, the model starts (up to a minute the first time). Then the chat appears.
3. No internet on the phone? Download `gemma-4-E2B-it.litertlm` on a computer (from the
   `litert-community/gemma-4-E2B-it-litert-lm` page on Hugging Face), copy it to the phone and
   use **Import a model file instead**.

**Phone requirements and limits**
- Google recommends **8 GB RAM** for this model. On 6 GB it may be slow; on 4 GB it may not
  start. The setup screen warns when the phone has less. The rest of the app is never affected.
- Speed depends heavily on the phone: on a flagship a reply takes seconds, on a budget phone
  expect tens of seconds.
- If the AI fails to start, use **⋮ › Compatibility mode** (CPU only). If the app was closed
  while the AI was starting (usually low memory), the next visit says so and waits for **Try
  again** instead of retrying automatically.
- **⋮ › Delete AI model** frees the 2.6 GB. Records are not affected.
- Test the assistant on a **real phone**. Browser emulators (such as Appetize) and most PC
  emulators can't run a model of this size.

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

## Privacy and security

- `INTERNET` is used for one thing: Android's download manager fetching the AI model file from
  Hugging Face. The app has no server and sends no records, prompts or audio anywhere; the AI
  runs on the phone.
- `RECORD_AUDIO` is requested only when you first tap the mic. Recordings stay in memory and
  are discarded after transcription.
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

All are AndroidX, Kotlin or Google AI Edge. There is no DI framework.

| | Version |
|---|---|
| Android Gradle Plugin / Gradle | 8.13.2 / 8.14.3 |
| LiteRT-LM (on-device AI runtime, Google) | 0.16.1, the newest release documented to build with Kotlin 2.2 |
| AI model (downloaded at run time, not bundled) | Gemma 4 E2B, pinned to Hugging Face commit `6e5c4f1e` (2,588,147,712 bytes) |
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
| `AssistantParsingTest` (unit) | JSON parsing from model output, action parsing (ages, genders, outcomes, dates never in the future, medicines), prompt/schema validity, pinned model URL, WAV header |
| `AssistantCoordinatorTest` (unit) | Full assistant flows with a scripted fake model: patient and consultation cards, nothing saved before **Save**, missing names asked for, ambiguous and unknown patients, record answers with sources, model failures, "Edit in form" |
| `ClinicDatabaseTest` (device) | ID generation and no reuse, edit, cascade delete, prescription order and replacement, history order and date filter, search across medicines, names and symptoms, wildcard literals, counts, sample seeder |
| `MigrationTest` (device) | The exported v1 schema opens with the current Room database |
| `AppNavigationTest` (device) | App launches; each bottom-bar screen opens, including Assistant |

## Known limitations

- UI text is English only and written directly in the Compose code; it is not yet in string
  resources.
- Lists show up to 500 consultations or 1,000 patients at a time. Search or a date range
  narrows them further.
- Search uses `LIKE` matching: case-insensitive for English letters, and finds words anywhere
  in the text. There is no spelling tolerance or ranking (planned for Phase 3).
- No release signing configuration. Release builds need your own keystore.
- AI: once started, the model stays in memory (1.5–2.5 GB) while the app is open, so Android may
  close the app sooner when you switch to other apps. Unsaved forms are restored either way.
- AI: speed, answer quality and Bengali speech recognition are untested on real phones.
  Constrained JSON output is used when the runtime supports it; otherwise the app falls back to
  plain prompting with a lenient parser.
- AI: LiteRT-LM doesn't document its minimum Android version. The app keeps Android 10 as its
  minimum; if the AI can't start on an older phone, the assistant says so.

## Roadmap

- **Next**: guardrails for the assistant (review rules, audit of AI-created records), then the
  security work below before real patient data.
- **Phase 2**: PDF/CSV reports, attachments, encrypted database, PIN/biometric lock,
  encrypted backup and restore.
- **Phase 3**: knowledge base of past cases, similar-case retrieval from symptoms and
  observations, on-device semantic search, optional local AI summaries that cite source
  consultations and require doctor review.

See `docs/ARCHITECTURE.md` for where each one plugs into the current code.
