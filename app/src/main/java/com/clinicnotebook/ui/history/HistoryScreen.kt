package com.clinicnotebook.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.clinicnotebook.ui.AppViewModelProvider
import com.clinicnotebook.ui.components.BackButton
import com.clinicnotebook.ui.components.ConsultationSummaryCard
import com.clinicnotebook.ui.components.DateRangeFilter
import com.clinicnotebook.ui.components.EmptyState
import com.clinicnotebook.ui.components.LoadingBox

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    onBack: (() -> Unit)?,
    onOpenConsultation: (Long) -> Unit,
    onNewConsultation: (patientId: Long?) -> Unit,
    viewModel: HistoryViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val items by viewModel.items.collectAsStateWithLifecycle()
    val patient by viewModel.patient.collectAsStateWithLifecycle()
    val scopedToPatient = viewModel.patientId != null

    Scaffold(
        modifier = Modifier.testTag("screen_history"),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (scopedToPatient) "History · ${patient?.name ?: ""}" else "Consultation history",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = { if (onBack != null) BackButton(onBack) },
                actions = {
                    TextButton(onClick = viewModel::toggleOrder) {
                        Text(if (filter.newestFirst) "Newest first" else "Oldest first")
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                text = { Text("New consultation") },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                onClick = { onNewConsultation(viewModel.patientId) },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            DateRangeFilter(
                range = filter.range,
                onFromChange = viewModel::setFrom,
                onToChange = viewModel::setTo,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            val list = items
            when {
                list == null -> LoadingBox()
                list.isEmpty() -> EmptyState(
                    title = "No consultations",
                    message = if (filter.range.isEmpty) "Nothing recorded yet." else "Nothing recorded in this date range.",
                )
                else -> LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item {
                        val countText = if (list.size >= HistoryViewModel.LIMIT) {
                            "Showing ${list.size} consultations (limit reached; narrow the dates to see older ones)"
                        } else {
                            "${list.size} consultation(s)"
                        }
                        Text(countText, style = MaterialTheme.typography.bodySmall)
                    }
                    items(list, key = { it.id }) { item ->
                        ConsultationSummaryCard(
                            item = item,
                            showPatient = !scopedToPatient,
                            onClick = { onOpenConsultation(item.id) },
                        )
                    }
                }
            }
        }
    }
}
