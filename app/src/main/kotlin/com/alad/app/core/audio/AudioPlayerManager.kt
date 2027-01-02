package com.kula.audiodubbing.core.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.launch
import kotlin.math.sqrt
import com.kula.audiodubbing.core.logging.AppLogRepository

class AudioPlayerManager(private val context: Context) {
    private var audioTrack: AudioTrack? = null
    private var audioManager: AudioManager? = null
    private val playerScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val audioChannel = Channel<ByteArray>(capacity = 12, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private var playbackJob: Job? = null
    private var initialMusicVolume: Int = -1
    private var maxMusicVolume: Int = 15
    private var audioFocusRequest: AudioFocusRequest? = null

    companion object {
        private const val TAG = "AudioPlayerManager"
        private const val SAMPLE_RATE = 24000
        private const val CHANNEL_CONFIG = AudioFormat.CHANNEL_OUT_MONO
        private const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
        private const val TARGET_RMS = 6200.0
        private const val SILENCE_RMS = 420.0
    }

    @Volatile private var currentVolume: Float = 1.0f
    @Volatile private var isDubbingMuted: Boolean = false
    @Volatile private var currentVoicePersona: String = "Puck"

    fun setVoicePersona(persona: String) {
        currentVoicePersona = persona
        Log.d(TAG, "Active voice persona set to: $persona")
    }

    @Synchronized
    fun start() {
        if (playbackJob?.isActive == true) return
        AppLogRepository.record(context, "AUDIO_OUTPUT", "PLAYER_START", "Initializing translated speech playback")
        audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

        try {
            initialMusicVolume = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: -1
            maxMusicVolume = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15
        } catch (e: Exception) {
            Log.w(TAG, "Could not query STREAM_MUSIC volume", e)
        }

        // Route translated speech through Android's separate accessibility volume stream.
        // Original media remains on STREAM_MUSIC.
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        try {
            // Request transient ducking focus so hardware volume keys control this speech stream.
            val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(audioAttributes)
                .setOnAudioFocusChangeListener { change ->
                    Log.d(TAG, "Accessibility audio focus changed: $change")
                }
                .setWillPauseWhenDucked(false)
                .build()
            audioFocusRequest = focusRequest
            val focusResult = audioManager?.requestAudioFocus(focusRequest)
                ?: AudioManager.AUDIOFOCUS_REQUEST_FAILED
            Log.d(TAG, "Accessibility audio focus request result=$focusResult")
            AppLogRepository.record(context, "AUDIO_OUTPUT", "AUDIO_FOCUS_REQUEST", "result=$focusResult")

            val minBufferSize = AudioTrack.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
            check(minBufferSize > 0) { "Invalid AudioTrack buffer size: $minBufferSize" }
            val audioFormat = AudioFormat.Builder()
                .setSampleRate(SAMPLE_RATE)
                .setChannelMask(CHANNEL_CONFIG)
                .setEncoding(AUDIO_FORMAT)
                .build()
            val track = AudioTrack.Builder()
                .setAudioAttributes(audioAttributes)
                .setAudioFormat(audioFormat)
                .setBufferSizeInBytes(maxOf(minBufferSize, 8192))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .build()
            check(track.state == AudioTrack.STATE_INITIALIZED) { "AudioTrack initialization failed" }
            track.setVolume(currentVolume)
            track.play()
            audioTrack = track
            AppLogRepository.record(context, "AUDIO_OUTPUT", "PLAYER_READY", "AudioTrack initialized at 24 kHz mono")
        } catch (e: Exception) {
            Log.e(TAG, "Could not initialize audio playback", e)
            AppLogRepository.record(context, "ERROR", "PLAYER_INITIALIZATION_FAILED", "${e.javaClass.simpleName}: ${e.message}")
            audioTrack?.release()
            audioTrack = null
            throw e
        }

        playbackJob = playerScope.launch {
            var smoothedGain = 1.0
            for (chunk in audioChannel) {
                if (isDubbingMuted || chunk.size < 2) continue
                try {
                    val sampleCount = chunk.size / 2
                    var sumSquares = 0.0

                    // Measure the original model audio without changing its voice/timbre.
                    for (i in 0 until sampleCount) {
                        val index = i * 2
                        val low = chunk[index].toInt() and 0xFF
                        val high = chunk[index + 1].toInt()
                        val sample = ((high shl 8) or low).toShort().toDouble()
                        sumSquares += sample * sample
                    }

                    val rms = sqrt(sumSquares / sampleCount)
                    val desiredGain = if (rms < SILENCE_RMS) 1.0
                        else (TARGET_RMS / rms).coerceIn(0.55, 1.6)
                    val smoothing = if (desiredGain < smoothedGain) 0.35 else 0.08
                    smoothedGain += (desiredGain - smoothedGain) * smoothing

                    // Avoid an extra output allocation when no gain correction is needed.
                    val output = if (kotlin.math.abs(smoothedGain - 1.0) < 0.015) {
                        chunk
                    } else {
                        ByteArray(sampleCount * 2).also { adjusted ->
                            for (i in 0 until sampleCount) {
                                val index = i * 2
                                val low = chunk[index].toInt() and 0xFF
                                val high = chunk[index + 1].toInt()
                                val sample = ((high shl 8) or low).toShort().toInt()
                                val scaled = (sample * smoothedGain).toInt().coerceIn(-29490, 29490)
                                adjusted[index] = (scaled and 0xFF).toByte()
                                adjusted[index + 1] = ((scaled shr 8) and 0xFF).toByte()
                            }
                        }
                    }

                    var offset = 0
                    while (offset < output.size) {
                        val written = audioTrack?.write(
                            output, offset, output.size - offset, AudioTrack.WRITE_BLOCKING
                        ) ?: 0
                        if (written <= 0) {
                            Log.w(TAG, "AudioTrack stopped accepting PCM (write=$written)")
                            AppLogRepository.record(context, "ERROR", "AUDIOTRACK_WRITE_FAILED", "writeResult=$written")
                            break
                        }
                        offset += written
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error processing/writing audio chunk", e)
                    AppLogRepository.record(context, "ERROR", "AUDIO_PLAYBACK_CHUNK_ERROR", "${e.javaClass.simpleName}: ${e.message}")
                }
            }
        }
    }

    fun playAudioData(data: ByteArray) {
        if (data.isNotEmpty()) audioChannel.trySend(data)
    }

    fun setDubbingAudio(volume: Float, isMuted: Boolean) {
        currentVolume = volume.coerceIn(0f, 1f)
        isDubbingMuted = isMuted
        try {
            audioTrack?.setVolume(if (isMuted) 0f else currentVolume)
        } catch (e: Exception) {
            Log.e(TAG, "Error setting dubbing volume", e)
        }
    }

    fun setOriginalMediaAudio(volumeRatio: Float, isMuted: Boolean) {
        try {
            // The original-volume slider is a percentage of the full media stream range.
            // Do not multiply it by the device's previous volume; that made 30% of a
            // 30% starting level become only 9% of maximum.
            val targetVolume = if (isMuted) 0 else
                (maxMusicVolume * volumeRatio.coerceIn(0f, 1f)).toInt().coerceIn(0, maxMusicVolume)
            audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, targetVolume, 0)
        } catch (e: Exception) {
            Log.w(TAG, "Error adjusting STREAM_MUSIC volume", e)
        }
    }

    @Synchronized
    fun stop() {
        if (initialMusicVolume >= 0) {
            try {
                audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, initialMusicVolume, 0)
            } catch (e: Exception) {
                Log.w(TAG, "Error restoring STREAM_MUSIC volume", e)
            }
        }
        playbackJob?.cancel()
        playbackJob = null
        audioChannel.close()
        playerScope.cancel()
        try {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.stop()
            audioTrack?.release()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping audioTrack", e)
        }
        audioTrack = null
        AppLogRepository.record(context, "AUDIO_OUTPUT", "PLAYER_STOP", "Translated audio player released")
        try {
            audioFocusRequest?.let { request ->
                audioManager?.abandonAudioFocusRequest(request)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error abandoning accessibility audio focus", e)
        }
        audioFocusRequest = null
        audioManager = null
    }
}
