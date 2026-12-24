package com.kula.aivideodescriber

import android.content.Context
import android.graphics.Bitmap
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Offline two-stage OCR for a single bitmap: Mobile DBNet++ text-region proposals,
 * then SVTRv2 recognition. The lightweight post-processor returns axis-aligned boxes;
 * highly rotated/curved text and full page-layout reconstruction remain future work.
 */
class OfflineKhmerOcrEngine(context: Context) : AutoCloseable {
    data class LineResult(val text: String, val confidence: Float, val bounds: android.graphics.Rect)

    private val environment = OrtEnvironment.getEnvironment()
    private val detector: OrtSession
    private val detectorInput: String
    private val recognizer = OfflineKhmerOcrRecognizer(context)

    init {
        check(OfflineOcrModelStore.isInstalled(context)) {
            context.getString(R.string.offline_ocr_verification_failed)
        }
        val model = OfflineOcrModelStore.requiredFiles.single {
            it.isOnnx && it.fileName.contains("det_repvit_dbpp")
        }
        val options = OrtSession.SessionOptions().apply { setIntraOpNumThreads(2) }
        try {
            detector = environment.createSession(
                File(OfflineOcrModelStore.modelDirectory(context), model.fileName).absolutePath,
                options
            )
        } finally {
            options.close()
        }
        detectorInput = detector.inputNames.firstOrNull()
            ?: throw IllegalStateException("DBNet++ graph has no input.")
        check(detector.outputNames.isNotEmpty()) { "DBNet++ graph has no output." }
    }

    /** Recognise text regions in a bitmap. Run on a worker thread. */
    fun recognize(bitmap: Bitmap, maxLines: Int = 80, minRecognitionConfidence: Float = 0.65f): List<LineResult> {
        require(bitmap.width > 0 && bitmap.height > 0)
        require(maxLines in 1..300)
        require(minRecognitionConfidence in 0f..1f)
        val boxes = detectBoxes(bitmap).take(maxLines)
        return boxes.mapNotNull { box ->
            val crop = Bitmap.createBitmap(bitmap, box.left, box.top, box.width(), box.height())
            try {
                val result = recognizer.recognizeLine(crop)
                if (result.text.isBlank() || result.confidence < minRecognitionConfidence) null
                else LineResult(result.text, result.confidence, android.graphics.Rect(box))
            } finally {
                if (crop !== bitmap) crop.recycle()
            }
        }
    }

    private fun detectBoxes(source: Bitmap): List<android.graphics.Rect> {
        val longSide = max(source.width, source.height)
        val shortSide = min(source.width, source.height)
        val scale = when {
            longSide > 1280 -> 1280f / longSide
            longSide < 736 -> 736f / longSide
            else -> 1f
        }
        val inputWidth = max(32, ((source.width * scale / 32f).roundToInt()) * 32)
        val inputHeight = max(32, ((source.height * scale / 32f).roundToInt()) * 32)
        val scaled = Bitmap.createScaledBitmap(source, inputWidth, inputHeight, true)
        try {
            val pixels = IntArray(inputWidth * inputHeight)
            scaled.getPixels(pixels, 0, inputWidth, 0, 0, inputWidth, inputHeight)
            val plane = inputWidth * inputHeight
            val input = FloatArray(plane * 3)
            // Upstream detector was trained on BGR with ImageNet mean/std.
            val mean = floatArrayOf(0.485f, 0.456f, 0.406f)
            val std = floatArrayOf(0.229f, 0.224f, 0.225f)
            for (i in pixels.indices) {
                val p = pixels[i]
                val b = (p and 0xff) / 255f
                val g = ((p shr 8) and 0xff) / 255f
                val r = ((p shr 16) and 0xff) / 255f
                input[i] = (b - mean[0]) / std[0]
                input[plane + i] = (g - mean[1]) / std[1]
                input[2 * plane + i] = (r - mean[2]) / std[2]
            }
            val shape = longArrayOf(1, 3, inputHeight.toLong(), inputWidth.toLong())
            OnnxTensor.createTensor(environment, FloatBuffer.wrap(input), shape).use { tensor ->
                detector.run(mapOf(detectorInput to tensor)).use { result ->
                    val output = result.get(0) as? OnnxTensor
                        ?: throw IllegalStateException("DBNet++ output is not a tensor.")
                    output.use {
                        val outputShape = it.info.shape
                        check(outputShape.size == 4 && outputShape[0] == 1L && outputShape[1] == 1L) {
                            "Unexpected DBNet++ probability map: ${outputShape.contentToString()}."
                        }
                        val mapHeight = outputShape[2].toInt()
                        val mapWidth = outputShape[3].toInt()
                        val buffer = it.floatBuffer
                        val probabilities = FloatArray(buffer.remaining())
                        buffer.get(probabilities)
                        return boxesFromProbabilityMap(
                            probabilities, mapWidth, mapHeight, source.width, source.height
                        )
                    }
                }
            }
        } finally {
            if (scaled !== source) scaled.recycle()
        }
    }

    override fun close() {
        detector.close()
        recognizer.close()
    }

    companion object {
        internal fun boxesFromProbabilityMap(
            probabilities: FloatArray,
            width: Int,
            height: Int,
            sourceWidth: Int,
            sourceHeight: Int,
            threshold: Float = 0.3f,
            boxThreshold: Float = 0.5f
        ): List<android.graphics.Rect> {
            require(width > 0 && height > 0 && sourceWidth > 0 && sourceHeight > 0)
            require(probabilities.size == width * height)
            val visited = BooleanArray(probabilities.size)
            val queue = IntArray(probabilities.size)
            val boxes = ArrayList<android.graphics.Rect>()
            for (start in probabilities.indices) {
                if (visited[start] || probabilities[start] <= threshold) continue
                var head = 0
                var tail = 0
                queue[tail++] = start
                visited[start] = true
                var minX = start % width
                var maxX = minX
                var minY = start / width
                var maxY = minY
                var sum = 0.0
                var count = 0
                while (head < tail) {
                    val index = queue[head++]
                    val x = index % width
                    val y = index / width
                    sum += probabilities[index]
                    count++
                    minX = min(minX, x); maxX = max(maxX, x)
                    minY = min(minY, y); maxY = max(maxY, y)
                    for (dy in -1..1) for (dx in -1..1) {
                        if (dx == 0 && dy == 0) continue
                        val nx = x + dx
                        val ny = y + dy
                        if (nx !in 0 until width || ny !in 0 until height) continue
                        val next = ny * width + nx
                        if (!visited[next] && probabilities[next] > threshold) {
                            visited[next] = true
                            queue[tail++] = next
                        }
                    }
                }
                if (count < 3 || sum / count < boxThreshold) continue
                val boxWidth = maxX - minX + 1
                val boxHeight = maxY - minY + 1
                val unclip = (boxWidth.toDouble() * boxHeight * 1.5 /
                    (2.0 * (boxWidth + boxHeight))).roundToInt()
                val left = (((minX - unclip).toFloat() / width) * sourceWidth).roundToInt()
                    .coerceIn(0, sourceWidth - 1)
                val top = (((minY - unclip).toFloat() / height) * sourceHeight).roundToInt()
                    .coerceIn(0, sourceHeight - 1)
                val right = (((maxX + 1 + unclip).toFloat() / width) * sourceWidth).roundToInt()
                    .coerceIn(left + 1, sourceWidth)
                val bottom = (((maxY + 1 + unclip).toFloat() / height) * sourceHeight).roundToInt()
                    .coerceIn(top + 1, sourceHeight)
                boxes.add(android.graphics.Rect(left, top, right, bottom))
            }
            return boxes.sortedWith(compareBy<android.graphics.Rect> { it.top }.thenBy { it.left })
        }
    }
}
