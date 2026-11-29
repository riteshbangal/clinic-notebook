package com.clinicnotebook

import com.clinicnotebook.data.sample.SampleData
import com.clinicnotebook.domain.model.Ages
import com.clinicnotebook.domain.model.DateRange
import com.clinicnotebook.domain.model.Gender
import com.clinicnotebook.domain.model.PatientCodes
import com.clinicnotebook.domain.model.TreatmentOutcome
import com.clinicnotebook.domain.validation.ConsultationValidator
import com.clinicnotebook.domain.validation.PatientValidator
import com.clinicnotebook.util.Formats
import com.clinicnotebook.util.PickerDates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class DomainRulesTest {

    @Test
    fun patientCodes_arePaddedAndLocaleIndependent() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG")) // locale with non-Latin digits
            assertEquals("P-00012", PatientCodes.format(12))
            assertEquals("P-123456", PatientCodes.format(123_456))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun currentAge_advancesWithTime() {
        val recorded = LocalDate.of(2024, 3, 10)
        assertEquals(40, Ages.currentAge(40, recorded, recorded))
        assertEquals(40, Ages.currentAge(40, recorded, LocalDate.of(2025, 3, 9)))
        assertEquals(41, Ages.currentAge(40, recorded, LocalDate.of(2025, 3, 10)))
        assertEquals(40, Ages.currentAge(40, null, LocalDate.of(2030, 1, 1)))
        assertNull(Ages.currentAge(null, recorded, recorded))
    }

    @Test
    fun dateRange_containsIsInclusiveAndHandlesOpenAndReversedEnds() {
        val jan1 = LocalDate.of(2026, 1, 1)
        val jan31 = LocalDate.of(2026, 1, 31)
        assertTrue(jan1 in DateRange(jan1, jan31))
        assertTrue(jan31 in DateRange(jan31, jan1))
        assertFalse(jan31.plusDays(1) in DateRange(jan1, jan31))
        assertTrue(jan1.minusYears(10) in DateRange(to = jan31))
        assertTrue(DateRange().isEmpty)
    }

    @Test
    fun enums_fallBackToSafeDefaultForUnknownStoredValues() {
        assertEquals(Gender.FEMALE, Gender.fromStorage("FEMALE"))
        assertEquals(Gender.UNSPECIFIED, Gender.fromStorage("SOMETHING_NEW"))
        assertEquals(TreatmentOutcome.NOT_ASSESSED, TreatmentOutcome.fromStorage(null))
    }

    @Test
    fun pickerDates_roundTripWithoutTimezoneShift() {
        val date = LocalDate.of(2026, 11, 29)
        assertEquals(date, PickerDates.fromUtcMillis(PickerDates.toUtcMillis(date)))
    }

    @Test
    fun formats_buildCompactLabels() {
        assertEquals("34 y · Female", Formats.ageAndGender(34, Gender.FEMALE))
        assertEquals("", Formats.ageAndGender(null, Gender.UNSPECIFIED))
        assertEquals("AV", Formats.initials("asha  verma kumari"))
        assertEquals("?", Formats.initials("  "))
        assertEquals("Arnica 30C", Formats.medicineTitle("Arnica", "30C"))
        assertEquals("4 pills · 7 days", Formats.medicineDetails("4 pills", "", "7 days"))
    }

    @Test
    fun sampleData_isValidAndInThePast() {
        val today = LocalDate.of(2026, 6, 15)
        assertTrue(SampleData.patients.size >= 5)
        for (sample in SampleData.patients) {
            val p = sample.patient
            assertTrue(p.name, PatientValidator.validate(p.name, p.ageYears?.toString() ?: "").isValid)
            assertTrue(p.medicalHistory.startsWith("[Fictional sample record]"))
            for (visit in sample.visits) {
                val draft = visit.toDraft(patientId = 1, today = today)
                val result = ConsultationValidator.validate(true, draft.date, today, draft.clinicalText, draft.medicines)
                assertTrue("${p.name} ${draft.date}", result.isValid)
            }
        }
    }
}
