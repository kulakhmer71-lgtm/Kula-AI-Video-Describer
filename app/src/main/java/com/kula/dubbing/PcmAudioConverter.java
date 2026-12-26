package com.kula.dubbing;

import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.AudioFormat;
import android.net.Uri;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Decodes a compressed audio track and writes mono, signed 16-bit PCM WAV at 16 kHz.
 * This is the normalized input format planned for the offline ASR stage.
 */
public final class PcmAudioConverter {
    private static final int TARGET_RATE = 16000;
    private static final long TIMEOUT_US = 10000;

    private PcmAudioConverter() {}

    public static File convertTo16kMonoWav(Context context, Uri source, String outputName)
            throws IOException {
        MediaExtractor extractor = new MediaExtractor();
        MediaCodec decoder = null;
        WavWriter writer = null;
        File output = null;
        boolean success = false;
        try {
            extractor.setDataSource(context, source, null);
            int track = -1;
            MediaFormat inputFormat = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat candidate = extractor.getTrackFormat(i);
                String mime = candidate.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    track = i;
                    inputFormat = candidate;
                    break;
                }
            }
            if (track < 0 || inputFormat == null) throw new IOException("NO_AUDIO_TRACK");

            String mime = inputFormat.getString(MediaFormat.KEY_MIME);
            decoder = MediaCodec.createDecoderByType(mime);
            decoder.configure(inputFormat, null, null, 0);
            decoder.start();
            extractor.selectTrack(track);

            File directory = new File(context.getCacheDir(), "asr_pcm");
            if (!directory.exists() && !directory.mkdirs()) {
                throw new IOException("PCM_CACHE_DIRECTORY_FAILED");
            }
            output = new File(directory, outputName + ".wav");
            if (output.exists() && !output.delete()) throw new IOException("PCM_OUTPUT_EXISTS");

            boolean inputDone = false;
            boolean outputDone = false;
            MediaFormat decodedFormat = decoder.getOutputFormat();
            Resampler resampler = null;
            MediaCodec.BufferInfo outputInfo = new MediaCodec.BufferInfo();

            while (!outputDone) {
                if (!inputDone) {
                    int inputIndex = decoder.dequeueInputBuffer(TIMEOUT_US);
                    if (inputIndex >= 0) {
                        ByteBuffer inputBuffer = decoder.getInputBuffer(inputIndex);
                        if (inputBuffer == null) throw new IOException("DECODER_INPUT_BUFFER_NULL");
                        inputBuffer.clear();
                        int sampleSize = extractor.readSampleData(inputBuffer, 0);
                        if (sampleSize < 0) {
                            decoder.queueInputBuffer(inputIndex, 0, 0, 0,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            long pts = Math.max(0, extractor.getSampleTime());
                            decoder.queueInputBuffer(inputIndex, 0, sampleSize, pts, 0);
                            extractor.advance();
                        }
                    }
                }

                int outputIndex = decoder.dequeueOutputBuffer(outputInfo, TIMEOUT_US);
                // Use a persistent BufferInfo for the actual output metadata.
                if (outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    continue;
                }
                if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    decodedFormat = decoder.getOutputFormat();
                    int rate = decodedFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    int channels = decodedFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    int encoding = decodedFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)
                            ? decodedFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
                            : AudioFormat.ENCODING_PCM_16BIT;
                    if (writer == null) {
                        writer = new WavWriter(output);
                        resampler = new Resampler(rate, channels, encoding, writer);
                    } else {
                        resampler.updateFormat(rate, channels, encoding);
                    }
                    continue;
                }
                if (outputIndex >= 0) {
                    ByteBuffer outputBuffer = decoder.getOutputBuffer(outputIndex);
                    if (outputInfo.size > 0 && outputBuffer != null) {
                        if (writer == null) {
                            int rate = decodedFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                            int channels = decodedFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                            int encoding = decodedFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)
                                    ? decodedFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
                                    : AudioFormat.ENCODING_PCM_16BIT;
                            writer = new WavWriter(output);
                            resampler = new Resampler(rate, channels, encoding, writer);
                        }
                        resampler.write(outputBuffer, outputInfo.offset, outputInfo.size);
                    }
                    if ((outputInfo.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true;
                    }
                    decoder.releaseOutputBuffer(outputIndex, false);
                }
            }
            if (writer == null) throw new IOException("NO_DECODED_PCM");
            writer.close();
            writer = null;
            if (output.length() <= 44) throw new IOException("EMPTY_PCM_OUTPUT");
            success = true;
            return output;
        } catch (IllegalStateException | IllegalArgumentException e) {
            throw new IOException("PCM_CONVERSION_FAILED: " + e.getMessage(), e);
        } finally {
            if (decoder != null) {
                try { decoder.stop(); } catch (Exception ignored) {}
                try { decoder.release(); } catch (Exception ignored) {}
            }
            try { extractor.release(); } catch (Exception ignored) {}
            if (writer != null) {
                try { writer.close(); } catch (Exception ignored) {}
            }
            if (!success && output != null && output.exists()) output.delete();
        }
    }

    private static final class Resampler {
        private int inputRate;
        private int channels;
        private int encoding;
        private LinearPcmResampler resampler;
        private final WavWriter writer;

        Resampler(int rate, int channelCount, int pcmEncoding, WavWriter wavWriter) {
            validateFormat(rate, channelCount, pcmEncoding);
            inputRate = rate; channels = channelCount; encoding = pcmEncoding; writer = wavWriter;
            resampler = new LinearPcmResampler(inputRate, TARGET_RATE);
        }

        void updateFormat(int rate, int channelCount, int pcmEncoding) {
            validateFormat(rate, channelCount, pcmEncoding);
            inputRate = rate; channels = channelCount; encoding = pcmEncoding;
            resampler = new LinearPcmResampler(inputRate, TARGET_RATE);
        }

        private static void validateFormat(int rate, int channelCount, int pcmEncoding) {
            if (rate < 8000 || rate > 192000) {
                throw new IllegalArgumentException("UNSUPPORTED_PCM_SAMPLE_RATE: " + rate);
            }
            if (channelCount < 1 || channelCount > 8) {
                throw new IllegalArgumentException("UNSUPPORTED_PCM_CHANNEL_COUNT: " + channelCount);
            }
            if (pcmEncoding != AudioFormat.ENCODING_PCM_16BIT
                    && pcmEncoding != AudioFormat.ENCODING_PCM_8BIT
                    && pcmEncoding != AudioFormat.ENCODING_PCM_FLOAT) {
                throw new IllegalArgumentException("UNSUPPORTED_PCM_ENCODING: " + pcmEncoding);
            }
        }

        void write(ByteBuffer source, int offset, int size) throws IOException {
            int bytesPerSample = encoding == AudioFormat.ENCODING_PCM_FLOAT ? 4
                    : encoding == AudioFormat.ENCODING_PCM_8BIT ? 1 : 2;
            int frameBytes = bytesPerSample * channels;
            if (offset < 0 || size < 0 || offset > source.capacity() - size) {
                throw new IOException("INVALID_DECODER_OUTPUT_RANGE");
            }
            if (size % frameBytes != 0) {
                throw new IOException("MISALIGNED_DECODER_PCM_FRAME");
            }
            ByteBuffer pcm = source.duplicate().order(ByteOrder.LITTLE_ENDIAN);
            pcm.position(offset);
            pcm.limit(offset + size);
            while (pcm.remaining() >= frameBytes) {
                long sum = 0;
                for (int channel = 0; channel < channels; channel++) {
                    int sample;
                    if (encoding == AudioFormat.ENCODING_PCM_FLOAT) {
                        float value = Math.max(-1f, Math.min(1f, pcm.getFloat()));
                        sample = Math.round(value * 32767f);
                    } else if (encoding == AudioFormat.ENCODING_PCM_8BIT) {
                        sample = ((pcm.get() & 0xff) - 128) << 8;
                    } else {
                        sample = pcm.getShort();
                    }
                    sum += sample;
                }
                short mono = (short) (sum / channels);
                resampler.write(mono, writer::writeSample);
            }
        }
    }

    private static final class WavWriter {
        private final RandomAccessFile file;
        private long dataBytes;

        WavWriter(File target) throws IOException {
            file = new RandomAccessFile(target, "rw");
            file.setLength(0);
            byte[] header = new byte[44];
            file.write(header);
        }

        void writeSample(short sample) throws IOException {
            if (dataBytes > 0xffffffffL - 2) throw new IOException("PCM_WAV_TOO_LARGE");
            file.write(sample & 0xff);
            file.write((sample >>> 8) & 0xff);
            dataBytes += 2;
        }

        void close() throws IOException {
            file.seek(0);
            file.writeBytes("RIFF");
            writeIntLE(file, (int) (36 + dataBytes));
            file.writeBytes("WAVE");
            file.writeBytes("fmt ");
            writeIntLE(file, 16);
            writeShortLE(file, 1);
            writeShortLE(file, 1);
            writeIntLE(file, TARGET_RATE);
            writeIntLE(file, TARGET_RATE * 2);
            writeShortLE(file, 2);
            writeShortLE(file, 16);
            file.writeBytes("data");
            writeIntLE(file, (int) dataBytes);
            file.close();
        }

        private static void writeIntLE(RandomAccessFile out, int value) throws IOException {
            out.write(value & 0xff); out.write((value >>> 8) & 0xff);
            out.write((value >>> 16) & 0xff); out.write((value >>> 24) & 0xff);
        }
        private static void writeShortLE(RandomAccessFile out, int value) throws IOException {
            out.write(value & 0xff); out.write((value >>> 8) & 0xff);
        }
    }
}
