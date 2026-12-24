package com.kula.aivideodescriber

import android.content.Context
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File

/**
 * Opens the downloaded OCR ONNX graphs to verify that ONNX Runtime can parse them.
 * The Khmer character dictionary is verified as a text asset, not opened as a graph.
 * This is a model-load smoke test only; it does not run OCR inference.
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
                        val inputs = session.inputNames.sorted().joinToString()
                        val outputs = session.outputNames.sorted().joinToString()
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
        val dictionaryEntries = dictionaryFile.readLines(Charsets.UTF_8).size
        return (graphResults + "${dictionary.fileName}: $dictionaryEntries entries verified")
            .joinToString("\n")
    }
}
