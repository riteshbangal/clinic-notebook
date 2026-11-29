package com.clinicnotebook

import com.clinicnotebook.domain.model.MedicineInput
import com.clinicnotebook.domain.validation.ConsultationValidator
import com.clinicnotebook.domain.validation.PatientValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PatientValidatorTest {

    @Test
    fun nameIsRequired() {
        val result = PatientValidator.validate("   ", "")
        assertFalse(result.isValid)
        assertNotNull(result.nameError)
    }

    @Test
    fun ageIsOptional() {
        val result = PatientValidator.validate("Asha", " ")
        assertTrue(result.isValid)
        assertNull(result.age)
    }

    @Test
    fun ageIsParsedAndRangeChecked() {
        assertEquals(34, PatientValidator.validate("Asha", "34").age)
        assertEquals(0, PatientValidator.validate("Baby", "0").age)
        assertNotNull(PatientValidator.validate("Asha", "131").ageError)
        assertNotNull(PatientValidator.validate("Asha", "-1").ageError)
        assertNotNull(PatientValidator.validate("Asha", "abc").ageError)
    }

    @Test
    fun overlongNameIsRejected() {
        assertNotNull(PatientValidator.validate("x".repeat(PatientValidator.MAX_NAME_LENGTH + 1), "").nameError)
    }
}

class ConsultationValidatorTest {
    private val today = LocalDate.of(2026, 6, 15)

    private fun validate(
        hasPatient: Boolean = true,
        date: LocalDate = today,
        text: List<String> = listOf("headache"),
        medicines: List<MedicineInput> = emptyList(),
    ) = ConsultationValidator.validate(hasPatient, date, today, text, medicines)

    @Test
    fun validConsultationPasses() {
        assertTrue(validate().isValid)
    }

    @Test
    fun patientIsRequired() {
        assertNotNull(validate(hasPatient = false).patientError)
    }

    @Test
    fun futureDateIsRejected_todayAndPastAccepted() {
        assertNotNull(validate(date = today.plusDays(1)).dateError)
        assertNull(validate(date = today).dateError)
        assertNull(validate(date = today.minusYears(3)).dateError)
    }

    @Test
    fun emptyConsultationIsRejected() {
        assertNotNull(validate(text = listOf("", "  ")).contentError)
    }

    @Test
    fun medicineAloneIsEnoughContent() {
        val result = validate(text = listOf(""), medicines = listOf(MedicineInput("Arnica montana", "30C")))
        assertTrue(result.isValid)
    }

    @Test
    fun blankMedicineRowsAreIgnored_partialRowsNeedAName() {
        val result = validate(
            medicines = listOf(
                MedicineInput(""),
                MedicineInput("", potency = "30C"),
                MedicineInput("  Nux vomica ", potency = " 200C "),
            ),
        )
        assertEquals(mapOf(1 to "Medicine name is required"), result.medicineErrors)
        assertEquals(listOf(MedicineInput("Nux vomica", potency = "200C")), result.medicines)
        assertFalse(result.isValid)
    }
}
