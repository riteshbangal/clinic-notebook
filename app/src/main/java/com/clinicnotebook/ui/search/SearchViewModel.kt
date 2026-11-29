package com.clinicnotebook.ui.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.clinicnotebook.data.db.entity.ConsultationSummary
import com.clinicnotebook.data.db.entity.PatientListItem
import com.clinicnotebook.data.db.query.ConsultationFilter
import com.clinicnotebook.data.repository.ConsultationRepository
import com.clinicnotebook.data.repository.PatientRepository
import com.clinicnotebook.domain.model.DateRange
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.LocalDate

data class SearchResults(
    /** True when there is nothing to search for yet (no text and no dates). */
    val idle: Boolean = true,
    val loading: Boolean = false,
    val patients: List<PatientListItem> = emptyList(),
    val consultations: List<ConsultationSummary> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class SearchViewModel(
    private val patients: PatientRepository,
    private val consultations: ConsultationRepository,
) : ViewModel() {

    var queryText by mutableStateOf("")
        private set

    private val query = MutableStateFlow("")
    private val _range = MutableStateFlow(DateRange())
    val range: StateFlow<DateRange> = _range.asStateFlow()

    val results: StateFlow<SearchResults> = combine(
        query.debounce(250).map { it.trim() }.distinctUntilChanged(),
        _range,
    ) { text, range -> text to range }
        .flatMapLatest { (text, range) ->
            when {
                text.isEmpty() && range.isEmpty -> flowOf(SearchResults(idle = true))
                else -> {
                    // Patients have no dates, so they are only listed for plain text searches.
                    val patientFlow = if (text.isNotEmpty() && range.isEmpty) {
                        patients.observePatients(text, limit = PATIENT_LIMIT)
                    } else {
                        flowOf(emptyList<PatientListItem>())
                    }
                    combine(
                        patientFlow,
                        consultations.observe(ConsultationFilter(text = text, range = range, limit = CONSULTATION_LIMIT)),
                    ) { p, c -> SearchResults(idle = false, patients = p, consultations = c) }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchResults())

    fun onQueryChange(value: String) {
        queryText = value
        query.value = value
    }

    fun setFrom(date: LocalDate?) = _range.update { it.copy(from = date) }

    fun setTo(date: LocalDate?) = _range.update { it.copy(to = date) }

    companion object {
        const val PATIENT_LIMIT = 50
        const val CONSULTATION_LIMIT = 200
    }
}
