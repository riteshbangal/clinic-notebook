package com.clinicnotebook.ui.consultation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.clinicnotebook.data.db.entity.ConsultationWithDetails
import com.clinicnotebook.data.repository.ConsultationRepository
import com.clinicnotebook.ui.LoadState
import com.clinicnotebook.ui.navigation.Routes
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

class ConsultationDetailViewModel(
    savedStateHandle: SavedStateHandle,
    private val consultations: ConsultationRepository,
) : ViewModel() {

    val consultationId: Long =
        checkNotNull(savedStateHandle.get<Long>(Routes.ARG_CONSULTATION_ID)) { "consultationId argument missing" }

    val state: StateFlow<LoadState<ConsultationWithDetails>> = consultations.observeDetails(consultationId)
        .map { if (it == null) LoadState.NotFound else LoadState.Loaded(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LoadState.Loading)

    var deleted by mutableStateOf(false)
        private set

    var errorMessage by mutableStateOf<String?>(null)
        private set

    fun delete() {
        viewModelScope.launch {
            try {
                consultations.delete(consultationId)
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
}
