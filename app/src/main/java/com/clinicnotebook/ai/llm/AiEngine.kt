package com.clinicnotebook.ai.llm

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.cancellation.CancellationException

sealed interface EngineState {
    data object Idle : EngineState

    data object Loading : EngineState

    data class Ready(val backend: String, val audioEnabled: Boolean) : EngineState

    data class Failed(val message: String) : EngineState
}

/**
 * Owns the single LiteRT-LM [Engine] (one loaded model uses 1.5–2.5 GB, so there is never more than
 * one). All model calls go through [withEngine] / [engineFlow], which run one at a time.
 *
 * Start-up tries GPU, then CPU, then CPU without audio. A GPU driver can crash the process natively
 * (which cannot be caught), so a flag is written before trying GPU: if the app dies during that
 * attempt, the next start goes straight to CPU ("compatibility mode").
 */
class AiEngine(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val mutex = Mutex()
    private var engine: Engine? = null

    private val _state = MutableStateFlow<EngineState>(EngineState.Idle)
    val state: StateFlow<EngineState> = _state.asStateFlow()

    var audioEnabled: Boolean = false
        private set

    /** CPU only: slower, but works on phones whose GPU driver is unsupported. */
    var compatibilityMode: Boolean
        get() = prefs.getBoolean(KEY_CPU_ONLY, false)
        set(value) {
            prefs.edit().putBoolean(KEY_CPU_ONLY, value).apply()
        }

    private data class Attempt(val backend: Backend, val audio: Boolean, val gpu: Boolean)

    /** Loads the model if it is not loaded yet. Safe to call repeatedly; retries after a failure. */
    suspend fun load(modelFile: File) = withContext(Dispatchers.Default) {
        mutex.withLock {
            if (engine != null) return@withLock
            _state.value = EngineState.Loading
            // Cleared below; still set on the next start if the process died while loading.
            prefs.edit().putBoolean(KEY_LOAD_PENDING, true).commit()
            try {
                loadLocked(modelFile)
            } finally {
                prefs.edit().putBoolean(KEY_LOAD_PENDING, false).commit()
            }
        }
    }

    /** True once if the app was closed while starting the model last time (usually low memory). */
    fun consumeInterruptedLoad(): Boolean {
        if (!prefs.getBoolean(KEY_LOAD_PENDING, false)) return false
        prefs.edit().putBoolean(KEY_LOAD_PENDING, false).apply()
        _state.value = EngineState.Failed(
            "The app closed while starting the AI last time, probably because the phone ran out of memory. " +
                "Close other apps and tap Try again.",
        )
        return true
    }

    private fun loadLocked(modelFile: File) {
        if (prefs.getBoolean(KEY_GPU_ATTEMPT_PENDING, false)) {
            // The previous GPU start never finished: the process crashed. Stay on CPU from now on.
            prefs.edit().putBoolean(KEY_GPU_ATTEMPT_PENDING, false).putBoolean(KEY_CPU_ONLY, true).commit()
        }

        val attempts = buildList {
            if (!compatibilityMode) add(Attempt(Backend.GPU(), audio = true, gpu = true))
            add(Attempt(Backend.CPU(), audio = true, gpu = false))
            add(Attempt(Backend.CPU(), audio = false, gpu = false))
        }

        var lastError: Throwable? = null
        for (attempt in attempts) {
            if (attempt.gpu) prefs.edit().putBoolean(KEY_GPU_ATTEMPT_PENDING, true).commit()
            try {
                val candidate = Engine(
                    EngineConfig(
                        modelPath = modelFile.absolutePath,
                        backend = attempt.backend,
                        // Audio runs on CPU, as in Google's reference app.
                        audioBackend = if (attempt.audio) Backend.CPU() else null,
                        maxNumTokens = MAX_CONTEXT_TOKENS,
                    ),
                )
                candidate.initialize()
                engine = candidate
                audioEnabled = attempt.audio
                _state.value = EngineState.Ready(attempt.backend.name, attempt.audio)
                return
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                lastError = t
            } finally {
                if (attempt.gpu) prefs.edit().putBoolean(KEY_GPU_ATTEMPT_PENDING, false).commit()
            }
        }
        _state.value = EngineState.Failed(
            lastError?.message ?: lastError?.javaClass?.simpleName ?: "Unknown error",
        )
    }

    /** Runs [block] with exclusive use of the loaded engine, off the main thread. */
    suspend fun <T> withEngine(block: suspend (Engine) -> T): T = withContext(Dispatchers.Default) {
        mutex.withLock {
            val loaded = engine ?: throw IllegalStateException("The AI model is not loaded yet")
            block(loaded)
        }
    }

    /** Like [withEngine] for streamed results; holds the engine until the flow completes. */
    fun <T> engineFlow(block: (Engine) -> Flow<T>): Flow<T> = flow {
        mutex.withLock {
            val loaded = engine ?: throw IllegalStateException("The AI model is not loaded yet")
            emitAll(block(loaded))
        }
    }.flowOn(Dispatchers.Default)

    /** Runs [block] under the engine lock even when nothing is loaded (for cleanup). */
    suspend fun <T> locked(block: suspend (Engine?) -> T): T = withContext(Dispatchers.Default) {
        mutex.withLock { block(engine) }
    }

    /** Frees the model's memory. Callers must close their conversations first (see [locked]). */
    suspend fun close() = withContext(Dispatchers.Default) {
        mutex.withLock {
            try {
                engine?.close()
            } catch (e: Exception) {
                // Already closed or never initialised; nothing else to release.
            }
            engine = null
            audioEnabled = false
            _state.value = EngineState.Idle
        }
    }

    companion object {
        private const val PREFS = "ai_engine"
        private const val KEY_CPU_ONLY = "cpu_only"
        private const val KEY_GPU_ATTEMPT_PENDING = "gpu_attempt_pending"
        private const val KEY_LOAD_PENDING = "load_pending"

        /** Prompt + history + reply. Kept modest: the KV cache grows with it. */
        const val MAX_CONTEXT_TOKENS = 4096
    }
}
