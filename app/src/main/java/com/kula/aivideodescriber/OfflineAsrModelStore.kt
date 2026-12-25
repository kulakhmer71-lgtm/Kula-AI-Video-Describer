package com.kula.aivideodescriber

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Installs the official Karna-base ONNX bundle into app-private storage.
 *
 * The model is fetched from a pinned Hugging Face revision. Its manifest lists
 * SHA-256 hashes for every payload file; no graph or vocabulary is accepted
 * until its digest matches that manifest.
 *
 * This is a large optional download (the ONNX graph is hundreds of MB). It is
 * deliberately not bundled in the APK and must be invoked from a worker thread.
 */
object OfflineAsrModelStore {
    private const val REPOSITORY = "Netra-Lab/karna-base"
    private const val REVISION = "c4fa72e8a6a3b4eda3f2ff3fa45fea6667586208"
    private const val MODEL_FOLDER = "onnx"
    private const val CONFIG_NAME = "netra-model.json"
    private const val MAX_CONFIG_BYTES = 256L * 1024L
    private const val MAX_MODEL_BYTES = 512L * 1024L * 1024L
    private const val MAX_VOCAB_BYTES = 8L * 1024L * 1024L

    data class DownloadProgress(
        val fileName: String,
        val downloadedBytes: Long,
        val totalBytes: Long
    )

    data class ModelBundle(
        val directory: File,
        val modelFile: File,
        val vocabularyFile: File,
        val sampleRateHz: Int,
        val epsilon: Float,
        val convolutionLayers: List<Triple<Int, Int, Int>>,
        val vocabularySize: Int,
        val modelRevision: String
    )

    fun modelDirectory(context: Context): File =
        File(context.filesDir, "offline-models/karna-base").apply { mkdirs() }

    fun isInstalled(context: Context): Boolean =
        runCatching { inspectInstalled(context) }.isSuccess

    fun inspectInstalled(context: Context): ModelBundle {
        val directory = modelDirectory(context)
        val configFile = File(directory, CONFIG_NAME)
        require(configFile.isFile && configFile.length() in 1..MAX_CONFIG_BYTES) {
            "Karna model manifest is missing."
        }
        val config = JSONObject(configFile.readText(Charsets.UTF_8))
        require(config.optString("format") == "netra-bundle" &&
            config.optInt("format_version") == 1
        ) { "Unsupported Karna model bundle format." }

        val files = config.optJSONObject("files")
            ?: throw IllegalStateException("Karna model manifest has no file checksums.")
        val graphs = config.getJSONObject("graphs")
        val graphName = safeRelativePath(graphs.getString("model"))
        val components = config.getJSONObject("components")
        val sampleRate = components.getJSONObject("preprocess").optInt("sample_rate", 16_000)
        val epsilon = components.getJSONObject("preprocess").optDouble("eps", 1e-7).toFloat()
        val vocabName = safeRelativePath(
            components.getJSONObject("tokenizer").getString("vocab")
        )

        val graphFile = verifiedPayload(directory, graphName, files, MAX_MODEL_BYTES)
        val vocabFile = verifiedPayload(directory, vocabName, files, MAX_VOCAB_BYTES)
        val vocabJson = JSONObject("{\"pieces\":[]}").let {
            // The official vocab.json is a JSON array, not an object.
            org.json.JSONArray(vocabFile.readText(Charsets.UTF_8))
        }
        require(vocabJson.length() in 9_000..10_000) {
            "Karna vocabulary has an unexpected number of tokens."
        }

        val convLayersJson = components.getJSONObject("frontend").getJSONArray("conv_layers")
        val convLayers = (0 until convLayersJson.length()).map { index ->
            val layer = convLayersJson.getJSONArray(index)
            require(layer.length() == 3) { "Invalid Karna convolution layer definition." }
            Triple(layer.getInt(0), layer.getInt(1), layer.getInt(2))
        }
        require(sampleRate == 16_000 && epsilon > 0f && convLayers.size == 7) {
            "Karna preprocessing configuration is not supported."
        }

        return ModelBundle(
            directory = directory,
            modelFile = graphFile,
            vocabularyFile = vocabFile,
            sampleRateHz = sampleRate,
            epsilon = epsilon,
            convolutionLayers = convLayers,
            vocabularySize = vocabJson.length(),
            modelRevision = REVISION
        )
    }

    /**
     * Downloads the pinned manifest first, then only the whole-utterance graph
     * and vocabulary required for on-device inference. Call on a worker thread.
     */
    fun download(
        context: Context,
        onProgress: (DownloadProgress) -> Unit = {}
    ): ModelBundle {
        val directory = modelDirectory(context)
        val configFile = File(directory, CONFIG_NAME)
        if (!configFile.isFile || configFile.length() !in 1..MAX_CONFIG_BYTES) {
            downloadFile(
                CONFIG_NAME,
                configFile,
                expectedSha256 = null,
                maxBytes = MAX_CONFIG_BYTES,
                onProgress = onProgress
            )
        }

        val config = JSONObject(configFile.readText(Charsets.UTF_8))
        require(config.optString("format") == "netra-bundle" &&
            config.optInt("format_version") == 1
        ) { "Unsupported Karna model bundle format." }
        val files = config.optJSONObject("files")
            ?: throw IllegalStateException("Karna model manifest has no file checksums.")
        val graphName = safeRelativePath(config.getJSONObject("graphs").getString("model"))
        val vocabName = safeRelativePath(
            config.getJSONObject("components").getJSONObject("tokenizer").getString("vocab")
        )

        for (relative in listOf(graphName, vocabName)) {
            val hash = files.optString(relative)
            require(hash.matches(Regex("^[0-9a-fA-F]{64}$"))) {
                "The pinned Karna manifest has no valid SHA-256 for $relative."
            }
            val limit = if (relative == graphName) MAX_MODEL_BYTES else MAX_VOCAB_BYTES
            val destination = File(directory, relative)
            if (destination.isFile && destination.length() in 1..limit &&
                sha256(destination).equals(hash, ignoreCase = true)
            ) continue
            downloadFile(relative, destination, hash, limit, onProgress)
        }

        return inspectInstalled(context)
    }

    private fun verifiedPayload(
        directory: File,
        relative: String,
        files: JSONObject,
        maxBytes: Long
    ): File {
        val expected = files.optString(relative)
        require(expected.matches(Regex("^[0-9a-fA-F]{64}$"))) {
            "Karna manifest has no valid SHA-256 for $relative."
        }
        val file = File(directory, relative)
        require(file.isFile && file.length() in 1..maxBytes) {
            "Karna model file is missing or exceeds its size limit: $relative."
        }
        require(sha256(file).equals(expected, ignoreCase = true)) {
            "Karna model file failed SHA-256 verification: $relative."
        }
        return file
    }

    private fun downloadFile(
        relative: String,
        destination: File,
        expectedSha256: String?,
        maxBytes: Long,
        onProgress: (DownloadProgress) -> Unit
    ) {
        val safeName = safeRelativePath(relative)
        destination.parentFile?.mkdirs()
        val partial = File(destination.parentFile, destination.name + ".part")
        if (partial.length() !in 0..maxBytes) partial.delete()

        val encodedPath = safeName.split("/").joinToString("/") { segment ->
            java.net.URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
        }
        val url = URL(
            "https://huggingface.co/$REPOSITORY/resolve/$REVISION/$MODEL_FOLDER/$encodedPath?download=true"
        )
        val connection = (url.openConnection() as HttpURLConnection).apply {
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
                "Karna model download failed for $relative (HTTP $status)."
            }

            val append = status == 206
            val offset = if (append) requestedOffset else 0L
            if (append) {
                val range = connection.getHeaderField("Content-Range")
                    ?: error("Resumed Karna download has no Content-Range header.")
                val start = Regex("^bytes (\\d+)-\\d+/(?:\\d+|\\*)$")
                    .matchEntire(range)?.groupValues?.get(1)?.toLongOrNull()
                check(start == requestedOffset) {
                    "Resumed Karna download starts at the wrong byte."
                }
            }

            val declaredLength = connection.contentLengthLong
            check(declaredLength < 0L || offset + declaredLength <= maxBytes) {
                "Karna model file exceeds its configured size limit: $relative."
            }
            if (!append) partial.delete()

            var transferred = 0L
            connection.inputStream.use { input ->
                FileOutputStream(partial, append).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        transferred += count
                        val total = offset + transferred
                        check(total <= maxBytes) {
                            "Karna model download exceeded its size limit: $relative."
                        }
                        output.write(buffer, 0, count)
                        onProgress(
                            DownloadProgress(
                                fileName = relative,
                                downloadedBytes = total,
                                totalBytes = if (declaredLength >= 0L) offset + declaredLength else -1L
                            )
                        )
                    }
                    output.fd.sync()
                }
            }

            require(partial.length() in 1..maxBytes) {
                "Karna model download is empty or too large: $relative."
            }
            if (expectedSha256 != null) {
                require(sha256(partial).equals(expectedSha256, ignoreCase = true)) {
                    "Karna model SHA-256 verification failed: $relative."
                }
            }
            destination.delete()
            check(partial.renameTo(destination)) {
                "Could not finalize Karna model file: $relative."
            }
        } finally {
            connection.disconnect()
            if (partial.length() > maxBytes) partial.delete()
        }
    }

    private fun safeRelativePath(path: String): String {
        require(path.isNotBlank() && !path.startsWith("/") &&
            path.split("/").none { it.isBlank() || it == "." || it == ".." } &&
            !path.contains('\\')
        ) { "Invalid model path in Karna manifest." }
        return path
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
