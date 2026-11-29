package com.clinicnotebook

import androidx.sqlite.db.SupportSQLiteProgram
import androidx.sqlite.db.SupportSQLiteQuery
import com.clinicnotebook.data.db.dao.ConsultationDao
import com.clinicnotebook.data.db.dao.PatientDao
import com.clinicnotebook.data.db.entity.ConsultationEntity
import com.clinicnotebook.data.db.entity.ConsultationSummary
import com.clinicnotebook.data.db.entity.ConsultationWithDetails
import com.clinicnotebook.data.db.entity.PatientEntity
import com.clinicnotebook.data.db.entity.PatientListItem
import com.clinicnotebook.data.db.entity.PrescriptionEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import java.time.LocalDate

/** Reads the bind arguments of a query built by SearchQueryBuilder, via the public bindTo API. */
private class CapturedArgs(query: SupportSQLiteQuery) : SupportSQLiteProgram {
    val longs = mutableListOf<Long>()
    val strings = mutableListOf<String>()

    init {
        query.bindTo(this)
    }

    /** Distinct search terms, from the "%term%" LIKE patterns. */
    val terms: List<String> get() = strings.distinct().map { it.removePrefix("%").removeSuffix("%").replace("\\", "") }

    override fun bindNull(index: Int) = Unit
    override fun bindLong(index: Int, value: Long) {
        longs += value
    }
    override fun bindDouble(index: Int, value: Double) = Unit
    override fun bindString(index: Int, value: String) {
        strings += value
    }
    override fun bindBlob(index: Int, value: ByteArray) = Unit
    override fun clearBindings() = Unit
    override fun close() = Unit
}

/**
 * In-memory stand-ins for the Room DAOs for JVM tests. Search is approximated in Kotlin (the real
 * SQL is covered by the instrumented ClinicDatabaseTest).
 */
class FakePatientDao : PatientDao() {
    val rows = linkedMapOf<Long, PatientEntity>()
    private var seq = 0L

    override suspend fun insertInternal(patient: PatientEntity): Long {
        seq++
        rows[seq] = patient.copy(id = seq)
        return seq
    }

    override suspend fun updateCode(id: Long, code: String) {
        rows[id] = rows.getValue(id).copy(patientCode = code)
    }

    override suspend fun update(patient: PatientEntity): Int {
        if (patient.id !in rows) return 0
        rows[patient.id] = patient
        return 1
    }

    override suspend fun deleteById(id: Long): Int = if (rows.remove(id) != null) 1 else 0
    override fun observeById(id: Long): Flow<PatientEntity?> = flowOf(rows[id])
    override suspend fun getById(id: Long): PatientEntity? = rows[id]
    override fun observeCount(): Flow<Int> = flowOf(rows.size)
    override suspend fun count(): Int = rows.size
    override fun observeList(query: SupportSQLiteQuery): Flow<List<PatientListItem>> = flowOf(search(query))
    override suspend fun list(query: SupportSQLiteQuery): List<PatientListItem> = search(query)

    private fun search(query: SupportSQLiteQuery): List<PatientListItem> {
        val terms = CapturedArgs(query).terms
        return rows.values
            .filter { p -> terms.all { t -> listOf(p.name, p.patientCode, p.medicalHistory).any { it.contains(t, ignoreCase = true) } } }
            .sortedBy { it.name.lowercase() }
            .map { PatientListItem(it, 0, null) }
    }
}

class FakeConsultationDao(private val patients: FakePatientDao) : ConsultationDao() {
    val rows = linkedMapOf<Long, ConsultationEntity>()
    val prescriptions = mutableListOf<PrescriptionEntity>()
    private var seq = 0L
    private var prescriptionSeq = 0L

    override suspend fun insertConsultation(consultation: ConsultationEntity): Long {
        seq++
        rows[seq] = consultation.copy(id = seq)
        return seq
    }

    override suspend fun updateConsultation(consultation: ConsultationEntity): Int {
        if (consultation.id !in rows) return 0
        rows[consultation.id] = consultation
        return 1
    }

    override suspend fun insertPrescriptions(prescriptions: List<PrescriptionEntity>) {
        prescriptions.forEach {
            prescriptionSeq++
            this.prescriptions += it.copy(id = prescriptionSeq)
        }
    }

    override suspend fun deletePrescriptionsFor(consultationId: Long) {
        prescriptions.removeAll { it.consultationId == consultationId }
    }

    override suspend fun deleteById(id: Long): Int = if (rows.remove(id) != null) 1 else 0

    private fun details(id: Long): ConsultationWithDetails? = rows[id]?.let {
        ConsultationWithDetails(it, prescriptions.filter { p -> p.consultationId == id }, patients.rows[it.patientId])
    }

    override fun observeDetails(id: Long): Flow<ConsultationWithDetails?> = flowOf(details(id))
    override suspend fun getDetails(id: Long): ConsultationWithDetails? = details(id)
    override fun observeSummaries(query: SupportSQLiteQuery): Flow<List<ConsultationSummary>> = flowOf(search(query))
    override suspend fun summaries(query: SupportSQLiteQuery): List<ConsultationSummary> = search(query)
    override fun observeCount(): Flow<Int> = flowOf(rows.size)
    override fun observeCountSince(from: LocalDate): Flow<Int> = flowOf(rows.values.count { !it.consultationDate.isBefore(from) })
    override fun observeCountForPatient(patientId: Long): Flow<Int> = flowOf(rows.values.count { it.patientId == patientId })
    override suspend fun prescriptionCount(): Int = prescriptions.size

    private fun search(query: SupportSQLiteQuery): List<ConsultationSummary> {
        val args = CapturedArgs(query)
        val patientId = if (query.sql.contains("c.patient_id = ?")) args.longs.firstOrNull() else null
        return rows.values
            .filter { patientId == null || it.patientId == patientId }
            .filter { c ->
                val medicines = prescriptions.filter { it.consultationId == c.id }.joinToString(" ") { it.medicineName + " " + it.potency }
                val haystack = listOf(c.symptoms, c.notes, c.diagnosis, medicines, patients.rows[c.patientId]?.name.orEmpty())
                args.terms.all { t -> haystack.any { it.contains(t, ignoreCase = true) } }
            }
            .sortedWith(compareByDescending<ConsultationEntity> { it.consultationDate }.thenByDescending { it.id })
            .map { c ->
                val p = patients.rows.getValue(c.patientId)
                ConsultationSummary(
                    id = c.id,
                    patientId = c.patientId,
                    patientName = p.name,
                    patientCode = p.patientCode,
                    consultationDate = c.consultationDate,
                    symptomsPreview = c.symptoms.take(160),
                    diagnosis = c.diagnosis,
                    outcome = c.outcome,
                    medicines = prescriptions.filter { it.consultationId == c.id }
                        .joinToString(", ") { if (it.potency.isEmpty()) it.medicineName else "${it.medicineName} ${it.potency}" }
                        .ifEmpty { null },
                )
            }
    }
}
