# Architecture

Single Gradle module, MVVM, manual dependency injection. The only network use is downloading
the AI model file once; no records leave the phone.

```
app/src/main/java/com/clinicnotebook/
├── domain/            Plain Kotlin, no Android imports (unit-tested on the JVM)
│   ├── model/         Gender, TreatmentOutcome, DateRange, inputs/drafts, patient code & age rules
│   └── validation/    Patient and consultation form validation
├── data/
│   ├── db/            Room database, entities, DAOs, type converters, migrations
│   │   └── query/     SearchQueryBuilder (plain Kotlin, unit-tested)
│   ├── repository/    PatientRepository, ConsultationRepository (the only API the UI uses)
│   └── sample/        Fictional sample data and its seeder
├── ai/                On-device AI assistant (v0.2)
│   ├── assistant/     Plain Kotlin: prompts + JSON schema, MiniJson, ActionParser, AssistantCoordinator,
│   │                  chat items, DraftStore (hands drafts to the normal forms). Unit-tested.
│   ├── llm/           AiEngine (one LiteRT-LM Engine, GPU→CPU fallback, crash guards),
│   │                  LiteRtAssistantModel (constrained JSON, answers, audio transcription)
│   ├── model/         ModelSpec (pinned Gemma 4 E2B file), ModelManager (DownloadManager / import)
│   └── audio/         VoiceRecorder (16 kHz mono PCM), WavEncoder
├── di/AppContainer    Builds the database, repositories and AI components once per process
├── ui/                Jetpack Compose + Material 3
│   ├── navigation/    Routes, NavHost, bottom-bar destinations
│   ├── components/    Shared widgets (date picker field, dropdown, cards, dialogs)
│   ├── dashboard/  patients/  consultation/  history/  search/  assistant/   Screen + ViewModel per feature
│   └── theme/
└── util/              Date and label formatting
```

**Data flow.** The screen calls the ViewModel. The ViewModel calls a repository, and the
repository calls a Room DAO. Lists are exposed as Kotlin `Flow`s, so screens update by
themselves after every insert, edit or delete.

**Form state.** Form fields live in Compose state inside the ViewModel, which keeps typing
responsive. They are mirrored into `SavedStateHandle` (Parcelable), so a half-written
consultation survives Android killing the app in the background. This happens often on budget
phones. Leaving a form with unsaved changes asks for confirmation.

## AI assistant flow

```
Doctor types or speaks ──► (voice) Gemma transcribes ──► text in the input box (editable)
        │
        ▼
AssistantCoordinator ──► model.decide(): one JSON action, constrained by a JSON schema
        │                 add_patient | add_consultation | find_records | reply
        ▼
ActionParser (validates: no future dates, known enums, length limits, medicine rows)
        │
        ├─ add_patient / add_consultation ─► app looks the patient up (one / several / none)
        │       └─► draft card ─► Save (repositories) or Edit in form (DraftStore ─► form screen)
        └─ find_records ─► app runs SearchQueryBuilder ─► up to 6 consultations
                └─► model.answer() streams an answer from those records; records shown as sources
```

The model never writes to the database. Required fields and patient matching are decided by
app code, so the same rules apply as in the forms.

## Screens

| Screen | Route | Notes |
|---|---|---|
| Dashboard | `dashboard` | Counts, recent consultations, quick actions, sample-data loader when empty |
| Assistant | `assistant` | Model setup (download/import, RAM check), chat with draft cards, voice input |
| Patients | `patients`, `patient/{id}`, `patient-new`, `patient-edit/{id}` | List + search, detail with recent visits, create/edit/delete |
| New consultation | `consultation-form?patientId=&consultationId=` | Also used for editing; patient picker; dynamic medicine rows |
| Consultation history | `history`, `patient-history/{id}` | Chronological, newest/oldest toggle, date-range filter |
| Search | `search` | Keyword search across patients and consultations + date range |
| Consultation detail | `consultation/{id}` | Read-only view with edit/delete |

## How Phase 2 and Phase 3 fit in

| Feature | Where it plugs in |
|---|---|
| Encrypted database | `ClinicDatabase.build()`: pass an encrypting `SupportSQLiteOpenHelper.Factory` (e.g. SQLCipher for Android) with a key held by Android Keystore, plus a one-time plaintext-to-encrypted copy. Repositories and UI are unchanged. |
| PIN / biometric lock | A lock gate composable around `ClinicNotebookRoot` in `MainActivity`, using `androidx.biometric` with device-credential fallback, re-locking on `ON_STOP` after a timeout. |
| Encrypted backup/restore | Export the database through the Storage Access Framework (user picks the location, so the app still needs no INTERNET permission). Encrypt with AES-GCM using a key derived from a backup passphrase (PBKDF2 or Argon2). Restore = validate, close the DB, replace the file, reopen. |
| PDF / CSV reports | New repository queries over the existing tables (by date range, medicine, outcome). CSV via plain writers; PDF via Android's built-in `PdfDocument` (no dependency). Report categories map to columns (medicines, symptoms, tests, advice). |
| Attachments | `attachments` table + files in app-private storage. Images are picked with the Photo Picker, so no storage permission is needed. |
| Knowledge base / similar cases | Start with an FTS4 index over consultation text, ranked by matching symptoms and observations. Then on-device embeddings (a small sentence-embedding model via an on-device runtime) stored per consultation, with cosine similarity computed locally. |
| Local AI | Done in v0.2 for data entry and questions (Gemma 4 E2B via LiteRT-LM). Answers cite the retrieved consultations. Next: guardrails (review rules, audit of AI-created records) and an embeddings index for similar-case retrieval. |
