package com.clinicnotebook.ui.consultation

import android.os.Parcelable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.clinicnotebook.ai.assistant.DraftStore
import com.clinicnotebook.ai.assistant.FormDraft
import com.clinicnotebook.data.db.entity.ConsultationWithDetails
import com.clinicnotebook.data.db.entity.PatientEntity
import com.clinicnotebook.data.db.entity.PatientListItem
import com.clinicnotebook.data.repository.ConsultationRepository
import com.clinicnotebook.data.repository.PatientRepository
import com.clinicnotebook.domain.model.ConsultationDraft
import com.clinicnotebook.domain.model.MedicineInput
import com.clinicnotebook.domain.model.TreatmentOutcome
import com.clinicnotebook.domain.validation.ConsultationValidation
import com.clinicnotebook.domain.validation.ConsultationValidator
import com.clinicnotebook.ui.navigation.Routes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.parcelize.Parcelize
import java.time.Clock
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException

@Parcelize
data class MedicineRowState(
    /** Stable identity for the row while editing; not stored in the database. */
    val key: Long,
    val name: String = "",
    val potency: String = "",
    val dosage: String = "",
    val frequency: String = "",
    val duration: String = "",
) : Parcelable {
    fun toInput(): MedicineInput = MedicineInput(name, potency, dosage, frequency, duration)
}

@Parcelize
data class ConsultationFormState(
    val patientId: Long? = null,
    val patientLabel: String = "",
    val dateEpochDay: Long,
    val symptoms: String = "",
    val observations: String = "",
    val diagnosis: String = "",
    val testResults: String = "",
    val advice: String = "",
    val followUp: String = "",
    val outcome: TreatmentOutcome = TreatmentOutcome.NOT_ASSESSED,
    val outcomeNotes: String = "",
    val notes: String = "",
    val medicines: List<MedicineRowState> = emptyList(),
    val nextMedicineKey: Long = 0,
) : Parcelable {
    val date: LocalDate get() = LocalDate.ofEpochDay(dateEpochDay)

    val clinicalText: List<String>
        get() = listOf(symptoms, observations, diagnosis, testResults, advice, followUp, outcomeNotes, notes)
}

/**
 * New/edit consultation form. As with the patient form, state is mirrored into [SavedStateHandle]
 * so a long consultation note is not lost if the phone kills the app in the background.
 */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class ConsultationEditViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val patients: PatientRepository,
    private val consultations: ConsultationRepository,
    draftStore: DraftStore? = null,
    private val clock: Clock = Clock.systemDefaultZone(),
) : ViewModel() {

    private val consultationId: Long? = savedStateHandle.get<Long>(Routes.ARG_CONSULTATION_ID)?.takeIf { it > 0 }
    private val presetPatientId: Long? = savedStateHandle.get<Long>(Routes.ARG_PATIENT_ID)?.takeIf { it > 0 }
    val isEditing: Boolean get() = consultationId != null

    private val restoredForm: ConsultationFormState? = savedStateHandle.get<ConsultationFormState>(KEY_FORM)

    /** Draft handed over by the AI assistant ("Edit in form"), used once. */
    private val assistantDraft: ConsultationFormState? = if (restoredForm == null && consultationId == null) {
        savedStateHandle.get<String>(Routes.ARG_DRAFT_KEY)
            ?.let { draftStore?.take(it) as? FormDraft.Consultation }
            ?.let { it.toFormState() }
    } else {
        null
    }

    var form by mutableStateOf(restoredForm ?: assistantDraft ?: blankForm())
        private set

    // An assistant draft compares against a blank form, so leaving it unsaved asks for confirmation.
    private var initialForm: ConsultationFormState =
        savedStateHandle.get<ConsultationFormState>(KEY_INITIAL) ?: if (assistantDraft != null) blankForm() else form

    var loading by mutableStateOf(
        restoredForm == null && assistantDraft == null && (consultationId != null || presetPatientId != null),
    )
        private set
    var notFound by mutableStateOf(false)
        private set
    var saving by mutableStateOf(false)
        private set
    var showErrors by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set

    /** Set after a successful save: (consultation ID, whether it was newly created). */
    var saveResult by mutableStateOf<Pair<Long, Boolean>?>(null)
        private set

    val validation: ConsultationValidation
        get() = ConsultationValidator.validate(
            hasPatient = form.patientId != null,
            date = form.date,
            today = LocalDate.now(clock),
            clinicalText = form.clinicalText,
            medicines = form.medicines.map { it.toInput() },
        )

    val isDirty: Boolean get() = form != initialForm

    // Patient picker
    var pickerQuery by mutableStateOf("")
        private set
    private val pickerQueryFlow = MutableStateFlow("")
    val pickerResults: StateFlow<List<PatientListItem>> = pickerQueryFlow
        .debounce(200)
        .flatMapLatest { patients.observePatients(it, limit = PICKER_LIMIT) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        assistantDraft?.let { draft ->
            setInitial(initialForm) // persist the blank baseline so "unsaved changes" survives process death
            update { draft }
        }
        if (restoredForm == null && assistantDraft == null) {
            val editId = consultationId
            val patientId = presetPatientId
            when {
                editId != null -> viewModelScope.launch {
                    val details = consultations.getDetails(editId)
                    if (details == null) notFound = true else replaceForm(details.toFormState())
                    loading = false
                }
                patientId != null -> viewModelScope.launch {
                    val patient = patients.getPatient(patientId)
                    replaceForm(
                        if (patient == null) form.copy(patientId = null) else form.copy(patientLabel = patientLabel(patient)),
                    )
                    loading = false
                }
            }
        }
    }

    fun update(transform: (ConsultationFormState) -> ConsultationFormState) {
        val updated = transform(form)
        form = updated
        savedStateHandle[KEY_FORM] = updated
    }

    fun updateMedicine(key: Long, transform: (MedicineRowState) -> MedicineRowState) = update { state ->
        state.copy(medicines = state.medicines.map { if (it.key == key) transform(it) else it })
    }

    fun addMedicine() = update { state ->
        state.copy(
            medicines = state.medicines + MedicineRowState(key = state.nextMedicineKey),
            nextMedicineKey = state.nextMedicineKey + 1,
        )
    }

    fun removeMedicine(key: Long) = update { state ->
        state.copy(medicines = state.medicines.filterNot { it.key == key })
    }

    fun onPickerQueryChange(value: String) {
        pickerQuery = value
        pickerQueryFlow.value = value
    }

    fun selectPatient(item: PatientListItem) = update {
        it.copy(patientId = item.patient.id, patientLabel = patientLabel(item.patient))
    }

    fun save() {
        if (saving) return
        val result = validation
        showErrors = true
        val patientId = form.patientId
        if (!result.isValid || patientId == null) return
        saving = true
        errorMessage = null
        val current = form
        viewModelScope.launch {
            try {
                val id = consultations.save(
                    ConsultationDraft(
                        id = consultationId,
                        patientId = patientId,
                        date = current.date,
                        symptoms = current.symptoms,
                        observations = current.observations,
                        diagnosis = current.diagnosis,
                        testResults = current.testResults,
                        advice = current.advice,
                        followUp = current.followUp,
                        outcome = current.outcome,
                        outcomeNotes = current.outcomeNotes,
                        notes = current.notes,
                        medicines = result.medicines,
                    ),
                )
                setInitial(current)
                saveResult = id to (consultationId == null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMessage = "Could not save: ${e.message}"
            } finally {
                saving = false
            }
        }
    }

    fun saveHandled() {
        saveResult = null
    }

    private fun FormDraft.Consultation.toFormState(): ConsultationFormState {
        val rows = draft.medicines.mapIndexed { index, m ->
            MedicineRowState(
                key = index.toLong(),
                name = m.name,
                potency = m.potency,
                dosage = m.dosage,
                frequency = m.frequency,
                duration = m.duration,
            )
        }.ifEmpty { listOf(MedicineRowState(key = 0)) }
        return ConsultationFormState(
            patientId = draft.patientId,
            patientLabel = patientLabel,
            dateEpochDay = draft.date.toEpochDay(),
            symptoms = draft.symptoms,
            observations = draft.observations,
            diagnosis = draft.diagnosis,
            testResults = draft.testResults,
            advice = draft.advice,
            followUp = draft.followUp,
            outcome = draft.outcome,
            outcomeNotes = draft.outcomeNotes,
            notes = draft.notes,
            medicines = rows,
            nextMedicineKey = rows.size.toLong(),
        )
    }

    private fun blankForm(): ConsultationFormState = ConsultationFormState(
        patientId = presetPatientId,
        dateEpochDay = LocalDate.now(clock).toEpochDay(),
        medicines = listOf(MedicineRowState(key = 0)),
        nextMedicineKey = 1,
    )

    private fun replaceForm(value: ConsultationFormState) {
        setInitial(value)
        update { value }
    }

    private fun setInitial(value: ConsultationFormState) {
        initialForm = value
        savedStateHandle[KEY_INITIAL] = value
    }

    private fun patientLabel(patient: PatientEntity) = "${patient.name} · ${patient.patientCode}"

    private fun ConsultationWithDetails.toFormState(): ConsultationFormState {
        val rows = orderedPrescriptions.mapIndexed { index, p ->
            MedicineRowState(
                key = index.toLong(),
                name = p.medicineName,
                potency = p.potency,
                dosage = p.dosage,
                frequency = p.frequency,
                duration = p.duration,
            )
        }.ifEmpty { listOf(MedicineRowState(key = 0)) }
        val c = consultation
        return ConsultationFormState(
            patientId = c.patientId,
            patientLabel = patient?.let { patientLabel(it) } ?: "",
            dateEpochDay = c.consultationDate.toEpochDay(),
            symptoms = c.symptoms,
            observations = c.observations,
            diagnosis = c.diagnosis,
            testResults = c.testResults,
            advice = c.advice,
            followUp = c.followUp,
            outcome = c.outcome,
            outcomeNotes = c.outcomeNotes,
            notes = c.notes,
            medicines = rows,
            nextMedicineKey = rows.size.toLong(),
        )
    }

    private companion object {
        const val KEY_FORM = "consultation_form"
        const val KEY_INITIAL = "consultation_form_initial"
        const val PICKER_LIMIT = 100
    }
}
