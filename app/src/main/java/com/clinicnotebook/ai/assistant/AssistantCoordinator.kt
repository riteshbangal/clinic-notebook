package com.clinicnotebook.ai.assistant

import com.clinicnotebook.data.db.entity.ConsultationWithDetails
import com.clinicnotebook.data.db.entity.PatientEntity
import com.clinicnotebook.data.db.query.ConsultationFilter
import com.clinicnotebook.data.repository.ConsultationRepository
import com.clinicnotebook.data.repository.PatientRepository
import com.clinicnotebook.domain.model.Ages
import com.clinicnotebook.domain.model.ConsultationDraft
import com.clinicnotebook.domain.model.Gender
import com.clinicnotebook.domain.model.PatientInput
import com.clinicnotebook.domain.validation.ConsultationValidator
import com.clinicnotebook.domain.validation.PatientValidator
import com.clinicnotebook.util.Formats
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException

/**
 * Runs the assistant conversation: sends each message to the model, turns the reply into draft
 * cards or record answers, and saves drafts through the normal repositories.
 *
 * The model only proposes; the app looks patients up, checks required fields and writes records.
 * Answers to questions are generated from records the app retrieved, which are shown as sources.
 */
class AssistantCoordinator(
    private val model: AssistantModel,
    private val patients: PatientRepository,
    private val consultations: ConsultationRepository,
    private val clock: Clock = Clock.systemDefaultZone(),
) {
    private val _items = MutableStateFlow<List<ChatItem>>(emptyList())
    val items: StateFlow<List<ChatItem>> = _items.asStateFlow()

    /** Short status while the assistant works ("Searching records…"), or null when idle. */
    private val _busy = MutableStateFlow<String?>(null)
    val busy: StateFlow<String?> = _busy.asStateFlow()

    private val mutex = Mutex()
    private var nextId = 1L

    private sealed interface Target {
        data class Consultation(val date: LocalDate, val fields: ConsultationFields) : Target

        data class Records(val action: AssistantAction.FindRecords, val question: String) : Target
    }

    /** Waiting for the name of a new patient the doctor asked to register. */
    private var awaitingNewPatient: AssistantAction.AddPatient? = null

    /** Waiting for the doctor to say which patient a consultation or question is about. */
    private var awaitingPatientFor: Target? = null

    /** Unresolved patient-choice cards and what to do once a patient is picked. */
    private val pendingChoices = mutableMapOf<Long, Target>()

    private val today: LocalDate get() = LocalDate.now(clock)

    suspend fun submit(text: String) = mutex.withLock {
        val message = text.trim()
        if (message.isEmpty()) return@withLock
        append(ChatItem.User(newId(), message))

        awaitingNewPatient?.let { draft ->
            awaitingNewPatient = null
            if (wordCount(message) <= MAX_NAME_WORDS) {
                showPatientDraft(draft.copy(name = message.take(PatientValidator.MAX_NAME_LENGTH)))
                return@withLock
            }
        }
        awaitingPatientFor?.let { target ->
            awaitingPatientFor = null
            if (wordCount(message) <= MAX_NAME_WORDS) {
                resolvePatientThen(message, target)
                return@withLock
            }
        }

        _busy.value = "Understanding…"
        val raw = try {
            model.decide(message, today)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            say("The AI could not process that (${e.message ?: e.javaClass.simpleName}). Please try again.", isError = true)
            return@withLock
        } finally {
            _busy.value = null
        }

        when (val result = ActionParser.parse(raw, today)) {
            is ParseResult.Failure -> say(
                "Sorry, I didn't understand that. You can say, for example, " +
                    "\"New patient Rina Das, 34, female\" or \"What did I give Asha last time?\"",
            )
            is ParseResult.Success -> handle(result.action, message)
        }
    }

    private suspend fun handle(action: AssistantAction, originalMessage: String) {
        when (action) {
            is AssistantAction.Reply -> say(action.text)
            is AssistantAction.AddPatient -> {
                if (action.name.isBlank()) {
                    awaitingNewPatient = action
                    say("What is the patient's full name?")
                } else {
                    showPatientDraft(action)
                }
            }
            is AssistantAction.AddConsultation -> {
                val target = Target.Consultation(action.date, action.fields)
                when {
                    action.fields.isEmpty ->
                        say("I didn't catch any symptoms, findings or medicines. Please describe the consultation.")
                    action.patientName.isBlank() -> {
                        awaitingPatientFor = target
                        say("Which patient is this consultation for?")
                    }
                    else -> resolvePatientThen(action.patientName, target)
                }
            }
            is AssistantAction.FindRecords -> {
                val target = Target.Records(action, originalMessage)
                if (action.patientName.isBlank()) runSearch(null, target) else resolvePatientThen(action.patientName, target)
            }
        }
    }

    private suspend fun showPatientDraft(action: AssistantAction.AddPatient) {
        val draft = PatientInput(action.name, action.age, action.gender, action.medicalHistory)
        val duplicate = patients.listPatients(action.name, limit = 20)
            .firstOrNull { it.patient.name.equals(action.name.trim(), ignoreCase = true) }
            ?.patient?.toRef()
        append(ChatItem.PatientCard(newId(), draft, duplicate))
    }

    private suspend fun resolvePatientThen(name: String, target: Target) {
        val matches = patients.listPatients(name, limit = 20).map { it.patient.toRef() }
        val exact = matches.filter { it.name.equals(name.trim(), ignoreCase = true) }
        val candidates = if (exact.size == 1) exact else matches
        val canCreate = target is Target.Consultation

        when {
            candidates.size == 1 -> proceed(target, candidates.single())
            candidates.isEmpty() && !canCreate -> say("I couldn't find a patient named \"$name\".")
            else -> {
                val id = newId()
                pendingChoices[id] = target
                val prompt = if (candidates.isEmpty()) {
                    "There is no patient named \"$name\" yet."
                } else {
                    "Which patient did you mean?"
                }
                append(
                    ChatItem.PatientChoice(
                        id = id,
                        prompt = prompt,
                        options = candidates.take(MAX_CHOICES),
                        createName = if (canCreate) name.trim().take(PatientValidator.MAX_NAME_LENGTH) else null,
                    ),
                )
            }
        }
    }

    private suspend fun proceed(target: Target, patient: PatientRef) {
        when (target) {
            is Target.Consultation -> {
                val validation = ConsultationValidator.validate(
                    hasPatient = true,
                    date = target.date,
                    today = today,
                    clinicalText = target.fields.clinicalText,
                    medicines = target.fields.medicines,
                )
                val problem = validation.dateError ?: validation.contentError ?: validation.medicineErrors.values.firstOrNull()
                append(ChatItem.ConsultationCard(newId(), patient, target.date, target.fields, problem))
            }
            is Target.Records -> runSearch(patient, target)
        }
    }

    private suspend fun runSearch(patient: PatientRef?, target: Target.Records) {
        val action = target.action
        _busy.value = "Searching records…"
        val filter = ConsultationFilter(
            text = action.keywords,
            patientId = patient?.id,
            range = action.range,
            limit = MAX_SOURCES,
        )
        var results = try {
            consultations.list(filter)
        } finally {
            _busy.value = null
        }
        if (results.isEmpty() && patient != null && action.keywords.isNotBlank()) {
            // Nothing matched the words; show the patient's latest visits instead.
            results = consultations.list(filter.copy(text = ""))
        }
        if (results.isEmpty()) {
            say(if (patient != null) "No matching records for ${patient.name}." else "No matching records found.")
            return
        }

        val details = results.mapNotNull { consultations.getDetails(it.id) }
        val cardId = newId()
        append(ChatItem.Answer(cardId, text = "", sources = results, streaming = true))
        _busy.value = "Writing answer…"
        try {
            model.answer(target.question, RecordFormatter.format(details)).collect { chunk ->
                updateItem<ChatItem.Answer>(cardId) { it.copy(text = it.text + chunk) }
            }
            updateItem<ChatItem.Answer>(cardId) {
                it.copy(streaming = false, text = it.text.trim().ifEmpty { "Here are the matching records." })
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            updateItem<ChatItem.Answer>(cardId) {
                it.copy(streaming = false, failed = true, text = "I found these records but could not write an answer.")
            }
        } finally {
            _busy.value = null
        }
    }

    suspend fun choosePatient(cardId: Long, patientId: Long) = mutex.withLock {
        val card = findItem<ChatItem.PatientChoice>(cardId) ?: return@withLock
        val patient = card.options.firstOrNull { it.id == patientId } ?: return@withLock
        val target = pendingChoices.remove(cardId) ?: return@withLock
        updateItem<ChatItem.PatientChoice>(cardId) { it.copy(resolved = true) }
        append(ChatItem.User(newId(), "${patient.name} · ${patient.code}"))
        proceed(target, patient)
    }

    suspend fun createPatientFromChoice(cardId: Long) = mutex.withLock {
        val card = findItem<ChatItem.PatientChoice>(cardId) ?: return@withLock
        val name = card.createName ?: return@withLock
        val target = pendingChoices.remove(cardId) ?: return@withLock
        updateItem<ChatItem.PatientChoice>(cardId) { it.copy(resolved = true) }
        val id = patients.createPatient(PatientInput(name, null, Gender.UNSPECIFIED, ""))
        val entity = patients.getPatient(id) ?: return@withLock
        say("Created patient ${entity.name} (${entity.patientCode}). Add age and history later from the Patients tab.")
        proceed(target, entity.toRef())
    }

    suspend fun savePatient(cardId: Long) = mutex.withLock {
        val card = findItem<ChatItem.PatientCard>(cardId) ?: return@withLock
        if (card.status != CardStatus.Pending && card.status !is CardStatus.Failed) return@withLock
        val validation = PatientValidator.validate(card.draft.name, card.draft.ageYears?.toString() ?: "")
        if (!validation.isValid) {
            setStatus(cardId, CardStatus.Failed(validation.nameError ?: validation.ageError ?: "Invalid patient"))
            return@withLock
        }
        setStatus(cardId, CardStatus.Saving)
        try {
            val id = patients.createPatient(card.draft)
            val code = patients.getPatient(id)?.patientCode ?: ""
            setStatus(cardId, CardStatus.Saved(id, "Saved as $code"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            setStatus(cardId, CardStatus.Failed("Could not save: ${e.message}"))
        }
    }

    suspend fun saveConsultation(cardId: Long) = mutex.withLock {
        val card = findItem<ChatItem.ConsultationCard>(cardId) ?: return@withLock
        if (card.status != CardStatus.Pending && card.status !is CardStatus.Failed) return@withLock
        if (card.problem != null) {
            setStatus(cardId, CardStatus.Failed(card.problem))
            return@withLock
        }
        setStatus(cardId, CardStatus.Saving)
        try {
            val id = consultations.save(card.toDraft())
            setStatus(cardId, CardStatus.Saved(id, "Saved to ${card.patient.name}'s record"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            setStatus(cardId, CardStatus.Failed("Could not save: ${e.message}"))
        }
    }

    /** Draft for opening the full patient form; marks the card so it can't also be saved here. */
    fun takePatientDraftForForm(cardId: Long): PatientInput? {
        val card = findItem<ChatItem.PatientCard>(cardId)?.takeIf { it.status == CardStatus.Pending } ?: return null
        setStatus(cardId, CardStatus.OpenedInForm)
        return card.draft
    }

    /** Draft and patient label for opening the consultation form; marks the card as opened. */
    fun takeConsultationDraftForForm(cardId: Long): Pair<ConsultationDraft, String>? {
        val card = findItem<ChatItem.ConsultationCard>(cardId)
            ?.takeIf { it.status == CardStatus.Pending || it.status is CardStatus.Failed } ?: return null
        setStatus(cardId, CardStatus.OpenedInForm)
        return card.toDraft() to "${card.patient.name} · ${card.patient.code}"
    }

    fun dismiss(cardId: Long) {
        setStatus(cardId, CardStatus.Dismissed)
        if (pendingChoices.remove(cardId) != null) {
            updateItem<ChatItem.PatientChoice>(cardId) { it.copy(resolved = true) }
        }
    }

    suspend fun clear() = mutex.withLock {
        _items.value = emptyList()
        pendingChoices.clear()
        awaitingNewPatient = null
        awaitingPatientFor = null
        model.reset()
    }

    /** Adds a note from the app itself (e.g. a transcription problem). */
    fun notice(text: String, isError: Boolean = false) = say(text, isError)

    // --- helpers -------------------------------------------------------------------------------

    private fun ChatItem.ConsultationCard.toDraft() = ConsultationDraft(
        patientId = patient.id,
        date = date,
        symptoms = fields.symptoms,
        observations = fields.observations,
        diagnosis = fields.diagnosis,
        testResults = fields.testResults,
        advice = fields.advice,
        followUp = fields.followUp,
        outcome = fields.outcome,
        outcomeNotes = fields.outcomeNotes,
        notes = fields.notes,
        medicines = fields.medicines,
    )

    private fun PatientEntity.toRef() = PatientRef(
        id = id,
        name = name,
        code = patientCode,
        age = Ages.currentAge(ageYears, ageRecordedOn, today),
        gender = gender,
    )

    private fun say(text: String, isError: Boolean = false) = append(ChatItem.Assistant(newId(), text, isError))

    private fun append(item: ChatItem) = _items.update { it + item }

    private fun newId(): Long = nextId++

    private inline fun <reified T : ChatItem> findItem(id: Long): T? =
        _items.value.firstOrNull { it.id == id } as? T

    private inline fun <reified T : ChatItem> updateItem(id: Long, crossinline transform: (T) -> T) =
        _items.update { list -> list.map { if (it.id == id && it is T) transform(it) else it } }

    private fun setStatus(id: Long, status: CardStatus) = _items.update { list ->
        list.map {
            when {
                it.id != id -> it
                it is ChatItem.PatientCard -> it.copy(status = status)
                it is ChatItem.ConsultationCard -> it.copy(status = status)
                else -> it
            }
        }
    }

    private fun wordCount(text: String) = text.trim().split(Regex("\\s+")).size

    companion object {
        const val MAX_CHOICES = 6
        const val MAX_SOURCES = 6
        private const val MAX_NAME_WORDS = 5
    }
}

/** Compact text of retrieved consultations for the answer prompt. */
object RecordFormatter {
    private const val FIELD_LIMIT = 220

    fun format(details: List<ConsultationWithDetails>): String =
        details.mapIndexed { index, d -> "[${index + 1}] " + formatOne(d) }.joinToString("\n")

    private fun formatOne(d: ConsultationWithDetails): String {
        val c = d.consultation
        val patient = d.patient?.let { "${it.name} (${it.patientCode})" } ?: "Unknown patient"
        val medicines = d.orderedPrescriptions.joinToString("; ") { p ->
            val details = Formats.medicineDetails(p.dosage, p.frequency, p.duration)
            Formats.medicineTitle(p.medicineName, p.potency) + if (details.isEmpty()) "" else " ($details)"
        }
        val parts = listOf(
            "Symptoms" to c.symptoms,
            "Observations" to c.observations,
            "Diagnosis" to c.diagnosis,
            "Medicines" to medicines,
            "Tests" to c.testResults,
            "Advice" to c.advice,
            "Follow-up" to c.followUp,
            "Outcome" to (if (c.outcome.name == "NOT_ASSESSED") "" else c.outcome.label) +
                (if (c.outcomeNotes.isBlank()) "" else " – ${c.outcomeNotes}"),
            "Notes" to c.notes,
        ).filter { it.second.isNotBlank() }
            .joinToString(" · ") { (label, value) -> "$label: ${value.trim().take(FIELD_LIMIT)}" }
        return "${c.consultationDate} · $patient" + if (parts.isEmpty()) "" else " · $parts"
    }
}
