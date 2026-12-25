package com.kula.aivideodescriber

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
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
 * conversation, as required by the model card. The previous sampled-frame
 * description is supplied as text context so the model can cautiously report
 * visible changes in posture, gestures, and activity across the sampled timeline.
 * This is not continuous video understanding, precise motion tracking, speaker
 * recognition, or a validated Khmer language model.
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

    fun isRuntimeSupported(): Boolean = OfflineVisionModelStore.supportsRuntimeAbi()

    /**
     * Run only on a worker thread. Cancellation is checked between model calls;
     * an active native inference call is allowed to finish safely.
     */
    fun analyze(
        context: Context,
        uri: Uri,
        outputLanguage: String,
        describeAdultScenes: Boolean = false,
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

                val basePrompt = (if (outputLanguage == "km") {
                    "ពិពណ៌នាតែអ្វីដែលអាចមើលឃើញច្បាស់ក្នុងរូបភាពនេះ។ " +
                        "ប្រើភាសាខ្មែរធម្មជាតិ ងាយយល់ និងពាក្យពេចន៍ព្យាក្រឹត។ " +
                        "ប្រាប់ពីមនុស្ស ទីតាំងរាងកាយ កាយវិការ ទឹកមុខ សម្លៀកបំពាក់ វត្ថុ " +
                        "ទីកន្លែង និងសកម្មភាពដែលអាចមើលឃើញ។ បើមានព័ត៌មានរូបភាពមុន " +
                        "សូមប្រៀបធៀបដោយប្រុងប្រយ័ត្ន ហើយប្រាប់ថាអ្វីបានផ្លាស់ប្តូរ " +
                        "ឧទាហរណ៍ ការប្រែទីតាំងរាងកាយ ការលើកឬបន្ទាបដៃ ការងាកក្បាល " +
                        "ការដើរ ឬការផ្លាស់ទីរបស់វត្ថុ។ កុំអះអាងថាជាចលនាបន្តជាក់លាក់ " +
                        "បើរូបភាពមិនបញ្ជាក់។ កុំសន្និដ្ឋានឈ្មោះ ទំនាក់ទំនង មូលហេតុ " +
                        "អាយុ ឬអារម្មណ៍ដែលមើលមិនឃើញ។ បើមិនច្បាស់ សូមប្រាប់ថាមិនច្បាស់។"
                } else {
                    "Describe only what is clearly visible in this video frame. " +
                        "State people, body posture, gestures, facial expressions, clothing, " +
                        "objects, setting, and visible actions. If a previous sampled-frame " +
                        "description is supplied, cautiously compare the current frame with it " +
                        "and state observable changes such as posture, hand or head position, " +
                        "walking, or object position. Do not claim continuous motion when the " +
                        "sampled images cannot establish it. Do not guess names, relationships, " +
                        "motives, age, or unobservable emotions. State when something is unclear."
                }) + if (describeAdultScenes) {
                    if (outputLanguage == "km") {
                        " ប្រសិនបើរូបភាពបង្ហាញឈុតស្និទ្ធស្នាលរបស់មនុស្សពេញវ័យដែលអាចបញ្ជាក់បាន " +
                            "សូមពិពណ៌នាឱ្យបានច្បាស់ និងមានព័ត៌មានលម្អិតតាមភស្តុតាងដែលមើលឃើញ៖ " +
                            "ចំនួនមនុស្ស ទីតាំងរបស់ពួកគេ ស្ថានភាពសម្លៀកបំពាក់ និងផ្នែករាងកាយដែលបើកចំហ " +
                            "ឬត្រូវបានគ្របដណ្ដប់ កាយវិការ ការថើប ការឱប ការប៉ះពាល់ និងទីតាំងរាងកាយ " +
                            "ព្រមទាំងការផ្លាស់ប្ដូរដែលអាចប្រៀបធៀបបានពីស៊ុមមុន។ ប្រើពាក្យអព្យាក្រឹត " +
                            "និងពាក្យកាយវិភាគសាស្ត្រត្រឹមត្រូវតែពេលអាចសម្គាល់បានច្បាស់។ " +
                            "បែងចែកអ្វីដែលមើលឃើញពីអ្វីដែលមិនច្បាស់ ហើយកុំសន្និដ្ឋានអំពីការយល់ព្រម " +
                            "បំណងប្រាថ្នា អារម្មណ៍ ឬទំនាក់ទំនង។ កុំបង្កើតសកម្មភាព ឬព័ត៌មានដែលរូបភាពមិនបង្ហាញ។ " +
                            "រក្សាការពិពណ៌នាឱ្យមានលក្ខណៈជាក់ស្តែង មិនរំញោចអារម្មណ៍ និងមិនរៀបរាប់មេកានិចផ្លូវភេទ។ " +
                            "បើអាយុមិនច្បាស់ ឬអាចជាអនីតិជន សូមកុំរៀបរាប់ខ្លឹមសារផ្លូវភេទ។"
                    } else {
                        " If a permitted adult intimate scene is clearly shown, give a clear, evidence-detailed " +
                            "account of the number and positions of people, clothing state, which " +
                            "body areas are visibly uncovered or covered, gestures, kissing, " +
                            "embracing, touching, body positions, and changes supported by comparison " +
                            "with the previous sampled frame. Use accurate neutral anatomical terms " +
                            "only when clearly identifiable. Separate visible facts from uncertainty; " +
                            "do not infer consent, desire, emotion, or relationships, and never invent " +
                            "actions not shown. Keep the account factual and non-erotic; do not narrate " +
                            "graphic sexual mechanics. If age is unclear or a participant may be under 18, " +
                            "do not describe sexual content."
                    }
                } else {
                    if (outputLanguage == "km") {
                        " ប្រសិនបើមានឈុតស្និទ្ធស្នាល ឬខ្លឹមសារមនុស្សពេញវ័យ សូមប្រាប់តែថាមាន " +
                            "ប្រភេទខ្លឹមសារនេះ ហើយព័ត៌មានលម្អិតត្រូវបានលាក់តាមការកំណត់របស់អ្នកប្រើ។ " +
                            "កុំអះអាងថាមិនមានខ្លឹមសារនោះទេ។"
                    } else {
                        " If intimate or adult content is present, only indicate that this " +
                            "category was omitted by the user's setting; do not claim it is absent."
                    }
                }

                var previousFrameDescription: String? = null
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
                            val previousContext = previousFrameDescription?.takeIf { it.isNotBlank() }
                            val prompt = buildString {
                                append(basePrompt)
                                if (previousContext != null) {
                                    append(
                                        if (outputLanguage == "km") {
                                            "\n\nការពិពណ៌នារូបភាពមុន (សម្រាប់ប្រៀបធៀបប៉ុណ្ណោះ): "
                                        } else {
                                            "\n\nPrevious sampled-frame description (comparison context only): "
                                        }
                                    )
                                    append(previousContext.take(1_200))
                                    append(
                                        if (outputLanguage == "km") {
                                            "\nសូមប្រាប់តែការផ្លាស់ប្តូរដែលរូបភាពបច្ចុប្បន្នគាំទ្រ។"
                                        } else {
                                            "\nReport only changes supported by the current image."
                                        }
                                    )
                                } else {
                                    append(
                                        if (outputLanguage == "km") {
                                            "\nនេះជារូបភាពដំបូងក្នុងលំដាប់។"
                                        } else {
                                            "\nThis is the first sampled frame."
                                        }
                                    )
                                }
                            }
                            val answer = engine.createConversation().use { conversation ->
                                conversation.sendMessage(
                                    Contents.of(
                                        Content.ImageFile(frameFile.absolutePath),
                                        Content.Text(prompt)
                                    )
                                ).toString().trim()
                            }
                            previousFrameDescription = answer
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
