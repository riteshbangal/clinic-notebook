package com.clinicnotebook.ai.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream

/**
 * Records the microphone as 16 kHz mono 16-bit PCM (what Gemma's audio input expects) and returns
 * it as WAV. Audio stays in memory and is discarded after transcription.
 * The caller must hold the RECORD_AUDIO permission.
 */
class VoiceRecorder {
    private var recorder: AudioRecord? = null
    private var job: Job? = null
    private val pcm = ByteArrayOutputStream()

    private val _elapsedMillis = MutableStateFlow(0L)
    val elapsedMillis: StateFlow<Long> = _elapsedMillis.asStateFlow()

    val isRecording: Boolean get() = recorder != null

    @SuppressLint("MissingPermission")
    fun start(scope: CoroutineScope, onMaxDuration: () -> Unit) {
        check(recorder == null) { "Already recording" }
        val minBuffer = AudioRecord.getMinBufferSize(WavEncoder.SAMPLE_RATE, CHANNEL, ENCODING)
        check(minBuffer > 0) { "This phone cannot record 16 kHz audio" }
        val record = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            WavEncoder.SAMPLE_RATE,
            CHANNEL,
            ENCODING,
            maxOf(minBuffer, WavEncoder.SAMPLE_RATE), // about half a second of buffer
        )
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            throw IllegalStateException("The microphone is not available")
        }
        synchronized(pcm) { pcm.reset() }
        _elapsedMillis.value = 0
        recorder = record
        record.startRecording()

        job = scope.launch(Dispatchers.IO) {
            val buffer = ByteArray(minBuffer)
            val started = SystemClock.elapsedRealtime()
            while (isActive && record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                val n = record.read(buffer, 0, buffer.size)
                if (n > 0) synchronized(pcm) { pcm.write(buffer, 0, n) }
                _elapsedMillis.value = SystemClock.elapsedRealtime() - started
                if (_elapsedMillis.value >= MAX_MILLIS) {
                    onMaxDuration()
                    break
                }
            }
        }
    }

    /** Stops recording and returns the audio as WAV bytes. */
    suspend fun stop(): ByteArray {
        val record = recorder ?: return ByteArray(0)
        runCatching { record.stop() }
        job?.join()
        record.release()
        recorder = null
        job = null
        val bytes = synchronized(pcm) { pcm.toByteArray().also { pcm.reset() } }
        return WavEncoder.wrap(bytes)
    }

    /** Stops and throws the audio away. */
    fun cancel() {
        val record = recorder ?: return
        job?.cancel()
        runCatching { record.stop() }
        record.release()
        recorder = null
        job = null
        synchronized(pcm) { pcm.reset() }
    }

    companion object {
        /** Gemma's audio input is tuned for short clips; Google's reference app caps them at 30 s. */
        const val MAX_MILLIS = 30_000L
        const val MIN_USEFUL_MILLIS = 600L
        private const val CHANNEL = AudioFormat.CHANNEL_IN_MONO
        private const val ENCODING = AudioFormat.ENCODING_PCM_16BIT
    }
}
