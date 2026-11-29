package com.clinicnotebook.ui.patients

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.clinicnotebook.data.db.entity.PatientListItem
import com.clinicnotebook.data.repository.PatientRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class PatientListViewModel(private val patients: PatientRepository) : ViewModel() {

    /** Text field state is Compose state so typing never lags behind the field. */
    var query by mutableStateOf("")
        private set

    private val queryFlow = MutableStateFlow("")

    /** Null while the first result is loading. */
    val items: StateFlow<List<PatientListItem>?> = queryFlow
        .debounce(200)
        .distinctUntilChanged()
        .flatMapLatest { patients.observePatients(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun onQueryChange(value: String) {
        query = value
        queryFlow.value = value
    }

    val limit: Int get() = PatientRepository.LIST_LIMIT
}
