# Database schema (version 1)

SQLite through Room. File: `clinic_notebook.db` in the app's private storage.
Foreign keys are enforced (Room enables `PRAGMA foreign_keys` for databases that declare them).

```mermaid
erDiagram
    patients ||--o{ consultations : "has (ON DELETE CASCADE)"
    consultations ||--o{ prescriptions : "has (ON DELETE CASCADE)"

    patients {
        INTEGER id PK "AUTOINCREMENT, never reused"
        TEXT patient_code UK "P-00001, derived from id"
        TEXT name
        INTEGER age_years "nullable"
        INTEGER age_recorded_on "epoch day, nullable"
        TEXT gender "enum name"
        TEXT medical_history
        INTEGER created_at "epoch ms"
        INTEGER updated_at "epoch ms"
    }
    consultations {
        INTEGER id PK
        INTEGER patient_id FK
        INTEGER consultation_date "epoch day"
        TEXT symptoms
        TEXT observations
        TEXT diagnosis
        TEXT test_results
        TEXT advice
        TEXT follow_up
        TEXT outcome "enum name"
        TEXT outcome_notes
        TEXT notes
        INTEGER created_at
        INTEGER updated_at
    }
    prescriptions {
        INTEGER id PK
        INTEGER consultation_id FK
        TEXT medicine_name
        TEXT potency "e.g. 30C, 200C, 1M"
        TEXT dosage
        TEXT frequency
        TEXT duration
        INTEGER sort_order
    }
```

## Tables

| Table | Purpose | Indexes |
|---|---|---|
| `patients` | One row per patient | unique `patient_code` |
| `consultations` | One row per dated visit | `(patient_id, consultation_date)`, `consultation_date` |
| `prescriptions` | Medicines prescribed in a visit, in entry order | `consultation_id`, `medicine_name` |

All text columns are `NOT NULL` (empty string when not filled in). Only `age_years` and
`age_recorded_on` are nullable.

## Design decisions

- **Patient ID.** `id` uses `AUTOINCREMENT`, so IDs are never reused after a deletion. The
  readable code `P-00012` is generated from it inside the insert transaction.
- **Age.** Stored as "age N on date D" instead of a date of birth, which patients often don't
  know exactly. The app shows the current age, computed from those two values.
- **Dates** are stored as epoch days (`INTEGER`), so date-range filters and sorting are integer
  comparisons that use the indexes.
- **Enums** (`gender`, `outcome`) are stored by name. An unknown value read from the database
  falls back to a safe default instead of crashing.
- **Structured outcome.** A fixed outcome scale (resolved / improved / partially improved /
  no change / worsened / not assessed) plus free-text notes, so a future knowledge base can
  filter similar cases by result.
- **Prescriptions are a separate table**, so reports and similar-case retrieval can query by
  medicine and potency.
- **Deletes cascade**: deleting a patient removes their consultations and prescriptions.

## Search

`SearchQueryBuilder` builds parameterised `LIKE` queries. Every word typed must match at least
one of these: patient name, patient ID, medical history (patient search), symptoms,
observations, diagnosis, test results, advice, follow-up, outcome notes, notes, medicine name
or potency (consultation search). User input is only ever passed as a bound argument, and
`%`, `_` and `\` are escaped.

`LIKE` scans are adequate for one practitioner's records (tens of thousands of consultations).
Phase 3 can add an FTS4 index or an embeddings table without changing the screens.

## Migrations

- The schema is exported to `app/schemas/` on every build by the Room Gradle plugin. Commit
  these files.
- Destructive migration is **not** enabled. A missing migration crashes the app rather than
  wiping clinical data.
- To change the schema: bump `ClinicDatabase.VERSION`, add a `Migration(n, n+1)` to
  `Migrations.ALL`, and add a test to `MigrationTest` using
  `MigrationTestHelper.runMigrationsAndValidate`.

## Planned tables (not created yet)

| Phase | Table | Shape |
|---|---|---|
| 2 | `attachments` | `consultation_id` FK, `file_name`, `mime_type`, `stored_path` (app-private storage), `created_at` |
| 3 | `consultation_fts` | FTS4 table over the consultation text columns |
| 3 | `consultation_embeddings` | `consultation_id` FK, `model_version`, `vector` BLOB |
