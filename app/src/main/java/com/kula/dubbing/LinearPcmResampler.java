package com.kula.dubbing;

import java.io.IOException;

/**
 * Stateful linear-interpolation resampler for mono signed 16-bit PCM.
 * State is retained across decoder output buffers so chunk boundaries do not
 * introduce repeated samples or discontinuities.
 */
final class LinearPcmResampler {
    interface Sink { void write(short sample) throws IOException; }

    private final int inputRate;
    private final int outputRate;
    private long inputFrameIndex;
    private long nextOutputPositionNumerator;
    private short previousSample;
    private boolean hasPrevious;

    LinearPcmResampler(int sourceRate, int destinationRate) {
        if (sourceRate < 1 || destinationRate < 1) {
            throw new IllegalArgumentException("SAMPLE_RATE_INVALID");
        }
        inputRate = sourceRate;
        outputRate = destinationRate;
    }

    void write(short currentSample, Sink sink) throws IOException {
        long currentPosition = inputFrameIndex * (long) outputRate;
        while (nextOutputPositionNumerator <= currentPosition) {
            long leftIndex = nextOutputPositionNumerator / outputRate;
            long remainder = nextOutputPositionNumerator % outputRate;
            short output;
            if (!hasPrevious || leftIndex >= inputFrameIndex) {
                output = currentSample;
            } else {
                double fraction = remainder / (double) outputRate;
                output = (short) Math.round(previousSample * (1.0 - fraction)
                        + currentSample * fraction);
            }
            sink.write(output);
            nextOutputPositionNumerator += inputRate;
        }
        previousSample = currentSample;
        hasPrevious = true;
        inputFrameIndex++;
    }
}
