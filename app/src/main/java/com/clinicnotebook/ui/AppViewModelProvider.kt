package com.clinicnotebook.ui

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.clinicnotebook.ClinicNotebookApplication
import com.clinicnotebook.ai.DeviceInfo
import com.clinicnotebook.di.AppContainer
import com.clinicnotebook.ui.assistant.AssistantViewModel
import com.clinicnotebook.ui.consultation.ConsultationDetailViewModel
import com.clinicnotebook.ui.consultation.ConsultationEditViewModel
import com.clinicnotebook.ui.dashboard.DashboardViewModel
import com.clinicnotebook.ui.history.HistoryViewModel
import com.clinicnotebook.ui.patients.PatientDetailViewModel
import com.clinicnotebook.ui.patients.PatientEditViewModel
import com.clinicnotebook.ui.patients.PatientListViewModel
import com.clinicnotebook.ui.search.SearchViewModel

/** Creates every ViewModel with its dependencies from [AppContainer]. */
object AppViewModelProvider {
    val Factory: ViewModelProvider.Factory = viewModelFactory {
        initializer {
            DashboardViewModel(
                container().patientRepository,
                container().consultationRepository,
                container().sampleDataSeeder,
            )
        }
        initializer { PatientListViewModel(container().patientRepository) }
        initializer {
            PatientDetailViewModel(
                createSavedStateHandle(),
                container().patientRepository,
                container().consultationRepository,
            )
        }
        initializer {
            PatientEditViewModel(createSavedStateHandle(), container().patientRepository, container().draftStore)
        }
        initializer {
            ConsultationEditViewModel(
                createSavedStateHandle(),
                container().patientRepository,
                container().consultationRepository,
                container().draftStore,
            )
        }
        initializer { ConsultationDetailViewModel(createSavedStateHandle(), container().consultationRepository) }
        initializer {
            HistoryViewModel(
                createSavedStateHandle(),
                container().patientRepository,
                container().consultationRepository,
            )
        }
        initializer { SearchViewModel(container().patientRepository, container().consultationRepository) }
        initializer {
            val deps = container()
            AssistantViewModel(
                patients = deps.patientRepository,
                consultations = deps.consultationRepository,
                modelManager = deps.modelManager,
                aiEngine = deps.aiEngine,
                draftStore = deps.draftStore,
                appScope = deps.appScope,
                ramGb = DeviceInfo.advertisedRamGb(application()),
            )
        }
    }
}

private fun CreationExtras.application(): ClinicNotebookApplication =
    this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as ClinicNotebookApplication

private fun CreationExtras.container(): AppContainer = application().container
