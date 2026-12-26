package com.kula.dubbing;

import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.media.MediaMetadataRetriever;
import android.net.Uri;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;

/**
 * Encodes the mixed 24 kHz PCM WAV to AAC, then remuxes it with the original
 * compressed video track. Video samples are copied without re-encoding.
 */
public final class Mp4DubbingMuxer {
    private static final int SAMPLE_RATE = 24000;
    private static final int CHANNELS = 1;
    private static final long TIMEOUT_US = 10000;
    private static final String AAC_MIME = "audio/mp4a-latm";

    private Mp4DubbingMuxer() {}

    public static File create(Context context, Uri originalVideo, File dubbedWav, File outputMp4)
            throws IOException {
        if (originalVideo == null || dubbedWav == null || !dubbedWav.isFile()) {
            throw new IOException("MP4_INPUT_MISSING");
        }
        File parent = outputMp4.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IOException("MP4_OUTPUT_DIRECTORY_FAILED");
        }
        File aac = File.createTempFile("kula_dub_audio_", ".m4a", parent);
        boolean success = false;
        try {
            encodeWavToAac(dubbedWav, aac);
            muxVideoAndAudio(context, originalVideo, aac, outputMp4);
            if (!outputMp4.isFile() || outputMp4.length() <= 1024) {
                throw new IOException("MP4_OUTPUT_EMPTY");
            }
            success = true;
            return outputMp4;
        } finally {
            // Temporary AAC is never exposed as the user's final output.
            //noinspection ResultOfMethodCallIgnored
            aac.delete();
            if (!success && outputMp4.exists()) {
                //noinspection ResultOfMethodCallIgnored
                outputMp4.delete();
            }
        }
    }

    private static void encodeWavToAac(File wav, File aac) throws IOException {
        MediaCodec encoder = null;
        MediaMuxer muxer = null;
        boolean muxerStarted = false;
        boolean encoderStarted = false;
        try (RandomAccessFile input = new RandomAccessFile(wav, "r")) {
            if (input.length() <= 44) throw new IOException("MP4_DUB_WAV_EMPTY");
            byte[] header = new byte[44];
            input.readFully(header);
            java.nio.ByteBuffer wavHeader = java.nio.ByteBuffer.wrap(header)
                    .order(java.nio.ByteOrder.LITTLE_ENDIAN);
            if (header[0] != 'R' || header[1] != 'I' || header[2] != 'F' || header[3] != 'F'
                    || header[8] != 'W' || header[9] != 'A' || header[10] != 'V' || header[11] != 'E'
                    || wavHeader.getShort(20) != 1 || wavHeader.getShort(22) != CHANNELS
                    || wavHeader.getInt(24) != SAMPLE_RATE || wavHeader.getShort(34) != 16) {
                throw new IOException("MP4_DUB_WAV_FORMAT_UNSUPPORTED");
            }
            MediaFormat format = MediaFormat.createAudioFormat(AAC_MIME, SAMPLE_RATE, CHANNELS);
            format.setInteger(MediaFormat.KEY_AAC_PROFILE, android.media.MediaCodecInfo.CodecProfileLevel.AACObjectLC);
            format.setInteger(MediaFormat.KEY_BIT_RATE, 96000);
            format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384);
            encoder = MediaCodec.createEncoderByType(AAC_MIME);
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            encoder.start();
            encoderStarted = true;
            muxer = new MediaMuxer(aac.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);

            boolean inputDone = false;
            boolean outputDone = false;
            int audioTrack = -1;
            long inputFrames = 0;
            byte[] pcm = new byte[8192];
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();

            while (!outputDone) {
                if (!inputDone) {
                    int inputIndex = encoder.dequeueInputBuffer(TIMEOUT_US);
                    if (inputIndex >= 0) {
                        ByteBuffer inputBuffer = encoder.getInputBuffer(inputIndex);
                        if (inputBuffer == null) throw new IOException("AAC_ENCODER_INPUT_NULL");
                        inputBuffer.clear();
                        int bytes = 0;
                        int inputLimit = Math.min(pcm.length, inputBuffer.remaining()) & ~1;
                        if (inputLimit <= 0) throw new IOException("AAC_ENCODER_INPUT_BUFFER_TOO_SMALL");
                        while (bytes < inputLimit) {
                            int count = input.read(pcm, bytes, inputLimit - bytes);
                            if (count < 0) break;
                            bytes += count;
                        }
                        if (bytes > 0) {
                            inputBuffer.put(pcm, 0, bytes);
                            long pts = inputFrames * 1000000L / SAMPLE_RATE;
                            inputFrames += bytes / 2;
                            encoder.queueInputBuffer(inputIndex, 0, bytes, pts, 0);
                        } else {
                            long pts = inputFrames * 1000000L / SAMPLE_RATE;
                            encoder.queueInputBuffer(inputIndex, 0, 0, pts,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        }
                    }
                }

                int outputIndex = encoder.dequeueOutputBuffer(info, TIMEOUT_US);
                if (outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    continue;
                } else if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (muxerStarted) throw new IOException("AAC_OUTPUT_FORMAT_CHANGED_TWICE");
                    audioTrack = muxer.addTrack(encoder.getOutputFormat());
                    muxer.start();
                    muxerStarted = true;
                } else if (outputIndex >= 0) {
                    ByteBuffer encoded = encoder.getOutputBuffer(outputIndex);
                    if (encoded == null) throw new IOException("AAC_ENCODER_OUTPUT_NULL");
                    if (info.size > 0 && muxerStarted
                            && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        encoded.position(info.offset);
                        encoded.limit(info.offset + info.size);
                        muxer.writeSampleData(audioTrack, encoded, info);
                    }
                    boolean eos = (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                    encoder.releaseOutputBuffer(outputIndex, false);
                    if (eos) outputDone = true;
                }
            }
            if (!muxerStarted) throw new IOException("AAC_ENCODER_NO_OUTPUT_FORMAT");
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("AAC_ENCODING_FAILED: " + e.getMessage(), e);
        } finally {
            if (encoder != null) {
                if (encoderStarted) try { encoder.stop(); } catch (Exception ignored) {}
                try { encoder.release(); } catch (Exception ignored) {}
            }
            if (muxer != null) {
                if (muxerStarted) try { muxer.stop(); } catch (Exception ignored) {}
                try { muxer.release(); } catch (Exception ignored) {}
            }
        }
    }

    private static void muxVideoAndAudio(Context context, Uri originalVideo, File aac, File output)
            throws IOException {
        MediaExtractor video = new MediaExtractor();
        MediaExtractor audio = new MediaExtractor();
        MediaMuxer muxer = null;
        boolean started = false;
        try {
            video.setDataSource(context, originalVideo, null);
            audio.setDataSource(aac.getAbsolutePath());
            int videoTrack = findTrack(video, "video/");
            int audioTrack = findTrack(audio, "audio/");
            if (videoTrack < 0) throw new IOException("MP4_VIDEO_TRACK_MISSING");
            if (audioTrack < 0) throw new IOException("MP4_AAC_TRACK_MISSING");

            MediaFormat videoFormat = video.getTrackFormat(videoTrack);
            String mime = videoFormat.getString(MediaFormat.KEY_MIME);
            if (!("video/avc".equals(mime) || "video/hevc".equals(mime)
                    || "video/mp4v-es".equals(mime))) {
                throw new IOException("MP4_VIDEO_CODEC_UNSUPPORTED: " + mime);
            }
            video.selectTrack(videoTrack);
            audio.selectTrack(audioTrack);

            muxer = new MediaMuxer(output.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int outVideoTrack = muxer.addTrack(videoFormat);
            int outAudioTrack = muxer.addTrack(audio.getTrackFormat(audioTrack));
            int rotation = readRotation(context, originalVideo);
            if (rotation == 90 || rotation == 180 || rotation == 270) {
                muxer.setOrientationHint(rotation);
            }
            muxer.start();
            started = true;
            copyInterleaved(video, outVideoTrack, audio, outAudioTrack, muxer);
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("MP4_MUX_FAILED: " + e.getMessage(), e);
        } finally {
            try { video.release(); } catch (Exception ignored) {}
            try { audio.release(); } catch (Exception ignored) {}
            if (muxer != null) {
                if (started) try { muxer.stop(); } catch (Exception ignored) {}
                try { muxer.release(); } catch (Exception ignored) {}
            }
        }
    }

    private static int findTrack(MediaExtractor extractor, String prefix) {
        for (int i = 0; i < extractor.getTrackCount(); i++) {
            String mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME);
            if (mime != null && mime.startsWith(prefix)) return i;
        }
        return -1;
    }

    private static int readRotation(Context context, Uri source) {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(context, source);
            String value = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
            return value == null ? 0 : Integer.parseInt(value);
        } catch (Exception ignored) {
            return 0;
        } finally {
            try { retriever.release(); } catch (Exception ignored) {}
        }
    }

    private static void copyInterleaved(MediaExtractor video, int outVideoTrack,
                                        MediaExtractor audio, int outAudioTrack,
                                        MediaMuxer muxer) throws IOException {
        ByteBuffer buffer = ByteBuffer.allocate(1024 * 1024);
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        boolean videoDone = video.getSampleTime() < 0;
        boolean audioDone = audio.getSampleTime() < 0;
        while (!videoDone || !audioDone) {
            boolean takeVideo = !videoDone && (audioDone
                    || video.getSampleTime() <= audio.getSampleTime());
            MediaExtractor selected = takeVideo ? video : audio;
            int destinationTrack = takeVideo ? outVideoTrack : outAudioTrack;
            int read;
            // getSampleSize() exists only from API 28. Grow the read buffer when
            // older Android releases encounter a sample larger than its capacity.
            while (true) {
                buffer.clear();
                read = selected.readSampleData(buffer, 0);
                if (read < 0 || read < buffer.capacity()) break;
                if (buffer.capacity() >= 32 * 1024 * 1024) {
                    throw new IOException("MP4_SAMPLE_TOO_LARGE");
                }
                buffer = ByteBuffer.allocate(buffer.capacity() * 2);
            }
            if (read < 0) {
                if (takeVideo) videoDone = true; else audioDone = true;
                continue;
            }
            info.set(0, read, selected.getSampleTime(), selected.getSampleFlags());
            buffer.position(0);
            buffer.limit(read);
            muxer.writeSampleData(destinationTrack, buffer, info);
            selected.advance();
            if (takeVideo) videoDone = video.getSampleTime() < 0;
            else audioDone = audio.getSampleTime() < 0;
        }
    }
}
