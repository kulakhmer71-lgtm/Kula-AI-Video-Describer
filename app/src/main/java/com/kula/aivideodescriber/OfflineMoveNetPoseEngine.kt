package com.kula.aivideodescriber

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.IntBuffer
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * CPU ONNX inference adapter for the pinned MoveNet MultiPose model.
 *
 * The graph signature is inspected at runtime instead of assuming an input
 * name, tensor type, or fixed spatial dimensions. Only documented NHWC RGB
 * UINT8/INT32 inputs and FLOAT [1,6,56] outputs are accepted.
 */
class OfflineMoveNetPoseEngine(context: Context) : AutoCloseable {
    private data class PreparedInput(
        val pixels: IntArray,
        val transform: MoveNetMultiPoseDecoder.CoordinateTransform
    )

    private val environment = OrtEnvironment.getEnvironment()
    private val session: OrtSession
    private val inputName: String
    private val inputType: OnnxJavaType
    private val inputWidth: Int
    private val inputHeight: Int

    init {
        check(OfflineMoveNetModelStore.isInstalled(context)) {
            "The verified MoveNet model is not installed."
        }
        val options = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(2)
            setInterOpNumThreads(1)
        }
        session = try {
            environment.createSession(
                OfflineMoveNetModelStore.modelFile(context).absolutePath,
                options
            )
        } finally {
            options.close()
        }

        try {
            check(session.inputInfo.size == 1) {
                "MoveNet graph must have exactly one input."
            }
            check(session.outputInfo.size == 1) {
                "MoveNet graph must have exactly one output."
            }
            val inputNode = session.inputInfo.values.single()
            inputName = inputNode.name
            val tensorInfo = inputNode.info as? TensorInfo
                ?: error("MoveNet input is not a tensor.")
            inputType = tensorInfo.type
            check(inputType == OnnxJavaType.UINT8 || inputType == OnnxJavaType.INT32) {
                "Unsupported MoveNet input element type: $inputType."
            }
            val shape = tensorInfo.shape
            check(shape.size == 4 && (shape[0] == 1L || shape[0] == -1L) &&
                (shape[3] == 3L || shape[3] == -1L)
            ) { "MoveNet input must use NHWC RGB layout." }
            inputHeight = resolveSpatialDimension(shape[1])
            inputWidth = resolveSpatialDimension(shape[2])

            val outputInfo = session.outputInfo.values.single().info as? TensorInfo
                ?: error("MoveNet output is not a tensor.")
            check(outputInfo.type == OnnxJavaType.FLOAT) {
                "MoveNet output must be float32."
            }
            val outputShape = outputInfo.shape
            check(outputShape.contentEquals(longArrayOf(1L, 6L, 56L))) {
                "Unexpected MoveNet output signature: ${outputShape.contentToString()}."
            }
        } catch (error: Throwable) {
            session.close()
            throw error
        }
    }

    /** Run one frame. Call on a worker thread; source bitmap remains caller-owned. */
    fun detect(source: Bitmap): List<MoveNetMultiPoseDecoder.DetectedPerson> {
        require(!source.isRecycled && source.width > 0 && source.height > 0)
        require(source.width.toLong() * source.height <= 16_000_000L) {
            "Source frame is too large for bounded pose preprocessing."
        }
        val prepared = prepareInput(source)
        val tensor = createInputTensor(prepared.pixels)
        try {
            session.run(mapOf(inputName to tensor)).use { result ->
                val output = result.get(0) as? OnnxTensor
                    ?: error("MoveNet returned a non-tensor output.")
                val shape = output.info.shape
                val buffer = output.floatBuffer
                val values = FloatArray(buffer.remaining())
                buffer.get(values)
                return MoveNetMultiPoseDecoder.decode(
                    values = values,
                    shape = shape,
                    coordinateTransform = prepared.transform
                )
            }
        } finally {
            tensor.close()
            prepared.pixels.fill(0)
        }
    }

    /** Run inference and conservatively associate the detections with prior frames. */
    fun detectAndTrack(
        source: Bitmap,
        timestampMs: Long,
        tracker: MoveNetPoseTrackAssociator
    ): List<OfflinePoseMovementAnalyzer.PoseFrame> =
        tracker.associate(timestampMs, detect(source))

    private fun resolveSpatialDimension(dimension: Long): Int {
        val resolved = if (dimension > 0L) dimension.toInt() else 256
        require(resolved in 32..512 && resolved % 32 == 0) {
            "Unsupported MoveNet input dimension: $dimension."
        }
        return resolved
    }

    private fun prepareInput(source: Bitmap): PreparedInput {
        val scale = min(
            inputWidth.toFloat() / source.width,
            inputHeight.toFloat() / source.height
        )
        val resizedWidth = (source.width * scale).roundToInt().coerceIn(1, inputWidth)
        val resizedHeight = (source.height * scale).roundToInt().coerceIn(1, inputHeight)
        val padLeft = (inputWidth - resizedWidth) / 2
        val padTop = (inputHeight - resizedHeight) / 2

        val canvasBitmap = Bitmap.createBitmap(
            inputWidth, inputHeight, Bitmap.Config.ARGB_8888
        )
        try {
            val canvas = Canvas(canvasBitmap)
            canvas.drawColor(Color.BLACK)
            val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
            canvas.drawBitmap(
                source,
                null,
                RectF(
                    padLeft.toFloat(),
                    padTop.toFloat(),
                    (padLeft + resizedWidth).toFloat(),
                    (padTop + resizedHeight).toFloat()
                ),
                paint
            )
            val pixels = IntArray(inputWidth * inputHeight)
            canvasBitmap.getPixels(pixels, 0, inputWidth, 0, 0, inputWidth, inputHeight)
            return PreparedInput(
                pixels = pixels,
                transform = MoveNetMultiPoseDecoder.CoordinateTransform(
                    inputWidth = inputWidth,
                    inputHeight = inputHeight,
                    resizedWidth = resizedWidth,
                    resizedHeight = resizedHeight,
                    padLeft = padLeft,
                    padTop = padTop
                )
            )
        } finally {
            canvasBitmap.recycle()
        }
    }

    private fun createInputTensor(pixels: IntArray): OnnxTensor {
        val shape = longArrayOf(1L, inputHeight.toLong(), inputWidth.toLong(), 3L)
        return when (inputType) {
            OnnxJavaType.UINT8 -> {
                val buffer = ByteBuffer.allocateDirect(pixels.size * 3)
                    .order(ByteOrder.nativeOrder())
                pixels.forEach { pixel ->
                    buffer.put(((pixel shr 16) and 0xff).toByte())
                    buffer.put(((pixel shr 8) and 0xff).toByte())
                    buffer.put((pixel and 0xff).toByte())
                }
                buffer.rewind()
                OnnxTensor.createTensor(environment, buffer, shape, OnnxJavaType.UINT8)
            }
            OnnxJavaType.INT32 -> {
                val bytes = ByteBuffer.allocateDirect(pixels.size * 3 * Int.SIZE_BYTES)
                    .order(ByteOrder.nativeOrder())
                val buffer: IntBuffer = bytes.asIntBuffer()
                pixels.forEach { pixel ->
                    buffer.put((pixel shr 16) and 0xff)
                    buffer.put((pixel shr 8) and 0xff)
                    buffer.put(pixel and 0xff)
                }
                buffer.rewind()
                OnnxTensor.createTensor(environment, buffer, shape)
            }
            else -> error("Unsupported MoveNet input type: $inputType.")
        }
    }

    override fun close() {
        session.close()
    }
}
