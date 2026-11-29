package com.clinicnotebook.domain.model

/**
 * Structured outcome of a consultation. Kept as a small fixed scale (plus free-text outcome notes)
 * so that a future knowledge base can filter similar cases by recorded result.
 *
 * Stored in the database by [name], so constants may be reordered but must never be renamed.
 */
enum class TreatmentOutcome(val label: String) {
    NOT_ASSESSED("Not assessed yet"),
    RESOLVED("Resolved"),
    IMPROVED("Improved"),
    PARTIALLY_IMPROVED("Partially improved"),
    NO_CHANGE("No change"),
    WORSENED("Worsened");

    companion object {
        fun fromStorage(value: String?): TreatmentOutcome =
            entries.firstOrNull { it.name == value } ?: NOT_ASSESSED
    }
}
