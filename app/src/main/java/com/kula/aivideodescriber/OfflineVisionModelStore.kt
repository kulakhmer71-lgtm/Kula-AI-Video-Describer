package com.kula.aivideodescriber

import android.content.Context
import android.os.Build
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.CancellationException

/**
 * App-private installer for the optional SmolVLM2 LiteRT-LM bundle.
 *
 * This class only installs and verifies the model. It does not load LiteRT-LM
 * or claim Khmer-language quality. Call download() on a worker thread.
 */
object OfflineVisionModelStore {
    const val MODEL_FILE_NAME = "SmolVLM2-500M.litertlm"
    const val MODEL_SIZE_BYTES = 363_085_824L
    const val MODEL_SHA256 =
        "7b432bbc0a5c54ba15ecb2f039a7711c1cfb1fe38badec01397a076b5043f74e"

    private const val MODEL_REVISION = "307bf6d1018edd2c2d0903b92628151bdb5cc2b7"
    private const val MODEL_URL =
        "https://huggingface.co/litert-community/SmolVLM2-500M/resolve/" +
            MODEL_REVISION + "/" + MODEL_FILE_NAME + "?download=true"
    private const val EXTRA_STORAGE_BYTES = 16L * 1024 * 1024

    data class Progress(
        val downloadedBytes: Long,
        val totalBytes: Long = MODEL_SIZE_BYTES
    ) {
        val percent: Int
            get() = ((downloadedBytes * 100L) / totalBytes)
                .coerceIn(0L, 100L).toInt()
    }

    fun supportsRuntimeAbi(): Boolean =
        Build.SUPPORTED_ABIS.any { it == "arm64-v8a" }

    fun modelDirectory(context: Context): File =
        File(context.filesDir, "offline-models/smolvlm2").apply { mkdirs() }

    fun modelFile(context: Context): File =
        File(modelDirectory(context), MODEL_FILE_NAME)

    /**
     * A verified marker avoids hashing a 363 MB file on every app launch.
     * The full SHA-256 is always checked after download and before installation.
     */
    fun isInstalled(context: Context): Boolean {
        val directory = modelDirectory(context)
        val model = File(directory, MODEL_FILE_NAME)
        val marker = File(directory, "$MODEL_FILE_NAME.verified")
        return model.isFile && model.length() == MODEL_SIZE_BYTES &&
            marker.isFile && runCatching {
                marker.readText(Charsets.UTF_8).trim() ==
                    "$MODEL_SIZE_BYTES:$MODEL_SHA256"
            }.getOrDefault(false)
    }

    /**
     * Downloads with safe HTTP Range resume, strict byte ceiling, cancellation,
     * and SHA-256 verification. Partial data is never exposed as an installed model.
     */
    @Synchronized
    fun download(
        context: Context,
        isCancelled: () -> Boolean = { false },
        onProgress: (Progress) -> Unit = {}
    ): File {
        val directory = modelDirectory(context)
        val destination = File(directory, MODEL_FILE_NAME)
        val marker = File(directory, "$MODEL_FILE_NAME.verified")
        val partial = File(directory, "$MODEL_FILE_NAME.part")

        if (isInstalled(context)) return destination

        destination.delete()
        marker.delete()
        if (partial.length() > MODEL_SIZE_BYTES) partial.delete()

        val requiredSpace = (MODEL_SIZE_BYTES - partial.length())
            .coerceAtLeast(0L) + EXTRA_STORAGE_BYTES
        check(directory.usableSpace >= requiredSpace) {
            "Not enough free storage for the 363 MB offline vision model."
        }

        checkCancelled(isCancelled)
        val requestedOffset = partial.length()
        val connection = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 20_000
            readTimeout = 90_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Kula-AI-Video-Describer")
            if (requestedOffset > 0L) {
                setRequestProperty("Range", "bytes=$requestedOffset-")
            }
        }

        try {
            connection.connect()
            val status = connection.responseCode
            check(status == 200 || (status == 206 && requestedOffset > 0L)) {
                "Offline vision model download failed (HTTP $status)."
            }

            val append = status == 206
            val offset = if (append) requestedOffset else 0L
            if (append) {
                val contentRange = connection.getHeaderField("Content-Range")
                    ?: error("Resumed model response has no Content-Range header.")
                val start = Regex("^bytes (\\d+)-\\d+/(?:\\d+|\\*)$")
                    .matchEntire(contentRange)?.groupValues?.get(1)?.toLongOrNull()
                check(start == requestedOffset) {
                    "Resumed model response starts at the wrong byte."
                }
            } else {
                partial.delete()
            }

            val responseLength = connection.contentLengthLong
            check(responseLength < 0L || offset + responseLength <= MODEL_SIZE_BYTES) {
                "Offline vision model exceeds its expected size."
            }

            var transferred = 0L
            connection.inputStream.use { input ->
                FileOutputStream(partial, append).use { output ->
                    val buffer = ByteArray(128 * 1024)
                    while (true) {
                        checkCancelled(isCancelled)
                        val count = input.read(buffer)
                        if (count < 0) break
                        transferred += count
                        val total = offset + transferred
                        check(total <= MODEL_SIZE_BYTES) {
                            "Offline vision model exceeds its expected size."
                        }
                        output.write(buffer, 0, count)
                        onProgress(Progress(total))
                    }
                    output.fd.sync()
                }
            }

            check(partial.length() == MODEL_SIZE_BYTES) {
                "Offline vision model is incomplete: ${partial.length()} of $MODEL_SIZE_BYTES bytes."
            }
            check(sha256(partial) == MODEL_SHA256) {
                "Offline vision model SHA-256 verification failed."
            }
            checkCancelled(isCancelled)
            check(partial.renameTo(destination)) {
                "Could not finalize the offline vision model file."
            }

            val markerTemp = File(directory, "$MODEL_FILE_NAME.verified.tmp")
            markerTemp.writeText(
                "$MODEL_SIZE_BYTES:$MODEL_SHA256",
                Charsets.UTF_8
            )
            check(markerTemp.renameTo(marker)) {
                markerTemp.delete()
                destination.delete()
                "Could not save offline vision model verification status."
            }
            return destination
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            throw error
        } finally {
            connection.disconnect()
            if (partial.length() > MODEL_SIZE_BYTES) partial.delete()
        }
    }

    /** Removes the installed model and any interrupted download. */
    @Synchronized
    fun delete(context: Context) {
        val directory = modelDirectory(context)
        File(directory, MODEL_FILE_NAME).delete()
        File(directory, "$MODEL_FILE_NAME.verified").delete()
        File(directory, "$MODEL_FILE_NAME.verified.tmp").delete()
        File(directory, "$MODEL_FILE_NAME.part").delete()
    }

    private fun checkCancelled(isCancelled: () -> Boolean) {
        if (isCancelled()) {
            throw CancellationException("Offline vision model download cancelled.")
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(128 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
