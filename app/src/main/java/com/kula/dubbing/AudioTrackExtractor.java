package com.kula.dubbing;

import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.net.Uri;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;

/** Extracts the original audio track without decoding or changing its timestamps. */
public final class AudioTrackExtractor {
    private AudioTrackExtractor() {}

    public static File extract(Context context, Uri source, String outputName) throws IOException {
        MediaExtractor extractor = new MediaExtractor();
        MediaMuxer muxer = null;
        boolean muxerStarted = false;
        try {
            extractor.setDataSource(context, source, null);
            int audioTrack = -1;
            MediaFormat audioFormat = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat format = extractor.getTrackFormat(i);
                String mime = format.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    audioTrack = i;
                    audioFormat = format;
                    break;
                }
            }
            if (audioTrack < 0 || audioFormat == null) {
                throw new IOException("NO_AUDIO_TRACK");
            }

            File directory = new File(context.getCacheDir(), "extracted_audio");
            if (!directory.exists() && !directory.mkdirs()) {
                throw new IOException("CACHE_DIRECTORY_FAILED");
            }
            File output = new File(directory, outputName + ".m4a");
            if (output.exists() && !output.delete()) {
                throw new IOException("OUTPUT_FILE_EXISTS");
            }

            muxer = new MediaMuxer(output.getAbsolutePath(),
                    MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int outputTrack = muxer.addTrack(audioFormat);
            muxer.start();
            muxerStarted = true;
            extractor.selectTrack(audioTrack);

            int maxInputSize = audioFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)
                    ? audioFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) : 1024 * 1024;
            ByteBuffer buffer = ByteBuffer.allocateDirect(Math.max(maxInputSize, 256 * 1024));
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            while (true) {
                buffer.clear();
                int size = extractor.readSampleData(buffer, 0);
                if (size < 0) break;
                info.offset = 0;
                info.size = size;
                info.presentationTimeUs = extractor.getSampleTime();
                info.flags = extractor.getSampleFlags();
                muxer.writeSampleData(outputTrack, buffer, info);
                if (!extractor.advance()) break;
            }
            muxer.stop();
            muxerStarted = false;
            if (output.length() == 0) {
                output.delete();
                throw new IOException("EMPTY_AUDIO_OUTPUT");
            }
            return output;
        } catch (IllegalArgumentException | IllegalStateException e) {
            throw new IOException("AUDIO_EXTRACTION_FAILED: " + e.getMessage(), e);
        } finally {
            if (muxer != null) {
                if (muxerStarted) {
                    try { muxer.stop(); } catch (Exception ignored) {}
                }
                try { muxer.release(); } catch (Exception ignored) {}
            }
            try { extractor.release(); } catch (Exception ignored) {}
        }
    }
}
