package com.kula.audiodubbing.core.audio

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.util.Log

class AudioCaptureManager {
    @Volatile private var isRecording = false
    @Volatile private var audioRecord: AudioRecord? = null
    private var captureThread: Thread? = null

    companion object {
        private const val TAG = "AudioCaptureManager"
        const val SAMPLE_RATE = 16000
        const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
        val MIN_BUFFER_SIZE = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
        const val CHUNK_SIZE = 1280 // 40 ms of 16 kHz, 16-bit mono PCM
    }

    @SuppressLint("MissingPermission")
    @Synchronized
    fun startCapture(mediaProjection: MediaProjection, appUid: Int, onAudioData: (ByteArray) -> Unit) {
        if (isRecording) return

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

            val bufferSize = maxOf(MIN_BUFFER_SIZE, CHUNK_SIZE * 4)
            val recorder = AudioRecord.Builder()
                .setAudioFormat(format)
                .setAudioPlaybackCaptureConfig(configBuilder.build())
                .setBufferSizeInBytes(bufferSize)
                .build()

            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                Log.e(TAG, "AudioRecord failed to initialize (state=${recorder.state})")
                recorder.release()
                return
            }

            recorder.startRecording()
            if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                Log.e(TAG, "AudioRecord did not enter recording state")
                recorder.release()
                return
            }

            audioRecord = recorder
            isRecording = true
            captureThread = Thread({
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO)
                val buffer = ByteArray(CHUNK_SIZE)
                try {
                    while (isRecording) {
                        val read = recorder.read(buffer, 0, buffer.size, AudioRecord.READ_BLOCKING)
                        when {
                            read > 0 -> {
                                try {
                                    onAudioData(buffer.copyOf(read))
                                } catch (callbackError: Exception) {
                                    Log.e(TAG, "Audio frame callback failed", callbackError)
                                }
                            }
                            read == 0 -> Unit
                            read == AudioRecord.ERROR_DEAD_OBJECT -> {
                                Log.e(TAG, "AudioRecord became unavailable")
                                break
                            }
                            else -> {
                                if (isRecording) Log.e(TAG, "AudioRecord read failed: $read")
                                break
                            }
                        }
                    }
                } catch (e: Exception) {
                    if (isRecording) Log.e(TAG, "Audio capture loop failed", e)
                } finally {
                    isRecording = false
                }
            }, "KulaAudioCapture").apply { start() }

            Log.d(TAG, "Audio playback capture started")
        } catch (e: Exception) {
            isRecording = false
            Log.e(TAG, "Error starting capture", e)
            audioRecord?.release()
            audioRecord = null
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
            captureThread?.join(600)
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
        Log.d(TAG, "Audio playback capture stopped")
    }
}
