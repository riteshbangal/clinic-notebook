package com.clinicnotebook.ui.consultation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.clinicnotebook.data.db.entity.PatientListItem
import com.clinicnotebook.domain.model.TreatmentOutcome
import com.clinicnotebook.ui.AppViewModelProvider
import com.clinicnotebook.ui.components.BackButton
import com.clinicnotebook.ui.components.DateField
import com.clinicnotebook.ui.components.DiscardChangesDialog
import com.clinicnotebook.ui.components.DropdownField
import com.clinicnotebook.ui.components.EmptyState
import com.clinicnotebook.ui.components.LoadingBox
import com.clinicnotebook.ui.components.SearchField
import com.clinicnotebook.ui.components.SectionHeader

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConsultationEditScreen(
    onBack: () -> Unit,
    onSaved: (consultationId: Long, wasNew: Boolean) -> Unit,
    viewModel: ConsultationEditViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    var showPicker by rememberSaveable { mutableStateOf(false) }
    val requestBack: () -> Unit = {
        if (viewModel.isDirty) {
            confirmDiscard = true
        } else {
            onBack()
        }
    }
    BackHandler(enabled = viewModel.isDirty) { confirmDiscard = true }

    val result = viewModel.saveResult
    LaunchedEffect(result) {
        if (result != null) {
            viewModel.saveHandled()
            onSaved(result.first, result.second)
        }
    }

    Scaffold(
        modifier = Modifier.testTag("screen_consultation_edit"),
        topBar = {
            TopAppBar(
                title = { Text(if (viewModel.isEditing) "Edit consultation" else "New consultation") },
                navigationIcon = { BackButton(requestBack) },
                actions = {
                    TextButton(onClick = viewModel::save, enabled = !viewModel.saving && !viewModel.loading) {
                        Text("Save")
                    }
                },
            )
        },
    ) { padding ->
        when {
            viewModel.notFound -> EmptyState(
                title = "Consultation not found",
                message = "This record may have been deleted.",
                modifier = Modifier.padding(padding),
            )
            viewModel.loading -> LoadingBox(Modifier.padding(padding))
            else -> ConsultationForm(
                viewModel = viewModel,
                onPickPatient = { showPicker = true },
                modifier = Modifier.padding(padding).consumeWindowInsets(padding),
            )
        }
    }

    if (showPicker) {
        val results by viewModel.pickerResults.collectAsStateWithLifecycle()
        PatientPickerDialog(
            query = viewModel.pickerQuery,
            onQueryChange = viewModel::onPickerQueryChange,
            results = results,
            onSelect = {
                viewModel.selectPatient(it)
                showPicker = false
            },
            onDismiss = { showPicker = false },
        )
    }

    if (confirmDiscard) {
        DiscardChangesDialog(
            onDiscard = {
                confirmDiscard = false
                onBack()
            },
            onDismiss = { confirmDiscard = false },
        )
    }
}

@Composable
private fun ConsultationForm(
    viewModel: ConsultationEditViewModel,
    onPickPatient: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val form = viewModel.form
    val validation = viewModel.validation
    val showErrors = viewModel.showErrors

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PatientSelector(
            label = form.patientLabel.takeIf { form.patientId != null },
            canChange = !viewModel.isEditing,
            error = validation.patientError.takeIf { showErrors },
            onPick = onPickPatient,
        )

        DateField(
            label = "Consultation date",
            date = form.date,
            onDateSelected = { date -> viewModel.update { it.copy(dateEpochDay = date.toEpochDay()) } },
            errorText = validation.dateError.takeIf { showErrors },
            modifier = Modifier.fillMaxWidth(),
        )

        SectionHeader("Presenting complaint")
        NoteField("Symptoms and complaints", form.symptoms, minLines = 3) { v -> viewModel.update { it.copy(symptoms = v) } }
        NoteField("Clinical observations", form.observations, minLines = 3) { v -> viewModel.update { it.copy(observations = v) } }
        NoteField("Diagnosis (if applicable)", form.diagnosis) { v -> viewModel.update { it.copy(diagnosis = v) } }

        SectionHeader("Medicines prescribed")
        form.medicines.forEachIndexed { index, row ->
            key(row.key) {
                MedicineRowEditor(
                    index = index,
                    row = row,
                    error = validation.medicineErrors[index].takeIf { showErrors },
                    onChange = { transform -> viewModel.updateMedicine(row.key, transform) },
                    onRemove = { viewModel.removeMedicine(row.key) },
                )
            }
        }
        TextButton(onClick = viewModel::addMedicine) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Text("Add medicine", modifier = Modifier.padding(start = 8.dp))
        }

        SectionHeader("Tests and advice")
        NoteField("Medical test results", form.testResults, minLines = 2) { v -> viewModel.update { it.copy(testResults = v) } }
        NoteField("Doctor's advice", form.advice, minLines = 2) { v -> viewModel.update { it.copy(advice = v) } }

        SectionHeader("Follow-up and outcome")
        NoteField("Follow-up observations", form.followUp, minLines = 2) { v -> viewModel.update { it.copy(followUp = v) } }
        DropdownField(
            label = "Treatment outcome",
            options = TreatmentOutcome.entries,
            selected = form.outcome,
            optionLabel = { it.label },
            onSelected = { outcome -> viewModel.update { it.copy(outcome = outcome) } },
            modifier = Modifier.fillMaxWidth(),
        )
        NoteField("Outcome notes", form.outcomeNotes) { v -> viewModel.update { it.copy(outcomeNotes = v) } }

        SectionHeader("Other")
        NoteField("Additional notes", form.notes, minLines = 2) { v -> viewModel.update { it.copy(notes = v) } }

        val contentError = validation.contentError.takeIf { showErrors }
        if (contentError != null) {
            Text(contentError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
        viewModel.errorMessage?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
        Button(
            onClick = viewModel::save,
            enabled = !viewModel.saving,
            modifier = Modifier.fillMaxWidth().testTag("button_save_consultation"),
        ) {
            Text(if (viewModel.saving) "Saving…" else "Save consultation")
        }
    }
}

@Composable
private fun NoteField(
    label: String,
    value: String,
    minLines: Int = 1,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        minLines = minLines,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun PatientSelector(label: String?, canChange: Boolean, error: String?, onPick: () -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Patient", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text(
                    label ?: "No patient selected",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (error != null) {
                    Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (canChange) {
                TextButton(onClick = onPick, modifier = Modifier.testTag("button_pick_patient")) {
                    Text(if (label == null) "Select" else "Change")
                }
            }
        }
    }
}

@Composable
private fun MedicineRowEditor(
    index: Int,
    row: MedicineRowState,
    error: String?,
    onChange: ((MedicineRowState) -> MedicineRowState) -> Unit,
    onRemove: () -> Unit,
) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Medicine ${index + 1}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                IconButton(onClick = onRemove) {
                    Icon(Icons.Filled.Close, contentDescription = "Remove medicine ${index + 1}")
                }
            }
            OutlinedTextField(
                value = row.name,
                onValueChange = { v -> onChange { it.copy(name = v) } },
                label = { Text("Medicine name") },
                isError = error != null,
                supportingText = if (error != null) {
                    { Text(error) }
                } else {
                    null
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallField("Potency", "e.g. 30C", row.potency, Modifier.weight(1f)) { v -> onChange { it.copy(potency = v) } }
                SmallField("Dose", "e.g. 4 pills", row.dosage, Modifier.weight(1f)) { v -> onChange { it.copy(dosage = v) } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallField("Frequency", "e.g. twice daily", row.frequency, Modifier.weight(1f)) { v -> onChange { it.copy(frequency = v) } }
                SmallField("Duration", "e.g. 7 days", row.duration, Modifier.weight(1f)) { v -> onChange { it.copy(duration = v) } }
            }
        }
    }
}

@Composable
private fun SmallField(
    label: String,
    placeholder: String,
    value: String,
    modifier: Modifier = Modifier,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        singleLine = true,
        modifier = modifier,
    )
}

@Composable
private fun PatientPickerDialog(
    query: String,
    onQueryChange: (String) -> Unit,
    results: List<PatientListItem>,
    onSelect: (PatientListItem) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.extraLarge, tonalElevation = 6.dp) {
            Column(
                Modifier
                    .padding(16.dp)
                    .heightIn(max = 560.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Select patient", style = MaterialTheme.typography.titleLarge)
                SearchField(value = query, onValueChange = onQueryChange, placeholder = "Name or patient ID")
                if (results.isEmpty()) {
                    Text(
                        "No matching patients. New patients are added from the Patients tab.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
                LazyColumn(Modifier.weight(1f, fill = false)) {
                    items(results, key = { it.patient.id }) { item ->
                        ListItem(
                            headlineContent = { Text(item.patient.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = { Text(item.patient.patientCode) },
                            modifier = Modifier.clickable { onSelect(item) },
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                }
            }
        }
    }
}
