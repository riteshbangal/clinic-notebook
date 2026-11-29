package com.clinicnotebook.ui.assistant

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.clinicnotebook.ai.assistant.CardStatus
import com.clinicnotebook.ai.assistant.ChatItem
import com.clinicnotebook.ai.audio.VoiceRecorder
import com.clinicnotebook.ai.llm.EngineState
import com.clinicnotebook.ai.model.ModelSpec
import com.clinicnotebook.ai.model.ModelState
import com.clinicnotebook.data.db.entity.ConsultationSummary
import com.clinicnotebook.domain.model.Gender
import com.clinicnotebook.domain.model.TreatmentOutcome
import com.clinicnotebook.ui.AppViewModelProvider
import com.clinicnotebook.ui.components.ConfirmDialog
import com.clinicnotebook.util.Formats
import java.util.Locale

private val SUGGESTIONS = listOf(
    "New patient Rina Das, 34, female, asthma since childhood",
    "Asha Verma came today with headache for 3 days, worse in the sun. Gave Belladonna 30C, 4 pills three times a day for 5 days.",
    "What did I prescribe Rahul Mehta last time?",
    "আশা ভার্মাকে শেষবার কী ওষুধ দিয়েছিলাম?",
)

/** Callbacks for buttons inside chat cards. */
private class CardActions(
    val savePatient: (Long) -> Unit,
    val editPatient: (Long) -> Unit,
    val saveConsultation: (Long) -> Unit,
    val editConsultation: (Long) -> Unit,
    val dismiss: (Long) -> Unit,
    val choosePatient: (cardId: Long, patientId: Long) -> Unit,
    val createPatient: (Long) -> Unit,
    val openPatient: (Long) -> Unit,
    val openConsultation: (Long) -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssistantScreen(
    onOpenPatient: (Long) -> Unit,
    onOpenConsultation: (Long) -> Unit,
    onEditPatientDraft: (draftKey: String) -> Unit,
    onEditConsultationDraft: (draftKey: String) -> Unit,
    viewModel: AssistantViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val modelState by viewModel.modelState.collectAsStateWithLifecycle()
    val engineState by viewModel.engineState.collectAsStateWithLifecycle()
    val items by viewModel.items.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val recordingMillis by viewModel.recordingMillis.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDeleteModel by rememberSaveable { mutableStateOf(false) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importModel(uri)
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.startRecording() else viewModel.micPermissionDenied()
    }
    val onMic: () -> Unit = {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) viewModel.startRecording() else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    val actions = CardActions(
        savePatient = viewModel::savePatient,
        editPatient = { id -> viewModel.patientDraftForForm(id)?.let(onEditPatientDraft) },
        saveConsultation = viewModel::saveConsultation,
        editConsultation = { id -> viewModel.consultationDraftForForm(id)?.let(onEditConsultationDraft) },
        dismiss = viewModel::dismiss,
        choosePatient = viewModel::choosePatient,
        createPatient = viewModel::createPatientFromChoice,
        openPatient = onOpenPatient,
        openConsultation = onOpenConsultation,
    )
    val ready = modelState is ModelState.Ready && engineState is EngineState.Ready

    Scaffold(
        modifier = Modifier.testTag("screen_assistant"),
        topBar = {
            TopAppBar(
                title = { Text("Assistant") },
                actions = {
                    if (ready) {
                        IconButton(onClick = viewModel::clearChat) {
                            Icon(Icons.Filled.Refresh, contentDescription = "New chat")
                        }
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More options")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (viewModel.compatibilityMode) {
                                            "Compatibility mode (CPU only): on"
                                        } else {
                                            "Compatibility mode (CPU only): off"
                                        },
                                    )
                                },
                                onClick = {
                                    menuOpen = false
                                    viewModel.changeCompatibilityMode(!viewModel.compatibilityMode)
                                },
                            )
                            if (modelState is ModelState.Ready) {
                                DropdownMenuItem(
                                    text = { Text("Delete AI model (frees ${viewModel.spec.sizeLabel})") },
                                    onClick = {
                                        menuOpen = false
                                        confirmDeleteModel = true
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .consumeWindowInsets(padding)
                .fillMaxSize()
                .imePadding(),
        ) {
            if (!ready) {
                SetupPanel(
                    modelState = modelState,
                    engineState = engineState,
                    spec = viewModel.spec,
                    ramGb = viewModel.ramGb,
                    onDownload = viewModel::download,
                    onCancel = viewModel::cancelDownload,
                    onImport = { importLauncher.launch(arrayOf("*/*")) },
                    onRetry = viewModel::retryEngine,
                    modifier = Modifier.weight(1f),
                )
            } else {
                ChatList(
                    items = items,
                    busy = busy,
                    onSuggestion = viewModel::useSuggestion,
                    actions = actions,
                    modifier = Modifier.weight(1f),
                )
                InputBar(
                    input = viewModel.input,
                    onInputChange = viewModel::onInputChange,
                    enabled = busy == null,
                    recording = viewModel.recording,
                    recordingMillis = recordingMillis,
                    transcribing = viewModel.transcribing,
                    voiceAvailable = viewModel.voiceAvailable,
                    onSend = viewModel::send,
                    onMic = onMic,
                    onStop = viewModel::stopRecording,
                    onCancelRecording = viewModel::cancelRecording,
                )
            }
        }
    }

    if (confirmDeleteModel) {
        ConfirmDialog(
            title = "Delete the AI model?",
            text = "This frees ${viewModel.spec.sizeLabel}. Your records are not affected. " +
                "To use the assistant again you will need to download the model again.",
            confirmLabel = "Delete",
            destructive = true,
            onConfirm = {
                confirmDeleteModel = false
                viewModel.deleteModel()
            },
            onDismiss = { confirmDeleteModel = false },
        )
    }
}

// --- setup -----------------------------------------------------------------------------------------

@Composable
private fun SetupPanel(
    modelState: ModelState,
    engineState: EngineState,
    spec: ModelSpec,
    ramGb: Int,
    onDownload: (wifiOnly: Boolean) -> Unit,
    onCancel: () -> Unit,
    onImport: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (modelState) {
            is ModelState.Ready -> when (engineState) {
                is EngineState.Failed -> {
                    Text("The AI could not start on this phone", style = MaterialTheme.typography.titleMedium)
                    Text(engineState.message, color = MaterialTheme.colorScheme.error)
                    Text(
                        "Close other apps and try again, or turn on Compatibility mode from the ⋮ menu.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(onClick = onRetry) { Text("Try again") }
                }
                else -> {
                    CircularProgressIndicator()
                    Text("Starting the AI model…", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "This can take up to a minute, especially the first time.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            is ModelState.Downloading -> {
                Text("Downloading the AI model", style = MaterialTheme.typography.titleMedium)
                LinearProgressIndicator(
                    progress = { fraction(modelState.downloaded, modelState.total) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("${gigabytes(modelState.downloaded)} of ${gigabytes(modelState.total)}")
                if (modelState.waitingForWifi) {
                    Text("Waiting for Wi-Fi…", color = MaterialTheme.colorScheme.primary)
                }
                Text(
                    "You can keep using the app. The download continues in the background and appears in your notifications.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedButton(onClick = onCancel) { Text("Cancel download") }
            }
            is ModelState.Importing -> {
                Text("Copying the model file…", style = MaterialTheme.typography.titleMedium)
                LinearProgressIndicator(
                    progress = { fraction(modelState.copied, modelState.total) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("${gigabytes(modelState.copied)} of ${gigabytes(modelState.total)}")
            }
            is ModelState.Missing, is ModelState.Failed -> {
                Text("Set up the AI assistant", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Type or speak to add patients, record consultations and ask about past records. " +
                        "The AI runs entirely on this phone; nothing is sent over the internet.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "It needs a one-time download of ${spec.displayName} (${spec.sizeLabel}).",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text("This phone has about $ramGb GB of RAM.", style = MaterialTheme.typography.bodyMedium)
                if (ramGb < spec.recommendedRamGb) {
                    Text(
                        "Google recommends ${spec.recommendedRamGb} GB for this model. On this phone the assistant " +
                            "may be slow or may not start. The rest of the app is not affected.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (modelState is ModelState.Failed) {
                    Text(modelState.message, color = MaterialTheme.colorScheme.error)
                }
                Button(onClick = { onDownload(true) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Download on Wi-Fi")
                }
                OutlinedButton(onClick = { onDownload(false) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Download now (may use mobile data)")
                }
                TextButton(onClick = onImport) { Text("Import a model file instead") }
            }
        }
    }
}

private fun fraction(done: Long, total: Long): Float =
    if (total <= 0) 0f else (done.toFloat() / total).coerceIn(0f, 1f)

private fun gigabytes(bytes: Long): String = String.format(Locale.ROOT, "%.2f GB", bytes / 1_000_000_000.0)

// --- chat --------------------------------------------------------------------------------------------

@Composable
private fun ChatList(
    items: List<ChatItem>,
    busy: String?,
    onSuggestion: (String) -> Unit,
    actions: CardActions,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val streamedLength = (items.lastOrNull() as? ChatItem.Answer)?.text?.length ?: 0
    val totalRows = (if (items.isEmpty()) 1 else items.size) + (if (busy != null) 1 else 0)
    LaunchedEffect(items.size, busy, streamedLength) {
        if (totalRows > 0) listState.animateScrollToItem(totalRows - 1)
    }
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (items.isEmpty()) {
            item(key = "welcome") { Welcome(onSuggestion) }
        }
        items(items, key = { it.id }) { item ->
            when (item) {
                is ChatItem.User -> Bubble(item.text, fromUser = true)
                is ChatItem.Assistant -> Bubble(item.text, fromUser = false, isError = item.isError)
                is ChatItem.PatientCard -> PatientCardView(item, actions)
                is ChatItem.ConsultationCard -> ConsultationCardView(item, actions)
                is ChatItem.PatientChoice -> PatientChoiceView(item, actions)
                is ChatItem.Answer -> AnswerView(item, actions)
            }
        }
        if (busy != null) {
            item(key = "busy") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(busy, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Welcome(onSuggestion: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Type or speak", style = MaterialTheme.typography.titleMedium)
        Text(
            "I can register patients, record consultations and answer questions from your records. " +
                "English, Bengali or a mix is fine. Tap an example to try it:",
            style = MaterialTheme.typography.bodyMedium,
        )
        SUGGESTIONS.forEach { suggestion ->
            OutlinedCard(onClick = { onSuggestion(suggestion) }, modifier = Modifier.fillMaxWidth()) {
                Text(suggestion, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
        Text(
            "The AI can mishear or misread. Check each card before you save it.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Bubble(text: String, fromUser: Boolean, isError: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (fromUser) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            color = when {
                fromUser -> colors.primaryContainer
                isError -> colors.errorContainer
                else -> colors.surfaceVariant
            },
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.widthIn(max = 320.dp),
        ) {
            SelectionContainer {
                Text(text, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
            }
        }
    }
}

@Composable
private fun DraftCard(
    title: String,
    subtitle: String?,
    status: CardStatus,
    canSave: Boolean,
    onSave: () -> Unit,
    onEdit: () -> Unit,
    onDismiss: () -> Unit,
    onOpen: (Long) -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.titleSmall)
            content()
            Spacer(Modifier.size(4.dp))
            when (status) {
                CardStatus.Pending, is CardStatus.Failed -> {
                    if (status is CardStatus.Failed) {
                        Text(status.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onSave, enabled = canSave) { Text("Save") }
                        OutlinedButton(onClick = onEdit) { Text("Edit in form") }
                        TextButton(onClick = onDismiss) { Text("Discard") }
                    }
                }
                CardStatus.Saving -> LinearProgressIndicator(Modifier.fillMaxWidth())
                is CardStatus.Saved -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "✓ ${status.label}",
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { onOpen(status.recordId) }) { Text("Open") }
                }
                CardStatus.OpenedInForm -> StatusNote("Opened in the form. Save it there.")
                CardStatus.Dismissed -> StatusNote("Discarded")
            }
        }
    }
}

@Composable
private fun StatusNote(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun CardField(label: String, value: String) {
    if (value.isBlank()) return
    Column(Modifier.padding(vertical = 2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun PatientCardView(card: ChatItem.PatientCard, actions: CardActions) {
    val draft = card.draft
    DraftCard(
        title = "New patient",
        subtitle = null,
        status = card.status,
        canSave = draft.name.isNotBlank(),
        onSave = { actions.savePatient(card.id) },
        onEdit = { actions.editPatient(card.id) },
        onDismiss = { actions.dismiss(card.id) },
        onOpen = actions.openPatient,
    ) {
        CardField("Name", draft.name)
        CardField("Age", draft.ageYears?.let { "$it years" } ?: "")
        CardField("Gender", draft.gender.takeIf { it != Gender.UNSPECIFIED }?.label ?: "")
        CardField("Medical history", draft.medicalHistory)
        card.possibleDuplicate?.let {
            Text(
                "A patient with this name already exists (${it.code}). Saving creates a second record.",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun ConsultationCardView(card: ChatItem.ConsultationCard, actions: CardActions) {
    val f = card.fields
    DraftCard(
        title = "New consultation",
        subtitle = "${card.patient.name} · ${card.patient.code} · ${Formats.date(card.date)}",
        status = card.status,
        canSave = card.problem == null,
        onSave = { actions.saveConsultation(card.id) },
        onEdit = { actions.editConsultation(card.id) },
        onDismiss = { actions.dismiss(card.id) },
        onOpen = actions.openConsultation,
    ) {
        CardField("Symptoms and complaints", f.symptoms)
        CardField("Clinical observations", f.observations)
        CardField("Diagnosis", f.diagnosis)
        if (f.medicines.isNotEmpty()) {
            CardField(
                "Medicines",
                f.medicines.joinToString("\n") { m ->
                    val details = Formats.medicineDetails(m.dosage, m.frequency, m.duration)
                    "• " + Formats.medicineTitle(m.name, m.potency) + if (details.isEmpty()) "" else " — $details"
                },
            )
        }
        CardField("Test results", f.testResults)
        CardField("Advice", f.advice)
        CardField("Follow-up observations", f.followUp)
        CardField("Outcome", if (f.outcome == TreatmentOutcome.NOT_ASSESSED) "" else f.outcome.label)
        CardField("Outcome notes", f.outcomeNotes)
        CardField("Notes", f.notes)
        card.problem?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun PatientChoiceView(card: ChatItem.PatientChoice, actions: CardActions) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(card.prompt, style = MaterialTheme.typography.bodyLarge)
            card.options.forEach { option ->
                OutlinedButton(
                    onClick = { actions.choosePatient(card.id, option.id) },
                    enabled = !card.resolved,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val details = listOfNotNull(
                        option.code,
                        Formats.ageAndGender(option.age, option.gender).ifEmpty { null },
                    ).joinToString(" · ")
                    Text("${option.name} · $details", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            card.createName?.let { name ->
                FilledTonalButton(onClick = { actions.createPatient(card.id) }, enabled = !card.resolved) {
                    Text("Create new patient \"$name\"", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun AnswerView(card: ChatItem.Answer, actions: CardActions) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(
            color = if (card.failed) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (card.text.isEmpty() && card.streaming) {
                    Text("Reading your records…", style = MaterialTheme.typography.bodyMedium)
                } else {
                    SelectionContainer { Text(card.text) }
                }
                if (card.streaming) {
                    Spacer(Modifier.size(6.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
        }
        if (card.sources.isNotEmpty()) {
            Text("Sources", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            card.sources.forEachIndexed { index, source ->
                SourceRow(index + 1, source) { actions.openConsultation(source.id) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SourceRow(number: Int, source: ConsultationSummary, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(
                "[$number] ${Formats.date(source.consultationDate)} · ${source.patientName}",
                style = MaterialTheme.typography.labelLarge,
            )
            val medicines = source.medicines
            if (!medicines.isNullOrBlank()) {
                Text("Rx: $medicines", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else if (source.symptomsPreview.isNotBlank()) {
                Text(source.symptomsPreview, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

// --- input -------------------------------------------------------------------------------------------

@Composable
private fun InputBar(
    input: String,
    onInputChange: (String) -> Unit,
    enabled: Boolean,
    recording: Boolean,
    recordingMillis: Long,
    transcribing: Boolean,
    voiceAvailable: Boolean,
    onSend: () -> Unit,
    onMic: () -> Unit,
    onStop: () -> Unit,
    onCancelRecording: () -> Unit,
) {
    Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
        when {
            recording -> Row(
                Modifier
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .testTag("recording_bar"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.error),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "Listening  ${clock(recordingMillis)} / ${clock(VoiceRecorder.MAX_MILLIS)}",
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onCancelRecording) { Text("Cancel") }
                FilledIconButton(onClick = onStop) {
                    Icon(AssistantIcons.Stop, contentDescription = "Stop and transcribe")
                }
            }
            transcribing -> Row(
                Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("Turning speech into text…")
            }
            else -> Row(
                Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = onInputChange,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("assistant_input"),
                    placeholder = { Text("Type, or tap the mic") },
                    maxLines = 5,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                IconButton(onClick = onMic, enabled = enabled && voiceAvailable) {
                    Icon(AssistantIcons.Mic, contentDescription = "Speak")
                }
                IconButton(onClick = onSend, enabled = enabled && input.isNotBlank()) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
                }
            }
        }
    }
}

private fun clock(millis: Long): String {
    val seconds = millis / 1000
    return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
}
