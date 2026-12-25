package com.kula.aivideodescriber

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Downloads the pinned Netra English-to-Khmer ONNX bundle into private storage.
 * The immutable model manifest supplies SHA-256 values for every graph/tokenizer file.
 */
object OfflineNetraTranslationModelStore {
    private const val REPOSITORY = "Netra-Lab/Netra-NMT"
    private const val REVISION = "7c650316bdd92a7039383e7108cf066cb0b9d108"
    private const val MODEL_FOLDER = "model"
    private const val CONFIG_NAME = "netra-model.json"
    private const val MAX_CONFIG_BYTES = 256L * 1024L
    private const val MAX_GRAPH_BYTES = 256L * 1024L * 1024L
    private const val MAX_TOKENIZER_BYTES = 16L * 1024L * 1024L

    data class DownloadProgress(
        val fileName: String,
        val downloadedBytes: Long,
        val totalBytes: Long
    )

    data class ModelBundle(
        val directory: File,
        val encoderFile: File,
        val decoderFile: File,
        val tokenizerFile: File,
        val layers: Int,
        val heads: Int,
        val headDim: Int,
        val padId: Int,
        val bosId: Int,
        val eosId: Int,
        val maxInputTokens: Int,
        val targetLanguageMarker: String,
        val revision: String
    )

    fun modelDirectory(context: Context): File =
        File(context.filesDir, "offline-models/netra-nmt").apply { mkdirs() }

    fun isInstalled(context: Context): Boolean =
        runCatching { inspectInstalled(context) }.isSuccess

    fun inspectInstalled(context: Context): ModelBundle {
        val directory = modelDirectory(context)
        val configFile = File(directory, CONFIG_NAME)
        require(configFile.isFile && configFile.length() in 1..MAX_CONFIG_BYTES) {
            "Netra translation manifest is missing."
        }
        val config = JSONObject(configFile.readText(Charsets.UTF_8))
        require(config.optString("format") == "netra-bundle" ||
            config.has("graphs")
        ) { "Unsupported Netra translation bundle format." }

        val components = config.getJSONObject("components")
        val decoder = components.getJSONObject("decoder")
        val preprocess = components.getJSONObject("preprocess")
        val tokenizer = components.getJSONObject("tokenizer")
        val files = config.getJSONObject("files")
        val graphNames = cpuGraphNames(config)
        val encoderName = safeRelativePath(graphNames.getString("encoder"))
        val decoderName = safeRelativePath(graphNames.getString("decoder_step"))
        val tokenizerName = safeRelativePath(tokenizer.getString("model"))

        val encoder = verifiedPayload(directory, encoderName, files, MAX_GRAPH_BYTES)
        val decoderFile = verifiedPayload(directory, decoderName, files, MAX_GRAPH_BYTES)
        val tokenizerFile = verifiedPayload(directory, tokenizerName, files, MAX_TOKENIZER_BYTES)

        val markers = preprocess.getJSONObject("lang_markers")
        val targetMarker = markers.getString("km")
        require(targetMarker == "<2km>") { "Unexpected Netra Khmer target marker." }
        val layers = decoder.getInt("layers")
        val heads = decoder.getInt("heads")
        val headDim = decoder.getInt("head_dim")
        val maxInput = preprocess.getInt("max_len")
        require(layers in 1..16 && heads in 1..32 && headDim in 1..256 &&
            maxInput in 8..1024
        ) { "Netra decoder configuration is outside supported limits." }

        return ModelBundle(
            directory = directory,
            encoderFile = encoder,
            decoderFile = decoderFile,
            tokenizerFile = tokenizerFile,
            layers = layers,
            heads = heads,
            headDim = headDim,
            padId = decoder.getInt("pad_id"),
            bosId = decoder.getInt("bos_id"),
            eosId = decoder.getInt("eos_id"),
            maxInputTokens = maxInput,
            targetLanguageMarker = targetMarker,
            revision = REVISION
        )
    }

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
        require(config.has("graphs") && config.has("components") && config.has("files")) {
            "Netra translation manifest is incomplete."
        }
        val graphNames = cpuGraphNames(config)
        val components = config.getJSONObject("components")
        val required = listOf(
            safeRelativePath(graphNames.getString("encoder")),
            safeRelativePath(graphNames.getString("decoder_step")),
            safeRelativePath(components.getJSONObject("tokenizer").getString("model"))
        ).distinct()
        val files = config.getJSONObject("files")

        for (relative in required) {
            val hash = files.optString(relative)
            require(hash.matches(Regex("^[0-9a-fA-F]{64}$"))) {
                "Pinned Netra manifest has no valid SHA-256 for $relative."
            }
            val maxBytes = if (relative.endsWith(".onnx")) {
                MAX_GRAPH_BYTES
            } else {
                MAX_TOKENIZER_BYTES
            }
            val destination = File(directory, relative)
            if (destination.isFile && destination.length() in 1..maxBytes &&
                sha256(destination).equals(hash, ignoreCase = true)
            ) continue
            downloadFile(relative, destination, hash, maxBytes, onProgress)
        }
        return inspectInstalled(context)
    }

    fun delete(context: Context) {
        modelDirectory(context).deleteRecursively()
    }

    private fun cpuGraphNames(config: JSONObject): JSONObject {
        val graphs = JSONObject(config.getJSONObject("graphs").toString())
        val variants = config.optJSONObject("variants") ?: return graphs
        val keys = variants.keys()
        while (keys.hasNext()) {
            val variant = variants.getJSONObject(keys.next())
            val devices = variant.optJSONArray("devices") ?: continue
            if ((0 until devices.length()).any { devices.optString(it) == "cpu" }) {
                val overrides = variant.optJSONObject("graphs") ?: continue
                val overrideKeys = overrides.keys()
                while (overrideKeys.hasNext()) {
                    val key = overrideKeys.next()
                    graphs.put(key, overrides.getString(key))
                }
                break
            }
        }
        return graphs
    }

    private fun verifiedPayload(
        directory: File,
        relative: String,
        files: JSONObject,
        maxBytes: Long
    ): File {
        val expected = files.optString(relative)
        require(expected.matches(Regex("^[0-9a-fA-F]{64}$"))) {
            "Netra manifest has no valid SHA-256 for $relative."
        }
        val file = File(directory, relative)
        require(file.isFile && file.length() in 1..maxBytes) {
            "Netra model file is missing or too large: $relative."
        }
        require(sha256(file).equals(expected, ignoreCase = true)) {
            "Netra model file failed SHA-256 verification: $relative."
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
        val encodedPath = safeName.split("/").joinToString("/") { part ->
            java.net.URLEncoder.encode(part, "UTF-8").replace("+", "%20")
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
            if (requestedOffset > 0L) connection.setRequestProperty("Range", "bytes=$requestedOffset-")
            connection.connect()
            val status = connection.responseCode
            check(status == 200 || (status == 206 && requestedOffset > 0L)) {
                "Netra model download failed for $relative (HTTP $status)."
            }
            val append = status == 206
            val offset = if (append) requestedOffset else 0L
            if (append) {
                val range = connection.getHeaderField("Content-Range")
                    ?: error("Resumed Netra download has no Content-Range header.")
                val start = Regex("^bytes (\\d+)-\\d+/(?:\\d+|\\*)$")
                    .matchEntire(range)?.groupValues?.get(1)?.toLongOrNull()
                check(start == requestedOffset) { "Resumed Netra download starts at the wrong byte." }
            }
            val declaredLength = connection.contentLengthLong
            check(declaredLength < 0L || offset + declaredLength <= maxBytes) {
                "Netra model file exceeds its configured size limit: $relative."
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
                        check(total <= maxBytes) { "Netra model download exceeded its size limit: $relative." }
                        output.write(buffer, 0, count)
                        onProgress(
                            DownloadProgress(
                                relative,
                                total,
                                if (declaredLength >= 0L) offset + declaredLength else -1L
                            )
                        )
                    }
                    output.fd.sync()
                }
            }
            require(partial.length() in 1..maxBytes) { "Netra model download is empty or too large: $relative." }
            if (expectedSha256 != null) {
                require(sha256(partial).equals(expectedSha256, ignoreCase = true)) {
                    "Netra model SHA-256 verification failed: $relative."
                }
            }
            destination.delete()
            check(partial.renameTo(destination)) { "Could not finalize Netra model file: $relative." }
        } finally {
            connection.disconnect()
            if (partial.length() > maxBytes) partial.delete()
        }
    }

    private fun safeRelativePath(path: String): String {
        require(path.isNotBlank() && !path.startsWith("/") &&
            path.split("/").none { it.isBlank() || it == "." || it == ".." } &&
            !path.contains('\\')
        ) { "Invalid relative path in Netra manifest." }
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
