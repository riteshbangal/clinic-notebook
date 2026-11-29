package com.clinicnotebook.ai.assistant

import com.clinicnotebook.domain.model.Ages
import com.clinicnotebook.domain.model.DateRange
import com.clinicnotebook.domain.model.Gender
import com.clinicnotebook.domain.model.MedicineInput
import com.clinicnotebook.domain.model.TreatmentOutcome
import java.time.LocalDate
import java.time.format.DateTimeParseException

/** What the doctor asked for, as understood from one message. */
sealed interface AssistantAction {

    data class AddPatient(
        val name: String,
        val age: Int?,
        val gender: Gender,
        val medicalHistory: String,
    ) : AssistantAction

    data class AddConsultation(
        val patientName: String,
        val date: LocalDate,
        val fields: ConsultationFields,
    ) : AssistantAction

    data class FindRecords(
        val patientName: String,
        val keywords: String,
        val range: DateRange,
        val question: String,
    ) : AssistantAction

    data class Reply(val text: String) : AssistantAction
}

data class ConsultationFields(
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
    val clinicalText: List<String>
        get() = listOf(symptoms, observations, diagnosis, testResults, advice, followUp, outcomeNotes, notes)

    val isEmpty: Boolean get() = clinicalText.all { it.isBlank() } && medicines.isEmpty()
}

sealed interface ParseResult {
    data class Success(val action: AssistantAction) : ParseResult

    data class Failure(val reason: String) : ParseResult
}

/**
 * Turns the model's JSON into an [AssistantAction], defensively: unknown values fall back to safe
 * defaults, dates are validated (no future consultation dates), and text is length-limited.
 */
object ActionParser {
    const val MAX_TEXT = 2_000
    const val MAX_MEDICINES = 15

    fun parse(raw: String, today: LocalDate): ParseResult {
        val json = MiniJson.parseFirstObject(raw) ?: return ParseResult.Failure("The model did not return JSON")
        val action = (json["action"] as? String)?.trim()?.lowercase()

        return when (action) {
            "add_patient" -> ParseResult.Success(
                AssistantAction.AddPatient(
                    name = text(json, "patient_name", 120),
                    age = age(json["age"]),
                    gender = gender(json["gender"]),
                    medicalHistory = text(json, "medical_history"),
                ),
            )
            "add_consultation" -> ParseResult.Success(
                AssistantAction.AddConsultation(
                    patientName = text(json, "patient_name", 120),
                    date = consultationDate(json["date"], today),
                    fields = ConsultationFields(
                        symptoms = text(json, "symptoms"),
                        observations = text(json, "observations"),
                        diagnosis = text(json, "diagnosis"),
                        testResults = text(json, "tests"),
                        advice = text(json, "advice"),
                        followUp = text(json, "follow_up"),
                        outcome = outcome(json["outcome"]),
                        outcomeNotes = text(json, "outcome_notes"),
                        notes = text(json, "notes"),
                        medicines = medicines(json["medicines"]),
                    ),
                ),
            )
            "find_records" -> ParseResult.Success(
                AssistantAction.FindRecords(
                    patientName = text(json, "patient_name", 120),
                    keywords = keywords(json["keywords"]),
                    range = DateRange(from = date(json["date_from"], today), to = date(json["date_to"], today)),
                    question = text(json, "question"),
                ),
            )
            "reply" -> ParseResult.Success(AssistantAction.Reply(text(json, "reply").ifBlank { HELP_TEXT }))
            else -> ParseResult.Failure("Unknown action: $action")
        }
    }

    const val HELP_TEXT =
        "I can register a patient, record a consultation, or look up past records. " +
            "For example: \"Asha Verma came today with headache, gave Belladonna 30C 4 pills three times a day.\""

    private fun text(json: Map<String, Any?>, key: String, max: Int = MAX_TEXT): String =
        when (val value = json[key]) {
            is String -> value
            is Number -> value.toString()
            is List<*> -> value.filterIsInstance<String>().joinToString(", ")
            else -> ""
        }.trim().take(max)

    internal fun age(value: Any?): Int? {
        val number = when (value) {
            is Number -> value.toDouble()
            is String -> value.trim().takeWhile { it.isDigit() }.toDoubleOrNull()
            else -> null
        } ?: return null
        val age = number.toInt()
        return age.takeIf { it in 0..Ages.MAX_AGE }
    }

    internal fun gender(value: Any?): Gender = when ((value as? String)?.trim()?.lowercase()) {
        "female", "f", "woman", "girl" -> Gender.FEMALE
        "male", "m", "man", "boy" -> Gender.MALE
        "other" -> Gender.OTHER
        else -> Gender.UNSPECIFIED
    }

    internal fun outcome(value: Any?): TreatmentOutcome =
        when ((value as? String)?.trim()?.lowercase()?.replace(' ', '_')) {
            "resolved", "cured" -> TreatmentOutcome.RESOLVED
            "improved", "better" -> TreatmentOutcome.IMPROVED
            "partially_improved", "partial", "partly_improved" -> TreatmentOutcome.PARTIALLY_IMPROVED
            "no_change", "same", "unchanged" -> TreatmentOutcome.NO_CHANGE
            "worsened", "worse" -> TreatmentOutcome.WORSENED
            else -> TreatmentOutcome.NOT_ASSESSED
        }

    /** Parses YYYY-MM-DD, "today" or "yesterday"; anything else is null. */
    internal fun date(value: Any?, today: LocalDate): LocalDate? {
        val s = (value as? String)?.trim()?.lowercase().orEmpty()
        return when {
            s.isEmpty() -> null
            s == "today" -> today
            s == "yesterday" -> today.minusDays(1)
            else -> try {
                LocalDate.parse(s.take(10))
            } catch (e: DateTimeParseException) {
                null
            }
        }
    }

    /** Consultation dates default to today and are never in the future. */
    internal fun consultationDate(value: Any?, today: LocalDate): LocalDate {
        val parsed = date(value, today) ?: return today
        return if (parsed.isAfter(today) || parsed.isBefore(today.minusYears(50))) today else parsed
    }

    private fun keywords(value: Any?): String = when (value) {
        is String -> value
        is List<*> -> value.filterIsInstance<String>().joinToString(" ")
        else -> ""
    }.trim().take(200)

    private fun medicines(value: Any?): List<MedicineInput> {
        val list = value as? List<*> ?: return emptyList()
        return list.mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            fun field(key: String) = (m[key] as? String)?.trim()?.take(100).orEmpty()
            val name = field("name")
            if (name.isEmpty()) null else MedicineInput(
                name = name,
                potency = field("potency"),
                dosage = field("dose").ifEmpty { field("dosage") },
                frequency = field("frequency"),
                duration = field("duration"),
            )
        }.take(MAX_MEDICINES)
    }
}
