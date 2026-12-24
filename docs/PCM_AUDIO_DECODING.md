# Android PCM audio decoding

## Streaming decoder

`AndroidPcmAudioDecoder` uses Android `MediaExtractor` and `MediaCodec` to decode the first audio track of a selected `content://` or `file://` video into timestamped PCM chunks.

Each chunk includes:
- presentation timestamp in microseconds;
- decoded sample rate and channel count;
- PCM encoding reported by the decoder (16-bit PCM is the documented fallback if the output format omits it);
- codec output flags and copied PCM bytes.

The callback receives each chunk immediately. The decoder does not retain the complete decoded soundtrack in memory. Run it on a worker thread; callbacks should be short and should not block the decoder.

## Limits and cancellation

The decoder bounds media duration, compressed input packet count and bytes, individual compressed packet size, PCM output chunk count and bytes, individual PCM chunk size, and consecutive no-progress polls. A cancellation callback is checked during decoding. Codec and extractor resources are released in a finally block.

A result distinguishes a fully drained end-of-track decode from a decode stopped by a resource limit, unsupported encrypted samples, or a stalled decoder. Partial output must not be represented as a complete soundtrack.

## Limitations

This is a first-track, device-codec-dependent PCM decoder. It does not yet perform resampling, channel remixing, voice activity detection, ASR, language identification, speaker diarization, emotion/delivery recognition, or Khmer synthesis. Encrypted samples are explicitly unsupported; DRM-protected sources may fail before or during extraction. Alternate audio-track selection and subtitle tracks remain future work.

The compressed-packet extractor remains available separately for diagnostics or future provider-specific packet workflows. This decoder is the preferred path for local PCM analysis.

## Next steps

1. Add PCM format normalization and deterministic timestamped PCM windowing.
2. Integrate a provider-neutral VAD/ASR/language-identification interface with explicit confidence and failure states.
3. Add diarization and speaker-turn reconciliation against the existing overlap-preserving timeline.
4. Test real media fixtures on multiple Android versions and devices, including codec changes, multi-track files, malformed inputs, cancellation, and resource limits.
