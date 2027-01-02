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

class AudioPlayerManager(private val context: Context) {
    private var audioTrack: AudioTrack? = null
    private var audioManager: AudioManager? = null
    private var focusRequest: AudioFocusRequest? = null
    private val playerScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val audioChannel = Channel<ByteArray>(capacity = 12, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private var playbackJob: Job? = null
    private var initialMusicVolume: Int = -1
    private var maxMusicVolume: Int = 15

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
        audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

        try {
            initialMusicVolume = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: -1
            maxMusicVolume = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15
            if (initialMusicVolume <= 0) initialMusicVolume = (maxMusicVolume * 0.7f).toInt().coerceAtLeast(1)
        } catch (e: Exception) {
            Log.w(TAG, "Could not query STREAM_MUSIC volume", e)
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(audioAttributes)
                .setAcceptsDelayedFocusGain(true)
                .setOnAudioFocusChangeListener { }
                .build()
            audioManager?.requestAudioFocus(focusRequest!!)
        } else {
            @Suppress("DEPRECATION")
            audioManager?.requestAudioFocus({ }, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        }

        try {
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
        } catch (e: Exception) {
            Log.e(TAG, "Could not initialize audio playback", e)
            audioTrack?.release()
            audioTrack = null
            throw e
        }

        playbackJob = playerScope.launch {
            var previousSample = 0f
            var smoothedGain = 1.0
            for (chunk in audioChannel) {
                if (isDubbingMuted || chunk.size < 2) continue
                try {
                    val sampleCount = chunk.size / 2
                    val samples = IntArray(sampleCount)
                    var sumSquares = 0.0
                    val persona = currentVoicePersona

                    for (i in 0 until sampleCount) {
                        val index = i * 2
                        val low = chunk[index].toInt() and 0xFF
                        val high = chunk[index + 1].toInt()
                        val input = ((high shl 8) or low).toShort().toFloat()
                        val shaped = when (persona) {
                            "Charon" -> ((input * 0.70f) + (previousSample * 0.30f)) * 1.08f
                            "Puck" -> (input * 0.85f) + ((input - previousSample) * 0.28f)
                            "Aoede" -> (input * 0.82f) + (previousSample * 0.18f)
                            "Fenrir" -> (input * 0.90f) + ((input - previousSample) * 0.18f)
                            "Kore" -> (input * 0.75f) + (previousSample * 0.25f)
                            else -> input
                        }
                        previousSample = shaped
                        val sample = shaped.toInt().coerceIn(-32768, 32767)
                        samples[i] = sample
                        sumSquares += sample.toDouble() * sample.toDouble()
                    }

                    val rms = if (sampleCount > 0) sqrt(sumSquares / sampleCount) else 0.0
                    val desiredGain = if (rms < SILENCE_RMS) {
                        1.0
                    } else {
                        (TARGET_RMS / rms).coerceIn(0.55, 2.0)
                    }
                    // Fast attenuation for loud passages; slower recovery avoids audible pumping.
                    val smoothing = if (desiredGain < smoothedGain) 0.35 else 0.08
                    smoothedGain += (desiredGain - smoothedGain) * smoothing

                    // Peak ceiling prevents clipping after level correction.
                    val output = ByteArray(sampleCount * 2)
                    for (i in samples.indices) {
                        val scaled = (samples[i] * smoothedGain).toInt().coerceIn(-29490, 29490)
                        val index = i * 2
                        output[index] = (scaled and 0xFF).toByte()
                        output[index + 1] = ((scaled shr 8) and 0xFF).toByte()
                    }

                    var offset = 0
                    while (offset < output.size) {
                        val written = audioTrack?.write(output, offset, output.size - offset, AudioTrack.WRITE_BLOCKING) ?: 0
                        if (written <= 0) {
                            Log.w(TAG, "AudioTrack stopped accepting PCM (write=$written)")
                            break
                        }
                        offset += written
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error processing/writing audio chunk", e)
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
            val baseVol = if (initialMusicVolume > 0) initialMusicVolume else (maxMusicVolume * 0.7f).toInt()
            val targetVolume = if (isMuted) 0 else
                (baseVol * volumeRatio.coerceIn(0f, 1f)).toInt().coerceIn(0, maxMusicVolume)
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { audioManager?.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            audioManager?.abandonAudioFocus { }
        }
        try {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.stop()
            audioTrack?.release()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping audioTrack", e)
        }
        audioTrack = null
        focusRequest = null
        audioManager = null
    }
}
