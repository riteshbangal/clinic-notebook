package com.clinicnotebook.ui.patients

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.clinicnotebook.data.db.entity.PatientEntity
import com.clinicnotebook.domain.model.Ages
import com.clinicnotebook.ui.AppViewModelProvider
import com.clinicnotebook.ui.LoadState
import com.clinicnotebook.ui.components.BackButton
import com.clinicnotebook.ui.components.ConfirmDialog
import com.clinicnotebook.ui.components.ConsultationSummaryCard
import com.clinicnotebook.ui.components.DetailField
import com.clinicnotebook.ui.components.EmptyState
import com.clinicnotebook.ui.components.LoadingBox
import com.clinicnotebook.ui.components.SectionHeader
import com.clinicnotebook.util.Formats
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PatientDetailScreen(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onNewConsultation: (Long) -> Unit,
    onOpenConsultation: (Long) -> Unit,
    onOpenHistory: (Long) -> Unit,
    onDeleted: () -> Unit,
    viewModel: PatientDetailViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val state by viewModel.patient.collectAsStateWithLifecycle()
    val recent by viewModel.recentConsultations.collectAsStateWithLifecycle()
    val count by viewModel.consultationCount.collectAsStateWithLifecycle()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel.deleted) {
        if (viewModel.deleted) onDeleted()
    }
    val error = viewModel.errorMessage
    LaunchedEffect(error) {
        if (error != null) {
            snackbarHostState.showSnackbar(error)
            viewModel.errorShown()
        }
    }

    val loaded = (state as? LoadState.Loaded<PatientEntity>)?.value
    Scaffold(
        modifier = Modifier.testTag("screen_patient_detail"),
        topBar = {
            TopAppBar(
                title = { Text(loaded?.name ?: "Patient", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    if (loaded != null) {
                        IconButton(onClick = { onEdit(loaded.id) }) {
                            Icon(Icons.Filled.Edit, contentDescription = "Edit patient")
                        }
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete patient")
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            if (loaded != null) {
                ExtendedFloatingActionButton(
                    text = { Text("New consultation") },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    onClick = { onNewConsultation(loaded.id) },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        when (val current = state) {
            LoadState.Loading -> LoadingBox(Modifier.padding(padding))
            LoadState.NotFound -> EmptyState(
                title = "Patient not found",
                message = "This record may have been deleted.",
                modifier = Modifier.padding(padding),
            )
            is LoadState.Loaded -> LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item { PatientInfoCard(current.value) }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionHeader("Consultations ($count)", Modifier.weight(1f))
                        if (count > 0) {
                            TextButton(onClick = { onOpenHistory(current.value.id) }) { Text("Full history") }
                        }
                    }
                }
                if (recent.isEmpty()) {
                    item {
                        EmptyState(
                            title = "No consultations yet",
                            message = "Tap \"New consultation\" to record this patient's first visit.",
                        )
                    }
                } else {
                    items(recent, key = { it.id }) { item ->
                        ConsultationSummaryCard(item = item, showPatient = false, onClick = { onOpenConsultation(item.id) })
                    }
                    if (count > recent.size) {
                        item {
                            TextButton(onClick = { onOpenHistory(current.value.id) }) {
                                Text("Show all $count consultations")
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmDelete && loaded != null) {
        ConfirmDialog(
            title = "Delete ${loaded.name}?",
            text = "This permanently deletes the patient and all $count consultation(s), including prescriptions. " +
                "This cannot be undone.",
            confirmLabel = "Delete",
            destructive = true,
            onConfirm = {
                confirmDelete = false
                viewModel.delete()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun PatientInfoCard(patient: PatientEntity) {
    val today = remember { LocalDate.now() }
    val age = Ages.currentAge(patient.ageYears, patient.ageRecordedOn, today)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(patient.patientCode, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Text(
                    Formats.ageAndGender(age, patient.gender).ifEmpty { "Age and gender not recorded" },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            DetailField("Medical history", patient.medicalHistory)
            Text(
                "Registered ${Formats.date(Formats.epochMillisToLocalDate(patient.createdAt))}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}
