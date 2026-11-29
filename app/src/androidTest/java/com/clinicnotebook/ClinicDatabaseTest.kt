package com.clinicnotebook

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.clinicnotebook.data.db.ClinicDatabase
import com.clinicnotebook.data.db.query.ConsultationFilter
import com.clinicnotebook.data.repository.ConsultationRepository
import com.clinicnotebook.data.repository.PatientRepository
import com.clinicnotebook.data.sample.SampleData
import com.clinicnotebook.data.sample.SampleDataSeeder
import com.clinicnotebook.domain.model.ConsultationDraft
import com.clinicnotebook.domain.model.DateRange
import com.clinicnotebook.domain.model.Gender
import com.clinicnotebook.domain.model.MedicineInput
import com.clinicnotebook.domain.model.PatientInput
import com.clinicnotebook.domain.model.TreatmentOutcome
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Runs the real Room database (in memory) on a device or emulator. */
@RunWith(AndroidJUnit4::class)
class ClinicDatabaseTest {

    private val today = LocalDate.of(2026, 6, 15)
    private val clock = Clock.fixed(Instant.parse("2026-06-15T10:00:00Z"), ZoneOffset.UTC)

    private lateinit var db: ClinicDatabase
    private lateinit var patients: PatientRepository
    private lateinit var consultations: ConsultationRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            ClinicDatabase::class.java,
        ).build()
        patients = PatientRepository(db.patientDao(), clock)
        consultations = ConsultationRepository(db.consultationDao(), clock)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun newPatient(name: String, age: Int? = 40, history: String = ""): Long =
        patients.createPatient(PatientInput(name, age, Gender.FEMALE, history))

    private fun visit(
        patientId: Long,
        daysAgo: Long,
        symptoms: String,
        vararg medicines: MedicineInput,
        notes: String = "",
    ) = ConsultationDraft(
        patientId = patientId,
        date = today.minusDays(daysAgo),
        symptoms = symptoms,
        notes = notes,
        medicines = medicines.toList(),
    )

    @Test
    fun createPatient_assignsSequentialUniqueCodes_andRecordsAgeDate() = runBlocking<Unit> {
        val first = newPatient("Asha Verma")
        val second = newPatient("Rahul Mehta", age = null)

        val a = patients.getPatient(first)!!
        val b = patients.getPatient(second)!!
        assertEquals("P-00001", a.patientCode)
        assertEquals("P-00002", b.patientCode)
        assertEquals(today, a.ageRecordedOn)
        assertNull(b.ageRecordedOn)
    }

    @Test
    fun patientCodes_areNotReusedAfterDeletion() = runBlocking<Unit> {
        val first = newPatient("To delete")
        patients.deletePatient(first)
        val second = newPatient("Next")
        assertEquals("P-00002", patients.getPatient(second)!!.patientCode)
    }

    @Test
    fun updatePatient_keepsCodeAndCreationTime() = runBlocking<Unit> {
        val id = newPatient("Asha", age = 34)
        val before = patients.getPatient(id)!!
        patients.updatePatient(id, PatientInput("Asha Verma", 34, Gender.FEMALE, "Migraine"))
        val after = patients.getPatient(id)!!
        assertEquals(before.patientCode, after.patientCode)
        assertEquals(before.createdAt, after.createdAt)
        assertEquals(before.ageRecordedOn, after.ageRecordedOn)
        assertEquals("Asha Verma", after.name)
        assertEquals("Migraine", after.medicalHistory)
    }

    @Test
    fun deletePatient_cascadesToConsultationsAndPrescriptions() = runBlocking<Unit> {
        val id = newPatient("Asha")
        consultations.save(visit(id, 1, "Headache", MedicineInput("Belladonna", "30C"), MedicineInput("Bryonia", "6C")))
        assertEquals(2, db.consultationDao().prescriptionCount())

        patients.deletePatient(id)

        assertNull(patients.getPatient(id))
        assertTrue(consultations.list(ConsultationFilter()).isEmpty())
        assertEquals(0, db.consultationDao().prescriptionCount())
    }

    @Test
    fun saveConsultation_storesPrescriptionsInOrder_andUpdateReplacesThem() = runBlocking<Unit> {
        val patientId = newPatient("Asha")
        val id = consultations.save(
            visit(patientId, 0, "Headache", MedicineInput("Belladonna", "30C", "4 pills", "TDS", "5 days"), MedicineInput("Arnica", "200C")),
        )

        val saved = consultations.getDetails(id)!!
        assertEquals(listOf("Belladonna", "Arnica"), saved.orderedPrescriptions.map { it.medicineName })
        assertEquals("4 pills", saved.orderedPrescriptions.first().dosage)
        assertEquals("Asha", saved.patient?.name)

        consultations.save(
            visit(patientId, 0, "Headache better", MedicineInput("Sanguinaria", "200C")).copy(
                id = id,
                outcome = TreatmentOutcome.IMPROVED,
            ),
        )
        val updated = consultations.getDetails(id)!!
        assertEquals(listOf("Sanguinaria"), updated.orderedPrescriptions.map { it.medicineName })
        assertEquals(TreatmentOutcome.IMPROVED, updated.consultation.outcome)
        assertEquals(saved.consultation.createdAt, updated.consultation.createdAt)
        assertEquals(1, db.consultationDao().prescriptionCount())
    }

    @Test
    fun history_isChronological_andFiltersByPatientAndDateRange() = runBlocking<Unit> {
        val asha = newPatient("Asha")
        val rahul = newPatient("Rahul")
        val old = consultations.save(visit(asha, 60, "First visit"))
        val mid = consultations.save(visit(asha, 30, "Second visit"))
        val recent = consultations.save(visit(asha, 1, "Third visit"))
        consultations.save(visit(rahul, 10, "Other patient"))

        val newestFirst = consultations.list(ConsultationFilter(patientId = asha))
        assertEquals(listOf(recent, mid, old), newestFirst.map { it.id })

        val oldestFirst = consultations.list(ConsultationFilter(patientId = asha, newestFirst = false))
        assertEquals(listOf(old, mid, recent), oldestFirst.map { it.id })

        val ranged = consultations.list(
            ConsultationFilter(range = DateRange(today.minusDays(40), today.minusDays(5))),
        )
        assertEquals(2, ranged.size)
        assertTrue(ranged.all { it.consultationDate in DateRange(today.minusDays(40), today.minusDays(5)) })
    }

    @Test
    fun search_matchesMedicinesSymptomsAndNames_andRequiresEveryTerm() = runBlocking<Unit> {
        val asha = newPatient("Asha Verma")
        val rahul = newPatient("Rahul Mehta")
        val headache = consultations.save(visit(asha, 5, "Throbbing headache", MedicineInput("Belladonna", "30C")))
        val stomach = consultations.save(visit(rahul, 3, "Burning stomach", MedicineInput("Nux vomica", "30C")))

        suspend fun ids(text: String): List<Long> = consultations.list(ConsultationFilter(text = text)).map { it.id }

        assertEquals(listOf(headache), ids("belladonna"))
        assertEquals(listOf(stomach, headache), ids("30C"))
        assertEquals(listOf(stomach), ids("rahul"))
        assertEquals(listOf(headache), ids("HEADACHE asha"))
        assertTrue(ids("headache rahul").isEmpty())
    }

    @Test
    fun search_treatsWildcardsLiterally() = runBlocking<Unit> {
        val id = newPatient("Asha")
        val match = consultations.save(visit(id, 2, "Pain", notes = "100% better"))
        consultations.save(visit(id, 1, "Pain", notes = "1000 better"))
        assertEquals(listOf(match), consultations.list(ConsultationFilter(text = "100%")).map { it.id })
    }

    @Test
    fun summaries_listMedicinesAndCounts() = runBlocking<Unit> {
        val id = newPatient("Asha")
        consultations.save(visit(id, 1, "Headache", MedicineInput("Belladonna", "30C"), MedicineInput("Bryonia")))

        val summary = consultations.list(ConsultationFilter()).single()
        assertEquals("Belladonna 30C, Bryonia", summary.medicines)
        assertEquals("P-00001", summary.patientCode)

        val listed = patients.listPatients("").single()
        assertEquals(1, listed.consultationCount)
        assertEquals(today.minusDays(1), listed.lastConsultationDate)
        assertEquals(1, consultations.observeCountSince(today.withDayOfMonth(1)).first())
    }

    @Test
    fun patientSearch_matchesNameCodeAndHistory() = runBlocking<Unit> {
        newPatient("Asha Verma", history = "Migraine")
        newPatient("Joseph D'Souza", history = "Type 2 diabetes")

        assertEquals(listOf("Joseph D'Souza"), patients.listPatients("diabetes").map { it.patient.name })
        assertEquals(listOf("Asha Verma"), patients.listPatients("p-00001").map { it.patient.name })
        assertEquals(listOf("Asha Verma", "Joseph D'Souza"), patients.listPatients("").map { it.patient.name })
    }

    @Test
    fun sampleSeeder_onlySeedsAnEmptyNotebook() = runBlocking<Unit> {
        val seeder = SampleDataSeeder(patients, consultations, clock)
        assertTrue(seeder.seedIfEmpty())
        assertEquals(SampleData.patients.size, patients.count())
        val visits = SampleData.patients.sumOf { it.visits.size }
        assertEquals(visits, consultations.list(ConsultationFilter()).size)

        assertFalse(seeder.seedIfEmpty())
        assertEquals(SampleData.patients.size, patients.count())
    }

    @Test
    fun observeDetails_emitsNullAfterDelete() = runBlocking<Unit> {
        val id = consultations.save(visit(newPatient("Asha"), 0, "Cough"))
        assertNotNull(consultations.observeDetails(id).first())
        consultations.delete(id)
        assertNull(consultations.observeDetails(id).first())
    }
}
