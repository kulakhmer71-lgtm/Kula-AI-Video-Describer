package com.kula.aivideodescriber

import android.content.Context
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import com.sentencepiece.Model
import com.sentencepiece.ResultBuilderImpl
import com.sentencepiece.Scoring
import com.sentencepiece.SentencePieceAlgorithm
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.CancellationException

/**
 * Experimental local English-to-Khmer translation using the pinned Netra-NMT
 * encoder/decoder ONNX graphs and its matching SentencePiece vocabulary.
 *
 * Translation is performed sentence-by-sentence. Original ASR timestamps are
 * preserved; they are not recalculated or treated as word-level alignment.
 */
class OfflineNetraTranslationEngine(context: Context) : AutoCloseable {
    data class SourceSegment(val startMs: Long, val endMs: Long, val text: String)
    data class TranslatedSegment(
        val startMs: Long,
        val endMs: Long,
        val sourceText: String,
        val translatedText: String
    )

    private val bundle = OfflineNetraTranslationModelStore.inspectInstalled(context)
    private val environment = OrtEnvironment.getEnvironment()
    private val encoder: OrtSession
    private val decoder: OrtSession
    private val tokenizer = Model.parseFrom(bundle.tokenizerFile.toPath())
    private val tokenizerAlgorithm = SentencePieceAlgorithm(true, Scoring.HIGHEST_SCORE)

    init {
        val options = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(2)
            setInterOpNumThreads(1)
        }
        try {
            encoder = environment.createSession(bundle.encoderFile.absolutePath, options)
            decoder = environment.createSession(bundle.decoderFile.absolutePath, options)
        } finally {
            options.close()
        }
        check(encoder.inputNames.containsAll(listOf("tokens", "mask")) &&
            encoder.outputNames.containsAll(listOf("cross_k", "cross_v"))
        ) { "Netra encoder graph has an unexpected input/output signature." }
        check(decoder.inputNames.containsAll(
            listOf("step_ids", "past_k", "past_v", "cross_k", "cross_v", "cross_mask")
        ) && decoder.outputNames.containsAll(listOf("logits", "present_k", "present_v"))) {
            "Netra decoder graph has an unexpected input/output signature."
        }
    }

    fun translateSegments(
        segments: List<SourceSegment>,
        isCancelled: () -> Boolean = { Thread.currentThread().isInterrupted }
    ): List<TranslatedSegment> {
        require(segments.isNotEmpty()) { "There are no recognized speech segments to translate." }
        val translated = ArrayList<TranslatedSegment>(segments.size)
        for (segment in segments) {
            if (isCancelled()) throw CancellationException("Offline translation was cancelled.")
            val source = segment.text.trim()
            if (source.isBlank()) continue
            val output = translateSentence(source, isCancelled)
            translated += TranslatedSegment(
                startMs = segment.startMs,
                endMs = segment.endMs,
                sourceText = source,
                translatedText = output
            )
        }
        return translated
    }

    private fun translateSentence(
        sourceText: String,
        isCancelled: () -> Boolean
    ): String {
        val normalized = Normalizer.normalize(sourceText, Normalizer.Form.NFC)
            .replace(Regex("\\s+"), " ")
            .trim()
            .lowercase(Locale.ROOT)
        val inputText = "${bundle.targetLanguageMarker} $normalized"
        val inputIds = tokenizer.encodeNormalized(inputText, tokenizerAlgorithm)
            .take(bundle.maxInputTokens)
            .map(Int::toLong)
            .toLongArray()
        require(inputIds.isNotEmpty()) { "Speech segment produced no tokenizer IDs." }

        val encoded = encodeSource(inputIds)
        val pastShape = longArrayOf(
            bundle.layers.toLong(), 1L, bundle.heads.toLong(), 0L, bundle.headDim.toLong()
        )
        var pastK = FloatArray(0)
        var pastV = FloatArray(0)
        var pastKShape = pastShape
        var pastVShape = pastShape
        var token = bundle.bosId
        val outputIds = ArrayList<Int>(MAX_NEW_TOKENS)

        try {
            repeat(MAX_NEW_TOKENS) {
                if (isCancelled()) throw CancellationException("Offline translation was cancelled.")
                val step = decodeStep(
                    token = token,
                    pastK = pastK,
                    pastKShape = pastKShape,
                    pastV = pastV,
                    pastVShape = pastVShape,
                    crossK = encoded.crossK,
                    crossKShape = encoded.crossKShape,
                    crossV = encoded.crossV,
                    crossVShape = encoded.crossVShape,
                    crossMask = encoded.crossMask,
                    crossMaskShape = encoded.crossMaskShape
                )
                token = step.nextToken
                if (token == bundle.eosId) return decodeKhmer(outputIds)
                if (token != bundle.padId && token != bundle.bosId) outputIds += token
                pastK = step.presentK
                pastV = step.presentV
                pastKShape = step.presentKShape
                pastVShape = step.presentVShape
            }
        } finally {
            encoded.close()
        }
        return decodeKhmer(outputIds)
    }

    private data class EncodedSource(
        val crossK: FloatArray,
        val crossKShape: LongArray,
        val crossV: FloatArray,
        val crossVShape: LongArray,
        val crossMask: FloatArray,
        val crossMaskShape: LongArray
    ) {
        fun close() {
            crossK.fill(0f)
            crossV.fill(0f)
            crossMask.fill(0f)
        }
    }

    private fun encodeSource(ids: LongArray): EncodedSource {
        val tokens = OnnxTensor.createTensor(
            environment,
            LongBuffer.wrap(ids),
            longArrayOf(1L, ids.size.toLong())
        )
        val mask = OnnxTensor.createTensor(
            environment,
            LongBuffer.wrap(LongArray(ids.size) { 1L }),
            longArrayOf(1L, ids.size.toLong())
        )
        try {
            encoder.run(mapOf("tokens" to tokens, "mask" to mask)).use { result ->
                val crossK = result.tensor("cross_k")
                val crossV = result.tensor("cross_v")
                val crossKShape = crossK.info.shape
                val crossVShape = crossV.info.shape
                val crossMaskShape = longArrayOf(1L, ids.size.toLong())
                return EncodedSource(
                    crossK = crossK.floatBuffer.toFloatArray(),
                    crossKShape = crossKShape,
                    crossV = crossV.floatBuffer.toFloatArray(),
                    crossVShape = crossVShape,
                    crossMask = FloatArray(ids.size),
                    crossMaskShape = crossMaskShape
                )
            }
        } finally {
            tokens.close()
            mask.close()
        }
    }

    private data class DecoderStep(
        val nextToken: Int,
        val presentK: FloatArray,
        val presentKShape: LongArray,
        val presentV: FloatArray,
        val presentVShape: LongArray
    )

    private fun decodeStep(
        token: Int,
        pastK: FloatArray,
        pastKShape: LongArray,
        pastV: FloatArray,
        pastVShape: LongArray,
        crossK: FloatArray,
        crossKShape: LongArray,
        crossV: FloatArray,
        crossVShape: LongArray,
        crossMask: FloatArray,
        crossMaskShape: LongArray
    ): DecoderStep {
        val stepIds = tensor(longArrayOf(token.toLong()), longArrayOf(1L, 1L))
        val pastKTensor = tensor(pastK, pastKShape)
        val pastVTensor = tensor(pastV, pastVShape)
        val crossKTensor = tensor(crossK, crossKShape)
        val crossVTensor = tensor(crossV, crossVShape)
        val crossMaskTensor = tensor(crossMask, crossMaskShape)
        try {
            decoder.run(
                mapOf(
                    "step_ids" to stepIds,
                    "past_k" to pastKTensor,
                    "past_v" to pastVTensor,
                    "cross_k" to crossKTensor,
                    "cross_v" to crossVTensor,
                    "cross_mask" to crossMaskTensor
                )
            ).use { result ->
                val logits = result.tensor("logits").floatBuffer.toFloatArray()
                require(logits.isNotEmpty()) { "Netra decoder returned empty logits." }
                val presentKTensor = result.tensor("present_k")
                val presentVTensor = result.tensor("present_v")
                val presentKShape = presentKTensor.info.shape
                val presentVShape = presentVTensor.info.shape
                val presentK = presentKTensor.floatBuffer.toFloatArray()
                val presentV = presentVTensor.floatBuffer.toFloatArray()
                return DecoderStep(
                    nextToken = argmax(logits),
                    presentK = presentK,
                    presentKShape = presentKShape,
                    presentV = presentV,
                    presentVShape = presentVShape
                )
            }
        } finally {
            stepIds.close()
            pastKTensor.close()
            pastVTensor.close()
            crossKTensor.close()
            crossVTensor.close()
            crossMaskTensor.close()
        }
    }

    private fun tensor(values: LongArray, shape: LongArray): OnnxTensor =
        OnnxTensor.createTensor(environment, LongBuffer.wrap(values), shape)

    private fun tensor(values: FloatArray, shape: LongArray): OnnxTensor =
        OnnxTensor.createTensor(environment, FloatBuffer.wrap(values), shape)

    private fun decodeKhmer(ids: List<Int>): String {
        val text = tokenizer.decodeSmart(ids)
        return desegmentKhmer(text)
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    override fun close() {
        decoder.close()
        encoder.close()
    }

    companion object {
        private const val MAX_NEW_TOKENS = 128

        private fun argmax(values: FloatArray): Int {
            var bestIndex = 0
            var bestValue = Float.NEGATIVE_INFINITY
            values.forEachIndexed { index, value ->
                if (value > bestValue) {
                    bestValue = value
                    bestIndex = index
                }
            }
            return bestIndex
        }

        private fun desegmentKhmer(text: String): String {
            val khmer = "ក-៿᧠-᧿"
            return Regex("(?<=[$khmer]) +(?=[$khmer])").replace(text, "")
        }
    }
}

private fun java.nio.FloatBuffer.toFloatArray(): FloatArray {
    val copy = duplicate()
    return FloatArray(copy.remaining()) { copy.get() }
}

private fun OrtSession.Result.tensor(name: String): OnnxTensor =
    get(name).orElseThrow { IllegalStateException("Netra graph returned no $name output.") }
        as? OnnxTensor ?: error("Netra graph output $name is not a tensor.")
