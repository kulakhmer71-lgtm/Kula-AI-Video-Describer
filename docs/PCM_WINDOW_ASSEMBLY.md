# PCM window assembly

`PcmWindowAssembler` consumes normalized mono signed 16-bit PCM chunks incrementally and emits timestamped windows. Defaults are 16 kHz, 20-second windows, and 2-second overlap.

## Behavior

- The assembler uses a fixed one-window sample buffer and consumes input samples incrementally.
- Windows may span multiple decoder chunks.
- Overlap preserves context at adjacent window boundaries.
- Input timestamps are checked against the expected next sample time. A discontinuity beyond the configured tolerance discards the incomplete prior segment and starts a new sequence; unrelated audio is not silently concatenated.
- `flush()` emits a remaining partial tail, but does not emit an overlap-only duplicate when the stream ends exactly at a completed window.
- `reset()` discards buffered samples and resets the stream window index.

## Constraints

- Input must already be mono PCM16 little-endian at the configured sample rate.
- Default window duration is 20 seconds; allowed range is 1–60 seconds.
- Default overlap is 2 seconds and must be shorter than the window.
- The implementation does not perform VAD, ASR, language identification, diarization, vocal-delivery classification, or synthesis.
- The assembler does not fill timestamp gaps with fabricated silence. A large gap starts a new segment.

Unit tests cover chunk-boundary assembly, overlap, timestamp gaps, small timestamp differences, partial flush, reset, malformed input, and avoiding duplicate overlap-only tails.
