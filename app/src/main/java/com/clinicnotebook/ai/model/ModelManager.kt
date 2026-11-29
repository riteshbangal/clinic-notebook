package com.clinicnotebook.ai.model

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.StatFs
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

sealed interface ModelState {
    data object Missing : ModelState

    data class Downloading(val downloaded: Long, val total: Long, val waitingForWifi: Boolean) : ModelState

    data class Importing(val copied: Long, val total: Long) : ModelState

    data class Ready(val file: File) : ModelState

    data class Failed(val message: String) : ModelState
}

/**
 * Gets the model file onto the phone, once.
 *
 * Downloads use Android's DownloadManager, which resumes after network drops, shows progress in
 * the notification shade and keeps going if the app is closed. The file lives in the app's own
 * external files folder (no storage permission needed; removed when the app is uninstalled).
 * As an alternative the doctor can import a file copied to the phone by other means.
 */
class ModelManager(context: Context, val spec: ModelSpec = ModelSpec.GEMMA_4_E2B) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val downloadManager = appContext.getSystemService(DownloadManager::class.java)

    private val _state = MutableStateFlow<ModelState>(ModelState.Missing)
    val state: StateFlow<ModelState> = _state.asStateFlow()

    private val modelDir: File? get() = appContext.getExternalFilesDir(MODELS_DIR)

    /** Re-checks the file and any download in progress. Call when the assistant screen opens. */
    fun refresh() {
        if (_state.value is ModelState.Importing) return
        val file = modelDir?.let { File(it, spec.fileName) }
        if (file != null && file.isFile && file.length() >= MIN_VALID_BYTES) {
            _state.value = ModelState.Ready(file)
            return
        }
        val id = prefs.getLong(KEY_DOWNLOAD_ID, NO_DOWNLOAD)
        if (id == NO_DOWNLOAD) {
            if (_state.value !is ModelState.Failed) _state.value = ModelState.Missing
        } else {
            poll(id)
        }
    }

    /** Follows a running download until it ends. Run it in a coroutine tied to the screen. */
    suspend fun watchDownload() {
        while (currentCoroutineIsActive()) {
            val id = prefs.getLong(KEY_DOWNLOAD_ID, NO_DOWNLOAD)
            if (id == NO_DOWNLOAD) return
            poll(id)
            if (_state.value !is ModelState.Downloading) return
            delay(POLL_MILLIS)
        }
    }

    fun startDownload(wifiOnly: Boolean) {
        val dir = modelDir ?: return fail("Phone storage is not available right now.")
        val free = StatFs(dir.path).availableBytes
        if (free < spec.sizeBytes + SPACE_MARGIN_BYTES) {
            return fail("Not enough free space. The model needs ${spec.sizeLabel} plus about 0.5 GB spare.")
        }
        File(dir, spec.fileName + PART_SUFFIX).delete()
        try {
            val request = DownloadManager.Request(Uri.parse(spec.downloadUrl))
                .setTitle("Clinic Notebook AI model")
                .setDescription("${spec.displayName} · ${spec.sizeLabel}")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                .setDestinationInExternalFilesDir(appContext, MODELS_DIR, spec.fileName + PART_SUFFIX)
                .setAllowedOverMetered(!wifiOnly)
                .setAllowedOverRoaming(false)
            val id = downloadManager.enqueue(request)
            prefs.edit().putLong(KEY_DOWNLOAD_ID, id).apply()
            _state.value = ModelState.Downloading(0, spec.sizeBytes, waitingForWifi = false)
        } catch (e: Exception) {
            fail("Could not start the download: ${e.message}")
        }
    }

    fun cancelDownload() {
        val id = prefs.getLong(KEY_DOWNLOAD_ID, NO_DOWNLOAD)
        if (id != NO_DOWNLOAD) downloadManager.remove(id) // also deletes the partial file
        prefs.edit().remove(KEY_DOWNLOAD_ID).apply()
        _state.value = ModelState.Missing
    }

    /** Copies a model file the doctor picked (e.g. transferred from a computer). */
    suspend fun importFrom(uri: Uri) = withContext(Dispatchers.IO) {
        val dir = modelDir ?: return@withContext fail("Phone storage is not available right now.")
        val total = sizeOf(uri) ?: spec.sizeBytes
        val part = File(dir, spec.fileName + IMPORT_SUFFIX)
        _state.value = ModelState.Importing(0, total)
        try {
            val input = appContext.contentResolver.openInputStream(uri) ?: throw IOException("Cannot open the file")
            input.use { source ->
                part.outputStream().use { target ->
                    val buffer = ByteArray(1 shl 20)
                    var copied = 0L
                    var lastReport = 0L
                    while (true) {
                        val n = source.read(buffer)
                        if (n < 0) break
                        target.write(buffer, 0, n)
                        copied += n
                        if (copied - lastReport >= REPORT_EVERY_BYTES) {
                            lastReport = copied
                            _state.value = ModelState.Importing(copied, total)
                        }
                    }
                }
            }
            if (part.length() < MIN_VALID_BYTES) throw IOException("This file is too small to be the AI model.")
            val target = File(dir, spec.fileName)
            target.delete()
            if (!part.renameTo(target)) throw IOException("Could not store the model file.")
            _state.value = ModelState.Ready(target)
        } catch (e: CancellationException) {
            part.delete()
            _state.value = ModelState.Missing
            throw e
        } catch (e: Exception) {
            part.delete()
            fail("Import failed: ${e.message}")
        }
    }

    /** Deletes the model to free space. The engine must be closed first. */
    fun deleteModel() {
        modelDir?.let { File(it, spec.fileName).delete() }
        _state.value = ModelState.Missing
    }

    private fun poll(id: Long) {
        val cursor = downloadManager.query(DownloadManager.Query().setFilterById(id)) ?: return
        cursor.use { c ->
            if (!c.moveToFirst()) {
                prefs.edit().remove(KEY_DOWNLOAD_ID).apply()
                _state.value = ModelState.Missing
                return
            }
            val status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            val reason = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
            val done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
            val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                .takeIf { it > 0 } ?: spec.sizeBytes
            when (status) {
                DownloadManager.STATUS_SUCCESSFUL -> finishDownload()
                DownloadManager.STATUS_FAILED -> {
                    prefs.edit().remove(KEY_DOWNLOAD_ID).apply()
                    downloadManager.remove(id)
                    fail(failureMessage(reason))
                }
                else -> _state.value = ModelState.Downloading(
                    downloaded = done,
                    total = total,
                    waitingForWifi = status == DownloadManager.STATUS_PAUSED &&
                        reason == DownloadManager.PAUSED_QUEUED_FOR_WIFI,
                )
            }
        }
    }

    private fun finishDownload() {
        prefs.edit().remove(KEY_DOWNLOAD_ID).apply()
        val dir = modelDir ?: return fail("Phone storage is not available right now.")
        val part = File(dir, spec.fileName + PART_SUFFIX)
        val target = File(dir, spec.fileName)
        if (part.length() != spec.sizeBytes) {
            part.delete()
            return fail("The downloaded file is incomplete (${part.length()} of ${spec.sizeBytes} bytes). Please try again.")
        }
        target.delete()
        if (!part.renameTo(target)) return fail("Could not store the model file.")
        _state.value = ModelState.Ready(target)
    }

    private fun failureMessage(reason: Int): String = when (reason) {
        DownloadManager.ERROR_INSUFFICIENT_SPACE -> "Download failed: not enough storage."
        DownloadManager.ERROR_DEVICE_NOT_FOUND -> "Download failed: storage not available."
        401, 403 -> "The model server refused the download. Use \"Import model file\" instead."
        404 -> "The model file was not found on the server. Use \"Import model file\" instead."
        else -> "Download failed (code $reason). Check the connection and try again."
    }

    private fun sizeOf(uri: Uri): Long? =
        appContext.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null
        }

    private fun fail(message: String) {
        _state.value = ModelState.Failed(message)
    }

    private suspend fun currentCoroutineIsActive(): Boolean = kotlin.coroutines.coroutineContext.isActive

    private companion object {
        const val PREFS = "ai_model"
        const val KEY_DOWNLOAD_ID = "download_id"
        const val NO_DOWNLOAD = -1L
        const val MODELS_DIR = "models"
        const val PART_SUFFIX = ".part"
        const val IMPORT_SUFFIX = ".import"
        const val POLL_MILLIS = 1_000L
        const val MIN_VALID_BYTES = 500_000_000L
        const val SPACE_MARGIN_BYTES = 500_000_000L
        const val REPORT_EVERY_BYTES = 16L shl 20
    }
}
