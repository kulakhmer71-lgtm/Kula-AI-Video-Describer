package com.kula.aivideodescriber

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.CancellationException

/**
 * Installs the pinned MoveNet MultiPose ONNX model into app-private storage.
 * The model is downloaded only on demand and is not packaged into the APK.
 */
object OfflineMoveNetModelStore {
    const val REVISION = "733c0edc75baf80c4a301dfb42cf07753a85b6b4"
    const val FILE_NAME = "movenet-multipose-lightning-int8.onnx"
    const val SHA256 = "dbbc2a5eed8dde08c469d9e1702d299964055d0f7012d663a9f246d1b1310f5c"
    const val MODEL_BYTES = 5_263_565L
    private const val MAX_MODEL_BYTES = 8L * 1024L * 1024L
    private const val MODEL_URL =
        "https://huggingface.co/Xenova/movenet-multipose-lightning/resolve/$REVISION/onnx/model_quantized.onnx?download=true"

    data class DownloadProgress(val downloadedBytes: Long, val totalBytes: Long)

    fun modelDirectory(context: Context): File =
        File(context.filesDir, "offline-models/movenet").apply { mkdirs() }

    fun modelFile(context: Context): File =
        File(modelDirectory(context), FILE_NAME)

    fun isInstalled(context: Context): Boolean {
        val file = modelFile(context)
        return file.isFile && file.length() in 1..MAX_MODEL_BYTES &&
            sha256(file) == SHA256
    }

    /** Call on a worker thread. A verified model is required before inference. */
    fun download(
        context: Context,
        isCancelled: () -> Boolean = { false },
        onProgress: (DownloadProgress) -> Unit = {}
    ): File {
        val destination = modelFile(context)
        if (isInstalled(context)) return destination

        val partial = File(destination.parentFile, FILE_NAME + ".part")
        if (partial.length() !in 0..MAX_MODEL_BYTES) partial.delete()
        val connection = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 20_000
            readTimeout = 90_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Kula-AI-Video-Describer")
        }

        try {
            val requestedOffset = partial.length()
            if (requestedOffset > 0L) {
                connection.setRequestProperty("Range", "bytes=$requestedOffset-")
            }
            connection.connect()
            val status = connection.responseCode
            check(status == 200 || (status == 206 && requestedOffset > 0L)) {
                "MoveNet model download failed (HTTP $status)."
            }

            val append = status == 206
            val offset = if (append) requestedOffset else 0L
            if (append) {
                val range = connection.getHeaderField("Content-Range")
                    ?: error("Resumed MoveNet download has no Content-Range header.")
                val start = Regex("^bytes (\\d+)-\\d+/(?:\\d+|\\*)$")
                    .matchEntire(range)?.groupValues?.get(1)?.toLongOrNull()
                check(start == requestedOffset) {
                    "Resumed MoveNet download starts at the wrong byte."
                }
            }
            val declaredLength = connection.contentLengthLong
            check(declaredLength < 0L || offset + declaredLength <= MAX_MODEL_BYTES) {
                "MoveNet model exceeds the configured size limit."
            }
            if (!append) partial.delete()

            var received = 0L
            connection.inputStream.use { input ->
                FileOutputStream(partial, append).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        if (isCancelled() || Thread.currentThread().isInterrupted) {
                            throw CancellationException("MoveNet model download cancelled.")
                        }
                        val count = input.read(buffer)
                        if (count < 0) break
                        received += count
                        val total = offset + received
                        check(total <= MAX_MODEL_BYTES) {
                            "MoveNet model exceeded the configured size limit."
                        }
                        output.write(buffer, 0, count)
                        onProgress(
                            DownloadProgress(
                                downloadedBytes = total,
                                totalBytes = if (declaredLength >= 0L) offset + declaredLength
                                else MODEL_BYTES
                            )
                        )
                    }
                    output.fd.sync()
                }
            }
            check(partial.length() == MODEL_BYTES) {
                "MoveNet model download is incomplete."
            }
            check(sha256(partial) == SHA256) {
                "MoveNet model SHA-256 verification failed."
            }
            check(partial.renameTo(destination)) {
                "Could not finalize the verified MoveNet model."
            }
            return destination
        } finally {
            connection.disconnect()
            if (partial.length() > MAX_MODEL_BYTES) partial.delete()
        }
    }

    fun delete(context: Context) {
        modelDirectory(context).deleteRecursively()
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
