package com.clinicnotebook.ui.patients

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.clinicnotebook.data.db.entity.ConsultationSummary
import com.clinicnotebook.data.db.entity.PatientEntity
import com.clinicnotebook.data.db.query.ConsultationFilter
import com.clinicnotebook.data.repository.ConsultationRepository
import com.clinicnotebook.data.repository.PatientRepository
import com.clinicnotebook.ui.LoadState
import com.clinicnotebook.ui.navigation.Routes
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

class PatientDetailViewModel(
    savedStateHandle: SavedStateHandle,
    private val patients: PatientRepository,
    consultations: ConsultationRepository,
) : ViewModel() {

    val patientId: Long = checkNotNull(savedStateHandle.get<Long>(Routes.ARG_PATIENT_ID)) { "patientId argument missing" }

    val patient: StateFlow<LoadState<PatientEntity>> = patients.observePatient(patientId)
        .map { if (it == null) LoadState.NotFound else LoadState.Loaded(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LoadState.Loading)

    val recentConsultations: StateFlow<List<ConsultationSummary>> = consultations
        .observe(ConsultationFilter(patientId = patientId, limit = RECENT_LIMIT))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val consultationCount: StateFlow<Int> = consultations.observeCountForPatient(patientId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    var deleted by mutableStateOf(false)
        private set

    var errorMessage by mutableStateOf<String?>(null)
        private set

    fun delete() {
        viewModelScope.launch {
            try {
                patients.deletePatient(patientId)
                deleted = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMessage = "Could not delete: ${e.message}"
            }
        }
    }

    fun errorShown() {
        errorMessage = null
    }

    companion object {
        const val RECENT_LIMIT = 20
    }
}
