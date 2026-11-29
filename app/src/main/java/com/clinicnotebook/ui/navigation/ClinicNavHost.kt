package com.clinicnotebook.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.clinicnotebook.ui.assistant.AssistantScreen
import com.clinicnotebook.ui.consultation.ConsultationDetailScreen
import com.clinicnotebook.ui.consultation.ConsultationEditScreen
import com.clinicnotebook.ui.dashboard.DashboardScreen
import com.clinicnotebook.ui.history.HistoryScreen
import com.clinicnotebook.ui.patients.PatientDetailScreen
import com.clinicnotebook.ui.patients.PatientEditScreen
import com.clinicnotebook.ui.patients.PatientListScreen
import com.clinicnotebook.ui.search.SearchScreen

/** Switches bottom-bar tabs while keeping each tab's own back stack and scroll state. */
fun NavHostController.navigateToTopLevel(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
fun ClinicNavHost(navController: NavHostController, modifier: Modifier = Modifier) {
    // Everything is declared inside the builder so the graph only depends on navController and is
    // not rebuilt when the parent recomposes.
    NavHost(navController = navController, startDestination = Routes.DASHBOARD, modifier = modifier) {
        val patientIdArg = navArgument(Routes.ARG_PATIENT_ID) { type = NavType.LongType }
        val consultationIdArg = navArgument(Routes.ARG_CONSULTATION_ID) { type = NavType.LongType }
        val openConsultation: (Long) -> Unit = { id -> navController.navigate(Routes.consultationDetail(id)) }
        val openPatient: (Long) -> Unit = { id -> navController.navigate(Routes.patientDetail(id)) }
        val goBack: () -> Unit = { navController.navigateUp() }
        val draftKeyArg = navArgument(Routes.ARG_DRAFT_KEY) {
            type = NavType.StringType
            nullable = true
            defaultValue = null
        }

        composable(Routes.DASHBOARD) {
            DashboardScreen(
                onNewConsultation = { navController.navigate(Routes.newConsultation()) },
                onNewPatient = { navController.navigate(Routes.newPatient()) },
                onOpenConsultation = openConsultation,
                onOpenHistory = { navController.navigateToTopLevel(Routes.HISTORY) },
                onOpenSearch = { navController.navigateToTopLevel(Routes.SEARCH) },
                onOpenAssistant = { navController.navigateToTopLevel(Routes.ASSISTANT) },
            )
        }
        composable(Routes.PATIENTS) {
            PatientListScreen(
                onAddPatient = { navController.navigate(Routes.newPatient()) },
                onOpenPatient = openPatient,
            )
        }
        composable(Routes.ASSISTANT) {
            AssistantScreen(
                onOpenPatient = openPatient,
                onOpenConsultation = openConsultation,
                onEditPatientDraft = { key -> navController.navigate(Routes.newPatientFromDraft(key)) },
                onEditConsultationDraft = { key -> navController.navigate(Routes.newConsultationFromDraft(key)) },
            )
        }
        composable(Routes.PATIENT_NEW, arguments = listOf(draftKeyArg)) {
            PatientEditScreen(
                onBack = goBack,
                onSaved = { id ->
                    navController.popBackStack()
                    navController.navigate(Routes.patientDetail(id))
                },
            )
        }
        composable(Routes.PATIENT_EDIT, arguments = listOf(patientIdArg)) {
            PatientEditScreen(onBack = goBack, onSaved = { navController.popBackStack() })
        }
        composable(Routes.PATIENT_DETAIL, arguments = listOf(patientIdArg)) {
            PatientDetailScreen(
                onBack = goBack,
                onEdit = { id -> navController.navigate(Routes.patientEdit(id)) },
                onNewConsultation = { id -> navController.navigate(Routes.newConsultation(id)) },
                onOpenConsultation = openConsultation,
                onOpenHistory = { id -> navController.navigate(Routes.patientHistory(id)) },
                onDeleted = { navController.popBackStack() },
            )
        }
        composable(Routes.HISTORY) {
            HistoryScreen(
                onBack = null,
                onOpenConsultation = openConsultation,
                onNewConsultation = { patientId -> navController.navigate(Routes.newConsultation(patientId)) },
            )
        }
        composable(Routes.PATIENT_HISTORY, arguments = listOf(patientIdArg)) {
            HistoryScreen(
                onBack = goBack,
                onOpenConsultation = openConsultation,
                onNewConsultation = { patientId -> navController.navigate(Routes.newConsultation(patientId)) },
            )
        }
        composable(
            Routes.CONSULTATION_FORM,
            arguments = listOf(
                navArgument(Routes.ARG_PATIENT_ID) {
                    type = NavType.LongType
                    defaultValue = -1L
                },
                navArgument(Routes.ARG_CONSULTATION_ID) {
                    type = NavType.LongType
                    defaultValue = -1L
                },
                draftKeyArg,
            ),
        ) {
            ConsultationEditScreen(
                onBack = goBack,
                onSaved = { id, wasNew ->
                    navController.popBackStack()
                    if (wasNew) navController.navigate(Routes.consultationDetail(id))
                },
            )
        }
        composable(Routes.CONSULTATION_DETAIL, arguments = listOf(consultationIdArg)) {
            ConsultationDetailScreen(
                onBack = goBack,
                onEdit = { id -> navController.navigate(Routes.editConsultation(id)) },
                onOpenPatient = openPatient,
                onDeleted = { navController.popBackStack() },
            )
        }
        composable(Routes.SEARCH) {
            SearchScreen(onOpenPatient = openPatient, onOpenConsultation = openConsultation)
        }
    }
}
