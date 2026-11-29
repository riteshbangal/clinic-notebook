package com.clinicnotebook.data.repository

import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteQuery
import com.clinicnotebook.data.db.dao.ConsultationDao
import com.clinicnotebook.data.db.dao.PatientDao
import com.clinicnotebook.data.db.entity.ConsultationEntity
import com.clinicnotebook.data.db.entity.ConsultationSummary
import com.clinicnotebook.data.db.entity.ConsultationWithDetails
import com.clinicnotebook.data.db.entity.PatientEntity
import com.clinicnotebook.data.db.entity.PatientListItem
import com.clinicnotebook.data.db.entity.PrescriptionEntity
import com.clinicnotebook.data.db.query.ConsultationFilter
import com.clinicnotebook.data.db.query.SearchQueryBuilder
import com.clinicnotebook.data.db.query.SqlQuery
import com.clinicnotebook.domain.model.Ages
import com.clinicnotebook.domain.model.ConsultationDraft
import com.clinicnotebook.domain.model.PatientInput
import com.clinicnotebook.domain.model.RecordNotFoundException
import kotlinx.coroutines.flow.Flow
import java.time.Clock
import java.time.LocalDate

internal fun SqlQuery.toRoomQuery(): SupportSQLiteQuery = SimpleSQLiteQuery(sql, args.toTypedArray())

class PatientRepository(
    private val dao: PatientDao,
    private val clock: Clock = Clock.systemDefaultZone(),
) {
    fun observePatients(query: String, limit: Int = LIST_LIMIT): Flow<List<PatientListItem>> =
        dao.observeList(SearchQueryBuilder.patients(query, limit).toRoomQuery())

    suspend fun listPatients(query: String, limit: Int = LIST_LIMIT): List<PatientListItem> =
        dao.list(SearchQueryBuilder.patients(query, limit).toRoomQuery())

    fun observePatient(id: Long): Flow<PatientEntity?> = dao.observeById(id)

    suspend fun getPatient(id: Long): PatientEntity? = dao.getById(id)

    fun observeCount(): Flow<Int> = dao.observeCount()

    suspend fun count(): Int = dao.count()

    suspend fun createPatient(input: PatientInput): Long {
        val now = clock.millis()
        return dao.insertWithGeneratedCode(
            PatientEntity(
                patientCode = "",
                name = input.name.trim(),
                ageYears = input.ageYears,
                ageRecordedOn = input.ageYears?.let { LocalDate.now(clock) },
                gender = input.gender,
                medicalHistory = input.medicalHistory.trim(),
                createdAt = now,
                updatedAt = now,
            ),
        )
    }

    suspend fun updatePatient(id: Long, input: PatientInput) {
        val existing = dao.getById(id) ?: throw RecordNotFoundException("Patient $id no longer exists")
        val today = LocalDate.now(clock)
        val shownAge = Ages.currentAge(existing.ageYears, existing.ageRecordedOn, today)
        // Keep the original age anchor unless the doctor actually changed the age.
        val (ageYears, recordedOn) = if (input.ageYears == shownAge) {
            existing.ageYears to existing.ageRecordedOn
        } else {
            input.ageYears to input.ageYears?.let { today }
        }
        dao.update(
            existing.copy(
                name = input.name.trim(),
                ageYears = ageYears,
                ageRecordedOn = recordedOn,
                gender = input.gender,
                medicalHistory = input.medicalHistory.trim(),
                updatedAt = clock.millis(),
            ),
        )
    }

    /** Deletes the patient and, through ON DELETE CASCADE, all of their consultations and prescriptions. */
    suspend fun deletePatient(id: Long) {
        dao.deleteById(id)
    }

    companion object {
        const val LIST_LIMIT = 1_000
    }
}

class ConsultationRepository(
    private val dao: ConsultationDao,
    private val clock: Clock = Clock.systemDefaultZone(),
) {
    fun observe(filter: ConsultationFilter): Flow<List<ConsultationSummary>> =
        dao.observeSummaries(SearchQueryBuilder.consultations(filter).toRoomQuery())

    suspend fun list(filter: ConsultationFilter): List<ConsultationSummary> =
        dao.summaries(SearchQueryBuilder.consultations(filter).toRoomQuery())

    fun observeDetails(id: Long): Flow<ConsultationWithDetails?> = dao.observeDetails(id)

    suspend fun getDetails(id: Long): ConsultationWithDetails? = dao.getDetails(id)

    fun observeCount(): Flow<Int> = dao.observeCount()

    fun observeCountSince(date: LocalDate): Flow<Int> = dao.observeCountSince(date)

    fun observeCountForPatient(patientId: Long): Flow<Int> = dao.observeCountForPatient(patientId)

    suspend fun save(draft: ConsultationDraft): Long {
        val now = clock.millis()
        val createdAt = if (draft.id == null) {
            now
        } else {
            dao.getDetails(draft.id)?.consultation?.createdAt
                ?: throw RecordNotFoundException("Consultation ${draft.id} no longer exists")
        }
        val entity = ConsultationEntity(
            id = draft.id ?: 0,
            patientId = draft.patientId,
            consultationDate = draft.date,
            symptoms = draft.symptoms.trim(),
            observations = draft.observations.trim(),
            diagnosis = draft.diagnosis.trim(),
            testResults = draft.testResults.trim(),
            advice = draft.advice.trim(),
            followUp = draft.followUp.trim(),
            outcome = draft.outcome,
            outcomeNotes = draft.outcomeNotes.trim(),
            notes = draft.notes.trim(),
            createdAt = createdAt,
            updatedAt = now,
        )
        val prescriptions = draft.medicines
            .map { it.trimmed() }
            .filter { it.name.isNotEmpty() }
            .map {
                PrescriptionEntity(
                    consultationId = entity.id,
                    medicineName = it.name,
                    potency = it.potency,
                    dosage = it.dosage,
                    frequency = it.frequency,
                    duration = it.duration,
                )
            }
        return dao.saveWithPrescriptions(entity, prescriptions)
    }

    suspend fun delete(id: Long) {
        dao.deleteById(id)
    }
}
