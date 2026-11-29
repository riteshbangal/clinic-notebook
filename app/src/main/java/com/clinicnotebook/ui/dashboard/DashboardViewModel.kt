package com.clinicnotebook.ui.dashboard

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.clinicnotebook.data.db.entity.ConsultationSummary
import com.clinicnotebook.data.db.query.ConsultationFilter
import com.clinicnotebook.data.repository.ConsultationRepository
import com.clinicnotebook.data.repository.PatientRepository
import com.clinicnotebook.data.sample.SampleDataSeeder
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException

data class DashboardUiState(
    val loading: Boolean = true,
    val patientCount: Int = 0,
    val consultationCount: Int = 0,
    val consultationsThisMonth: Int = 0,
    val recent: List<ConsultationSummary> = emptyList(),
) {
    val isEmpty: Boolean get() = !loading && patientCount == 0
}

class DashboardViewModel(
    patients: PatientRepository,
    consultations: ConsultationRepository,
    private val seeder: SampleDataSeeder,
    clock: Clock = Clock.systemDefaultZone(),
) : ViewModel() {

    private val monthStart: LocalDate = LocalDate.now(clock).withDayOfMonth(1)

    val uiState: StateFlow<DashboardUiState> = combine(
        patients.observeCount(),
        consultations.observeCount(),
        consultations.observeCountSince(monthStart),
        consultations.observe(ConsultationFilter(limit = RECENT_LIMIT)),
    ) { patientCount, consultationCount, thisMonth, recent ->
        DashboardUiState(
            loading = false,
            patientCount = patientCount,
            consultationCount = consultationCount,
            consultationsThisMonth = thisMonth,
            recent = recent,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardUiState())

    var message by mutableStateOf<String?>(null)
        private set

    var seeding by mutableStateOf(false)
        private set

    fun loadSampleData() {
        if (seeding) return
        seeding = true
        viewModelScope.launch {
            try {
                message = if (seeder.seedIfEmpty()) {
                    "Fictional sample records added"
                } else {
                    "Sample data can only be added to an empty notebook"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "Could not add sample data: ${e.message}"
            } finally {
                seeding = false
            }
        }
    }

    fun messageShown() {
        message = null
    }

    companion object {
        const val RECENT_LIMIT = 5
    }
}
