package com.kula.aivideodescriber.audio

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteBuffer
import java.util.concurrent.CancellationException

/**
 * Streams compressed packets from the first audio track of a user-selected video.
 *
 * This deliberately does not decode audio to PCM and does not retain the whole track in memory.
 * Call from a worker thread. The consumer receives one copied packet at a time.
 */
class AndroidAudioTrackExtractor {

    fun extract(
        context: Context,
        uri: Uri,
        limits: AudioExtractionLimits = AudioExtractionLimits(),
        isCancelled: () -> Boolean = { false },
        consumer: (CompressedAudioPacket) -> Unit
    ): AudioExtractionResult {
        val extractor = MediaExtractor()
        try {
            when (uri.scheme?.lowercase()) {
                "content" -> extractor.setDataSource(context, uri, null)
                "file" -> extractor.setDataSource(requireNotNull(uri.path) { "File URI has no path." })
                else -> throw IllegalArgumentException("Only content:// and file:// media URIs are supported.")
            }

            val trackIndex = findFirstAudioTrack(extractor)
                ?: throw IllegalArgumentException("The selected video contains no readable audio track.")
            val format = extractor.getTrackFormat(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME)
                ?: throw IllegalArgumentException("The audio track does not declare a codec MIME type.")
            extractor.selectTrack(trackIndex)

            val metadata = AudioTrackMetadata(
                trackIndex = trackIndex,
                mimeType = mime,
                sampleRateHz = format.intOrNull(MediaFormat.KEY_SAMPLE_RATE),
                channelCount = format.intOrNull(MediaFormat.KEY_CHANNEL_COUNT),
                durationUs = format.longOrNull(MediaFormat.KEY_DURATION),
                maxInputSizeBytes = format.intOrNull(MediaFormat.KEY_MAX_INPUT_SIZE)
            )

            val requestedBufferSize = metadata.maxInputSizeBytes
                ?.coerceAtLeast(MIN_PACKET_BUFFER_BYTES)
                ?: DEFAULT_PACKET_BUFFER_BYTES
            val bufferSize = requestedBufferSize.coerceAtMost(limits.maxPacketBytes)
            val buffer = ByteBuffer.allocateDirect(bufferSize)
            val maxDurationUs = limits.maxDurationMs * 1_000L

            var packetCount = 0
            var totalBytes = 0L
            while (true) {
                if (isCancelled()) throw CancellationException("Audio extraction was cancelled.")
                val sampleTimeUs = extractor.sampleTime
                if (sampleTimeUs < 0L) {
                    return AudioExtractionResult(metadata, packetCount, totalBytes, true,
                        AudioExtractionStopReason.END_OF_TRACK)
                }
                if (sampleTimeUs >= maxDurationUs) {
                    return AudioExtractionResult(metadata, packetCount, totalBytes, false,
                        AudioExtractionStopReason.DURATION_LIMIT)
                }
                if (packetCount >= limits.maxPackets) {
                    return AudioExtractionResult(metadata, packetCount, totalBytes, false,
                        AudioExtractionStopReason.PACKET_LIMIT)
                }

                buffer.clear()
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) {
                    return AudioExtractionResult(metadata, packetCount, totalBytes, true,
                        AudioExtractionStopReason.END_OF_TRACK)
                }
                if (sampleSize > limits.maxPacketBytes || sampleSize > buffer.capacity()) {
                    return AudioExtractionResult(metadata, packetCount, totalBytes, false,
                        AudioExtractionStopReason.PACKET_TOO_LARGE)
                }
                if (totalBytes + sampleSize.toLong() > limits.maxTotalBytes) {
                    return AudioExtractionResult(metadata, packetCount, totalBytes, false,
                        AudioExtractionStopReason.BYTE_LIMIT)
                }

                buffer.position(0)
                buffer.limit(sampleSize)
                val packetBytes = ByteArray(sampleSize)
                buffer.get(packetBytes)
                consumer(
                    CompressedAudioPacket(
                        index = packetCount,
                        presentationTimeUs = sampleTimeUs,
                        flags = extractor.sampleFlags,
                        data = packetBytes
                    )
                )
                packetCount++
                totalBytes += sampleSize.toLong()
                if (!extractor.advance()) {
                    return AudioExtractionResult(metadata, packetCount, totalBytes, true,
                        AudioExtractionStopReason.END_OF_TRACK)
                }
            }
        } finally {
            extractor.release()
        }
    }

    private fun findFirstAudioTrack(extractor: MediaExtractor): Int? {
        for (index in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(index)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) return index
        }
        return null
    }

    private fun MediaFormat.intOrNull(key: String): Int? =
        if (containsKey(key)) getInteger(key) else null

    private fun MediaFormat.longOrNull(key: String): Long? =
        if (containsKey(key)) getLong(key) else null

    companion object {
        private const val MIN_PACKET_BUFFER_BYTES = 64 * 1024
        private const val DEFAULT_PACKET_BUFFER_BYTES = 1024 * 1024
    }
}

data class AudioExtractionLimits(
    val maxDurationMs: Long = 30 * 60 * 1000L,
    val maxPackets: Int = 500_000,
    val maxTotalBytes: Long = 512L * 1024 * 1024,
    val maxPacketBytes: Int = 4 * 1024 * 1024
) {
    init {
        require(maxDurationMs in 1..(24 * 60 * 60 * 1000L)) { "maxDurationMs must be between 1 ms and 24 hours." }
        require(maxPackets > 0) { "maxPackets must be positive." }
        require(maxTotalBytes > 0L) { "maxTotalBytes must be positive." }
        require(maxPacketBytes >= 64 * 1024) { "maxPacketBytes must be at least 64 KiB." }
        require(maxPacketBytes.toLong() <= maxTotalBytes) { "maxPacketBytes cannot exceed maxTotalBytes." }
    }
}

data class AudioTrackMetadata(
    val trackIndex: Int,
    val mimeType: String,
    val sampleRateHz: Int?,
    val channelCount: Int?,
    val durationUs: Long?,
    val maxInputSizeBytes: Int?
)

data class CompressedAudioPacket(
    val index: Int,
    val presentationTimeUs: Long,
    val flags: Int,
    val data: ByteArray
)

enum class AudioExtractionStopReason {
    END_OF_TRACK,
    DURATION_LIMIT,
    PACKET_LIMIT,
    BYTE_LIMIT,
    PACKET_TOO_LARGE
}

data class AudioExtractionResult(
    val track: AudioTrackMetadata,
    val packetCount: Int,
    val totalBytes: Long,
    val complete: Boolean,
    val stopReason: AudioExtractionStopReason
)
