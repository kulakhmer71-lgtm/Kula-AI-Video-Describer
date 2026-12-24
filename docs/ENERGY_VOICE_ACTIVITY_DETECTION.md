# Energy-based voice activity detection baseline

`EnergyVoiceActivityDetector` processes one timestamped mono signed PCM16
`PcmAudioWindow` at a time. It calculates short-frame RMS energy and uses
separate start/end thresholds, an adaptive low-level noise estimate, minimum
speech/silence durations, and configurable pre-roll/post-roll.

The output contains speech-like sample ranges and their absolute presentation
timestamps. It is suitable as a lightweight gate before a later speech
recognizer; overlapping input windows may naturally report overlapping ranges.

## Important limitations

- This is an energy heuristic, not a neural or learned VAD.
- Music, impacts, and other loud non-speech sounds can be marked as speech.
- Quiet speech may be missed, especially with loud background noise.
- It does not recognize words, identify languages, separate speakers, or infer
  vocal emotion/delivery.
- It does not decode media itself; it consumes normalized PCM windows produced
  by the existing audio pipeline.
- Thresholds and duration defaults need evaluation against diverse Khmer and
  multilingual recordings before production use.

Default processing uses 20 ms frames, a 120 ms minimum speech candidate,
240 ms minimum silence, 80 ms pre-roll, and 100 ms post-roll. These are
configurable per detector instance.
