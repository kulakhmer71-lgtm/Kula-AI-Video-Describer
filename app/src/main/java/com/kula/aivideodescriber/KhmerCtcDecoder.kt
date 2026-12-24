package com.kula.aivideodescriber

/**
 * Greedy CTC decoder for the Anaksor SVTRv2 OCR recognition graph.
 *
 * Output class 0 is the CTC blank. The remaining class indices map to the
 * downloaded Khmer dictionary followed by a space character.
 */
object KhmerCtcDecoder {
    data class Result(val text: String, val confidence: Float)

    fun decode(
        probabilities: FloatArray,
        timeSteps: Int,
        classCount: Int,
        charset: List<String>
    ): Result {
        require(timeSteps > 0) { "CTC output must contain at least one time step." }
        require(classCount == charset.size + 1) {
            "CTC class count does not match the Khmer dictionary."
        }
        require(probabilities.size == timeSteps * classCount) {
            "CTC output dimensions do not match the supplied tensor data."
        }

        val text = StringBuilder()
        var previousClass = -1
        var confidenceTotal = 0.0
        var emitted = 0

        for (time in 0 until timeSteps) {
            val offset = time * classCount
            var bestClass = 0
            var bestProbability = Float.NEGATIVE_INFINITY
            for (index in 0 until classCount) {
                val probability = probabilities[offset + index]
                require(probability.isFinite()) { "CTC output contains a non-finite value." }
                if (probability > bestProbability) {
                    bestProbability = probability
                    bestClass = index
                }
            }

            if (bestClass != 0 && bestClass != previousClass) {
                text.append(charset[bestClass - 1])
                confidenceTotal += bestProbability.toDouble()
                emitted++
            }
            previousClass = bestClass
        }

        return Result(
            text = text.toString(),
            confidence = if (emitted == 0) 0f else (confidenceTotal / emitted).toFloat()
        )
    }

    fun readCharset(dictionaryText: String): List<String> {
        val characters = dictionaryText
            .split('\n')
            .map { it.removeSuffix("\r") }
            .dropLastWhile { it.isEmpty() }
        require(characters.isNotEmpty() && characters.none { it.isEmpty() }) {
            "Khmer OCR dictionary contains an empty character entry."
        }
        return characters + " "
    }
}
