package com.kula.aivideodescriber

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaMetadataRetriever
import android.media.MediaFormat
import android.net.Uri
import com.kula.aivideodescriber.audio.AndroidPcmAudioDecoder
import com.kula.aivideodescriber.audio.AudioDecodeLimits
import java.util.Locale

/**
 * Experimental, on-device media pipeline diagnostic.
 * It verifies local metadata, video frame decoding, and audio decoding.
 * It deliberately does not claim to perform semantic AI analysis.
 */
object OfflineVideoDiagnostics {
    data class Report(
        val durationMs: Long?,
        val width: Int?,
        val height: Int?,
        val videoMime: String?,
        val audioMime: String?,
        val decodedFrameCount: Int,
        val decodedAudioBytes: Long,
        val decodedAudioSampleRate: Int,
        val decodedAudioChannels: Int,
        val audioStopReason: String
    ) {
        fun toLocalizedText(context: Context): String = buildString {
            append(context.getString(R.string.offline_report_title))
            append("\n")
            append(context.getString(R.string.offline_report_duration, durationMs?.let { "%.1f".format(Locale.ROOT, it / 1000.0) } ?: "—"))
            append("\n")
            append(context.getString(R.string.offline_report_resolution, width?.toString() ?: "—", height?.toString() ?: "—"))
            append("\n")
            append(context.getString(R.string.offline_report_video_codec, videoMime ?: "—"))
            append("\n")
            append(context.getString(R.string.offline_report_audio_codec, audioMime ?: context.getString(R.string.offline_report_no_audio)))
            append("\n")
            append(context.getString(R.string.offline_report_frames, decodedFrameCount))
            append("\n")
            append(context.getString(R.string.offline_report_audio_bytes, decodedAudioBytes))
            append("\n")
            append(context.getString(R.string.offline_report_audio_format, decodedAudioSampleRate, decodedAudioChannels))
            append("\n")
            append(context.getString(R.string.offline_report_stop_reason, audioStopReason))
            append("\n\n")
            append(context.getString(R.string.offline_report_limitations))
        }
    }

    fun scan(context: Context, uri: Uri): Report {
        val retriever = MediaMetadataRetriever()
        var duration: Long? = null
        var width: Int? = null
        var height: Int? = null
        var frames = 0
        try {
            retriever.setDataSource(context, uri)
            duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
            val durationUs = ((duration ?: 0L).coerceAtLeast(0L)) * 1000L
            val sampleTimes = listOf(0L, durationUs / 2L, (durationUs - 1L).coerceAtLeast(0L)).distinct()
            for (timeUs in sampleTimes) {
                val bitmap = runCatching {
                    retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }.getOrNull()
                if (bitmap != null) {
                    frames++
                    bitmap.recycle()
                }
            }
        } finally {
            runCatching { retriever.release() }
        }

        var audioMime: String? = null
        var videoMime: String? = null
        val extractor = MediaExtractor()
        try {
            when (uri.scheme?.lowercase(Locale.ROOT)) {
                "content" -> extractor.setDataSource(context, uri, null)
                "file" -> extractor.setDataSource(requireNotNull(uri.path))
                else -> throw IllegalArgumentException("Unsupported local video URI.")
            }
            for (index in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(index)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/") && audioMime == null) audioMime = mime
                if (mime.startsWith("video/") && videoMime == null) videoMime = mime
            }
        } finally {
            extractor.release()
        }

        var audioBytes = 0L
        var sampleRate = 0
        var channels = 0
        var stopReason = "NO_AUDIO_TRACK"
        if (audioMime != null) {
            val decoded = AndroidPcmAudioDecoder().decode(
                context,
                uri,
                limits = AudioDecodeLimits(
                    maxDurationMs = 60_000L,
                    maxCompressedBytes = 64L * 1024 * 1024,
                    maxPcmBytes = 16L * 1024 * 1024
                )
            ) { chunk ->
                audioBytes += chunk.data.size
                sampleRate = chunk.sampleRateHz
                channels = chunk.channelCount
            }
            stopReason = decoded.stopReason.name
        }

        return Report(
            durationMs = duration,
            width = width,
            height = height,
            videoMime = videoMime,
            audioMime = audioMime,
            decodedFrameCount = frames,
            decodedAudioBytes = audioBytes,
            decodedAudioSampleRate = sampleRate,
            decodedAudioChannels = channels,
            audioStopReason = stopReason
        )
    }
}
