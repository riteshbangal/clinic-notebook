package com.clinicnotebook.ui.patients

import android.os.Parcelable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.clinicnotebook.ai.assistant.DraftStore
import com.clinicnotebook.ai.assistant.FormDraft
import com.clinicnotebook.data.repository.PatientRepository
import com.clinicnotebook.domain.model.Ages
import com.clinicnotebook.domain.model.Gender
import com.clinicnotebook.domain.model.PatientInput
import com.clinicnotebook.domain.validation.PatientValidation
import com.clinicnotebook.domain.validation.PatientValidator
import com.clinicnotebook.ui.navigation.Routes
import kotlinx.coroutines.launch
import kotlinx.parcelize.Parcelize
import java.time.Clock
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException

@Parcelize
data class PatientFormState(
    val name: String = "",
    val age: String = "",
    val gender: Gender = Gender.UNSPECIFIED,
    val medicalHistory: String = "",
) : Parcelable

/**
 * Form state lives in Compose state (so typing stays responsive) and is mirrored into
 * [SavedStateHandle], so a half-filled form survives the app being killed in the background.
 */
class PatientEditViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val patients: PatientRepository,
    draftStore: DraftStore? = null,
    private val clock: Clock = Clock.systemDefaultZone(),
) : ViewModel() {

    val patientId: Long? = savedStateHandle.get<Long>(Routes.ARG_PATIENT_ID)?.takeIf { it > 0 }
    val isEditing: Boolean get() = patientId != null

    private val restoredForm: PatientFormState? = savedStateHandle.get<PatientFormState>(KEY_FORM)

    /** Draft handed over by the AI assistant ("Edit in form"), used once. */
    private val assistantDraft: PatientFormState? = if (restoredForm == null && patientId == null) {
        savedStateHandle.get<String>(Routes.ARG_DRAFT_KEY)
            ?.let { draftStore?.take(it) as? FormDraft.Patient }
            ?.input
            ?.let { PatientFormState(it.name, it.ageYears?.toString() ?: "", it.gender, it.medicalHistory) }
    } else {
        null
    }

    var form by mutableStateOf(restoredForm ?: assistantDraft ?: PatientFormState())
        private set

    private var initialForm: PatientFormState = savedStateHandle.get<PatientFormState>(KEY_INITIAL) ?: PatientFormState()

    var loading by mutableStateOf(patientId != null && restoredForm == null)
        private set
    var notFound by mutableStateOf(false)
        private set
    var saving by mutableStateOf(false)
        private set
    var showErrors by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set
    var savedPatientId by mutableStateOf<Long?>(null)
        private set

    val validation: PatientValidation get() = PatientValidator.validate(form.name, form.age)
    val isDirty: Boolean get() = form != initialForm

    init {
        // Keep an assistant draft across process death; it stays "dirty" until saved.
        assistantDraft?.let { draft -> updateForm { draft } }
        val id = patientId
        if (id != null && restoredForm == null) {
            viewModelScope.launch {
                val patient = patients.getPatient(id)
                if (patient == null) {
                    notFound = true
                } else {
                    val age = Ages.currentAge(patient.ageYears, patient.ageRecordedOn, LocalDate.now(clock))
                    val loaded = PatientFormState(
                        name = patient.name,
                        age = age?.toString() ?: "",
                        gender = patient.gender,
                        medicalHistory = patient.medicalHistory,
                    )
                    setInitial(loaded)
                    updateForm { loaded }
                }
                loading = false
            }
        }
    }

    fun updateForm(transform: (PatientFormState) -> PatientFormState) {
        val updated = transform(form)
        form = updated
        savedStateHandle[KEY_FORM] = updated
    }

    fun save() {
        if (saving) return
        val result = validation
        showErrors = true
        if (!result.isValid) return
        saving = true
        errorMessage = null
        viewModelScope.launch {
            try {
                val input = PatientInput(
                    name = form.name,
                    ageYears = result.age,
                    gender = form.gender,
                    medicalHistory = form.medicalHistory,
                )
                val id = patientId
                val savedId = if (id == null) {
                    patients.createPatient(input)
                } else {
                    patients.updatePatient(id, input)
                    id
                }
                setInitial(form)
                savedPatientId = savedId
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMessage = "Could not save: ${e.message}"
            } finally {
                saving = false
            }
        }
    }

    fun savedHandled() {
        savedPatientId = null
    }

    private fun setInitial(value: PatientFormState) {
        initialForm = value
        savedStateHandle[KEY_INITIAL] = value
    }

    private companion object {
        const val KEY_FORM = "patient_form"
        const val KEY_INITIAL = "patient_form_initial"
    }
}
