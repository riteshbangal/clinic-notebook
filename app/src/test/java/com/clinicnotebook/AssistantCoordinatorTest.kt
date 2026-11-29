package com.clinicnotebook

import com.clinicnotebook.ai.assistant.AssistantCoordinator
import com.clinicnotebook.ai.assistant.AssistantModel
import com.clinicnotebook.ai.assistant.CardStatus
import com.clinicnotebook.ai.assistant.ChatItem
import com.clinicnotebook.data.repository.ConsultationRepository
import com.clinicnotebook.data.repository.PatientRepository
import com.clinicnotebook.domain.model.ConsultationDraft
import com.clinicnotebook.domain.model.Gender
import com.clinicnotebook.domain.model.MedicineInput
import com.clinicnotebook.domain.model.PatientInput
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Scripted stand-in for the on-device model. */
private class FakeModel : AssistantModel {
    val decisions = ArrayDeque<String>()
    val decideCalls = mutableListOf<String>()
    var answerChunks = listOf("Belladonna 30C ", "on 2026-11-28 [1].")
    var lastRecords: String? = null
    var failAnswer = false

    override suspend fun decide(message: String, today: LocalDate): String {
        decideCalls += message
        return decisions.removeFirstOrNull() ?: error("No scripted decision for: $message")
    }

    override fun answer(question: String, records: String): Flow<String> = flow {
        lastRecords = records
        if (failAnswer) throw IllegalStateException("model crashed")
        answerChunks.forEach { emit(it) }
    }

    override suspend fun reset() = Unit
}

class AssistantCoordinatorTest {
    private val clock = Clock.fixed(Instant.parse("2026-11-29T10:00:00Z"), ZoneOffset.UTC)
    private val today = LocalDate.of(2026, 11, 29)

    private lateinit var model: FakeModel
    private lateinit var patientDao: FakePatientDao
    private lateinit var consultationDao: FakeConsultationDao
    private lateinit var patients: PatientRepository
    private lateinit var consultations: ConsultationRepository
    private lateinit var coordinator: AssistantCoordinator

    @Before
    fun setUp() {
        model = FakeModel()
        patientDao = FakePatientDao()
        consultationDao = FakeConsultationDao(patientDao)
        patients = PatientRepository(patientDao, clock)
        consultations = ConsultationRepository(consultationDao, clock)
        coordinator = AssistantCoordinator(model, patients, consultations, clock)
    }

    private val items get() = coordinator.items.value
    private inline fun <reified T : ChatItem> last(): T = items.filterIsInstance<T>().last()

    @Test
    fun addPatient_showsDraftCard_andSavesOnlyWhenAsked() = runBlocking<Unit> {
        model.decisions += """{"action":"add_patient","patient_name":"Rina Das","age":34,"gender":"female","medical_history":"Asthma"}"""
        coordinator.submit("New patient Rina Das, 34, female, asthma")

        val card = last<ChatItem.PatientCard>()
        assertEquals(PatientInput("Rina Das", 34, Gender.FEMALE, "Asthma"), card.draft)
        assertEquals(0, patientDao.rows.size) // nothing written yet

        coordinator.savePatient(card.id)
        val saved = last<ChatItem.PatientCard>().status as CardStatus.Saved
        assertEquals("Saved as P-00001", saved.label)
        assertEquals("Rina Das", patientDao.rows.getValue(saved.recordId).name)

        coordinator.savePatient(card.id) // second tap does nothing
        assertEquals(1, patientDao.rows.size)
    }

    @Test
    fun addPatient_withoutName_asksForIt_withoutCallingTheModelAgain() = runBlocking<Unit> {
        model.decisions += """{"action":"add_patient","age":60}"""
        coordinator.submit("Add a new patient, 60 years old")
        assertEquals("What is the patient's full name?", last<ChatItem.Assistant>().text)

        coordinator.submit("Joseph D'Souza")
        assertEquals(1, model.decideCalls.size)
        assertEquals(PatientInput("Joseph D'Souza", 60, Gender.UNSPECIFIED, ""), last<ChatItem.PatientCard>().draft)
    }

    @Test
    fun duplicateNameIsFlagged() = runBlocking<Unit> {
        patients.createPatient(PatientInput("Asha Verma", 34, Gender.FEMALE, ""))
        model.decisions += """{"action":"add_patient","patient_name":"asha verma"}"""
        coordinator.submit("new patient asha verma")
        assertEquals("P-00001", last<ChatItem.PatientCard>().possibleDuplicate?.code)
    }

    @Test
    fun addConsultation_forKnownPatient_buildsCard_andSaves() = runBlocking<Unit> {
        patients.createPatient(PatientInput("Asha Verma", 34, Gender.FEMALE, ""))
        model.decisions += """{"action":"add_consultation","patient_name":"Asha Verma","date":"today",
            "symptoms":"Headache 3 days, worse in sun","medicines":[{"name":"Belladonna","potency":"30C",
            "dose":"4 pills","frequency":"three times a day","duration":"5 days"}]}"""
        coordinator.submit("Asha Verma came today with headache, gave Belladonna 30C")

        val card = last<ChatItem.ConsultationCard>()
        assertEquals("P-00001", card.patient.code)
        assertEquals(today, card.date)
        assertNull(card.problem)

        coordinator.saveConsultation(card.id)
        val status = last<ChatItem.ConsultationCard>().status as CardStatus.Saved
        val details = consultationDao.getDetails(status.recordId)!!
        assertEquals("Headache 3 days, worse in sun", details.consultation.symptoms)
        assertEquals(listOf("Belladonna"), details.orderedPrescriptions.map { it.medicineName })
        assertEquals("4 pills", details.orderedPrescriptions.single().dosage)
    }

    @Test
    fun addConsultation_withAmbiguousName_asksWhichPatient() = runBlocking<Unit> {
        patients.createPatient(PatientInput("Asha Verma", 34, Gender.FEMALE, ""))
        val second = patients.createPatient(PatientInput("Asha Roy", 50, Gender.FEMALE, ""))
        model.decisions += """{"action":"add_consultation","patient_name":"Asha","symptoms":"Cough"}"""
        coordinator.submit("Asha has a cough")

        val choice = last<ChatItem.PatientChoice>()
        assertEquals(setOf("Asha Verma", "Asha Roy"), choice.options.map { it.name }.toSet())
        coordinator.choosePatient(choice.id, second)

        assertTrue(last<ChatItem.PatientChoice>().resolved)
        assertEquals("Asha Roy", last<ChatItem.ConsultationCard>().patient.name)
    }

    @Test
    fun addConsultation_forUnknownPatient_offersToCreateThem() = runBlocking<Unit> {
        model.decisions += """{"action":"add_consultation","patient_name":"Mita Sen","symptoms":"Fever"}"""
        coordinator.submit("Mita Sen has fever")

        val choice = last<ChatItem.PatientChoice>()
        assertTrue(choice.options.isEmpty())
        assertEquals("Mita Sen", choice.createName)

        coordinator.createPatientFromChoice(choice.id)
        assertEquals("Mita Sen", patientDao.rows.values.single().name)
        assertEquals("Mita Sen", last<ChatItem.ConsultationCard>().patient.name)
    }

    @Test
    fun addConsultation_withoutPatient_asksWhoItIsFor() = runBlocking<Unit> {
        patients.createPatient(PatientInput("Rahul Mehta", 45, Gender.MALE, ""))
        model.decisions += """{"action":"add_consultation","symptoms":"Acidity","medicines":[{"name":"Nux vomica","potency":"30C"}]}"""
        coordinator.submit("Acidity after meals, gave Nux vomica 30C")
        assertEquals("Which patient is this consultation for?", last<ChatItem.Assistant>().text)

        coordinator.submit("Rahul")
        assertEquals("Rahul Mehta", last<ChatItem.ConsultationCard>().patient.name)
        assertEquals(1, model.decideCalls.size)
    }

    @Test
    fun emptyConsultationIsNotTurnedIntoACard() = runBlocking<Unit> {
        model.decisions += """{"action":"add_consultation","patient_name":"Asha"}"""
        coordinator.submit("consultation for Asha")
        assertTrue(items.none { it is ChatItem.ConsultationCard })
    }

    @Test
    fun question_retrievesRecords_andAnswersFromThem() = runBlocking<Unit> {
        val asha = patients.createPatient(PatientInput("Asha Verma", 34, Gender.FEMALE, ""))
        consultations.save(
            ConsultationDraft(
                patientId = asha,
                date = LocalDate.of(2026, 11, 28),
                symptoms = "Headache",
                medicines = listOf(MedicineInput("Belladonna", "30C", "4 pills", "TDS", "5 days")),
            ),
        )
        model.decisions += """{"action":"find_records","patient_name":"Asha","keywords":"","question":"What did I give Asha last time?"}"""
        coordinator.submit("What did I give Asha last time?")

        val answer = last<ChatItem.Answer>()
        assertEquals("Belladonna 30C on 2026-11-28 [1].", answer.text)
        assertEquals(false, answer.streaming)
        assertEquals("Asha Verma", answer.sources.single().patientName)
        val records = model.lastRecords!!
        assertTrue(records, records.contains("[1] 2026-11-28 · Asha Verma (P-00001)"))
        assertTrue(records, records.contains("Belladonna 30C (4 pills · TDS · 5 days)"))
        assertNull(coordinator.busy.value)
    }

    @Test
    fun question_withUnmatchedKeywords_fallsBackToPatientsLatestVisits() = runBlocking<Unit> {
        val asha = patients.createPatient(PatientInput("Asha Verma", 34, Gender.FEMALE, ""))
        consultations.save(ConsultationDraft(patientId = asha, date = today, symptoms = "Headache"))
        model.decisions += """{"action":"find_records","patient_name":"Asha Verma","keywords":"arnica","question":"Did Asha get Arnica?"}"""
        coordinator.submit("Did Asha get Arnica?")
        assertEquals(1, last<ChatItem.Answer>().sources.size)
    }

    @Test
    fun question_aboutUnknownPatient_saysSo() = runBlocking<Unit> {
        model.decisions += """{"action":"find_records","patient_name":"Nobody","question":"?"}"""
        coordinator.submit("What did I give Nobody?")
        assertEquals("I couldn't find a patient named \"Nobody\".", last<ChatItem.Assistant>().text)
    }

    @Test
    fun answerFailure_keepsTheSources() = runBlocking<Unit> {
        val asha = patients.createPatient(PatientInput("Asha Verma", 34, Gender.FEMALE, ""))
        consultations.save(ConsultationDraft(patientId = asha, date = today, symptoms = "Headache"))
        model.failAnswer = true
        model.decisions += """{"action":"find_records","patient_name":"Asha Verma","question":"?"}"""
        coordinator.submit("Asha's last visit?")
        val answer = last<ChatItem.Answer>()
        assertTrue(answer.failed)
        assertEquals(1, answer.sources.size)
    }

    @Test
    fun unparsableModelOutput_givesAFriendlyMessage() = runBlocking<Unit> {
        model.decisions += "I think you should..."
        coordinator.submit("hello?")
        assertTrue(last<ChatItem.Assistant>().text.startsWith("Sorry, I didn't understand"))
    }

    @Test
    fun editInForm_handsOverDraftOnce() = runBlocking<Unit> {
        model.decisions += """{"action":"add_patient","patient_name":"Rina Das"}"""
        coordinator.submit("new patient Rina Das")
        val card = last<ChatItem.PatientCard>()

        assertNotNull(coordinator.takePatientDraftForForm(card.id))
        assertEquals(CardStatus.OpenedInForm, last<ChatItem.PatientCard>().status)
        assertNull(coordinator.takePatientDraftForForm(card.id))
        coordinator.savePatient(card.id) // can't also be saved from the chat
        assertEquals(0, patientDao.rows.size)
    }
}
