package com.clinicnotebook.ui.dashboard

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
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.clinicnotebook.ui.AppViewModelProvider
import com.clinicnotebook.ui.assistant.AssistantIcons
import com.clinicnotebook.ui.components.ConsultationSummaryCard
import com.clinicnotebook.ui.components.EmptyState
import com.clinicnotebook.ui.components.LoadingBox
import com.clinicnotebook.ui.components.SectionHeader

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    onNewConsultation: () -> Unit,
    onNewPatient: () -> Unit,
    onOpenConsultation: (Long) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenAssistant: () -> Unit,
    viewModel: DashboardViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val message = viewModel.message
    LaunchedEffect(message) {
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.messageShown()
        }
    }

    Scaffold(
        modifier = Modifier.testTag("screen_dashboard"),
        topBar = { TopAppBar(title = { Text("Clinic Notebook") }) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (!state.isEmpty) {
                ExtendedFloatingActionButton(
                    text = { Text("New consultation") },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    onClick = onNewConsultation,
                )
            }
        },
    ) { padding ->
        if (state.loading) {
            LoadingBox(Modifier.padding(padding))
        } else {
            DashboardContent(
                state = state,
                padding = padding,
                seeding = viewModel.seeding,
                onNewPatient = onNewPatient,
                onLoadSample = viewModel::loadSampleData,
                onOpenConsultation = onOpenConsultation,
                onOpenHistory = onOpenHistory,
                onOpenSearch = onOpenSearch,
                onOpenAssistant = onOpenAssistant,
            )
        }
    }
}

@Composable
private fun DashboardContent(
    state: DashboardUiState,
    padding: PaddingValues,
    seeding: Boolean,
    onNewPatient: () -> Unit,
    onLoadSample: () -> Unit,
    onOpenConsultation: (Long) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenAssistant: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.padding(padding).fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.isEmpty) {
            item {
                WelcomeCard(
                    seeding = seeding,
                    onAddPatient = onNewPatient,
                    onLoadSample = onLoadSample,
                )
            }
            return@LazyColumn
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatCard("Patients", state.patientCount, Modifier.weight(1f))
                StatCard("Consultations", state.consultationCount, Modifier.weight(1f))
                StatCard("This month", state.consultationsThisMonth, Modifier.weight(1f))
            }
        }
        item {
            FilledTonalButton(onClick = onOpenAssistant, modifier = Modifier.fillMaxWidth()) {
                Icon(AssistantIcons.Sparkle, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Assistant: type or speak")
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onNewPatient, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Person, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Add patient")
                }
                OutlinedButton(onClick = onOpenSearch, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Search, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Search")
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionHeader("Recent consultations", Modifier.weight(1f))
                if (state.recent.isNotEmpty()) {
                    TextButton(onClick = onOpenHistory) { Text("See all") }
                }
            }
        }
        if (state.recent.isEmpty()) {
            item {
                EmptyState(
                    title = "No consultations yet",
                    message = "Tap \"New consultation\" to record the first one.",
                )
            }
        } else {
            items(state.recent, key = { it.id }) { item ->
                ConsultationSummaryCard(item = item, onClick = { onOpenConsultation(item.id) })
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: Int, modifier: Modifier = Modifier) {
    Card(modifier = modifier) {
        Column(Modifier.padding(12.dp)) {
            Text(value.toString(), style = MaterialTheme.typography.headlineSmall)
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun WelcomeCard(seeding: Boolean, onAddPatient: () -> Unit, onLoadSample: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Your notebook is empty", style = MaterialTheme.typography.titleLarge)
            Text(
                "Records stay on this phone only. Nothing is sent over the internet.",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
            Button(onClick = onAddPatient, modifier = Modifier.fillMaxWidth()) { Text("Add first patient") }
            OutlinedButton(onClick = onLoadSample, enabled = !seeding, modifier = Modifier.fillMaxWidth()) {
                Text(if (seeding) "Adding sample data…" else "Load fictional sample data")
            }
            Text(
                "Sample data is for trying the app. To remove it later: Android Settings › Apps › " +
                    "Clinic Notebook › Storage › Clear storage.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
