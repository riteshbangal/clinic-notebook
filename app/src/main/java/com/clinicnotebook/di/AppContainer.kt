package com.clinicnotebook.di

import android.content.Context
import com.clinicnotebook.ai.assistant.DraftStore
import com.clinicnotebook.ai.llm.AiEngine
import com.clinicnotebook.ai.model.ModelManager
import com.clinicnotebook.data.db.ClinicDatabase
import com.clinicnotebook.data.repository.ConsultationRepository
import com.clinicnotebook.data.repository.PatientRepository
import com.clinicnotebook.data.sample.SampleDataSeeder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Manual dependency injection: one place that wires the app together, no DI framework needed. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: ClinicDatabase by lazy { ClinicDatabase.build(appContext) }

    val patientRepository: PatientRepository by lazy { PatientRepository(database.patientDao()) }

    val consultationRepository: ConsultationRepository by lazy { ConsultationRepository(database.consultationDao()) }

    val sampleDataSeeder: SampleDataSeeder by lazy { SampleDataSeeder(patientRepository, consultationRepository) }

    // --- AI assistant ---

    /** Lives as long as the process; used for work that must outlive a screen (unloading the model). */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val modelManager: ModelManager by lazy { ModelManager(appContext) }

    /** One model instance for the whole app: it occupies 1.5–2.5 GB while loaded. */
    val aiEngine: AiEngine by lazy { AiEngine(appContext) }

    val draftStore: DraftStore = DraftStore()
}
