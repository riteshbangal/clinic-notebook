package com.clinicnotebook.ui.patients

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.clinicnotebook.domain.model.Gender
import com.clinicnotebook.ui.AppViewModelProvider
import com.clinicnotebook.ui.components.BackButton
import com.clinicnotebook.ui.components.DiscardChangesDialog
import com.clinicnotebook.ui.components.DropdownField
import com.clinicnotebook.ui.components.EmptyState
import com.clinicnotebook.ui.components.LoadingBox

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PatientEditScreen(
    onBack: () -> Unit,
    onSaved: (Long) -> Unit,
    viewModel: PatientEditViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    val requestBack: () -> Unit = {
        if (viewModel.isDirty) {
            confirmDiscard = true
        } else {
            onBack()
        }
    }
    BackHandler(enabled = viewModel.isDirty) { confirmDiscard = true }

    val savedId = viewModel.savedPatientId
    LaunchedEffect(savedId) {
        if (savedId != null) {
            viewModel.savedHandled()
            onSaved(savedId)
        }
    }

    Scaffold(
        modifier = Modifier.testTag("screen_patient_edit"),
        topBar = {
            TopAppBar(
                title = { Text(if (viewModel.isEditing) "Edit patient" else "New patient") },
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
                title = "Patient not found",
                message = "This record may have been deleted.",
                modifier = Modifier.padding(padding),
            )
            viewModel.loading -> LoadingBox(Modifier.padding(padding))
            else -> PatientForm(viewModel, Modifier.padding(padding).consumeWindowInsets(padding))
        }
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
private fun PatientForm(viewModel: PatientEditViewModel, modifier: Modifier = Modifier) {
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
        val nameError = validation.nameError.takeIf { showErrors }
        OutlinedTextField(
            value = form.name,
            onValueChange = { value -> viewModel.updateForm { it.copy(name = value) } },
            label = { Text("Full name *") },
            isError = nameError != null,
            supportingText = if (nameError != null) {
                { Text(nameError) }
            } else {
                null
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth().testTag("field_patient_name"),
        )

        val ageError = validation.ageError.takeIf { showErrors }
        OutlinedTextField(
            value = form.age,
            onValueChange = { value ->
                if (value.length <= 3 && value.all { it.isDigit() }) viewModel.updateForm { it.copy(age = value) }
            },
            label = { Text("Age (years)") },
            isError = ageError != null,
            supportingText = if (ageError != null) {
                { Text(ageError) }
            } else {
                { Text("Current age; it updates automatically over time") }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )

        DropdownField(
            label = "Gender",
            options = Gender.entries,
            selected = form.gender,
            optionLabel = { it.label },
            onSelected = { gender -> viewModel.updateForm { it.copy(gender = gender) } },
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = form.medicalHistory,
            onValueChange = { value -> viewModel.updateForm { it.copy(medicalHistory = value) } },
            label = { Text("Medical history") },
            supportingText = { Text("Past illnesses, allergies, family history, current medication") },
            minLines = 4,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )

        viewModel.errorMessage?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }

        Button(
            onClick = viewModel::save,
            enabled = !viewModel.saving,
            modifier = Modifier.fillMaxWidth().testTag("button_save_patient"),
        ) {
            Text(if (viewModel.saving) "Saving…" else "Save patient")
        }
    }
}
