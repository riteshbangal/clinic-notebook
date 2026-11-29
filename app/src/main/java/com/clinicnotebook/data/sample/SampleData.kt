package com.clinicnotebook.data.sample

import com.clinicnotebook.domain.model.ConsultationDraft
import com.clinicnotebook.domain.model.Gender
import com.clinicnotebook.domain.model.MedicineInput
import com.clinicnotebook.domain.model.PatientInput
import com.clinicnotebook.domain.model.TreatmentOutcome
import java.time.LocalDate

/**
 * FICTIONAL records for testing and demonstration only. Names, histories and prescriptions are
 * invented and must not be read as clinical guidance.
 */
data class SamplePatient(val patient: PatientInput, val visits: List<SampleVisit>)

data class SampleVisit(
    val daysAgo: Long,
    val symptoms: String,
    val observations: String = "",
    val diagnosis: String = "",
    val medicines: List<MedicineInput> = emptyList(),
    val testResults: String = "",
    val advice: String = "",
    val followUp: String = "",
    val outcome: TreatmentOutcome = TreatmentOutcome.NOT_ASSESSED,
    val outcomeNotes: String = "",
    val notes: String = "",
) {
    fun toDraft(patientId: Long, today: LocalDate): ConsultationDraft = ConsultationDraft(
        patientId = patientId,
        date = today.minusDays(daysAgo),
        symptoms = symptoms,
        observations = observations,
        diagnosis = diagnosis,
        testResults = testResults,
        advice = advice,
        followUp = followUp,
        outcome = outcome,
        outcomeNotes = outcomeNotes,
        notes = notes,
        medicines = medicines,
    )
}

object SampleData {
    private const val MARKER = "[Fictional sample record] "

    val patients: List<SamplePatient> = listOf(
        SamplePatient(
            PatientInput("Asha Verma", 34, Gender.FEMALE, MARKER + "Migraine since 2019. No known drug allergies."),
            listOf(
                SampleVisit(
                    daysAgo = 75,
                    symptoms = "Right-sided throbbing headache 3 times a week, worse from sun and noise, better lying in a dark room. Nausea during attacks.",
                    observations = "Flushed face during attack. Irritable. Sleep disturbed.",
                    diagnosis = "Migraine without aura",
                    medicines = listOf(MedicineInput("Belladonna", "30C", "4 pills", "3 times a day", "5 days")),
                    advice = "Keep a headache diary. Regular meals. Reduce screen time in the evening.",
                ),
                SampleVisit(
                    daysAgo = 45,
                    symptoms = "Headaches reduced to once a week, less intense.",
                    observations = "Calmer. Sleeping better.",
                    medicines = listOf(MedicineInput("Sanguinaria canadensis", "200C", "1 dose", "Once", "Single dose")),
                    followUp = "Frequency down from 3 per week to 1 per week since last visit.",
                    outcome = TreatmentOutcome.IMPROVED,
                    outcomeNotes = "Headache diary confirms fewer attacks.",
                ),
                SampleVisit(
                    daysAgo = 8,
                    symptoms = "One mild headache in the last month after a missed meal.",
                    followUp = "Diary shows 1 episode in 4 weeks.",
                    outcome = TreatmentOutcome.IMPROVED,
                    advice = "Continue diary. Review in 6 weeks or earlier if attacks increase.",
                ),
            ),
        ),
        SamplePatient(
            PatientInput("Rahul Mehta", 45, Gender.MALE, MARKER + "Desk job, irregular meals, 6-8 cups of tea a day."),
            listOf(
                SampleVisit(
                    daysAgo = 60,
                    symptoms = "Burning in the stomach and sour belching after meals, worse in the morning. Constipation with ineffectual urging.",
                    observations = "Chilly, impatient. Tongue coated at the back.",
                    diagnosis = "Gastritis / dyspepsia",
                    medicines = listOf(MedicineInput("Nux vomica", "30C", "4 pills", "Twice a day", "7 days")),
                    testResults = "Upper GI endoscopy (2025): mild antral gastritis. H. pylori negative.",
                    advice = "Reduce tea to 2 cups a day. Dinner at least 2 hours before bed.",
                ),
                SampleVisit(
                    daysAgo = 30,
                    symptoms = "Burning much less. Bowels more regular.",
                    followUp = "Tea reduced to 3 cups a day.",
                    outcome = TreatmentOutcome.PARTIALLY_IMPROVED,
                    medicines = listOf(MedicineInput("Nux vomica", "200C", "1 dose", "Once a week", "3 weeks")),
                ),
            ),
        ),
        SamplePatient(
            PatientInput("Priya Nair", 8, Gender.FEMALE, MARKER + "Recurrent tonsillitis, 4 episodes last winter. Fully vaccinated."),
            listOf(
                SampleVisit(
                    daysAgo = 20,
                    symptoms = "Sore throat and fever 101°F since yesterday. Wants company, weepy. No thirst.",
                    observations = "Tonsils enlarged and red, no pus. Mother present during consultation.",
                    diagnosis = "Acute tonsillitis",
                    medicines = listOf(MedicineInput("Pulsatilla", "30C", "3 pills", "3 times a day", "3 days")),
                    advice = "Warm fluids. Rest. Return immediately if breathing difficulty or fever above 103°F.",
                ),
                SampleVisit(
                    daysAgo = 15,
                    symptoms = "Fever settled on day 2. Throat comfortable.",
                    followUp = "Eating normally, back to school.",
                    outcome = TreatmentOutcome.RESOLVED,
                ),
            ),
        ),
        SamplePatient(
            PatientInput("Joseph D'Souza", 62, Gender.MALE, MARKER + "Type 2 diabetes on metformin (managed by physician). Hypertension."),
            listOf(
                SampleVisit(
                    daysAgo = 90,
                    symptoms = "Pain in both knees, worse on first movement after rest and in damp weather, better with continued gentle movement.",
                    observations = "Crepitus both knees. Restless at night.",
                    diagnosis = "Osteoarthritis of knees",
                    medicines = listOf(
                        MedicineInput("Rhus toxicodendron", "30C", "4 pills", "Twice a day", "14 days"),
                        MedicineInput("Calcarea carbonica", "200C", "1 dose", "Once a week", "4 weeks"),
                    ),
                    testResults = "X-ray both knees: grade 2 osteoarthritis. HbA1c 7.1% (from physician).",
                    advice = "Quadriceps exercises daily. Avoid squatting. Continue diabetes medication as prescribed by physician.",
                ),
                SampleVisit(
                    daysAgo = 50,
                    symptoms = "Morning stiffness shorter. Can walk 20 minutes.",
                    followUp = "Walking distance improved from 10 to 20 minutes.",
                    outcome = TreatmentOutcome.IMPROVED,
                ),
                SampleVisit(
                    daysAgo = 3,
                    symptoms = "Knees stable. Mild pain only after long standing.",
                    outcome = TreatmentOutcome.IMPROVED,
                    notes = "Review in 2 months.",
                ),
            ),
        ),
        SamplePatient(
            PatientInput("Fatima Shaikh", 29, Gender.FEMALE, MARKER + "Hand eczema since starting work as a baker in 2024."),
            listOf(
                SampleVisit(
                    daysAgo = 40,
                    symptoms = "Dry, cracked skin on both palms with sticky honey-like discharge, itching worse at night.",
                    observations = "Fissures on fingertips. No signs of infection.",
                    diagnosis = "Contact dermatitis / hand eczema",
                    medicines = listOf(MedicineInput("Graphites", "30C", "4 pills", "Once a day", "10 days")),
                    advice = "Cotton-lined gloves at work. Fragrance-free moisturiser after every wash.",
                ),
                SampleVisit(
                    daysAgo = 12,
                    symptoms = "Discharge stopped. Cracks healing; still dry.",
                    outcome = TreatmentOutcome.PARTIALLY_IMPROVED,
                    outcomeNotes = "Gloves only used half the time.",
                ),
            ),
        ),
        SamplePatient(
            PatientInput("Sanjay Patel", 51, Gender.MALE, MARKER + "Business owner. No chronic illness reported."),
            listOf(
                SampleVisit(
                    daysAgo = 25,
                    symptoms = "Difficulty falling asleep, mind full of business worries. Wakes at 2 am anxious and restless.",
                    observations = "Anxious, fastidious. Feels cold easily.",
                    diagnosis = "Insomnia with anxiety",
                    medicines = listOf(MedicineInput("Arsenicum album", "30C", "4 pills", "At bedtime", "7 days")),
                    advice = "No screens after 10 pm. Fixed wake-up time. Short evening walk.",
                ),
                SampleVisit(
                    daysAgo = 5,
                    symptoms = "Sleep unchanged. Still waking at night with racing thoughts.",
                    followUp = "No improvement after one week.",
                    outcome = TreatmentOutcome.NO_CHANGE,
                    medicines = listOf(MedicineInput("Coffea cruda", "30C", "4 pills", "At bedtime", "7 days")),
                    notes = "Case re-taken; prescription changed.",
                ),
            ),
        ),
    )
}
