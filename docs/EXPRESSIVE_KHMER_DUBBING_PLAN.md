# Expressive Khmer Dubbing Engineering Plan

## Goal
Produce intelligible Khmer dialogue that preserves the source performance's observable vocal delivery and scene-appropriate style, while keeping a stable synthetic voice for each temporary speaker throughout the video.

This document defines an implementation plan. The current Android repository contains provider-neutral data models only; it does not yet perform audio recognition, diarization, Khmer translation, or speech synthesis.

## 1. Audio segmentation and speaker continuity
- Decode audio into bounded, timestamped segments with explicit sample rate and channel metadata.
- Detect speech regions and non-speech vocal events; retain original timestamps.
- Run speaker diarization to assign opaque, job-local speaker references such as speaker-1. Never treat these references as real-world identities.
- Link turns across scene cuts only when diarization confidence supports continuity. If uncertain, create a new temporary reference rather than merging two speakers.
- Preserve overlapping speech as overlapping turns; do not force two simultaneous speakers into one sequence.
- Store the evidence segment, model/version, confidence, and uncertainty for each output.

## 1A. Bounded audio segmentation
- Split the source audio timeline into bounded windows with configurable overlap so speech at a segment boundary is less likely to be cut off.
- Retain exact source timestamps and stable segment indices; cap the number of windows and explicitly report when the budget leaves part of the media unprocessed.
- The Android-side `AudioSegmentationPlan` currently creates deterministic timestamp windows only. It does not decode, resample, or extract audio samples.

## 1B. Timestamped speech-turn representation
- Represent each detected speech turn or non-speech vocal event with start/end timestamps, audio evidence reference, transcript/language when applicable, confidence, and optional job-local speaker reference.
- Keep turns with unknown speaker assignment explicitly unassigned until evidence is sufficient; do not guess a speaker.
- Preserve overlapping turns from different speakers. Do not serialize simultaneous dialogue into a false non-overlapping sequence.
- Validate every turn against the media duration, reject duplicate turn identifiers, and expose the index in chronological order while retaining overlaps.
- The Android-side `AudioSpeechTurn` and `AudioTurnTimeline` currently provide this validated data foundation; audio decoding, voice activity detection, ASR, and diarization are not implemented by these models.

## 2. Observable vocal-delivery analysis
For each speaker turn, estimate only acoustic characteristics supported by the audio:
- delivery: neutral, soft, whisper, loud, shout, crying, laughter, breathless, trembling, singing, or unclear;
- speaking rate and pause pattern;
- pitch range and pitch movement;
- intensity/loudness relative to the local recording;
- voice quality descriptors only when validated and useful.

Do not equate acoustic delivery with private emotion. A loud or shouted line does not automatically mean anger; a soft line does not prove affection. Keep delivery cues separate from optional cautious scene interpretation.

When audio is noisy, music-masked, clipped, overlapped, or too short, lower confidence and use neutral delivery rather than inventing a style.

## 3. Stable synthetic voice assignment
- Assign one licensed Khmer synthetic voice to each temporary speaker reference for the duration of the job.
- Offer masculine-presenting, feminine-presenting, and neutral/androgynous voice options when actual Khmer voice assets support them.
- A user-selected assignment always takes precedence and remains editable.
- If source vocal presentation is unclear, use the user's default or a neutral option. Never infer a person's gender identity from appearance, body shape, clothing, or name.
- Do not merge two speaker references merely because their voices sound similar.
- Do not clone or imitate a named actor's unique voice without documented authorization. Similar broad delivery characteristics may be rendered using licensed synthetic voices.

## 4. Khmer translation and performance planning
- Translate the complete meaning into natural Khmer before synthesis; preserve names, numbers, context, intent, and register.
- Split translated text into timed phrases that correspond to source turns without changing meaning.
- Map observed delivery into synthesis controls only when supported by the selected engine: rate, pitch, intensity, pauses, and style.
- Apply expressive controls proportionally. Shouting should sound stronger, not painfully loud; whispering should remain intelligible; crying/laughter should not distort Khmer words.
- Use a neutral fallback for unsupported styles or low-confidence analysis.
- Keep narration and scene descriptions out of dialogue intervals where possible.

## 5. Synthesis capability contract
Each voice adapter must declare supported capabilities, for example:
- Khmer language support and pronunciation quality;
- stable voice identifier;
- speaking-rate range;
- pitch control;
- loudness/intensity control;
- pause and prosody control;
- supported expressive styles;
- streaming/latency and offline availability;
- license and permitted usage.

The app must not display controls that the selected engine cannot honor. If an engine supports only plain TTS, label it as standard/neutral output and do not imply cinematic performance matching.

## 5A. Capability-aware performance mapping
- Convert each evidence-backed source delivery profile into a synthesis plan only after reading the selected engine's declared capabilities.
- Preserve supported delivery/style controls; clamp rate and pitch to the engine's advertised safe ranges.
- If a capability is missing, use a neutral value and mark that a fallback was applied. Never silently claim the engine reproduced a shout, whisper, or emotional style it cannot synthesize.
- The Android-side `VoicePerformancePlan` currently implements this deterministic mapping as a provider-neutral planning model; it does not call a TTS engine or create audio.

## 6. Audio mixing and synchronization
- Preserve source timestamps and align dubbed phrase boundaries to the original turn.
- Support independent original-audio and Khmer-dubbing levels, including reduced or muted original speech.
- Preserve music/ambience only when separation is reliable; otherwise disclose the limitation.
- Avoid clipping, sudden volume jumps, and TalkBack interruption.
- Provide a neutral speech fallback if expressive synthesis would miss timing or reduce intelligibility.

## 7. Evaluation
Build a consent-cleared test set containing dialogue across multiple speakers, languages, emotions and delivery styles, including soft speech, whispers, shouts, crying, laughter, overlapping speech, music, and scene cuts.

Measure:
- diarization speaker error and speaker consistency across cuts;
- delivery-class precision/recall and confidence calibration;
- Khmer translation fidelity and pronunciation;
- perceived match of rate, intensity, pauses, and broad style;
- intelligibility, naturalness, synchronization, and overlap;
- loudness safety and TalkBack coexistence.

Have Khmer speakers and blind/low-vision users evaluate outputs. Keep a neutral baseline for every test. Do not claim that a generated voice is the original actor's voice.

## 8. Current implementation status
- Data model for evidence-backed, timestamped vocal-delivery profiles: added.
- Data model for stable per-speaker synthetic voice assignment and user override source: added.
- Capability-aware mapping from source delivery profiles to bounded synthesis controls, including neutral fallback when the selected engine lacks a feature: added (planning model only).
- Product requirements and roadmap: updated.
- Bounded, overlapping audio-window planning with explicit sample-budget completeness: added (timestamp planning only).
- Timestamped speech/non-speech turn data model and overlap-preserving chronological timeline: added (data foundation only).
- Actual audio decoding, voice activity detection, ASR, diarization, delivery classification, translation, expressive TTS integration, and listening evaluation: not implemented yet.
