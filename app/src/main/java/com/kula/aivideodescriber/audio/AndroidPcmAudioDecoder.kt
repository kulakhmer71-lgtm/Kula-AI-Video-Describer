package com.kula.aivideodescriber.audio

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteBuffer
import java.util.concurrent.CancellationException

/**
 * Decodes the first audio track of a selected video into bounded, timestamped PCM chunks.
 *
 * Run on a worker thread. PCM is streamed to the consumer and is never accumulated in memory.
 * This class does not upload audio or perform speech recognition.
 */
class AndroidPcmAudioDecoder {

    fun decode(
        context: Context,
        uri: Uri,
        limits: AudioDecodeLimits = AudioDecodeLimits(),
        isCancelled: () -> Boolean = { false },
        consumer: (PcmAudioChunk) -> Unit
    ): AudioDecodeResult {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            when (uri.scheme?.lowercase()) {
                "content" -> extractor.setDataSource(context, uri, null)
                "file" -> extractor.setDataSource(requireNotNull(uri.path) { "File URI has no path." })
                else -> throw IllegalArgumentException("Only content:// and file:// media URIs are supported.")
            }

            val trackIndex = findFirstAudioTrack(extractor)
                ?: throw IllegalArgumentException("The selected video contains no readable audio track.")
            val inputFormat = extractor.getTrackFormat(trackIndex)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)
                ?: throw IllegalArgumentException("The audio track does not declare a codec MIME type.")
            extractor.selectTrack(trackIndex)

            val metadata = AudioTrackMetadata(
                trackIndex = trackIndex,
                mimeType = mime,
                sampleRateHz = inputFormat.intOrNull(MediaFormat.KEY_SAMPLE_RATE),
                channelCount = inputFormat.intOrNull(MediaFormat.KEY_CHANNEL_COUNT),
                durationUs = inputFormat.longOrNull(MediaFormat.KEY_DURATION),
                maxInputSizeBytes = inputFormat.intOrNull(MediaFormat.KEY_MAX_INPUT_SIZE)
            )

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            var sampleRate = metadata.sampleRateHz ?: 0
            var channelCount = metadata.channelCount ?: 0
            var pcmEncoding = inputFormat.intOrNull(MediaFormat.KEY_PCM_ENCODING)
                ?: AudioFormat.ENCODING_PCM_16BIT
            var inputEosQueued = false
            var outputEosSeen = false
            var inputPacketCount = 0
            var inputBytes = 0L
            var outputChunkCount = 0
            var outputBytes = 0L
            var idlePolls = 0
            var stopReason = AudioDecodeStopReason.END_OF_TRACK

            val info = MediaCodec.BufferInfo()
            while (!outputEosSeen) {
                if (isCancelled()) throw CancellationException("PCM audio decoding was cancelled.")
                var madeProgress = false

                if (!inputEosQueued) {
                    val inputIndex = codec.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
                    if (inputIndex >= 0) {
                        madeProgress = true
                        val inputBuffer = codec.getInputBuffer(inputIndex)
                            ?: throw IllegalStateException("Decoder returned a null input buffer.")
                        inputBuffer.clear()

                        val sampleTimeUs = extractor.sampleTime
                        if (sampleTimeUs < 0L) {
                            codec.queueInputBuffer(
                                inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputEosQueued = true
                        } else if (sampleTimeUs >= limits.maxDurationMs * 1_000L) {
                            stopReason = AudioDecodeStopReason.DURATION_LIMIT
                            codec.queueInputBuffer(
                                inputIndex, 0, 0, sampleTimeUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputEosQueued = true
                        } else if (inputPacketCount >= limits.maxInputPackets) {
                            stopReason = AudioDecodeStopReason.INPUT_PACKET_LIMIT
                            codec.queueInputBuffer(
                                inputIndex, 0, 0, sampleTimeUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputEosQueued = true
                        } else {
                            val sampleFlags = extractor.sampleFlags
                            if (sampleFlags and MediaExtractor.SAMPLE_FLAG_ENCRYPTED != 0) {
                                codec.queueInputBuffer(
                                    inputIndex, 0, 0, sampleTimeUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputEosQueued = true
                                stopReason = AudioDecodeStopReason.ENCRYPTED_SAMPLE_UNSUPPORTED
                            } else {
                                val sampleSize = extractor.readSampleData(inputBuffer, 0)
                                if (sampleSize < 0) {
                                    codec.queueInputBuffer(
                                        inputIndex, 0, 0, sampleTimeUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                    )
                                    inputEosQueued = true
                                } else if (sampleSize > limits.maxCompressedPacketBytes ||
                                    sampleSize > inputBuffer.capacity()
                                ) {
                                    codec.queueInputBuffer(
                                        inputIndex, 0, 0, sampleTimeUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                    )
                                    inputEosQueued = true
                                    stopReason = AudioDecodeStopReason.COMPRESSED_PACKET_TOO_LARGE
                                } else if (inputBytes + sampleSize.toLong() > limits.maxCompressedBytes) {
                                    codec.queueInputBuffer(
                                        inputIndex, 0, 0, sampleTimeUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                    )
                                    inputEosQueued = true
                                    stopReason = AudioDecodeStopReason.COMPRESSED_BYTE_LIMIT
                                } else {
                                    var codecFlags = if (
                                        sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0
                                    ) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                                    if (sampleFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME != 0) {
                                        codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME
                                    }
                                    codec.queueInputBuffer(
                                        inputIndex, 0, sampleSize, sampleTimeUs, codecFlags
                                    )
                                    inputPacketCount++
                                    inputBytes += sampleSize.toLong()
                                    if (!extractor.advance()) {
                                        // The next input request queues the decoder EOS marker.
                                    }
                                }
                            }
                        }
                    }
                }

                val outputIndex = codec.dequeueOutputBuffer(info, DEQUEUE_TIMEOUT_US)
                when {
                    outputIndex >= 0 -> {
                        madeProgress = true
                        val outputBuffer = codec.getOutputBuffer(outputIndex)
                        if (info.size > 0) {
                            if (outputChunkCount >= limits.maxOutputChunks) {
                                stopReason = AudioDecodeStopReason.OUTPUT_CHUNK_LIMIT
                                codec.releaseOutputBuffer(outputIndex, false)
                                break
                            }
                            if (info.size > limits.maxPcmChunkBytes) {
                                stopReason = AudioDecodeStopReason.PCM_CHUNK_TOO_LARGE
                                codec.releaseOutputBuffer(outputIndex, false)
                                break
                            }
                            if (outputBytes + info.size.toLong() > limits.maxPcmBytes) {
                                stopReason = AudioDecodeStopReason.PCM_BYTE_LIMIT
                                codec.releaseOutputBuffer(outputIndex, false)
                                break
                            }
                            val pcmBuffer = outputBuffer
                                ?: throw IllegalStateException("Decoder returned a null PCM output buffer.")
                            pcmBuffer.position(info.offset)
                            pcmBuffer.limit(info.offset + info.size)
                            val pcmBytes = ByteArray(info.size)
                            pcmBuffer.get(pcmBytes)

                            consumer(
                                PcmAudioChunk(
                                    index = outputChunkCount,
                                    presentationTimeUs = info.presentationTimeUs,
                                    sampleRateHz = sampleRate,
                                    channelCount = channelCount,
                                    pcmEncoding = pcmEncoding,
                                    flags = info.flags,
                                    data = pcmBytes
                                )
                            )
                            outputChunkCount++
                            outputBytes += info.size.toLong()
                        }
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            outputEosSeen = true
                        }
                        codec.releaseOutputBuffer(outputIndex, false)
                    }

                    outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        madeProgress = true
                        val outputFormat = codec.outputFormat
                        sampleRate = outputFormat.intOrNull(MediaFormat.KEY_SAMPLE_RATE) ?: sampleRate
                        channelCount = outputFormat.intOrNull(MediaFormat.KEY_CHANNEL_COUNT) ?: channelCount
                        pcmEncoding = outputFormat.intOrNull(MediaFormat.KEY_PCM_ENCODING)
                            ?: AudioFormat.ENCODING_PCM_16BIT
                    }

                    outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                }

                if (madeProgress) {
                    idlePolls = 0
                } else {
                    idlePolls++
                    if (idlePolls >= limits.maxIdlePolls) {
                        stopReason = AudioDecodeStopReason.DECODER_STALLED
                        break
                    }
                }
            }

            val complete = outputEosSeen && stopReason == AudioDecodeStopReason.END_OF_TRACK
            return AudioDecodeResult(
                track = metadata,
                sampleRateHz = sampleRate,
                channelCount = channelCount,
                pcmEncoding = pcmEncoding,
                inputPacketCount = inputPacketCount,
                inputBytes = inputBytes,
                outputChunkCount = outputChunkCount,
                outputBytes = outputBytes,
                complete = complete,
                stopReason = stopReason
            )
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            extractor.release()
        }
    }

    private fun findFirstAudioTrack(extractor: MediaExtractor): Int? {
        for (index in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) return index
        }
        return null
    }

    private fun MediaFormat.intOrNull(key: String): Int? =
        if (containsKey(key)) getInteger(key) else null

    private fun MediaFormat.longOrNull(key: String): Long? =
        if (containsKey(key)) getLong(key) else null

    companion object {
        private const val DEQUEUE_TIMEOUT_US = 10_000L
    }
}

data class AudioDecodeLimits(
    val maxDurationMs: Long = 30 * 60 * 1000L,
    val maxInputPackets: Int = 500_000,
    val maxCompressedBytes: Long = 512L * 1024 * 1024,
    val maxCompressedPacketBytes: Int = 4 * 1024 * 1024,
    val maxOutputChunks: Int = 500_000,
    val maxPcmBytes: Long = 1024L * 1024 * 1024,
    val maxPcmChunkBytes: Int = 4 * 1024 * 1024,
    val maxIdlePolls: Int = 6_000
) {
    init {
        require(maxDurationMs in 1..(24 * 60 * 60 * 1000L))
        require(maxInputPackets > 0)
        require(maxCompressedBytes > 0L)
        require(maxCompressedPacketBytes >= 64 * 1024)
        require(maxCompressedPacketBytes.toLong() <= maxCompressedBytes)
        require(maxOutputChunks > 0)
        require(maxPcmBytes > 0L)
        require(maxPcmChunkBytes >= 64 * 1024)
        require(maxPcmChunkBytes.toLong() <= maxPcmBytes)
        require(maxIdlePolls > 0)
    }
}

data class PcmAudioChunk(
    val index: Int,
    val presentationTimeUs: Long,
    val sampleRateHz: Int,
    val channelCount: Int,
    val pcmEncoding: Int,
    val flags: Int,
    val data: ByteArray
)

enum class AudioDecodeStopReason {
    END_OF_TRACK,
    DURATION_LIMIT,
    INPUT_PACKET_LIMIT,
    COMPRESSED_BYTE_LIMIT,
    COMPRESSED_PACKET_TOO_LARGE,
    PCM_BYTE_LIMIT,
    PCM_CHUNK_TOO_LARGE,
    OUTPUT_CHUNK_LIMIT,
    ENCRYPTED_SAMPLE_UNSUPPORTED,
    DECODER_STALLED
}

data class AudioDecodeResult(
    val track: AudioTrackMetadata,
    val sampleRateHz: Int,
    val channelCount: Int,
    val pcmEncoding: Int,
    val inputPacketCount: Int,
    val inputBytes: Long,
    val outputChunkCount: Int,
    val outputBytes: Long,
    val complete: Boolean,
    val stopReason: AudioDecodeStopReason
)
