# Android audio extraction pipeline

## First implementation: compressed audio-track packet streaming

`AndroidAudioTrackExtractor` uses Android `MediaExtractor` to locate the first audio track in a user-selected `content://` or `file://` video and stream its compressed samples to a callback.

For each packet it preserves:
- presentation timestamp in microseconds;
- extractor sample flags;
- packet order and the original compressed bytes.

Track metadata includes codec MIME type, sample rate, channel count, duration, and the platform's suggested input-buffer size when available.

## Resource and privacy safeguards

- Extraction runs synchronously on the caller's thread; the app must call it from a background worker, never the UI thread.
- Packets are delivered one at a time. The extractor does not accumulate the entire audio track in memory.
- Duration, packet count, total bytes, and individual packet size are bounded by `AudioExtractionLimits`.
- A cancellation callback is checked between packets.
- The caller owns the packet bytes after the callback returns and must decide whether to process, upload, or discard them.
- The extractor releases `MediaExtractor` on success, cancellation, and failure.
- No audio is uploaded, persisted, transcribed, or sent to a provider by this component.

## Explicit limitations

This is compressed-track extraction, **not PCM decoding**. It does not perform voice activity detection, ASR, language detection, speaker diarization, emotion/delivery recognition, or Khmer synthesis. It selects the first audio track only; alternate-language track selection and subtitle extraction remain future work. Codec support depends on the Android device and source container. DRM-protected or inaccessible sources may fail.

## Next integration steps

1. Add a MediaCodec decoder that converts supported compressed packets into timestamp-aligned PCM.
2. Add bounded PCM chunking and sample-rate/channel normalization.
3. Connect a provider-neutral analysis interface for VAD, multilingual ASR, language identification, and diarization.
4. Keep all network calls behind explicit consent, authenticated backend jobs, upload limits, and retention controls.
5. Test real media fixtures across Android versions, codecs, multi-track files, malformed media, cancellation, and low-memory devices.
