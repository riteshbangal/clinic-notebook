package com.clinicnotebook.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Transaction
import androidx.room.Update
import androidx.sqlite.db.SupportSQLiteQuery
import com.clinicnotebook.data.db.entity.ConsultationEntity
import com.clinicnotebook.data.db.entity.PatientEntity
import com.clinicnotebook.data.db.entity.PatientListItem
import com.clinicnotebook.domain.model.PatientCodes
import kotlinx.coroutines.flow.Flow
import java.util.UUID

@Dao
abstract class PatientDao {

    @Insert
    abstract suspend fun insertInternal(patient: PatientEntity): Long

    @Query("UPDATE patients SET patient_code = :code WHERE id = :id")
    abstract suspend fun updateCode(id: Long, code: String)

    /**
     * Inserts the patient and assigns its human-readable code from the new row ID, atomically.
     * A random temporary code satisfies the unique index until the real code is known.
     */
    @Transaction
    open suspend fun insertWithGeneratedCode(patient: PatientEntity): Long {
        val id = insertInternal(patient.copy(id = 0, patientCode = "TMP-" + UUID.randomUUID().toString()))
        updateCode(id, PatientCodes.format(id))
        return id
    }

    @Update
    abstract suspend fun update(patient: PatientEntity): Int

    @Query("DELETE FROM patients WHERE id = :id")
    abstract suspend fun deleteById(id: Long): Int

    @Query("SELECT * FROM patients WHERE id = :id")
    abstract fun observeById(id: Long): Flow<PatientEntity?>

    @Query("SELECT * FROM patients WHERE id = :id")
    abstract suspend fun getById(id: Long): PatientEntity?

    @Query("SELECT COUNT(*) FROM patients")
    abstract fun observeCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM patients")
    abstract suspend fun count(): Int

    /** Query built by [com.clinicnotebook.data.db.query.SearchQueryBuilder.patients]. */
    @RawQuery(observedEntities = [PatientEntity::class, ConsultationEntity::class])
    abstract fun observeList(query: SupportSQLiteQuery): Flow<List<PatientListItem>>

    @RawQuery
    abstract suspend fun list(query: SupportSQLiteQuery): List<PatientListItem>
}
