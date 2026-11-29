package com.clinicnotebook.di

import android.content.Context
import com.clinicnotebook.data.db.ClinicDatabase
import com.clinicnotebook.data.repository.ConsultationRepository
import com.clinicnotebook.data.repository.PatientRepository
import com.clinicnotebook.data.sample.SampleDataSeeder

/** Manual dependency injection: one place that wires the app together, no DI framework needed. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: ClinicDatabase by lazy { ClinicDatabase.build(appContext) }

    val patientRepository: PatientRepository by lazy { PatientRepository(database.patientDao()) }

    val consultationRepository: ConsultationRepository by lazy { ConsultationRepository(database.consultationDao()) }

    val sampleDataSeeder: SampleDataSeeder by lazy { SampleDataSeeder(patientRepository, consultationRepository) }
}
