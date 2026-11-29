package com.clinicnotebook.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Relation
import com.clinicnotebook.domain.model.TreatmentOutcome
import java.time.LocalDate

/** Row shown in consultation lists. Column names match [com.clinicnotebook.data.db.query.ConsultationSql]. */
data class ConsultationSummary(
    @ColumnInfo(name = "id") val id: Long,
    @ColumnInfo(name = "patient_id") val patientId: Long,
    @ColumnInfo(name = "patient_name") val patientName: String,
    @ColumnInfo(name = "patient_code") val patientCode: String,
    @ColumnInfo(name = "consultation_date") val consultationDate: LocalDate,
    @ColumnInfo(name = "symptoms_preview") val symptomsPreview: String,
    @ColumnInfo(name = "diagnosis") val diagnosis: String,
    @ColumnInfo(name = "outcome") val outcome: TreatmentOutcome,
    /** Comma-separated "name potency" list, or null when nothing was prescribed. */
    @ColumnInfo(name = "medicines") val medicines: String?,
)

/** Row shown in patient lists. */
data class PatientListItem(
    @Embedded val patient: PatientEntity,
    @ColumnInfo(name = "consultation_count") val consultationCount: Int,
    @ColumnInfo(name = "last_consultation_date") val lastConsultationDate: LocalDate?,
)

/** A consultation with its prescriptions and patient, for the detail and edit screens. */
data class ConsultationWithDetails(
    @Embedded val consultation: ConsultationEntity,
    @Relation(parentColumn = "id", entityColumn = "consultation_id")
    val prescriptions: List<PrescriptionEntity>,
    @Relation(parentColumn = "patient_id", entityColumn = "id")
    val patient: PatientEntity?,
) {
    val orderedPrescriptions: List<PrescriptionEntity>
        get() = prescriptions.sortedWith(compareBy<PrescriptionEntity> { it.sortOrder }.thenBy { it.id })
}
