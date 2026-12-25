package com.kula.aivideodescriber

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Downloads the pinned Anaksor Khmer OCR ONNX graphs into app-private storage.
 *
 * Files are never loaded from an untrusted archive and are accepted only after
 * their SHA-256 matches the upstream model specification.
 */
object OfflineOcrModelStore {
    private const val REVISION = "7b88e650814bb93a7a1b78524f980631d5806df8"
    private const val BASE_URL =
        "https://huggingface.co/Sokheng/anaksor-ocr/resolve/$REVISION/"

    data class ModelFile(
        val fileName: String,
        val sha256: String,
        val maxBytes: Long,
        val isOnnx: Boolean = true
    )

    val requiredFiles = listOf(
        ModelFile(
            "khmer_det_repvit_dbpp_latest.onnx",
            "9568bd2e1c410d86bd75b32a2c57ad5b4168650341e11d872c06b2b017e34c9c",
            32L * 1024 * 1024
        ),
        ModelFile(
            "khmer_rec_svtrv2_latest.onnx",
            "afe130ebd442b35cff553efc91213219d33afc5f1c1883a0ddad402a8d1c96ec",
            128L * 1024 * 1024
        ),
        ModelFile(
            "khmer_dict_v3.txt",
            "c1b460ce84665af03d92fb43e64752ca11afe0a72ba163cbcea48ecd08d57483",
            16L * 1024,
            isOnnx = false
        )
    )

    fun modelDirectory(context: Context): File =
        File(context.filesDir, "offline-models/anaksor").apply { mkdirs() }

    fun isInstalled(context: Context): Boolean {
        val directory = modelDirectory(context)
        return requiredFiles.all { model ->
            val file = File(directory, model.fileName)
            file.isFile && file.length() in 1..model.maxBytes &&
                sha256(file) == model.sha256
        }
    }

    /**
     * Call from a worker thread. Existing valid files are reused. Partial downloads
     * are resumed with HTTP Range when supported, and never used until SHA-256 passes.
     */
    fun download(context: Context, onProgress: (String, Long, Long) -> Unit = { _, _, _ -> }) {
        val directory = modelDirectory(context)
        for (model in requiredFiles) {
            val destination = File(directory, model.fileName)
            if (destination.isFile && destination.length() in 1..model.maxBytes &&
                sha256(destination) == model.sha256
            ) continue

            destination.delete()
            val temporary = File(directory, model.fileName + ".part")
            if (temporary.length() !in 0..model.maxBytes) temporary.delete()

            val connection = (URL(BASE_URL + model.fileName + "?download=true")
                .openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 20_000
                readTimeout = 60_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Kula-AI-Video-Describer")
            }

            try {
                val requestedOffset = temporary.length()
                if (requestedOffset > 0L) {
                    connection.setRequestProperty("Range", "bytes=$requestedOffset-")
                }
                connection.connect()
                val status = connection.responseCode
                check(status == 200 || (status == 206 && requestedOffset > 0L)) {
                    "Model download failed (HTTP $status)."
                }

                // Some hosting/CDN layers ignore Range. In that case restart safely.
                val append = status == 206
                val offset = if (append) requestedOffset else 0L
                if (append) {
                    val range = connection.getHeaderField("Content-Range")
                        ?: error("Resumed model response has no Content-Range header.")
                    val rangeStart = Regex("^bytes (\\d+)-\\d+/(?:\\d+|\\*)$")
                        .matchEntire(range)?.groupValues?.get(1)?.toLongOrNull()
                    check(rangeStart == requestedOffset) {
                        "Resumed model response starts at the wrong byte."
                    }
                }

                val declaredLength = connection.contentLengthLong
                check(declaredLength < 0L || offset + declaredLength <= model.maxBytes) {
                    "Model file is larger than the allowed limit."
                }
                if (!append) temporary.delete()

                var downloadedThisRequest = 0L
                connection.inputStream.use { input ->
                    FileOutputStream(temporary, append).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            downloadedThisRequest += count
                            val totalDownloaded = offset + downloadedThisRequest
                            check(totalDownloaded <= model.maxBytes) {
                                "Model download exceeded its size limit."
                            }
                            output.write(buffer, 0, count)
                            onProgress(
                                model.fileName,
                                totalDownloaded,
                                if (declaredLength >= 0L) offset + declaredLength else -1L
                            )
                        }
                        output.fd.sync()
                    }
                }
                check(temporary.length() > 0L) { "The downloaded model file is empty." }
                check(temporary.length() <= model.maxBytes) {
                    "Model download exceeded its size limit."
                }
                check(sha256(temporary) == model.sha256) {
                    "SHA-256 verification failed for ${model.fileName}."
                }
                check(temporary.renameTo(destination)) {
                    "Could not finalize downloaded model ${model.fileName}."
                }
            } finally {
                connection.disconnect()
                // Keep a bounded .part file after network/interruption errors so the
                // next attempt can resume it. A verified file is renamed above.
                if (temporary.length() > model.maxBytes) temporary.delete()
            }
        }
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
