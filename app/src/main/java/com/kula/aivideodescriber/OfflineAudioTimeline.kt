package com.kula.aivideodescriber

import android.content.Context
import android.media.AudioFormat
import android.net.Uri
import com.kula.aivideodescriber.audio.AndroidPcmAudioDecoder
import com.kula.aivideodescriber.audio.AudioDecodeLimits
import com.kula.aivideodescriber.audio.AudioDecodeStopReason
import com.kula.aivideodescriber.audio.PcmAudioChunk
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Measures approximate one-second audio energy windows locally.
 * Energy is not speech recognition and cannot identify a sound source.
 */
object OfflineAudioTimeline {
    private data class EnergyBucket(var squaredSum: Double = 0.0, var sampleCount: Long = 0L)

    data class Entry(val second: Long, val rmsPercent: Int, val labelRes: Int)

    data class Result(
        val hasAudioTrack: Boolean,
        val supportedPcm: Boolean,
        val entries: List<Entry>,
        val complete: Boolean,
        val stopReason: AudioDecodeStopReason?
    ) {
        fun toLocalizedText(context: Context): String = buildString {
            append(context.getString(R.string.offline_audio_timeline_title))
            append("\n")
            if (!hasAudioTrack) {
                append(context.getString(R.string.offline_audio_timeline_no_track))
                return@buildString
            }
            if (!supportedPcm) {
                append(context.getString(R.string.offline_audio_timeline_unsupported))
                return@buildString
            }
            entries.forEach { entry ->
                append(context.getString(
                    R.string.offline_audio_timeline_interval,
                    entry.second,
                    context.getString(entry.labelRes),
                    entry.rmsPercent
                ))
                append("\n")
            }
            if (!complete) {
                append(context.getString(
                    R.string.offline_audio_timeline_partial,
                    stopReason?.name ?: "UNKNOWN"
                ))
                append("\n")
            }
            append(context.getString(R.string.offline_audio_timeline_limit))
        }
    }

    fun analyze(context: Context, uri: Uri): Result {
        val buckets = sortedMapOf<Long, EnergyBucket>()
        var supportedPcm = true
        val decode = try {
            AndroidPcmAudioDecoder().decode(
                context,
                uri,
                limits = AudioDecodeLimits(
                    maxDurationMs = 60_000L,
                    maxCompressedBytes = 64L * 1024 * 1024,
                    maxPcmBytes = 16L * 1024 * 1024
                )
            ) { chunk ->
                if (chunk.pcmEncoding != AudioFormat.ENCODING_PCM_16BIT ||
                    chunk.sampleRateHz <= 0 || chunk.channelCount <= 0
                ) {
                    supportedPcm = false
                } else if (supportedPcm) {
                    accumulate(chunk, buckets)
                }
            }
        } catch (error: IllegalArgumentException) {
            if (error.message?.contains("no readable audio track", ignoreCase = true) == true) {
                return Result(false, false, emptyList(), false, null)
            }
            throw error
        }

        if (!supportedPcm) return Result(true, false, emptyList(), decode.complete, decode.stopReason)
        val entries = buckets.map { (second, bucket) ->
            val rms = if (bucket.sampleCount == 0L) 0.0
                else sqrt(bucket.squaredSum / bucket.sampleCount.toDouble())
            val percent = (rms * 100.0).roundToInt().coerceIn(0, 100)
            val label = when {
                rms < 0.015 -> R.string.offline_audio_timeline_silence
                rms < 0.060 -> R.string.offline_audio_timeline_low
                rms < 0.180 -> R.string.offline_audio_timeline_medium
                else -> R.string.offline_audio_timeline_loud
            }
            Entry(second, percent, label)
        }
        return Result(true, true, entries, decode.complete, decode.stopReason)
    }

    private fun accumulate(chunk: PcmAudioChunk, buckets: MutableMap<Long, EnergyBucket>) {
        val bytesPerFrame = chunk.channelCount * 2
        val frameCount = chunk.data.size / bytesPerFrame
        for (frame in 0 until frameCount) {
            var channelSquared = 0.0
            for (channel in 0 until chunk.channelCount) {
                val offset = frame * bytesPerFrame + channel * 2
                val raw = (chunk.data[offset].toInt() and 0xff) or
                    ((chunk.data[offset + 1].toInt() and 0xff) shl 8)
                val signed = if (raw and 0x8000 != 0) raw - 0x10000 else raw
                val normalized = signed / 32768.0
                channelSquared += normalized * normalized
            }
            val frameSquared = channelSquared / chunk.channelCount
            val timestampUs = chunk.presentationTimeUs +
                frame.toLong() * 1_000_000L / chunk.sampleRateHz
            val second = (timestampUs.coerceAtLeast(0L) / 1_000_000L)
            val bucket = buckets.getOrPut(second) { EnergyBucket() }
            bucket.squaredSum += frameSquared
            bucket.sampleCount++
        }
    }
}
