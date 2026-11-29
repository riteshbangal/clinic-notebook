package com.clinicnotebook.ui.assistant

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.clinicnotebook.ai.assistant.AssistantCoordinator
import com.clinicnotebook.ai.assistant.ChatItem
import com.clinicnotebook.ai.assistant.DraftStore
import com.clinicnotebook.ai.assistant.FormDraft
import com.clinicnotebook.ai.audio.VoiceRecorder
import com.clinicnotebook.ai.audio.WavEncoder
import com.clinicnotebook.ai.llm.AiEngine
import com.clinicnotebook.ai.llm.EngineState
import com.clinicnotebook.ai.llm.LiteRtAssistantModel
import com.clinicnotebook.ai.model.ModelManager
import com.clinicnotebook.ai.model.ModelSpec
import com.clinicnotebook.ai.model.ModelState
import com.clinicnotebook.data.repository.ConsultationRepository
import com.clinicnotebook.data.repository.PatientRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

class AssistantViewModel(
    patients: PatientRepository,
    consultations: ConsultationRepository,
    private val modelManager: ModelManager,
    private val aiEngine: AiEngine,
    private val draftStore: DraftStore,
    /** Outlives this ViewModel, so the model can be unloaded after the screen is gone. */
    private val appScope: CoroutineScope,
    /** Phone RAM as advertised, for the "may be slow" warning. */
    val ramGb: Int,
) : ViewModel() {

    private val model = LiteRtAssistantModel(aiEngine)
    private val coordinator = AssistantCoordinator(model, patients, consultations)
    private val recorder = VoiceRecorder()

    val spec: ModelSpec get() = modelManager.spec
    val items: StateFlow<List<ChatItem>> = coordinator.items
    val busy: StateFlow<String?> = coordinator.busy
    val modelState: StateFlow<ModelState> = modelManager.state
    val engineState: StateFlow<EngineState> = aiEngine.state
    val recordingMillis: StateFlow<Long> = recorder.elapsedMillis

    var input by mutableStateOf("")
        private set
    var recording by mutableStateOf(false)
        private set
    var transcribing by mutableStateOf(false)
        private set
    var compatibilityMode by mutableStateOf(aiEngine.compatibilityMode)
        private set

    init {
        modelManager.refresh()
        viewModelScope.launch { modelManager.watchDownload() }
        // Start the model as soon as the file is on the phone.
        viewModelScope.launch {
            modelManager.state.collect { state ->
                if (state is ModelState.Ready && aiEngine.state.value !is EngineState.Ready) {
                    // After a crash during start-up, wait for the doctor to tap "Try again".
                    if (!aiEngine.consumeInterruptedLoad()) aiEngine.load(state.file)
                }
            }
        }
    }

    fun onInputChange(value: String) {
        input = value
    }

    fun useSuggestion(text: String) {
        input = text
    }

    fun send() {
        val text = input.trim()
        if (text.isEmpty() || busy.value != null || transcribing || recording) return
        input = ""
        viewModelScope.launch { coordinator.submit(text) }
    }

    // --- model setup ---------------------------------------------------------------------------

    fun download(wifiOnly: Boolean) {
        modelManager.startDownload(wifiOnly)
        viewModelScope.launch { modelManager.watchDownload() }
    }

    fun cancelDownload() = modelManager.cancelDownload()

    fun importModel(uri: Uri) {
        viewModelScope.launch { modelManager.importFrom(uri) }
    }

    fun retryEngine() {
        val ready = modelState.value as? ModelState.Ready ?: return
        viewModelScope.launch { aiEngine.load(ready.file) }
    }

    fun changeCompatibilityMode(enabled: Boolean) {
        aiEngine.compatibilityMode = enabled
        compatibilityMode = enabled
        viewModelScope.launch {
            model.release()
            (modelState.value as? ModelState.Ready)?.let { aiEngine.load(it.file) }
        }
    }

    fun deleteModel() {
        viewModelScope.launch {
            model.release()
            modelManager.deleteModel()
        }
    }

    fun clearChat() {
        viewModelScope.launch { coordinator.clear() }
    }

    // --- voice ---------------------------------------------------------------------------------

    val voiceAvailable: Boolean get() = (engineState.value as? EngineState.Ready)?.audioEnabled == true

    fun startRecording() {
        if (recording || transcribing) return
        try {
            recorder.start(viewModelScope) { viewModelScope.launch { stopRecording() } }
            recording = true
        } catch (e: Exception) {
            coordinator.notice("Could not start the microphone: ${e.message}", isError = true)
        }
    }

    fun stopRecording() {
        if (!recording) return
        recording = false
        viewModelScope.launch {
            val wav = recorder.stop()
            if (WavEncoder.durationMillis(maxOf(0, wav.size - WAV_HEADER_BYTES)) < VoiceRecorder.MIN_USEFUL_MILLIS) {
                coordinator.notice("That recording was too short. Hold on a moment longer and try again.")
                return@launch
            }
            transcribing = true
            try {
                val text = model.transcribe(wav)
                if (text.isBlank()) {
                    coordinator.notice("I couldn't hear any words. Please try again closer to the phone.")
                } else {
                    input = listOf(input.trim(), text).filter { it.isNotEmpty() }.joinToString(" ")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                coordinator.notice("Voice input failed: ${e.message}", isError = true)
            } finally {
                transcribing = false
            }
        }
    }

    fun cancelRecording() {
        recorder.cancel()
        recording = false
    }

    fun micPermissionDenied() {
        coordinator.notice("Voice input needs microphone permission. You can allow it in Android Settings › Apps.")
    }

    // --- card actions --------------------------------------------------------------------------

    fun savePatient(cardId: Long) {
        viewModelScope.launch { coordinator.savePatient(cardId) }
    }

    fun saveConsultation(cardId: Long) {
        viewModelScope.launch { coordinator.saveConsultation(cardId) }
    }

    fun choosePatient(cardId: Long, patientId: Long) {
        viewModelScope.launch { coordinator.choosePatient(cardId, patientId) }
    }

    fun createPatientFromChoice(cardId: Long) {
        viewModelScope.launch { coordinator.createPatientFromChoice(cardId) }
    }

    fun dismiss(cardId: Long) = coordinator.dismiss(cardId)

    /** Returns a draft key for the patient form, or null if the card can't be edited any more. */
    fun patientDraftForForm(cardId: Long): String? =
        coordinator.takePatientDraftForForm(cardId)?.let { draftStore.put(FormDraft.Patient(it)) }

    /** Returns a draft key for the consultation form, or null if the card can't be edited any more. */
    fun consultationDraftForForm(cardId: Long): String? =
        coordinator.takeConsultationDraftForForm(cardId)?.let { (draft, label) ->
            draftStore.put(FormDraft.Consultation(draft, label))
        }

    override fun onCleared() {
        recorder.cancel()
        // viewModelScope is already cancelled here; free the model's memory on the app scope.
        appScope.launch { model.release() }
    }

    private companion object {
        const val WAV_HEADER_BYTES = 44
    }
}
