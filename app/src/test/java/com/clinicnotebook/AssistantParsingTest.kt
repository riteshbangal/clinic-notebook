package com.clinicnotebook

import com.clinicnotebook.ai.assistant.ActionParser
import com.clinicnotebook.ai.assistant.AssistantAction
import com.clinicnotebook.ai.assistant.AssistantPrompts
import com.clinicnotebook.ai.assistant.MiniJson
import com.clinicnotebook.ai.assistant.ParseResult
import com.clinicnotebook.ai.audio.WavEncoder
import com.clinicnotebook.ai.model.ModelSpec
import com.clinicnotebook.domain.model.Gender
import com.clinicnotebook.domain.model.MedicineInput
import com.clinicnotebook.domain.model.TreatmentOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.LocalDate

class MiniJsonTest {

    @Test
    fun parsesNestedValuesEscapesAndUnicode() {
        val value = MiniJson.parse("""{"a":[1,2.5,-3e2],"b":{"c":true,"d":null},"s":"x\"y\\z\nআ"}""")
        val map = value as Map<*, *>
        assertEquals(listOf(1.0, 2.5, -300.0), map["a"])
        assertEquals(mapOf("c" to true, "d" to null), map["b"])
        assertEquals("x\"y\\z\nআ", map["s"])
    }

    @Test
    fun findsObjectInsideFencesAndProse() {
        val text = "Sure! Here it is:\n```json\n{\"action\":\"reply\",\"reply\":\"Hi {there}\"}\n```"
        assertEquals(mapOf("action" to "reply", "reply" to "Hi {there}"), MiniJson.parseFirstObject(text))
    }

    @Test
    fun returnsNullWithoutValidObject() {
        assertNull(MiniJson.parseFirstObject("no json here"))
        assertNull(MiniJson.parseFirstObject("{\"broken\": tru"))
    }

    @Test(expected = MiniJson.ParseException::class)
    fun rejectsTrailingGarbage() {
        MiniJson.parse("{} x")
    }
}

class ActionParserTest {
    private val today = LocalDate.of(2026, 11, 29)

    private fun parse(json: String): AssistantAction =
        (ActionParser.parse(json, today) as ParseResult.Success).action

    @Test
    fun parsesPatient() {
        val action = parse("""{"action":"add_patient","patient_name":" Rina Das ","age":34,"gender":"Female","medical_history":"Asthma"}""")
        assertEquals(AssistantAction.AddPatient("Rina Das", 34, Gender.FEMALE, "Asthma"), action)
    }

    @Test
    fun ageAcceptsStringsAndRejectsNonsense() {
        assertEquals(34, (parse("""{"action":"add_patient","patient_name":"A","age":"34 years"}""") as AssistantAction.AddPatient).age)
        assertNull((parse("""{"action":"add_patient","patient_name":"A","age":400}""") as AssistantAction.AddPatient).age)
        assertEquals(Gender.UNSPECIFIED, (parse("""{"action":"add_patient","patient_name":"A","gender":"x"}""") as AssistantAction.AddPatient).gender)
    }

    @Test
    fun parsesConsultationWithMedicines() {
        val action = parse(
            """{"action":"add_consultation","patient_name":"Asha Verma","date":"2026-11-28",
            "symptoms":"Headache","medicines":[{"name":"Belladonna","potency":"30C","dose":"4 pills",
            "frequency":"3 times a day","duration":"5 days"},{"name":""},{"potency":"200C"}],
            "outcome":"improved"}""",
        ) as AssistantAction.AddConsultation
        assertEquals("Asha Verma", action.patientName)
        assertEquals(LocalDate.of(2026, 11, 28), action.date)
        assertEquals("Headache", action.fields.symptoms)
        assertEquals(TreatmentOutcome.IMPROVED, action.fields.outcome)
        assertEquals(listOf(MedicineInput("Belladonna", "30C", "4 pills", "3 times a day", "5 days")), action.fields.medicines)
    }

    @Test
    fun consultationDateDefaultsToTodayAndIsNeverInTheFuture() {
        fun dateOf(raw: String) = (parse("""{"action":"add_consultation","patient_name":"A","symptoms":"x","date":"$raw"}""") as AssistantAction.AddConsultation).date
        assertEquals(today, dateOf(""))
        assertEquals(today, dateOf("tomorrow-ish"))
        assertEquals(today, dateOf("2027-01-01"))
        assertEquals(today.minusDays(1), dateOf("yesterday"))
    }

    @Test
    fun parsesRecordSearch() {
        val action = parse("""{"action":"find_records","patient_name":"Rahul","keywords":"nux","date_from":"2026-01-01","date_to":"","question":"What did I give?"}""")
            as AssistantAction.FindRecords
        assertEquals("Rahul", action.patientName)
        assertEquals("nux", action.keywords)
        assertEquals(LocalDate.of(2026, 1, 1), action.range.from)
        assertNull(action.range.to)
    }

    @Test
    fun emptyReplyFallsBackToHelp_andUnknownActionFails() {
        assertEquals(AssistantAction.Reply(ActionParser.HELP_TEXT), parse("""{"action":"reply","reply":""}"""))
        assertTrue(ActionParser.parse("""{"action":"delete_everything"}""", today) is ParseResult.Failure)
        assertTrue(ActionParser.parse("not json", today) is ParseResult.Failure)
    }

    @Test
    fun longTextIsTruncated() {
        val long = "x".repeat(5_000)
        val action = parse("""{"action":"add_consultation","patient_name":"A","symptoms":"$long"}""") as AssistantAction.AddConsultation
        assertEquals(ActionParser.MAX_TEXT, action.fields.symptoms.length)
    }
}

class AssistantPromptsTest {

    @Test
    fun actionSchemaIsValidJsonAndRequiresAction() {
        val schema = MiniJson.parse(AssistantPrompts.ACTION_SCHEMA) as Map<*, *>
        assertEquals(listOf("action"), schema["required"])
        val properties = schema["properties"] as Map<*, *>
        assertTrue(properties.keys.containsAll(listOf("patient_name", "medicines", "keywords", "reply")))
    }

    @Test
    fun answerPromptHasNoStrayIndentation() {
        val prompt = AssistantPrompts.answerPrompt("When?", "[1] line one\n[2] line two")
        assertFalse(prompt.lines().any { it.startsWith(" ") })
        assertTrue(prompt.contains("[2] line two"))
    }

    @Test
    fun userTurnIncludesTodayForRelativeDates() {
        assertTrue(AssistantPrompts.userTurn("hi", LocalDate.of(2026, 11, 29)).startsWith("Today is 2026-11-29 (Sunday)."))
    }

    @Test
    fun modelUrlIsPinnedToACommit() {
        val spec = ModelSpec.GEMMA_4_E2B
        assertTrue(spec.downloadUrl.contains("/resolve/${spec.commit}/"))
        assertEquals("2.6 GB", spec.sizeLabel)
    }
}

class WavEncoderTest {

    @Test
    fun writesStandardPcmHeader() {
        val pcm = ByteArray(32_000) // one second of 16 kHz mono 16-bit audio
        val wav = WavEncoder.wrap(pcm)
        val header = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals(36 + pcm.size, header.getInt(4))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
        assertEquals(1.toShort(), header.getShort(20)) // PCM
        assertEquals(1.toShort(), header.getShort(22)) // mono
        assertEquals(16_000, header.getInt(24))
        assertEquals(32_000, header.getInt(28)) // byte rate
        assertEquals(16.toShort(), header.getShort(34))
        assertEquals("data", String(wav, 36, 4, Charsets.US_ASCII))
        assertEquals(pcm.size, header.getInt(40))
        assertEquals(44 + pcm.size, wav.size)
        assertEquals(1_000L, WavEncoder.durationMillis(pcm.size))
    }
}
