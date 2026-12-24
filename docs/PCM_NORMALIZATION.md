# PCM normalization

`PcmAudioNormalizer` converts one decoded `PcmAudioChunk` at a time to mono signed 16-bit little-endian PCM. The default target is 16 kHz, configurable from 8 kHz to 96 kHz.

## Supported source encodings

- Unsigned 8-bit PCM
- Signed 16-bit PCM little-endian
- 32-bit floating-point PCM little-endian

The normalizer validates sample rate, channel count, timestamp, encoding, and complete interleaved frames. It averages up to eight channels into mono, clamps samples to the valid range, and uses linear interpolation to resample. It preserves the input chunk index and presentation timestamp.

## Limits and caveats

- Processing is bounded to a single decoder chunk; it does not buffer the whole soundtrack.
- Each chunk is normalized independently. A later streaming window assembler should use timestamps and account for small resampling-boundary rounding differences rather than assuming sample counts concatenate perfectly.
- Linear interpolation is a simple baseline, not a high-quality band-limited resampler. Audio quality must be evaluated on representative devices and source material.
- This component does not perform voice activity detection, speech recognition, language identification, speaker diarization, vocal-delivery classification, or Khmer synthesis.
- No audio is uploaded by this normalizer.

Unit tests cover stereo downmixing, 8-bit conversion, float clipping, resampling, malformed frames, and empty chunks.
