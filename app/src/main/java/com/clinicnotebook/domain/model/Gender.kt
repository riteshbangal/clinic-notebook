package com.clinicnotebook.domain.model

/** Stored in the database by [name], so constants may be reordered but must never be renamed. */
enum class Gender(val label: String) {
    FEMALE("Female"),
    MALE("Male"),
    OTHER("Other"),
    UNSPECIFIED("Not specified");

    companion object {
        fun fromStorage(value: String?): Gender = entries.firstOrNull { it.name == value } ?: UNSPECIFIED
    }
}
