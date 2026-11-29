package com.clinicnotebook.ui.patients

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.clinicnotebook.data.db.entity.PatientListItem
import com.clinicnotebook.domain.model.Ages
import com.clinicnotebook.ui.AppViewModelProvider
import com.clinicnotebook.ui.components.EmptyState
import com.clinicnotebook.ui.components.InitialsAvatar
import com.clinicnotebook.ui.components.LoadingBox
import com.clinicnotebook.ui.components.SearchField
import com.clinicnotebook.util.Formats
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PatientListScreen(
    onAddPatient: () -> Unit,
    onOpenPatient: (Long) -> Unit,
    viewModel: PatientListViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val items by viewModel.items.collectAsStateWithLifecycle()

    Scaffold(
        modifier = Modifier.testTag("screen_patients"),
        topBar = { TopAppBar(title = { Text("Patients") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddPatient) {
                Icon(Icons.Filled.Add, contentDescription = "Add patient")
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            SearchField(
                value = viewModel.query,
                onValueChange = viewModel::onQueryChange,
                placeholder = "Name, patient ID or history",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            val list = items
            when {
                list == null -> LoadingBox()
                list.isEmpty() && viewModel.query.isBlank() -> EmptyState(
                    title = "No patients yet",
                    message = "Add a patient to start recording consultations.",
                    action = { Button(onClick = onAddPatient) { Text("Add patient") } },
                )
                list.isEmpty() -> EmptyState(
                    title = "No matches",
                    message = "No patient matches \"${viewModel.query.trim()}\".",
                )
                else -> PatientList(list, viewModel.limit, onOpenPatient)
            }
        }
    }
}

@Composable
private fun PatientList(list: List<PatientListItem>, limit: Int, onOpenPatient: (Long) -> Unit) {
    val today = remember { LocalDate.now() }
    LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
        items(list, key = { it.patient.id }) { item ->
            PatientRow(item, today, onClick = { onOpenPatient(item.patient.id) })
            HorizontalDivider()
        }
        if (list.size >= limit) {
            item {
                Text(
                    "Showing the first $limit patients. Search to narrow the list.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }
}

@Composable
fun PatientRow(item: PatientListItem, today: LocalDate, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val patient = item.patient
    val age = Ages.currentAge(patient.ageYears, patient.ageRecordedOn, today)
    val details = listOf(patient.patientCode, Formats.ageAndGender(age, patient.gender))
        .filter { it.isNotBlank() }
        .joinToString(separator = " · ")
    val visits = buildString {
        append(Formats.visits(item.consultationCount))
        item.lastConsultationDate?.let { append(" · last ").append(Formats.date(it)) }
    }
    ListItem(
        headlineContent = { Text(patient.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Column {
                Text(details, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(visits, style = MaterialTheme.typography.bodySmall)
            }
        },
        leadingContent = { InitialsAvatar(patient.name) },
        modifier = modifier.clickable(onClick = onClick),
    )
}
