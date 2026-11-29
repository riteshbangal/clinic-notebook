package com.clinicnotebook.ui.consultation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.clinicnotebook.data.db.entity.ConsultationWithDetails
import com.clinicnotebook.domain.model.TreatmentOutcome
import com.clinicnotebook.ui.AppViewModelProvider
import com.clinicnotebook.ui.LoadState
import com.clinicnotebook.ui.components.BackButton
import com.clinicnotebook.ui.components.ConfirmDialog
import com.clinicnotebook.ui.components.DetailField
import com.clinicnotebook.ui.components.EmptyState
import com.clinicnotebook.ui.components.LoadingBox
import com.clinicnotebook.ui.components.OutcomeBadge
import com.clinicnotebook.ui.components.SectionHeader
import com.clinicnotebook.util.Formats

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConsultationDetailScreen(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onOpenPatient: (Long) -> Unit,
    onDeleted: () -> Unit,
    viewModel: ConsultationDetailViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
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

    val loaded = (state as? LoadState.Loaded<ConsultationWithDetails>)?.value
    Scaffold(
        modifier = Modifier.testTag("screen_consultation_detail"),
        topBar = {
            TopAppBar(
                title = { Text(loaded?.let { Formats.date(it.consultation.consultationDate) } ?: "Consultation") },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    if (loaded != null) {
                        IconButton(onClick = { onEdit(loaded.consultation.id) }) {
                            Icon(Icons.Filled.Edit, contentDescription = "Edit consultation")
                        }
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete consultation")
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        when (val current = state) {
            LoadState.Loading -> LoadingBox(Modifier.padding(padding))
            LoadState.NotFound -> EmptyState(
                title = "Consultation not found",
                message = "This record may have been deleted.",
                modifier = Modifier.padding(padding),
            )
            is LoadState.Loaded -> ConsultationDetails(
                details = current.value,
                onOpenPatient = onOpenPatient,
                modifier = Modifier.padding(padding),
            )
        }
    }

    if (confirmDelete && loaded != null) {
        ConfirmDialog(
            title = "Delete this consultation?",
            text = "The consultation of ${Formats.date(loaded.consultation.consultationDate)} and its prescriptions " +
                "will be permanently deleted.",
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConsultationDetails(
    details: ConsultationWithDetails,
    onOpenPatient: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = details.consultation
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val patient = details.patient
        if (patient != null) {
            Card(onClick = { onOpenPatient(patient.id) }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(patient.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${patient.patientCode} · open patient record",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        SectionHeader("Presenting complaint")
        DetailField("Symptoms and complaints", c.symptoms)
        DetailField("Clinical observations", c.observations)
        DetailField("Diagnosis", c.diagnosis)

        val prescriptions = details.orderedPrescriptions
        if (prescriptions.isNotEmpty()) {
            SectionHeader("Medicines prescribed")
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    prescriptions.forEachIndexed { index, p ->
                        if (index > 0) HorizontalDivider()
                        Column(Modifier.padding(vertical = 8.dp)) {
                            Text(
                                "${index + 1}. ${Formats.medicineTitle(p.medicineName, p.potency)}",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            val line = Formats.medicineDetails(p.dosage, p.frequency, p.duration)
                            if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }

        SectionHeader("Tests and advice")
        DetailField("Medical test results", c.testResults)
        DetailField("Doctor's advice", c.advice)

        SectionHeader("Follow-up and outcome")
        DetailField("Follow-up observations", c.followUp)
        Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Treatment outcome: ",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            if (c.outcome == TreatmentOutcome.NOT_ASSESSED) {
                Text(c.outcome.label, style = MaterialTheme.typography.bodyLarge)
            } else {
                OutcomeBadge(c.outcome)
            }
        }
        DetailField("Outcome notes", c.outcomeNotes)
        DetailField("Additional notes", c.notes)

        Text(
            "Recorded ${Formats.date(Formats.epochMillisToLocalDate(c.createdAt))}" +
                if (c.updatedAt != c.createdAt) " · edited ${Formats.date(Formats.epochMillisToLocalDate(c.updatedAt))}" else "",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 16.dp),
        )
    }
}
