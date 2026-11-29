package com.clinicnotebook.data.sample

import com.clinicnotebook.data.repository.ConsultationRepository
import com.clinicnotebook.data.repository.PatientRepository
import java.time.Clock
import java.time.LocalDate

/** Loads [SampleData] into an empty notebook. Refuses to mix sample records with existing ones. */
class SampleDataSeeder(
    private val patients: PatientRepository,
    private val consultations: ConsultationRepository,
    private val clock: Clock = Clock.systemDefaultZone(),
) {
    /** Returns true if sample data was added, false if the notebook already had patients. */
    suspend fun seedIfEmpty(): Boolean {
        if (patients.count() > 0) return false
        val today = LocalDate.now(clock)
        for (sample in SampleData.patients) {
            val patientId = patients.createPatient(sample.patient)
            for (visit in sample.visits) {
                consultations.save(visit.toDraft(patientId, today))
            }
        }
        return true
    }
}
