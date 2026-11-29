package com.clinicnotebook.ai.assistant

import com.clinicnotebook.domain.model.ConsultationDraft
import com.clinicnotebook.domain.model.PatientInput
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** A draft the assistant hands to a normal form screen ("Edit in form"). */
sealed interface FormDraft {
    data class Patient(val input: PatientInput) : FormDraft

    data class Consultation(val draft: ConsultationDraft, val patientLabel: String) : FormDraft
}

/**
 * Passes drafts to form screens by key (navigation arguments can't carry objects). Each draft is
 * taken once; the form then keeps it in its own saved state.
 */
class DraftStore {
    private val drafts = ConcurrentHashMap<String, FormDraft>()

    fun put(draft: FormDraft): String {
        val key = UUID.randomUUID().toString()
        drafts[key] = draft
        return key
    }

    fun take(key: String): FormDraft? = drafts.remove(key)
}
