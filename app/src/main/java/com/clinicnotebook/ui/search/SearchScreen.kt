package com.clinicnotebook.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.clinicnotebook.ui.AppViewModelProvider
import com.clinicnotebook.ui.components.ConsultationSummaryCard
import com.clinicnotebook.ui.components.DateRangeFilter
import com.clinicnotebook.ui.components.SearchField
import com.clinicnotebook.ui.components.SectionHeader
import com.clinicnotebook.ui.patients.PatientRow
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    onOpenPatient: (Long) -> Unit,
    onOpenConsultation: (Long) -> Unit,
    viewModel: SearchViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val results by viewModel.results.collectAsStateWithLifecycle()
    val range by viewModel.range.collectAsStateWithLifecycle()
    val today = remember { LocalDate.now() }

    Scaffold(
        modifier = Modifier.testTag("screen_search"),
        topBar = { TopAppBar(title = { Text("Search") }) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                SearchField(
                    value = viewModel.queryText,
                    onValueChange = viewModel::onQueryChange,
                    placeholder = "Symptom, medicine, name, note…",
                )
            }
            item {
                DateRangeFilter(range = range, onFromChange = viewModel::setFrom, onToChange = viewModel::setTo)
            }

            if (results.idle) {
                item { SearchHint() }
            } else {
                if (results.patients.isNotEmpty()) {
                    item { SectionHeader("Patients (${results.patients.size})") }
                    items(results.patients, key = { "p-${it.patient.id}" }) { item ->
                        Card {
                            PatientRow(item = item, today = today, onClick = { onOpenPatient(item.patient.id) })
                        }
                    }
                }
                item {
                    val count = results.consultations.size
                    val suffix = if (count >= SearchViewModel.CONSULTATION_LIMIT) " – showing newest $count" else ""
                    SectionHeader("Consultations ($count)$suffix")
                }
                if (results.consultations.isEmpty()) {
                    item {
                        Text(
                            "No matching consultations.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    items(results.consultations, key = { "c-${it.id}" }) { item ->
                        ConsultationSummaryCard(item = item, onClick = { onOpenConsultation(item.id) })
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchHint() {
    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("How search works", style = MaterialTheme.typography.titleSmall)
            Text(
                "Searches patient names and IDs, symptoms, observations, diagnoses, medicines and potencies, " +
                    "test results, advice, follow-up and notes.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "Every word must match somewhere in the consultation, e.g. \"headache Belladonna\".",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "Set only a date range to list all consultations in that period.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
