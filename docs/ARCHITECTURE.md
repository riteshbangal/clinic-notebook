# Architecture

Single Gradle module, MVVM, manual dependency injection. No network code and no permissions.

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
├── di/AppContainer    Builds the database and repositories once per process
├── ui/                Jetpack Compose + Material 3
│   ├── navigation/    Routes, NavHost, bottom-bar destinations
│   ├── components/    Shared widgets (date picker field, dropdown, cards, dialogs)
│   ├── dashboard/  patients/  consultation/  history/  search/   Screen + ViewModel per feature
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

## Screens

| Screen | Route | Notes |
|---|---|---|
| Dashboard | `dashboard` | Counts, recent consultations, quick actions, sample-data loader when empty |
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
| Local AI summaries | Optional on-device model. Every generated statement must cite the consultation IDs it came from, be shown as a draft for the doctor to review, and never produce prescriptions by itself. |
