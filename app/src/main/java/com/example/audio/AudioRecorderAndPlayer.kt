package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.example.model.AudioPlayerState
import com.example.model.RecorderState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

class StudioAudioPlayer(private val scope: CoroutineScope) {
    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null

    private val _state = MutableStateFlow(AudioPlayerState())
    val state: StateFlow<AudioPlayerState> = _state.asStateFlow()

    fun togglePlayFile(filePath: String, title: String, recordId: Long? = null) {
        val current = _state.value
        if (current.activeFilePath == filePath && mediaPlayer != null) {
            if (current.isPlaying) pause() else resume()
            return
        }
        playFile(filePath, title, recordId)
    }

    fun playFile(filePath: String, title: String, recordId: Long? = null) {
        stop()
        val file = File(filePath)
        if (!file.exists() || file.length() == 0L) return

        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener {
                    progressJob?.cancel()
                    _state.update { it.copy(isPlaying = false, positionMs = it.durationMs) }
                }
                start()
            }
            mediaPlayer = mp
            _state.value = AudioPlayerState(
                activeRecordId = recordId,
                activeFilePath = filePath,
                activeTitle = title,
                isPlaying = true,
                positionMs = 0L,
                durationMs = mp.duration.toLong().coerceAtLeast(0L)
            )
            startPolling()
        } catch (_: Exception) {
            stop()
        }
    }

    fun pause() {
        mediaPlayer?.let { mp ->
            if (mp.isPlaying) {
                mp.pause()
                progressJob?.cancel()
                _state.update { it.copy(isPlaying = false, positionMs = mp.currentPosition.toLong()) }
            }
        }
    }

    fun resume() {
        mediaPlayer?.let { mp ->
            if (!mp.isPlaying) {
                if (_state.value.positionMs >= _state.value.durationMs && _state.value.durationMs > 0L) {
                    mp.seekTo(0)
                }
                mp.start()
                _state.update { it.copy(isPlaying = true) }
                startPolling()
            }
        }
    }

    fun seekTo(fraction: Float) {
        val mp = mediaPlayer ?: return
        val dur = mp.duration.takeIf { it > 0 } ?: return
        val target = (dur * fraction.coerceIn(0f, 1f)).toInt()
        mp.seekTo(target)
        _state.update { it.copy(positionMs = target.toLong()) }
    }

    fun stop() {
        progressJob?.cancel()
        progressJob = null
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
        _state.value = AudioPlayerState()
    }

    private fun startPolling() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                val mp = mediaPlayer ?: break
                if (!mp.isPlaying) break
                _state.update {
                    it.copy(
                        positionMs = mp.currentPosition.toLong().coerceAtLeast(0L),
                        durationMs = mp.duration.toLong().coerceAtLeast(it.durationMs)
                    )
                }
                delay(120L)
            }
        }
    }
}

class VoiceSampleRecorder(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private var recorder: MediaRecorder? = null
    private var pollJob: Job? = null
    private var startTimeMs: Long = 0L

    private val _state = MutableStateFlow(RecorderState())
    val state: StateFlow<RecorderState> = _state.asStateFlow()

    fun setPermissionDenied(denied: Boolean) {
        _state.update { it.copy(permissionDenied = denied) }
    }

    fun startRecording(): Result<Unit> {
        stopRecordingInternal(discard = true)
        return try {
            val dir = File(context.filesDir, "voice_samples").apply { mkdirs() }
            val file = File(dir, "sample_${System.currentTimeMillis()}.m4a")
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(44100)
                setAudioEncodingBitRate(128000)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            recorder = mr
            startTimeMs = System.currentTimeMillis()
            _state.value = RecorderState(
                isRecording = true,
                elapsedSeconds = 0L,
                amplitude = 0.08f,
                samplePath = file.absolutePath,
                sampleDisplayName = file.name,
                isImportedFile = false,
                permissionDenied = false
            )
            pollJob = scope.launch {
                while (isActive) {
                    val elapsed = (System.currentTimeMillis() - startTimeMs) / 1000L
                    val amp = try {
                        ((recorder?.maxAmplitude ?: 0) / 32767f).coerceIn(0.05f, 1f)
                    } catch (_: Exception) {
                        0.05f
                    }
                    _state.update { it.copy(elapsedSeconds = elapsed, amplitude = amp) }
                    delay(100L)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            stopRecordingInternal(discard = true)
            Result.failure(e)
        }
    }

    fun stopRecording() {
        val elapsed = ((System.currentTimeMillis() - startTimeMs) / 1000L).coerceAtLeast(1L)
        val path = _state.value.samplePath
        stopRecordingInternal(discard = false)
        val measured = path?.let {
            val f = File(it)
            if (f.exists()) (measureAudioDurationMs(f) / 1000L).coerceAtLeast(elapsed) else elapsed
        } ?: elapsed
        _state.update {
            it.copy(
                isRecording = false,
                amplitude = 0f,
                sampleDurationSec = measured,
                elapsedSeconds = measured
            )
        }
    }

    suspend fun importAudioSample(uri: Uri): Result<File> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val displayName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            } ?: "imported_voice_${System.currentTimeMillis()}.wav"

            val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val dir = File(context.filesDir, "voice_samples").apply { mkdirs() }
            val dest = File(dir, "imp_${System.currentTimeMillis()}_$safeName")
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output) }
            } ?: return@withContext Result.failure(IllegalStateException("Unable to read selected audio file."))

            val durationSec = (measureAudioDurationMs(dest) / 1000L).coerceAtLeast(1L)
            _state.value = RecorderState(
                isRecording = false,
                elapsedSeconds = durationSec,
                sampleDurationSec = durationSec,
                amplitude = 0f,
                samplePath = dest.absolutePath,
                sampleDisplayName = displayName,
                isImportedFile = true,
                permissionDenied = false
            )
            Result.success(dest)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun clearSample() {
        stopRecordingInternal(discard = true)
        _state.value = RecorderState()
    }

    fun release() {
        stopRecordingInternal(discard = false)
    }

    private fun stopRecordingInternal(discard: Boolean) {
        pollJob?.cancel()
        pollJob = null
        val oldPath = _state.value.samplePath
        try {
            recorder?.stop()
        } catch (_: Exception) {
        }
        try {
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null
        if (discard && oldPath != null && !_state.value.isImportedFile) {
            try {
                File(oldPath).delete()
            } catch (_: Exception) {
            }
        }
    }
}

object AudioExportHelper {
    suspend fun copyFileToUri(context: Context, sourcePath: String, targetUri: Uri): Result<Long> =
        withContext(Dispatchers.IO) {
            try {
                val src = File(sourcePath)
                if (!src.exists()) {
                    return@withContext Result.failure(IllegalStateException("Audio file not found."))
                }
                context.contentResolver.openOutputStream(targetUri)?.use { out ->
                    FileInputStream(src).use { input -> input.copyTo(out) }
                } ?: return@withContext Result.failure(IllegalStateException("Unable to open destination file."))
                Result.success(src.length())
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun writeTextToUri(context: Context, content: String, targetUri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openOutputStream(targetUri)?.use { out ->
                    // UTF-8 cleanly encodes Bengali, Hindi, English, and Urdu subtitles
                    out.write(content.toByteArray(Charsets.UTF_8))
                } ?: return@withContext Result.failure(IllegalStateException("Unable to open subtitle destination."))
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
}
