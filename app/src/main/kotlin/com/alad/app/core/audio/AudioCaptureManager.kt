package com.kula.audiodubbing.core.audio

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.util.Log

class AudioCaptureManager {
    @Volatile private var isRecording = false
    @Volatile private var audioRecord: AudioRecord? = null
    private var captureThread: Thread? = null

    companion object {
        private const val TAG = "KulaAudioCapture"
        const val SAMPLE_RATE = 16000
        const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
        const val CHUNK_SIZE = 1280 // 40 ms of 16 kHz, 16-bit mono PCM; restore the previous Gemini 3.5 chunk size
        private val MIN_BUFFER_SIZE = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
    }

    @SuppressLint("MissingPermission")
    @Synchronized
    fun startCapture(
        mediaProjection: MediaProjection,
        appUid: Int,
        onAudioData: (ByteArray) -> Unit,
        onCaptureError: (String) -> Unit
    ): Boolean {
        if (isRecording) return true

        try {
            val configBuilder = AudioPlaybackCaptureConfiguration.Builder(mediaProjection)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)

            if (appUid > 0) configBuilder.excludeUid(appUid)

            val format = AudioFormat.Builder()
                .setEncoding(AUDIO_FORMAT)
                .setSampleRate(SAMPLE_RATE)
                .setChannelMask(CHANNEL_CONFIG)
                .build()

            val safeMinBuffer = MIN_BUFFER_SIZE.takeIf { it > 0 } ?: CHUNK_SIZE * 4
            val bufferSize = maxOf(safeMinBuffer, CHUNK_SIZE * 4)
            val recorder = AudioRecord.Builder()
                .setAudioFormat(format)
                .setAudioPlaybackCaptureConfig(configBuilder.build())
                .setBufferSizeInBytes(bufferSize)
                .build()

            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                throw IllegalStateException("Android could not initialize playback audio capture")
            }

            recorder.startRecording()
            if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                recorder.release()
                throw IllegalStateException("Android did not start playback audio capture")
            }

            audioRecord = recorder
            isRecording = true
            captureThread = Thread({
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO)
                val buffer = ByteArray(CHUNK_SIZE)
                var failure: String? = null
                try {
                    while (isRecording) {
                        val read = recorder.read(buffer, 0, buffer.size, AudioRecord.READ_BLOCKING)
                        when {
                            read > 0 -> {
                                try {
                                    onAudioData(buffer.copyOf(read))
                                } catch (callbackError: Exception) {
                                    Log.e(TAG, "Audio frame callback failed", callbackError)
                                    failure = "Audio frame processing failed"
                                    break
                                }
                            }
                            read == 0 -> Unit
                            read == AudioRecord.ERROR_DEAD_OBJECT -> {
                                failure = "Android playback audio capture became unavailable"
                                break
                            }
                            else -> {
                                if (isRecording) failure = "Android playback audio capture read failed ($read)"
                                break
                            }
                        }
                    }
                } catch (e: Exception) {
                    if (isRecording) {
                        Log.e(TAG, "Audio capture loop failed", e)
                        failure = e.message ?: "Audio capture stopped unexpectedly"
                    }
                } finally {
                    isRecording = false
                    if (failure != null) {
                        Log.e(TAG, failure!!)
                        onCaptureError(failure!!)
                    }
                }
            }, "KulaAudioCapture").apply { start() }

            Log.d(TAG, "Android playback audio capture started (16 kHz mono PCM)")
            return true
        } catch (e: Exception) {
            isRecording = false
            audioRecord?.release()
            audioRecord = null
            val message = e.message ?: "Unable to start Android playback audio capture"
            Log.e(TAG, "Could not start playback capture", e)
            onCaptureError(message)
            return false
        }
    }

    @Synchronized
    fun stopCapture() {
        isRecording = false
        val recorder = audioRecord
        try {
            if (recorder?.recordingState == AudioRecord.RECORDSTATE_RECORDING) recorder.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping AudioRecord", e)
        }

        try {
            if (captureThread !== Thread.currentThread()) captureThread?.join(800)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        captureThread = null

        try {
            recorder?.release()
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing AudioRecord", e)
        }
        audioRecord = null
        Log.d(TAG, "Android playback audio capture stopped")
    }
}
