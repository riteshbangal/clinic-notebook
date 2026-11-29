package com.clinicnotebook.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Transaction
import androidx.room.Update
import androidx.sqlite.db.SupportSQLiteQuery
import com.clinicnotebook.data.db.entity.ConsultationEntity
import com.clinicnotebook.data.db.entity.ConsultationSummary
import com.clinicnotebook.data.db.entity.ConsultationWithDetails
import com.clinicnotebook.data.db.entity.PatientEntity
import com.clinicnotebook.data.db.entity.PrescriptionEntity
import com.clinicnotebook.domain.model.RecordNotFoundException
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
abstract class ConsultationDao {

    @Insert
    abstract suspend fun insertConsultation(consultation: ConsultationEntity): Long

    @Update
    abstract suspend fun updateConsultation(consultation: ConsultationEntity): Int

    @Insert
    abstract suspend fun insertPrescriptions(prescriptions: List<PrescriptionEntity>)

    @Query("DELETE FROM prescriptions WHERE consultation_id = :consultationId")
    abstract suspend fun deletePrescriptionsFor(consultationId: Long)

    @Query("DELETE FROM consultations WHERE id = :id")
    abstract suspend fun deleteById(id: Long): Int

    /**
     * Saves a consultation and replaces its prescriptions in one transaction.
     * Returns the consultation ID.
     */
    @Transaction
    open suspend fun saveWithPrescriptions(
        consultation: ConsultationEntity,
        prescriptions: List<PrescriptionEntity>,
    ): Long {
        val id = if (consultation.id == 0L) {
            insertConsultation(consultation)
        } else {
            if (updateConsultation(consultation) == 0) {
                throw RecordNotFoundException("Consultation ${consultation.id} no longer exists")
            }
            consultation.id
        }
        deletePrescriptionsFor(id)
        if (prescriptions.isNotEmpty()) {
            insertPrescriptions(
                prescriptions.mapIndexed { index, item -> item.copy(id = 0, consultationId = id, sortOrder = index) },
            )
        }
        return id
    }

    @Transaction
    @Query("SELECT * FROM consultations WHERE id = :id")
    abstract fun observeDetails(id: Long): Flow<ConsultationWithDetails?>

    @Transaction
    @Query("SELECT * FROM consultations WHERE id = :id")
    abstract suspend fun getDetails(id: Long): ConsultationWithDetails?

    /** Query built by [com.clinicnotebook.data.db.query.SearchQueryBuilder.consultations]. */
    @RawQuery(observedEntities = [ConsultationEntity::class, PatientEntity::class, PrescriptionEntity::class])
    abstract fun observeSummaries(query: SupportSQLiteQuery): Flow<List<ConsultationSummary>>

    @RawQuery
    abstract suspend fun summaries(query: SupportSQLiteQuery): List<ConsultationSummary>

    @Query("SELECT COUNT(*) FROM consultations")
    abstract fun observeCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM consultations WHERE consultation_date >= :from")
    abstract fun observeCountSince(from: LocalDate): Flow<Int>

    @Query("SELECT COUNT(*) FROM consultations WHERE patient_id = :patientId")
    abstract fun observeCountForPatient(patientId: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM prescriptions")
    abstract suspend fun prescriptionCount(): Int
}
