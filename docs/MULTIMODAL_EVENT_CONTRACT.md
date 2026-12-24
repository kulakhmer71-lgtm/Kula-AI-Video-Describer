# Multimodal understanding event contract

This document defines the internal contract between perception, reasoning, narration planning, and Android playback. It is a data contract, not a claim that the processing pipeline is already implemented.

## Design goals
- Preserve a single, timestamped story timeline across video, audio, and OCR.
- Keep direct observations separate from inferred meaning.
- Make every statement traceable to evidence and confidence.
- Allow providers and local models to be replaced without changing the Android UI.
- Deliver concise, natural Khmer narration suitable for blind and low-vision listeners.

## Event record

A normalized event contains:
- `id`: stable job-local event identifier.
- `start_ms`, `end_ms`: media timestamps; end must be greater than start.
- `kind`: `visual_observation`, `speech`, `sound`, `ocr`, `action`, `scene_change`, `interpretation`, or `narration`.
- `observation`: concise description of directly detected evidence.
- `interpretation`: optional contextual meaning, never substituted for observation.
- `evidence_ids`: references to source frame, audio segment, OCR, or metadata records.
- `confidence`: calibrated value from 0.0 to 1.0.
- `entity_refs`: temporary, non-identifying references only when continuity is supported.
- `speaker_ref`: temporary speaker-turn reference when supported by audio.
- `language`: detected source language for speech/OCR when known.
- `priority`: narration importance from 0.0 to 1.0.
- `uncertainty_reason`: optional reason such as occlusion, noise, blur, or model disagreement.

## Example (illustrative only)

```json
{
  "id": "evt_0007",
  "start_ms": 12400,
  "end_ms": 16800,
  "kind": "action",
  "observation": "A person places a small box on the table and opens it.",
  "interpretation": "The person may be demonstrating the contents of the box.",
  "evidence_ids": ["frame_0124", "frame_0131", "frame_0140"],
  "confidence": 0.91,
  "entity_refs": ["person_1", "object_box_1"],
  "speaker_ref": null,
  "language": null,
  "priority": 0.82,
  "uncertainty_reason": null
}
```

The example must not be treated as an actual analysis result.

## Evidence rules
1. Visual claims must cite one or more sampled frames or a tracked visual sequence.
2. Speech claims must cite the aligned audio segment and ASR confidence.
3. OCR claims must cite the crop/frame and OCR confidence.
4. Interpretations must cite the observations they depend on.
5. Do not infer identity, ethnicity, health, or personal relationships from appearance.
6. When evidence is insufficient, omit the claim or say in Khmer that the detail is unclear.
7. When audio and visual evidence disagree, preserve both observations and flag the conflict.

## Context state per job
Maintain:
- chronological event timeline;
- scene boundary list;
- temporary entity continuity map;
- speaker-turn map;
- names and terminology glossary;
- source-language map by segment;
- unresolved questions and contradictions;
- already narrated event IDs to avoid repetition.

Context summaries must be bounded in size and must retain timestamps and unresolved uncertainty. Do not store hidden chain-of-thought.

## Narration planner
- Rank events by importance to understanding the story.
- Prioritize actions, scene changes, spatial relationships, and context not conveyed by dialogue.
- Avoid speaking over important dialogue when possible.
- Do not repeat dialogue as scene description.
- Fit utterances into available gaps; if no gap exists, use a short pause or defer low-priority details.
- Support brief, balanced, and detailed modes.
- Generate Khmer as the sole target language for translated narration.
- Preserve names, numbers, and technical terms consistently using the job glossary.

## Quality gates
Before a result is released, validate:
- timestamp order and media duration bounds;
- evidence references exist;
- no event has an invalid confidence value;
- interpretation is supported by cited observations;
- contradictions are flagged;
- repeated narration is suppressed;
- Khmer output is coherent and does not omit critical negation, numbers, names, or instructions;
- audio timing does not collide unnecessarily with original dialogue or TalkBack.

## Privacy and retention
Evidence references should point to short-lived job-scoped media derivatives. Apply deletion policy to source uploads, sampled frames, audio chunks, transcripts, and derived artifacts. Do not include raw media or full transcripts in routine logs.


## Android foundation status

The Android project currently contains validated event and timeline models plus a job-local continuity index. These classes organize analyzer-provided evidence and references; they do not perform video recognition, speaker diarization, identity matching, translation, or narration. A repeated entity or speaker reference must be assigned by a future analyzer only when its evidence supports continuity. Missing references remain unlinked rather than being guessed.


## Whole-video story context

The Android foundation also includes `VideoStoryContext`. It groups the validated timeline into chronological scene windows using only explicit `SCENE_CHANGE` event timestamps. Each event is assigned to the scene containing its start timestamp; this keeps the grouping deterministic even when an event overlaps a boundary. Events at the exact video-end timestamp remain in the final scene.

The story context exposes the existing `VideoContextIndex` for entity and speaker continuity. It does not generate scene summaries, infer plot or intent, decide that two unlinked references are the same person/object, or resolve contradictions. Those tasks require future multimodal analyzers and evidence-backed reasoning services. Empty or uncertain evidence must remain empty or explicitly uncertain rather than being filled with guesses.


## Uncertainty and contradiction review model

The Android foundation includes `VideoEvidenceReview`, a validated container for findings explicitly supplied by a future analyzer. A finding is either an uncertainty or a contradiction, carries a severity and explanation, and references one or more known timeline event IDs. Contradictions must cite at least two distinct events. Unknown event references and duplicate finding IDs are rejected.

This model does not automatically decide that two claims conflict, assign severity, or resolve disagreements. The analyzer must provide those judgments and evidence links. An empty review means no findings were supplied; it is not proof that the video is fully understood or error-free. The app should preserve uncertainty in user-facing narration rather than silently choosing one unsupported claim.


## Typed cross-modal evidence index

The Android foundation includes `EvidenceReference` and `VideoEvidenceIndex`. Each evidence reference has a job-local ID, modality (`VISUAL_FRAME`, `AUDIO_SEGMENT`, `SPEECH_TRANSCRIPT`, `OCR_TEXT`, or `MEDIA_METADATA`), media timestamp range, an opaque source reference, confidence, and optional language.

The index validates that:
- evidence IDs are unique and all event evidence IDs resolve;
- evidence and event timestamps remain within the video duration;
- each linked evidence time range overlaps the event it supports;
- one evidence item can support multiple events, and reverse lookup remains available;
- evidence can be grouped by modality for cross-modal review.

The source reference is an opaque, job-scoped handle, not a filesystem path or embedded media. The model stores references and metadata only; it does not decode frames, transcribe speech, run OCR, align audio, judge semantic agreement, or infer that two sources describe the same real-world person or object. Unlinked evidence may be retained for later analyzer review, but it is not silently attached to an event.


## Unified video analysis snapshot

`VideoAnalysisSnapshot` is the immutable job-level boundary that combines the validated timeline, typed evidence index, explicit scene grouping, continuity index, analyzer-supplied uncertainty/contradiction review, narrative claims, and job-local terminology glossary. It is created as one unit so every component is validated against the same timeline and video duration.

The snapshot exposes the chronological event IDs and read-only access to each foundation model, including scene/whole-video narrative claims and approved source-to-Khmer term mappings. It rejects missing evidence references, out-of-range evidence, mismatched evidence/event time ranges, and review findings that point to unknown events. Empty inputs are permitted for a job that has not yet been analyzed; an empty snapshot must never be presented as a successful or complete understanding of the video.

This aggregate does not itself summarize a story, infer intent, translate speech, run OCR, identify speakers, or generate Khmer narration. It is the consistent, validated input that future perception and reasoning services can consume. The Android app must distinguish a job that is merely created from one whose analysis stages have actually completed.


## Evidence-grounded narrative context

`VideoNarrativeContext` stores claims supplied by a future analyzer and organizes them for scene-by-scene narration and whole-video context. Each claim declares whether it is a direct observation or an interpretation, its scope (one scene or the whole video), confidence, supporting event IDs, and optional uncertainty/contradiction finding IDs.

Validation rules:
- Every claim must cite at least one known timeline event.
- Scene-scoped claims must reference events assigned to that exact scene.
- Whole-video claims use an explicit whole-video scope and may connect events across scenes.
- Optional review-finding references must resolve to known findings.
- Claim IDs and references must be unique within their respective lists; confidence must be within 0.0–1.0.
- Claims are exposed in chronological order and immutable collections.

The model does not generate summaries, infer intent, decide whether events are causally related, or improve the analyzer's confidence. In particular, an interpretation remains an analyzer-supplied hypothesis and must not be narrated as a directly observed fact. Empty narrative claims mean no narrative claims were supplied, not that the video has no story. `VideoAnalysisSnapshot` now optionally accepts these claims and validates them against the same timeline, scene grouping, and review findings.


## Consistent terminology and Khmer glossary

`VideoTerminologyGlossary` stores job-local term mappings supplied by a future analyzer or translation service. Each entry contains the source term, its approved Khmer rendering, source language, category, aliases, confidence, and one or more supporting timeline event IDs.

The glossary:
- Uses exact source-term/alias lookup with case-insensitive matching for Latin-script terms.
- Rejects duplicate IDs, duplicate source terms/aliases, invalid confidence, and unknown event references.
- Keeps entries and aliases immutable.
- Returns no mapping for an unknown term; callers must not invent a Khmer rendering or silently select a similar entry.
- Keeps names, speaker labels, place names, organizations, objects, and technical/general terms categorized separately.

The glossary does not translate terms, identify a person, infer that two different names refer to the same entity, or persist information outside the current video job. A future translator may use approved entries to keep names and terminology consistent across scenes while preserving the source meaning.


## Cross-scene continuity memory

The Android foundation includes `VideoContinuityMemory`, derived from explicit scene groups and analyzer-assigned temporary entity/speaker references. Each track records first/last timestamps, scene indices, supporting event IDs, evidence IDs, and average event confidence. This allows later narration to refer consistently to the same tracked entity or speaker across scenes.

Only an identical opaque reference supplied by the analyzer is linked. Missing references remain unlinked; different references are never merged based on appearance, voice similarity, names, or assumptions. The memory is immutable and limited to one analysis job. It does not recognize people, identify real-world speakers, infer relationships, or create descriptive names.


## Analyzer-reported event relationship graph

The Android foundation includes `VideoEventRelationGraph`, an immutable graph of explicitly reported relationships between known timeline events. Supported relationship labels are `PRECEDES`, `CONTINUES`, `RESPONDS_TO`, `SAME_ACTIVITY`, and `CONTRASTS_WITH`. Each link has a stable job-local ID, source and target event IDs, a short explanation, and confidence. The graph supports incoming and outgoing lookup for narration planning.

Every endpoint must resolve to the same validated timeline; self-links and duplicate relation IDs are rejected. A `PRECEDES` link must agree with event timestamps. The graph does not infer relationships, prove causation, or convert an interpretation into an observation. These links must be supplied by a future analyzer and remain hypotheses when their confidence is limited. `VideoAnalysisSnapshot` now accepts and validates the graph alongside the other job-level models.


## Evidence-grounded person appearance and anatomy

The Android foundation includes `VideoPersonAppearance`, an immutable per-person, per-time-range visual description supplied by a future visual analyzer. It stores a temporary job-local person reference, timestamp range, confidence, supporting visual-frame evidence IDs, face descriptors (face shape, hair, eyes, eyebrows, nose, mouth, ears, facial hair, and visible expression), body-build description, posture, movement, clothing, and per-body-part visibility.

Body-part coverage distinguishes head/face and facial features, neck and torso, shoulders, chest/back/abdomen/waist/hips, and left/right arms, hands, fingers, legs, knees, feet and toes. Each part can be marked `CLEAR`, `PARTLY_VISIBLE`, `OCCLUDED`, `OUT_OF_FRAME`, or `UNCLEAR`. A missing part is not evidence that the part is absent. The model requires supporting visual-frame references that overlap its timestamp range and is validated by `VideoAnalysisSnapshot`.

These descriptors describe only visible appearance and movement. They must not be used to identify a real person, infer gender/sex, ethnicity, health, age, personality, or relationships. In particular, apparent clothing or body shape must never be treated as proof of whether someone is male or female. If a user needs a clear account of a person's appearance, the narrator should use neutral wording such as “a person with short hair, wearing a blue shirt” and state when a feature is hidden, blurred, distant, or uncertain. The model stores analyzer-provided descriptions; it does not itself detect people, locate anatomical landmarks, classify body parts, or generate narration.


## Evidence-grounded human action and posture observations

The Android foundation includes `VideoHumanMotion`, an immutable observation for one tracked participant over a timestamp range. It stores one or more action labels, posture at the start and end of the interval, motion phase, involved body parts, related temporary entity references, confidence, a concise description, and supporting visual-frame evidence IDs.

The action vocabulary covers stationary postures (standing, sitting, lying, kneeling, squatting, crouching), transitions (bending, leaning, stretching, reaching, getting up, falling), locomotion (walking, running, sprinting, jumping, hopping, skipping, crawling, climbing, descending, rolling), expressive movement (turning, nodding, shaking the head, waving, pointing, gesturing, raising/lowering hands, clapping), object interaction (pushing, pulling, lifting, carrying, throwing, catching, kicking, opening, closing, picking up and putting down), and common activities (dancing, swimming, cycling, riding, eating, drinking, speaking, singing, laughing, crying, writing, drawing, typing, exercising and playing sport). The vocabulary is extensible; unknown or ambiguous activity must remain `UNKNOWN` rather than be guessed.

The snapshot validates that each motion references existing visual-frame evidence that overlaps its time range and falls within the video duration. Multiple adjacent observations can represent a sequence such as standing → walking → running → jumping → landing → kneeling. A future analyzer should describe the order, duration, direction, speed changes, body-part involvement, interaction with nearby objects, and transitions between postures. It must not infer intent, emotion, injury, or cause from a movement alone.

The appearance model includes a general pelvic/intimate-region visibility marker only for cautious content and privacy handling. It is not a request to generate explicit anatomical descriptions. If intimate content is detected, use a non-graphic safety label or omit unnecessary detail; do not infer a person's sex/gender, age, identity, or other sensitive traits from anatomy or appearance.

This is a validated data foundation, not a pose-estimation or action-recognition engine. Real detection requires future visual models, temporal tracking, and evaluation across camera angles, occlusion, low light, motion blur, different body shapes, mobility aids, and diverse movement patterns.


## Human affect, interaction tone, and broad apparent age

The Android foundation includes two separate evidence-backed records:

- `VideoHumanAffect` stores a time-bounded apparent affect (joy, happiness, sadness, melancholy, anger, frustration, fear, anxiety, surprise, disgust, calm, confusion, excitement, affection, tenderness, neutral, mixed, or unclear), an interaction tone (romantic tone, affectionate, friendly, hostile, formal, playful, supportive, or unknown), the evidence modality, observable cues, evidence IDs, and confidence.
- `VideoApparentAge` stores only a broad visual age band (child, teenager, young adult, adult, older adult, or unclear), supporting visual evidence, confidence, and an uncertainty note. It never stores an exact age.

Affect labels are hypotheses about the expression or tone visible/audible in a particular segment, not facts about someone's private internal feelings or mental health. The analyzer should describe observable cues first (for example, smiling, tears, a raised voice, relaxed posture, or gentle speech) and use cautious wording such as “appears joyful” only when multiple cues support it. A smile alone does not prove happiness; tears do not prove sadness. Mixed, acted, masked, culturally different, or unclear expressions must remain possible.

“Romantic tone” describes a possible tone of an interaction only when contextual cues support it. It must not be used to claim that people are a couple, are in love, or have consented to anything. Do not infer sexuality, gender identity, relationship status, personality, or mental-health diagnosis from appearance or expression.

Age estimates must remain broad and uncertain because lighting, camera angle, makeup, image quality, and individual variation make visual age estimation unreliable. Do not output exact ages or use a visual estimate as proof of legal age. When age matters for safety, use conservative handling and do not assume an adult from appearance alone.

Gender and sex are not inferred from face, voice, body shape, clothing, anatomy, or movement. Use neutral descriptions unless a person explicitly self-identifies in the content and that information is relevant to the user's request. Snapshot validation requires affect evidence to match its declared modality and age estimates to reference overlapping visual-frame evidence.

These are validated data models and integration points, not a trained emotion, relationship, or age detector. Actual recognition still requires model adapters, calibration, bias testing across cultures and presentations, and human evaluation.


## Evidence-grounded interaction between people

The Android foundation includes `VideoHumanInteraction`, a timestamped observation of an interaction between two distinct temporary person references. Its vocabulary distinguishes approaching/moving away, facing each other, holding hands, hugging, kissing, gentle touch, caressing, comforting, supporting, handshake, high-five, dancing together, helping, playful/shared activity, argument gestures, and physical conflict.

Each record stores the two tracked participant references, time range, interaction type, broad non-graphic contact area, an observed response category (reciprocal, welcoming, neutral, withdrawing, resisting, not observed, unclear), observable cues, confidence, and supporting visual-frame evidence IDs. The snapshot validates that the interaction is within video duration and every evidence reference is a known visual frame overlapping the interaction.

These labels describe visible behavior only. They do not establish that participants are romantic partners, are in love, or have consented. A reciprocal or welcoming response is only an observed movement pattern, not proof of consent. If a participant's response is hidden or ambiguous, use `UNCLEAR` or `NOT_OBSERVED`. Narration should say “two people are holding hands” or “one person appears to hug the other,” not “the couple” unless a relationship is explicitly established by relevant content. Use non-graphic descriptions and avoid unnecessary intimate detail.

This is a validated data model, not a trained interaction-recognition system. Actual recognition requires visual interaction models, temporal tracking, confidence calibration, testing under occlusion/camera cuts, and human evaluation.


## Complete visible-body coverage checklist

VideoPersonAppearance exposes a complete checklist covering every declared body-part label, including left/right paired parts from head and face through shoulders, arms, hands, fingers, torso, abdomen, hips, legs, knees, calves, ankles, feet, and toes. It also includes broad pelvic/intimate-region visibility labels for privacy-aware, non-graphic handling.

For every body-part label the checklist returns one explicit visibility state: CLEAR, PARTLY_VISIBLE, OCCLUDED, OUT_OF_FRAME, or UNCLEAR. If the analyzer supplied no observation, the model reports UNCLEAR and lists that part as unreported; it never assumes the part is visible or absent. This improves completeness auditing but cannot guarantee that a perception model actually detects every part in every frame. Occlusion, clothing, camera framing, resolution, motion blur, and sampling gaps remain limitations.

The model records visible anatomy only. It must not infer sex, gender identity, or other personal identity attributes from anatomy or appearance. Any intimate-region content must remain non-graphic, privacy-aware, and limited to what is necessary for accessibility.
