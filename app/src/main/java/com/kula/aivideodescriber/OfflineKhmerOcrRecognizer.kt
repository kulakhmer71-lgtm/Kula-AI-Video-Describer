package com.kula.aivideodescriber

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File
import java.nio.FloatBuffer

/**
 * Runs the pinned SVTRv2 CTC graph on an already-cropped, upright text line.
 *
 * Text-box detection, perspective cropping and page reading order are separate stages;
 * this class deliberately does not pretend a whole video frame is an OCR line.
 */
class OfflineKhmerOcrRecognizer(context: Context) : AutoCloseable {
    private val environment = OrtEnvironment.getEnvironment()
    private val session: OrtSession
    private val inputName: String
    private val charset: List<String>

    init {
        check(OfflineOcrModelStore.isInstalled(context)) {
            context.getString(R.string.offline_ocr_verification_failed)
        }
        val directory = OfflineOcrModelStore.modelDirectory(context)
        val dictionary = OfflineOcrModelStore.requiredFiles.single { !it.isOnnx }
        charset = KhmerCtcDecoder.readCharset(
            File(directory, dictionary.fileName).readText(Charsets.UTF_8)
        )
        check(charset.size == 212) { "Unexpected Khmer OCR dictionary size: ${charset.size}." }

        val model = OfflineOcrModelStore.requiredFiles.single {
            it.isOnnx && it.fileName.contains("rec_svtrv2")
        }
        val options = OrtSession.SessionOptions().apply { setIntraOpNumThreads(2) }
        try {
            session = environment.createSession(File(directory, model.fileName).absolutePath, options)
        } finally {
            options.close()
        }
        inputName = session.inputNames.firstOrNull()
            ?: throw IllegalStateException("SVTRv2 graph has no input.")
        check(session.outputNames.isNotEmpty()) { "SVTRv2 graph has no output." }
    }

    /** Recognise one upright text-line crop. Call from a worker thread. */
    fun recognizeLine(line: Bitmap): KhmerCtcDecoder.Result {
        require(line.width > 0 && line.height > 0) { "Text-line image is empty." }
        // Match Anaksor's recognition crop margin: 10% horizontally and 16% vertically.
        // A clean white margin keeps Khmer dependent vowels/subscripts from being clipped.
        val padX = (line.width * 0.10f).toInt().coerceAtLeast(1)
        val padY = (line.height * 0.16f).toInt().coerceAtLeast(1)
        val padded = Bitmap.createBitmap(
            line.width + padX * 2, line.height + padY * 2, Bitmap.Config.ARGB_8888
        )
        Canvas(padded).apply {
            drawColor(Color.WHITE)
            drawBitmap(line, padX.toFloat(), padY.toFloat(), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        val (width, height) = inputSizeFor(padded.width, padded.height)
        val scaled = Bitmap.createScaledBitmap(padded, width, height, true)
        try {
            val pixels = IntArray(width * height)
            scaled.getPixels(pixels, 0, width, 0, 0, width, height)
            val input = FloatArray(3 * width * height)
            val plane = width * height
            for (i in pixels.indices) {
                val pixel = pixels[i]
                input[i] = (((pixel shr 16) and 0xff) / 255f - 0.5f) / 0.5f
                input[plane + i] = (((pixel shr 8) and 0xff) / 255f - 0.5f) / 0.5f
                input[2 * plane + i] = ((pixel and 0xff) / 255f - 0.5f) / 0.5f
            }

            val shape = longArrayOf(1, 3, height.toLong(), width.toLong())
            OnnxTensor.createTensor(environment, FloatBuffer.wrap(input), shape).use { tensor ->
                session.run(mapOf(inputName to tensor)).use { result ->
                    val output = result.get(0) as? OnnxTensor
                        ?: throw IllegalStateException("SVTRv2 output is not a tensor.")
                    output.use {
                        val outputShape = it.info.shape
                        check(outputShape.size == 3 && outputShape[0] == 1L) {
                            "Unexpected SVTRv2 CTC output shape: ${outputShape.contentToString()}."
                        }
                        val timeSteps = outputShape[1].toInt()
                        val classCount = outputShape[2].toInt()
                        val buffer = it.floatBuffer
                        val probabilities = FloatArray(buffer.remaining())
                        buffer.get(probabilities)
                        return KhmerCtcDecoder.decode(
                            probabilities, timeSteps, classCount, charset
                        )
                    }
                }
            }
        } finally {
            if (scaled !== padded) scaled.recycle()
            padded.recycle()
        }
    }

    override fun close() {
        session.close()
    }

    companion object {
        /** Returns (width, height) using the upstream SVTRv2 aspect-ratio buckets. */
        internal fun inputSizeFor(sourceWidth: Int, sourceHeight: Int): Pair<Int, Int> {
            require(sourceWidth > 0 && sourceHeight > 0)
            val ratio = (sourceWidth.toDouble() / sourceHeight).let {
                kotlin.math.round(it).toInt().coerceIn(1, 20)
            }
            val buckets = arrayOf(
                64 to 64,
                96 to 48,
                144 to 48,
                192 to 48
            )
            return if (ratio <= buckets.size) buckets[ratio - 1]
            else (48 * ratio) to 48
        }
    }
}
