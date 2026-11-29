package com.clinicnotebook.ui.history

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.clinicnotebook.data.db.entity.ConsultationSummary
import com.clinicnotebook.data.db.entity.PatientEntity
import com.clinicnotebook.data.db.query.ConsultationFilter
import com.clinicnotebook.data.repository.ConsultationRepository
import com.clinicnotebook.data.repository.PatientRepository
import com.clinicnotebook.ui.navigation.Routes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.LocalDate

/** Chronological consultation list: all patients (History tab) or one patient (patient history). */
@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel(
    savedStateHandle: SavedStateHandle,
    patients: PatientRepository,
    consultations: ConsultationRepository,
) : ViewModel() {

    val patientId: Long? = savedStateHandle.get<Long>(Routes.ARG_PATIENT_ID)?.takeIf { it > 0 }

    private val _filter = MutableStateFlow(ConsultationFilter(patientId = patientId, limit = LIMIT))
    val filter: StateFlow<ConsultationFilter> = _filter.asStateFlow()

    val patient: StateFlow<PatientEntity?> = (patientId?.let { patients.observePatient(it) } ?: flowOf(null))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Null while loading. */
    val items: StateFlow<List<ConsultationSummary>?> = _filter
        .flatMapLatest { consultations.observe(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setFrom(date: LocalDate?) = _filter.update { it.copy(range = it.range.copy(from = date)) }

    fun setTo(date: LocalDate?) = _filter.update { it.copy(range = it.range.copy(to = date)) }

    fun toggleOrder() = _filter.update { it.copy(newestFirst = !it.newestFirst) }

    companion object {
        const val LIMIT = 500
    }
}
