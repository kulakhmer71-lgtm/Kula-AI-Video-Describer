package com.kula.aivideodescriber

import android.content.Context
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession

/**
 * Opens each downloaded OCR graph once to verify that ONNX Runtime can parse it.
 * This is a model-load smoke test only; it does not run OCR inference.
 */
object OfflineOcrModelDiagnostics {
    fun inspect(context: Context): String {
        check(OfflineOcrModelStore.isInstalled(context)) {
            context.getString(R.string.offline_ocr_verification_failed)
        }

        val environment = OrtEnvironment.getEnvironment()
        return OfflineOcrModelStore.requiredFiles.mapIndexed { index, model ->
            val path = java.io.File(
                OfflineOcrModelStore.modelDirectory(context),
                model.fileName
            ).absolutePath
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
        }.joinToString("\n")
    }
}
