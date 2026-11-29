package com.clinicnotebook.ai.assistant

import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/**
 * Prompts and the JSON schema used with the on-device model. Kept short: on a budget phone every
 * prompt token costs prefill time.
 */
object AssistantPrompts {

    val SYSTEM_INSTRUCTION = """
        You are the assistant inside Clinic Notebook, the offline record book of a homeopathy doctor.
        Turn each message from the doctor into exactly one JSON object with an "action":
        - "add_patient": register a new patient. Fields: patient_name, age (years), gender (female, male, other or unknown), medical_history.
        - "add_consultation": record a visit. Fields: patient_name, date (YYYY-MM-DD, or "today"), symptoms, observations, diagnosis, medicines (list of {name, potency, dose, frequency, duration}), tests, advice, follow_up, outcome (resolved, improved, partially_improved, no_change, worsened or not_assessed), outcome_notes, notes.
        - "find_records": a question about past records. Fields: patient_name, keywords (medicine or symptom words to look for, else empty), date_from, date_to (YYYY-MM-DD or empty), question.
        - "reply": anything else, such as greetings or questions about how to use the app. Field: reply.
        Rules:
        - Use only what the doctor said. Never invent or suggest medicines, doses, diagnoses or dates.
        - Leave a field empty when it was not mentioned.
        - The doctor may write or speak English, Bengali or a mix. Write record fields in English, but copy medicine names and potencies (such as 30C, 200C, 1M) exactly.
        - Write "reply" in the language the doctor used.
    """.trimIndent()

    /** Constrains the model output (LiteRT-LM response format / constrained decoding). */
    val ACTION_SCHEMA = """
        {"type":"object","properties":{
        "action":{"type":"string","enum":["add_patient","add_consultation","find_records","reply"]},
        "patient_name":{"type":"string"},
        "age":{"type":"integer"},
        "gender":{"type":"string","enum":["female","male","other","unknown"]},
        "medical_history":{"type":"string"},
        "date":{"type":"string"},
        "symptoms":{"type":"string"},
        "observations":{"type":"string"},
        "diagnosis":{"type":"string"},
        "medicines":{"type":"array","items":{"type":"object","properties":{
          "name":{"type":"string"},"potency":{"type":"string"},"dose":{"type":"string"},
          "frequency":{"type":"string"},"duration":{"type":"string"}},
          "required":["name"],"additionalProperties":false}},
        "tests":{"type":"string"},
        "advice":{"type":"string"},
        "follow_up":{"type":"string"},
        "outcome":{"type":"string","enum":["resolved","improved","partially_improved","no_change","worsened","not_assessed"]},
        "outcome_notes":{"type":"string"},
        "notes":{"type":"string"},
        "keywords":{"type":"string"},
        "date_from":{"type":"string"},
        "date_to":{"type":"string"},
        "question":{"type":"string"},
        "reply":{"type":"string"}},
        "required":["action"],"additionalProperties":false}
    """.trimIndent().replace("\n", "")

    /** Per-message wrapper so relative dates ("yesterday") can be resolved. */
    fun userTurn(message: String, today: LocalDate): String {
        val weekday = today.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
        return "Today is $today ($weekday).\nDoctor: ${message.trim()}"
    }

    /** Fallback when constrained decoding is unavailable on the device. */
    fun userTurnWithoutSchema(message: String, today: LocalDate): String =
        userTurn(message, today) + "\nRespond with only the JSON object."

    // Built line by line: trimIndent() would run after interpolating the multi-line records.
    fun answerPrompt(question: String, records: String): String = listOf(
        "You answer a homeopathy doctor's question about their own patient records.",
        "Records, newest first:",
        records.trim(),
        "",
        "Question: ${question.trim()}",
        "",
        "Answer in 1 to 4 short sentences using ONLY the records above. Mention dates and refer to records like [1].",
        "If the records do not contain the answer, say that. Do not give medical advice or suggest new medicines.",
        "Reply in the same language as the question.",
    ).joinToString("\n")

    const val TRANSCRIBE_PROMPT =
        "Transcribe this audio word for word. The speaker is a doctor and may mix English and Bengali. " +
            "Write English words in English and Bengali words in Bengali script. Output only the transcription."
}
