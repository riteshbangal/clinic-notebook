package com.clinicnotebook.domain.validation

import com.clinicnotebook.domain.model.Ages
import com.clinicnotebook.domain.model.MedicineInput
import java.time.LocalDate

data class PatientValidation(
    val nameError: String? = null,
    val ageError: String? = null,
    /** Parsed age when [ageError] is null; null also means "age not entered". */
    val age: Int? = null,
) {
    val isValid: Boolean get() = nameError == null && ageError == null
}

object PatientValidator {
    const val MAX_NAME_LENGTH = 120

    fun validate(name: String, ageText: String): PatientValidation {
        val trimmedName = name.trim()
        val nameError = when {
            trimmedName.isEmpty() -> "Name is required"
            trimmedName.length > MAX_NAME_LENGTH -> "Name is too long (maximum $MAX_NAME_LENGTH characters)"
            else -> null
        }

        val trimmedAge = ageText.trim()
        if (trimmedAge.isEmpty()) return PatientValidation(nameError = nameError)

        val parsed = trimmedAge.toIntOrNull()
        return if (parsed == null || parsed < 0 || parsed > Ages.MAX_AGE) {
            PatientValidation(nameError = nameError, ageError = "Enter an age between 0 and ${Ages.MAX_AGE}")
        } else {
            PatientValidation(nameError = nameError, age = parsed)
        }
    }
}

data class ConsultationValidation(
    val patientError: String? = null,
    val dateError: String? = null,
    val contentError: String? = null,
    /** Errors keyed by the index of the medicine row as shown in the form. */
    val medicineErrors: Map<Int, String> = emptyMap(),
    /** Non-blank, trimmed medicine rows ready to save. */
    val medicines: List<MedicineInput> = emptyList(),
) {
    val isValid: Boolean
        get() = patientError == null && dateError == null && contentError == null && medicineErrors.isEmpty()
}

object ConsultationValidator {

    fun validate(
        hasPatient: Boolean,
        date: LocalDate,
        today: LocalDate,
        clinicalText: List<String>,
        medicines: List<MedicineInput>,
    ): ConsultationValidation {
        val medicineErrors = buildMap {
            medicines.forEachIndexed { index, medicine ->
                if (!medicine.isBlank && medicine.name.isBlank()) put(index, "Medicine name is required")
            }
        }
        val cleanedMedicines = medicines.map { it.trimmed() }.filter { it.name.isNotEmpty() }
        val isEmpty = clinicalText.all { it.isBlank() } && cleanedMedicines.isEmpty()

        return ConsultationValidation(
            patientError = if (hasPatient) null else "Select a patient",
            dateError = if (date.isAfter(today)) "Consultation date cannot be in the future" else null,
            contentError = if (isEmpty) "Enter symptoms, observations or at least one medicine" else null,
            medicineErrors = medicineErrors,
            medicines = cleanedMedicines,
        )
    }
}
