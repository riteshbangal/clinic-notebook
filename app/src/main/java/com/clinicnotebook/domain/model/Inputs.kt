package com.clinicnotebook.domain.model

import java.time.LocalDate

/** Validated data needed to create or update a patient. */
data class PatientInput(
    val name: String,
    val ageYears: Int?,
    val gender: Gender,
    val medicalHistory: String,
)

/** One prescribed medicine as entered by the doctor. */
data class MedicineInput(
    val name: String,
    val potency: String = "",
    val dosage: String = "",
    val frequency: String = "",
    val duration: String = "",
) {
    val isBlank: Boolean
        get() = name.isBlank() && potency.isBlank() && dosage.isBlank() && frequency.isBlank() && duration.isBlank()

    fun trimmed(): MedicineInput = MedicineInput(
        name = name.trim(),
        potency = potency.trim(),
        dosage = dosage.trim(),
        frequency = frequency.trim(),
        duration = duration.trim(),
    )
}

/** Validated data needed to create (id == null) or update a consultation. */
data class ConsultationDraft(
    val id: Long? = null,
    val patientId: Long,
    val date: LocalDate,
    val symptoms: String = "",
    val observations: String = "",
    val diagnosis: String = "",
    val testResults: String = "",
    val advice: String = "",
    val followUp: String = "",
    val outcome: TreatmentOutcome = TreatmentOutcome.NOT_ASSESSED,
    val outcomeNotes: String = "",
    val notes: String = "",
    val medicines: List<MedicineInput> = emptyList(),
) {
    /** All free-text clinical fields, used to check that a consultation is not empty. */
    val clinicalText: List<String>
        get() = listOf(symptoms, observations, diagnosis, testResults, advice, followUp, outcomeNotes, notes)
}
