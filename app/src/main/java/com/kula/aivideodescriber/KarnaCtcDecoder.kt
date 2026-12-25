package com.kula.aivideodescriber

import java.text.Normalizer

/**
 * Greedy CTC decoder for the official Karna character vocabulary.
 *
 * Token 0 is CTC blank; IDs 0..3 are special symbols. The SentencePiece
 * space marker is rendered as a normal space. Timings are model-frame
 * estimates, not word-level forced alignment.
 */
object KarnaCtcDecoder {
    private val specialTokenIds = setOf(0, 1, 2, 3)
    private val sentenceEnd = Regex("[.!?។៕]+")

    data class TimedSegment(
        val startMs: Long,
        val endMs: Long,
        val text: String
    )

    private data class Emission(
        val tokenId: Int,
        val startFrame: Int,
        var endFrame: Int
    )

    fun decode(frameTokenIds: IntArray, vocabulary: List<String>): String =
        decodeEmissions(frameTokenIds, vocabulary)
            .joinToString("") { renderPiece(vocabulary[it.tokenId]) }
            .let(::normalizeText)

    /**
     * Decodes CTC output into punctuation-bounded text spans with approximate
     * model-frame timestamps. The frame-to-sample mapping uses the convolution
     * stack's effective stride and receptive-field center.
     */
    fun decodeTimed(
        frameTokenIds: IntArray,
        vocabulary: List<String>,
        sampleOffset: Int,
        frameOffset: Int,
        sampleRateHz: Int,
        convolutionLayers: List<Triple<Int, Int, Int>>,
        maxSampleExclusive: Int
    ): List<TimedSegment> {
        require(sampleRateHz > 0)
        require(convolutionLayers.isNotEmpty())
        val emissions = decodeEmissions(frameTokenIds, vocabulary)
        if (emissions.isEmpty()) return emptyList()

        var jump = 1L
        var receptiveField = 1L
        for ((kernel, stride) in convolutionLayers) {
            require(kernel > 0 && stride > 0)
            receptiveField += (kernel - 1L) * jump
            jump *= stride.toLong()
        }
        val centerOffset = (receptiveField - 1L) / 2.0

        fun frameStartMs(frame: Int): Long {
            val sample = sampleOffset + (frame + frameOffset) * jump + centerOffset
            return (sample.coerceAtLeast(0.0) * 1_000.0 / sampleRateHz).toLong()
        }
        fun frameEndMs(frame: Int): Long {
            val sample = sampleOffset + (frame + frameOffset + 1L) * jump + centerOffset
            val bounded = minOf(sample, maxSampleExclusive.toDouble())
            return (bounded.coerceAtLeast(0.0) * 1_000.0 / sampleRateHz).toLong()
        }

        val output = mutableListOf<TimedSegment>()
        val text = StringBuilder()
        var segmentStart = -1
        var segmentEnd = -1

        fun flush() {
            val value = normalizeText(text.toString())
            if (value.isNotBlank() && segmentStart >= 0 && segmentEnd >= segmentStart) {
                output += TimedSegment(
                    startMs = frameStartMs(segmentStart),
                    endMs = maxOf(frameEndMs(segmentEnd), frameStartMs(segmentStart) + 1L),
                    text = value
                )
            }
            text.setLength(0)
            segmentStart = -1
            segmentEnd = -1
        }

        for (emission in emissions) {
            val piece = renderPiece(vocabulary[emission.tokenId])
            if (piece.isEmpty()) continue
            if (segmentStart < 0) segmentStart = emission.startFrame
            segmentEnd = emission.endFrame
            text.append(piece)
            if (sentenceEnd.containsMatchIn(piece)) flush()
        }
        flush()
        return output
    }

    private fun decodeEmissions(
        frameTokenIds: IntArray,
        vocabulary: List<String>
    ): List<Emission> {
        require(vocabulary.size in 9_000..10_000) {
            "Karna vocabulary has an unexpected token count."
        }
        val emissions = mutableListOf<Emission>()
        var previousToken = -1

        for ((frame, tokenId) in frameTokenIds.withIndex()) {
            require(tokenId in vocabulary.indices) {
                "Karna output contains a token outside the vocabulary."
            }
            if (tokenId != previousToken && tokenId !in specialTokenIds) {
                emissions += Emission(tokenId, frame, frame)
            } else if (tokenId == previousToken && tokenId !in specialTokenIds) {
                emissions.lastOrNull()?.endFrame = frame
            }
            previousToken = tokenId
        }
        return emissions
    }

    private fun renderPiece(piece: String): String = if (piece == "▁") " " else piece

    private fun normalizeText(value: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFC)
            .replace(Regex("\\s+"), " ")
            .trim()
}
