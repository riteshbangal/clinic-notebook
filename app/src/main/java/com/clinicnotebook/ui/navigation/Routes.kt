package com.clinicnotebook.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.graphics.vector.ImageVector

object Routes {
    const val ARG_PATIENT_ID = "patientId"
    const val ARG_CONSULTATION_ID = "consultationId"

    // Top-level (bottom bar) destinations
    const val DASHBOARD = "dashboard"
    const val PATIENTS = "patients"
    const val HISTORY = "history"
    const val SEARCH = "search"

    // Other destinations. Distinct prefixes avoid any ambiguity between literal and argument segments.
    const val PATIENT_NEW = "patient-new"
    const val PATIENT_EDIT = "patient-edit/{$ARG_PATIENT_ID}"
    const val PATIENT_DETAIL = "patient/{$ARG_PATIENT_ID}"
    const val PATIENT_HISTORY = "patient-history/{$ARG_PATIENT_ID}"
    const val CONSULTATION_FORM = "consultation-form?$ARG_PATIENT_ID={$ARG_PATIENT_ID}&$ARG_CONSULTATION_ID={$ARG_CONSULTATION_ID}"
    const val CONSULTATION_DETAIL = "consultation/{$ARG_CONSULTATION_ID}"

    fun patientEdit(patientId: Long) = "patient-edit/$patientId"
    fun patientDetail(patientId: Long) = "patient/$patientId"
    fun patientHistory(patientId: Long) = "patient-history/$patientId"
    fun newConsultation(patientId: Long? = null) =
        if (patientId == null) "consultation-form" else "consultation-form?$ARG_PATIENT_ID=$patientId"
    fun editConsultation(consultationId: Long) = "consultation-form?$ARG_CONSULTATION_ID=$consultationId"
    fun consultationDetail(consultationId: Long) = "consultation/$consultationId"
}

enum class TopLevelDestination(val route: String, val label: String, val icon: ImageVector) {
    HOME(Routes.DASHBOARD, "Home", Icons.Filled.Home),
    PATIENTS(Routes.PATIENTS, "Patients", Icons.Filled.Person),
    HISTORY(Routes.HISTORY, "History", Icons.Filled.DateRange),
    SEARCH(Routes.SEARCH, "Search", Icons.Filled.Search);

    companion object {
        val routes: Set<String> = entries.map { it.route }.toSet()
    }
}
