package com.clinicnotebook.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.clinicnotebook.domain.model.Gender
import com.clinicnotebook.domain.model.TreatmentOutcome
import java.time.LocalDate

/**
 * A patient. [id] uses AUTOINCREMENT, so IDs are never reused after deletion and the derived
 * [patientCode] (e.g. "P-00012") stays unique for the life of the database.
 */
@Entity(
    tableName = "patients",
    indices = [Index(value = ["patient_code"], unique = true)],
)
data class PatientEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id") val id: Long = 0,
    @ColumnInfo(name = "patient_code") val patientCode: String,
    @ColumnInfo(name = "name") val name: String,
    /** Age in years as entered; see [ageRecordedOn]. */
    @ColumnInfo(name = "age_years") val ageYears: Int?,
    /** Date [ageYears] was recorded, so the current age can be derived later. */
    @ColumnInfo(name = "age_recorded_on") val ageRecordedOn: LocalDate?,
    @ColumnInfo(name = "gender") val gender: Gender,
    @ColumnInfo(name = "medical_history") val medicalHistory: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

/** One dated consultation. Deleted automatically when its patient is deleted. */
@Entity(
    tableName = "consultations",
    foreignKeys = [
        ForeignKey(
            entity = PatientEntity::class,
            parentColumns = ["id"],
            childColumns = ["patient_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["patient_id", "consultation_date"]),
        Index(value = ["consultation_date"]),
    ],
)
data class ConsultationEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id") val id: Long = 0,
    @ColumnInfo(name = "patient_id") val patientId: Long,
    @ColumnInfo(name = "consultation_date") val consultationDate: LocalDate,
    @ColumnInfo(name = "symptoms") val symptoms: String = "",
    @ColumnInfo(name = "observations") val observations: String = "",
    @ColumnInfo(name = "diagnosis") val diagnosis: String = "",
    @ColumnInfo(name = "test_results") val testResults: String = "",
    @ColumnInfo(name = "advice") val advice: String = "",
    @ColumnInfo(name = "follow_up") val followUp: String = "",
    @ColumnInfo(name = "outcome") val outcome: TreatmentOutcome = TreatmentOutcome.NOT_ASSESSED,
    @ColumnInfo(name = "outcome_notes") val outcomeNotes: String = "",
    @ColumnInfo(name = "notes") val notes: String = "",
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

/**
 * A medicine prescribed in a consultation. A separate table (rather than a text field) lets future
 * reports and the knowledge base query by medicine and potency.
 */
@Entity(
    tableName = "prescriptions",
    foreignKeys = [
        ForeignKey(
            entity = ConsultationEntity::class,
            parentColumns = ["id"],
            childColumns = ["consultation_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["consultation_id"]),
        Index(value = ["medicine_name"]),
    ],
)
data class PrescriptionEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id") val id: Long = 0,
    @ColumnInfo(name = "consultation_id") val consultationId: Long,
    @ColumnInfo(name = "medicine_name") val medicineName: String,
    @ColumnInfo(name = "potency") val potency: String = "",
    @ColumnInfo(name = "dosage") val dosage: String = "",
    @ColumnInfo(name = "frequency") val frequency: String = "",
    @ColumnInfo(name = "duration") val duration: String = "",
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
)
