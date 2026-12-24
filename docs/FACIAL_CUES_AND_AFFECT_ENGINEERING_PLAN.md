# Facial cues, temporal body language, and apparent-affect engineering plan

## Status and scope

This document defines the implementation contract for future facial-cue, gaze, posture, gesture, interaction, voice-prosody, and apparent-affect components. It is a design specification, not a claim that a recognition model or backend is already connected.

The system must describe evidence before offering an interpretation. It must never claim direct access to a person's private thoughts, feelings, intentions, desire, pleasure, consent, personality, or mental-health state.

## 1. Two-stage output: cues first, interpretation second

Every analysis interval should produce two logically separate records.

### A. Observable cue record

A cue record should include:
- stable, job-local participant reference (never a real-world identity);
- start and end timestamps;
- cue family and normalized label;
- concise neutral description of what is visible or audible;
- modality and supporting evidence IDs (frames, audio segments, transcript, or OCR only when relevant);
- visibility/quality flags: clear, partly visible, occluded, out of frame, blurred, low light, off-axis, or unclear;
- model name/version and calibrated confidence, if available.

Cue families include:
- face movement: eyebrow movement, eye opening/closing, visible gaze direction, cheek movement, mouth configuration, smile-like movement, frown-like movement, jaw movement;
- head and gaze: head turn, nod, head lowered/raised, looking toward/away from a visible target;
- posture and movement: body orientation, leaning, stillness, pacing, sudden movement, approach, withdrawal, posture transition;
- hands and gestures: open/closed hand, pointing, reaching, covering face, hand-to-face movement, visible contact;
- interaction response: observable approach, pause, withdrawal, reciprocal movement, resistance, or no clear response;
- voice/audio: pitch range, loudness, speaking rate, pauses, laughter, crying-like vocalization, tremor-like quality, and prosodic change. These are acoustic observations, not proof of emotion.

Do not emit a cue when the relevant region or audio is not sufficiently observable. Record the limitation instead.

### B. Optional apparent-affect interpretation

Only after cue extraction, a separate interpretation stage may produce:
- a broad apparent-affect category already defined in `VideoHumanAffect`;
- optional interaction-tone category;
- a cautious natural-language phrase (for example, “appears tense” or “may be excited”);
- linked cue IDs and evidence IDs;
- confidence calibrated on held-out evaluation data;
- uncertainty reason and any conflicting cues.

An interpretation must not be generated from one isolated cue. If independent cues do not converge, report the cues and mark affect as MIXED or UNCLEAR. The system must be able to return no affect interpretation at all.

## 2. Temporal reasoning

Use short overlapping windows around meaningful changes, then aggregate across a scene:
1. detect and track a participant with a temporary reference;
2. sample multiple frames with timestamps, increasing density during fast movement or expression change;
3. extract face/body/gesture cues with visibility and quality flags;
4. align available voice and dialogue evidence to the same media time;
5. compare changes across adjacent windows and the participant's recent baseline within that clip;
6. distinguish a brief event from a sustained pattern;
7. produce a cautious interpretation only if evidence and calibration thresholds are met.

Never use a person's appearance, demographic assumptions, disability, clothing, or body shape as an affect baseline. A camera cut or shot/reverse-shot must not be mistaken for a person changing expression. If tracking identity continuity is uncertain, start a new temporary track rather than merging people.

## 3. Multi-cue evidence rules

- A smile-like mouth shape alone does not establish happiness.
- Tears alone do not establish sadness.
- Loud speech alone does not establish anger.
- Stillness does not establish calm or agreement.
- Physical closeness does not establish affection, romance, or consent.
- A gaze direction does not establish attraction, intention, or attention with certainty.
- Laughter may be nervous, social, scripted, or unrelated to happiness.
- Vocal pitch or loudness varies naturally between speakers and contexts.
- Excitement, agitation, surprise, fear, affection, and possible arousal-related cues must remain distinct; do not collapse them into one label.

When possible, require converging evidence from at least two distinct cue families (for example, facial movement plus posture, or gesture plus prosody). This is a conservative design gate, not a universal scientific rule; thresholds must be tuned and validated for each model and deployment condition. Multiple frames from the same short burst are not independent modalities.

## 4. Adult-scene and possible arousal-cue handling

The adult-scene narration preference is independent from ordinary scene description, translation, OCR, and general action narration. When disabled, omit the permitted adult-scene detail without claiming the scene was absent. When enabled, describe only relevant observable behavior neutrally and proportionately.

Possible arousal-related cues are especially uncertain. The system may report a directly visible cue or explicit spoken self-report and, only when supported, say it could be associated with arousal. It must not assert an internal arousal state, desire, pleasure, intent, or consent. It must not infer adult status from appearance. If age is uncertain or a participant may be under 18, do not generate explicit sexualized descriptions; apply the non-graphic safety classification and applicable restrictions. User preferences cannot disable these safeguards.

## 5. Quality and fairness evaluation

Build a consented, appropriately licensed, privacy-reviewed benchmark with diverse clips and independent human annotations. Include:
- varied skin tones, age bands, face shapes, disabilities and neurodiversity;
- varied cultural expression norms and communication styles;
- glasses, masks, facial hair, makeup, head coverings, mobility aids;
- low light, backlighting, camera motion, blur, occlusion, low resolution, off-axis faces;
- animation, staged performance, comedy, news, documentary, and ordinary conversation;
- clips where cues are intentionally ambiguous or contradictory.

Measure separately:
- cue detection precision/recall and per-class false-positive/false-negative rates;
- tracking identity switches and incorrect participant merges;
- timestamp alignment and event duration error;
- apparent-affect precision/recall only where labels are appropriate and annotator agreement is adequate;
- confidence calibration, abstention quality, and subgroup performance;
- Khmer narration factuality, uncertainty phrasing, usefulness, and unnecessary verbosity.

Do not train or evaluate against presumed inner states as if they were objectively visible. Human annotations should label observable cues separately from annotators' uncertain interpretations. If annotation agreement is low, do not treat that label as a reliable ground truth.

## 6. Privacy, safety, and user experience

- Use temporary participant references; do not perform face identification or search for a person's identity.
- Process locally where feasible; obtain explicit consent before cloud upload.
- Minimize retention of face crops and raw media; define deletion and access controls.
- Make all settings TalkBack accessible and announce state changes.
- Provide concise, balanced, and detailed narration levels.
- Let the listener request “describe the visible cues” separately from “what might the mood be?”
- Expose model limitations and allow abstention; never present a confidence number without calibration evidence.

## 7. Suggested delivery sequence

1. Define typed cue and quality records with validation and unit tests.
2. Add a provider-neutral face/body/gesture/prosody adapter interface.
3. Add timestamped cue aggregation and participant-track continuity checks.
4. Add a separate apparent-affect interpreter that consumes cue records only.
5. Add calibrated thresholds, abstention, and contradiction handling.
6. Build the benchmark and evaluate across diverse conditions before enabling default narration.
7. Connect the result to Khmer narration and the independent adult-scene preference.
8. Run TalkBack, privacy, performance, battery, and multi-device tests.

A completed schema, adapter interface, or settings control is not evidence that recognition works. Mark each stage as NOT_STARTED, PROCESSING, PARTIAL, COMPLETE, or FAILED, and expose only validated capabilities.
