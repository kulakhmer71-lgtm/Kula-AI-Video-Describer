package com.kula.aivideodescriber

import java.text.Normalizer

/**
 * Greedy CTC decoder for the official Karna character vocabulary.
 *
 * Karna uses token 0 as CTC blank and token IDs 0..3 as special symbols.
 * Its SentencePiece-style space marker (▁) is rendered as a normal space.
 */
object KarnaCtcDecoder {
    private val specialTokenIds = setOf(0, 1, 2, 3)

    fun decode(frameTokenIds: IntArray, vocabulary: List<String>): String {
        require(vocabulary.size in 9_000..10_000) {
            "Karna vocabulary has an unexpected token count."
        }
        val output = StringBuilder()
        var previousToken = -1

        for (tokenId in frameTokenIds) {
            require(tokenId in vocabulary.indices) {
                "Karna output contains a token outside the vocabulary."
            }
            if (tokenId != previousToken && tokenId !in specialTokenIds) {
                val piece = vocabulary[tokenId]
                output.append(if (piece == "▁") " " else piece)
            }
            previousToken = tokenId
        }

        return Normalizer.normalize(output.toString(), Normalizer.Form.NFC)
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
