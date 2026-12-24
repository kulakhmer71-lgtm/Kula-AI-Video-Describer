package com.kula.aivideodescriber

import android.content.Context
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File

/**
 * Opens the downloaded OCR ONNX graphs and checks their tensor signatures.
 * The Khmer character dictionary is verified as a text asset, not opened as a graph.
 * This is a model-load and contract smoke test; it does not run OCR inference.
 */
object OfflineOcrModelDiagnostics {
    fun inspect(context: Context): String {
        check(OfflineOcrModelStore.isInstalled(context)) {
            context.getString(R.string.offline_ocr_verification_failed)
        }

        val directory = OfflineOcrModelStore.modelDirectory(context)
        val environment = OrtEnvironment.getEnvironment()
        val graphResults = OfflineOcrModelStore.requiredFiles
            .filter { it.isOnnx }
            .mapIndexed { index, model ->
                val path = File(directory, model.fileName).absolutePath
                val options = OrtSession.SessionOptions()
                options.setIntraOpNumThreads(2)
                try {
                    environment.createSession(path, options).use { session ->
                        val inputs = describeNodes(session.inputInfo)
                        val outputs = describeNodes(session.outputInfo)
                        context.getString(
                            R.string.offline_ocr_graph_loaded,
                            index + 1,
                            inputs,
                            outputs
                        )
                    }
                } finally {
                    options.close()
                }
            }

        val dictionary = OfflineOcrModelStore.requiredFiles.single { !it.isOnnx }
        val dictionaryFile = File(directory, dictionary.fileName)
        val charset = KhmerCtcDecoder.readCharset(dictionaryFile.readText(Charsets.UTF_8))
        check(charset.size == 212) {
            "Khmer OCR charset mismatch: expected 212 classes including space, found ${charset.size}."
        }
        val dictionaryResult =
            "${dictionary.fileName}: ${charset.size - 1} dictionary entries + space verified"
        return (graphResults + dictionaryResult).joinToString("\n")
    }

    private fun describeNodes(nodes: Map<String, ai.onnxruntime.NodeInfo>): String =
        nodes.entries.joinToString("; ") { entry ->
            val info = entry.value.info
            val shape = runCatching {
                info.javaClass.getMethod("getShape").invoke(info) as? LongArray
            }.getOrNull()
            val type = runCatching {
                info.javaClass.getMethod("getType").invoke(info)?.toString()
            }.getOrNull()
            "${entry.key}: ${type ?: info.javaClass.simpleName} ${shape?.contentToString() ?: "shape unavailable"}"
        }
}
