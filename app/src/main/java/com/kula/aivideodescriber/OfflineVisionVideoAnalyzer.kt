package com.kula.aivideodescriber

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.CancellationException

/**
 * Experimental, on-device semantic descriptions for a bounded chronological
 * sample of video frames. The selected video and frames stay on this device.
 *
 * SmolVLM2-500M is used as a single-image model: every frame gets a fresh
 * conversation, as required by the model card. This is not continuous video
 * understanding, speaker recognition, or a validated Khmer language model.
 */
object OfflineVisionVideoAnalyzer {
    const val MAX_FRAMES = 12
    const val SAMPLE_INTERVAL_MS = 10_000L
    const val MAX_DURATION_MS = MAX_FRAMES * SAMPLE_INTERVAL_MS
    private const val MAX_IMAGE_EDGE = 1024

    data class FrameDescription(
        val timestampMs: Long,
        val description: String,
        val frameDecoded: Boolean
    )

    data class Result(
        val durationMs: Long,
        val frames: List<FrameDescription>,
        val wasTruncated: Boolean
    )

    fun isRuntimeSupported(): Boolean =
        Build.SUPPORTED_ABIS.any { it == "arm64-v8a" }

    /**
     * Run only on a worker thread. Cancellation is checked between model calls;
     * an active native inference call is allowed to finish safely.
     */
    fun analyze(
        context: Context,
        uri: Uri,
        outputLanguage: String,
        isCancelled: () -> Boolean = { false },
        onProgress: (completed: Int, total: Int, timestampMs: Long) -> Unit = { _, _, _ -> }
    ): Result {
        require(isRuntimeSupported()) {
            "Offline visual understanding currently requires a 64-bit ARM (arm64-v8a) device."
        }
        require(OfflineVisionModelStore.isInstalled(context)) {
            "The verified offline visual model is not installed."
        }
        val modelFile = OfflineVisionModelStore.modelFile(context)
        val cacheDirectory = File(context.cacheDir, "offline-vision-runtime").apply {
            check(mkdirs() || isDirectory) { "Could not create the private vision cache directory." }
        }
        val frameFile = File(cacheDirectory, "current-frame.jpg")
        val retriever = MediaMetadataRetriever()
        val descriptions = ArrayList<FrameDescription>(MAX_FRAMES)

        try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_DURATION
            )?.toLongOrNull()?.coerceAtLeast(0L)
                ?: throw IllegalStateException("Could not read video duration.")
            require(durationMs > 0L) { "The selected video has no readable duration." }

            val engineConfig = EngineConfig(
                modelPath = modelFile.absolutePath,
                backend = Backend.CPU(),
                visionBackend = Backend.CPU(),
                maxNumImages = 1,
                maxNumTokens = 2048,
                cacheDir = cacheDirectory.absolutePath
            )

            Engine(engineConfig).use { engine ->
                engine.initialize()

                val prompt = if (outputLanguage == "km") {
                    "Describe only what is clearly visible in this video frame. " +
                        "Write in natural, simple Khmer. State visible people, body positions, " +
                        "gestures, facial expressions, clothing, objects, setting, and visible " +
                        "actions. Be direct, neutral, factual, and concise. Do not guess names, " +
                        "relationships, motives, emotions, ages, or events outside this frame. " +
                        "If a detail is unclear, say it is unclear. Do not invent details."
                } else {
                    "Describe only what is clearly visible in this video frame. " +
                        "State visible people, body positions, gestures, facial expressions, " +
                        "clothing, objects, setting, and visible actions. Be direct, neutral, " +
                        "factual, and concise. Do not guess names, relationships, motives, " +
                        "emotions, ages, or events outside this frame. If a detail is unclear, " +
                        "say it is unclear. Do not invent details."
                }

                var timestampMs = 0L
                while (timestampMs < durationMs && descriptions.size < MAX_FRAMES) {
                    checkCancelled(isCancelled)
                    val frame = retriever.getFrameAtTime(
                        timestampMs * 1_000L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                    )
                    if (frame == null) {
                        descriptions += FrameDescription(timestampMs, "", false)
                    } else {
                        try {
                            writeCompressedFrame(frame, frameFile)
                            checkCancelled(isCancelled)
                            val answer = engine.createConversation().use { conversation ->
                                conversation.sendMessage(
                                    Contents.of(
                                        Content.ImageFile(frameFile.absolutePath),
                                        Content.Text(prompt)
                                    )
                                ).toString().trim()
                            }
                            descriptions += FrameDescription(timestampMs, answer, true)
                        } finally {
                            frame.recycle()
                            frameFile.delete()
                        }
                    }
                    onProgress(descriptions.size, MAX_FRAMES, timestampMs)
                    timestampMs += SAMPLE_INTERVAL_MS
                }
            }

            val wasTruncated = descriptions.size >= MAX_FRAMES &&
                (descriptions.lastOrNull()?.timestampMs?.plus(SAMPLE_INTERVAL_MS) ?: 0L) < durationMs
            return Result(durationMs, descriptions, wasTruncated)
        } finally {
            frameFile.delete()
            runCatching { retriever.release() }
        }
    }

    private fun writeCompressedFrame(source: Bitmap, destination: File) {
        val longestEdge = maxOf(source.width, source.height)
        val scale = minOf(1f, MAX_IMAGE_EDGE.toFloat() / longestEdge.toFloat())
        val width = (source.width * scale).toInt().coerceAtLeast(1)
        val height = (source.height * scale).toInt().coerceAtLeast(1)
        val scaled = if (width == source.width && height == source.height) {
            source
        } else {
            Bitmap.createScaledBitmap(source, width, height, true)
        }
        try {
            FileOutputStream(destination).use { output ->
                check(scaled.compress(Bitmap.CompressFormat.JPEG, 86, output)) {
                    "Could not encode a sampled video frame."
                }
                output.fd.sync()
            }
        } finally {
            if (scaled !== source) scaled.recycle()
        }
    }

    private fun checkCancelled(isCancelled: () -> Boolean) {
        if (isCancelled()) {
            throw CancellationException("Offline visual analysis was cancelled.")
        }
    }
}
