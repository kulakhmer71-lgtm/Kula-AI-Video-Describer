# Complete visual truth and accessibility policy

## Purpose

The Kula AI Video Describer exists to give blind and low-vision users access to the visual information that a sighted viewer can obtain from a video. The analyzer should be thorough, direct, respectful, and evidence-grounded. It must not omit a relevant visible detail merely because it is unusual, intimate, sensitive, or uncomfortable to describe. At the same time, it must not invent details or present uncertain interpretations as facts.

This policy defines what future perception, reasoning, and Khmer narration components must do. It is a product and engineering contract, not a claim that automatic recognition is already implemented or perfectly accurate.

## The central rule: report what the media actually shows

For every relevant claim, the system must distinguish:

1. **Observed:** directly visible or audible in the source.
2. **Inferred:** a possible explanation supported by multiple observations.
3. **Unknown:** not visible, obscured, too small, blurred, outside the frame, or otherwise not reliably determined.

Narration must never silently turn an inference or unknown into a fact. Prefer precise language such as “the frame shows…”, “appears to…”, “may be…”, and “this part is not clear”. If the evidence does not support a detail, say so or leave it unreported; never fill the gap with a guess.

## Complete visual coverage

The analyzer should inspect and report relevant details across all visible parts of the frame, not just the central subject:

- People: visible body parts, posture, movement, clothing, accessories, position, orientation, and changes over time.
- Objects: shape, size relative to nearby objects, color when reliable, material appearance, condition, position, handling, and movement.
- Places and surroundings: indoor/outdoor setting, room or environment layout, surfaces, furniture, landscape, weather cues, lighting, and relevant background activity.
- Text and symbols: subtitles, signs, labels, screens, documents, logos, numbers, and other readable on-screen content, with OCR uncertainty retained.
- Actions and events: what happens, who or what is involved, the order of actions, transitions, cause only when supported, and the result that is actually visible.
- Spatial relationships: near/far, left/right within the frame, above/below, in front/behind, entering/leaving, and object/person contact when observable.
- Audio context: speech, speaker turns, language changes, music, environmental sounds, and important sound events, aligned to media time.
- Scene continuity: recurring tracked entities, objects, clothing changes, scene changes, and unresolved identity/continuity uncertainty.

The analyzer must not focus only on faces or prominent objects. It should use adaptive sampling and revisit important or ambiguous intervals when permitted by the processing budget.

## Human body and anatomy coverage

The body-part checklist is a completeness audit, not a detector. A future visual model must actively inspect every applicable region in the sampled frames and record one of these states for each region:

- CLEAR: visible with enough detail to describe.
- PARTLY_VISIBLE: only part of the region is visible.
- OCCLUDED: another object or person blocks it.
- COVERED: clothing or another covering hides the underlying region.
- OUT_OF_FRAME: the camera does not include it.
- UNCLEAR: the image does not support a reliable determination.
- NOT_APPLICABLE: the region is not relevant to the tracked subject or cannot meaningfully be assessed in that observation.

Do not confuse COVERED, OCCLUDED, OUT_OF_FRAME, and UNCLEAR. A hidden body part must never be reported as absent. Left and right sides should be distinguished only when the frame supports the distinction.

When an anatomical region is genuinely visible, the system may describe the visible anatomy in neutral, factual, non-graphic language, including intimate body regions when relevant to understanding the scene. Do not suppress a relevant observation solely because the region is private. Describe only what the image establishes; do not infer biological sex, gender identity, sexual orientation, reproductive status, age, consent, relationship, or personal identity from anatomy, body shape, clothing, voice, or movement. Do not add erotic embellishment, speculate about private life, or turn a brief visual observation into a judgment about the person.

For every region, record the time range, supporting frame evidence, visibility/covering state, confidence, and any limitation such as blur, low resolution, lighting, camera angle, motion, or obstruction. If the image cannot distinguish a feature, explicitly mark it unclear. Never claim complete anatomical recognition merely because every checklist entry has a value.

## Human actions, interaction, expression, and apparent age

Describe visible posture and action sequences with timestamps and involved body parts where supported. Describe interactions as observable behavior: for example, two people face each other, one reaches toward the other, or one person steps away. Do not turn a gesture into a claim about relationship, intention, willingness, or consent.

Describe facial and vocal cues before any affect interpretation. Use cautious labels such as “appears upset” only when multiple cues support them. A smile alone does not prove happiness; tears alone do not prove sadness. Do not diagnose mental health or personality.

If a broad apparent-age description is relevant and permitted, keep it uncertain and broad. Never claim an exact age or treat visual appearance as proof of legal age. If age is unclear, say so.

## Facial expression, body language, and apparent affect

The analyzer should first record visible and audible cues, then (optionally) produce a cautious interpretation. Relevant cues may include:

- Facial movement and configuration: visible changes around the eyebrows, eyes, cheeks, and mouth; smiling, frowning, jaw tension, or other clearly observable movement.
- Gaze and head movement: looking toward/away from another participant, head turning, nodding, or lowered head, without assuming what the person is thinking.
- Posture and gesture: body orientation, muscle/posture tension when visually evident, open/closed posture, hand gestures, pacing, sudden movement, stillness, and changes in distance.
- Interaction response: approach, withdrawal, reciprocal or non-reciprocal movement, pause, hesitation, or observable resistance. These are behavior descriptions, not proof of willingness or consent.
- Audio cues: loudness, pace, pitch/prosody, laughter, crying, pauses, and explicit spoken statements, aligned with the video timeline.

Use multiple frames over time and combine independent modalities when available. A single smile does not prove happiness; tears do not prove sadness; raised volume does not prove anger; physical closeness does not prove affection or consent. When evidence is mixed or weak, describe the cues and mark the apparent affect as mixed or unclear. Use cautious phrasing (“appears…”, “may suggest…”) and never claim direct access to a person's inner state.

Possible excitement, agitation, surprise, fear, affection, and arousal-related cues must not be collapsed into one category. For adult scenes, report only directly observable behavior or physiological cues and clearly mark any possible association with arousal as uncertain. Do not infer desire, pleasure, consent, intent, personality, or a mental-health condition. Do not infer adult status from appearance; age uncertainty continues to trigger the applicable non-graphic safety handling.

Facial-expression and affect recognition must be evaluated for false positives and false negatives across lighting, camera angle, motion blur, occlusion, skin tones, age bands, disability, neurodiversity, and cultural variation. If a model is not validated for the conditions in a clip, downgrade confidence or report the feature as unclear/unavailable.

## Evidence and confidence requirements

Every important visual statement must link to one or more actual frame/evidence references and a media timestamp. Speech statements must link to aligned audio and transcript evidence. OCR statements must link to the image crop/frame. Cross-modal interpretations must cite each modality used.

Confidence must be calibrated against real validation data; it must not be a decorative number invented by the model. The system should retain:
- source evidence IDs and timestamps;
- direct observation text;
- optional interpretation stored separately;
- confidence and uncertainty reason;
- model/provider and model version;
- sampling interval and processing limitations;
- contradiction or disagreement flags.

If two models or modalities disagree, preserve the conflicting observations and mark the conflict for review. A second model may verify high-impact or low-confidence details selectively. Agreement between models is not proof if they rely on the same weak evidence.

## Narration for blind and low-vision listeners

The final Khmer narration should help the listener construct a coherent mental picture:
- begin with a concise overview of the scene and setting;
- describe the main subjects and their relevant visible appearance;
- explain important actions in chronological order;
- include spatial relationships and meaningful background details;
- mention relevant text and sounds;
- explain scene changes and continuity;
- distinguish direct observation from interpretation;
- disclose uncertainty and important unseen/obscured areas;
- avoid repeating dialogue when the dialogue already communicates the same information;
- fit narration into audio gaps where possible and provide detail modes without losing essential facts.

Do not overwhelm the listener with repetitive low-value details. Prioritize information that changes the listener's understanding, but make deeper detail available on request or in a detailed narration mode. The user must be able to choose concise, balanced, or detailed narration.

## Privacy, dignity, and safety

The goal is accessibility, not concealment or sensationalism. Relevant visible information should be described neutrally and proportionately. Do not identify private individuals, infer protected traits, sexualize people, or speculate about intimate relationships. Do not infer consent from body language. If a clip contains nudity or intimate imagery, use factual non-graphic anatomical language limited to what is necessary for understanding; follow applicable platform and legal restrictions.

## Required engineering stages before claiming deep understanding

1. Decode media and build timestamp-accurate frame/audio segments.
2. Adaptive scene detection and frame sampling, including important transitions and fast motion.
3. Visual detection and tracking for people, body regions, objects, and scene elements.
4. Pose/keypoint and temporal action recognition, with explicit visibility and occlusion states.
5. OCR, speech recognition, language detection, speaker-turn tracking, and sound-event detection.
6. Cross-modal event fusion and whole-video continuity context.
7. Evidence-grounded interpretation with contradiction checks and calibrated uncertainty.
8. Khmer narration planning, translation, TTS/dubbing, and audio synchronization.
9. Automated benchmark evaluation and human review, including Khmer speakers and blind/low-vision users.

Evaluate precision, recall, false positives, missed details, temporal ordering, evidence traceability, uncertainty calibration, Khmer fluency, audio overlap, and usefulness to blind/low-vision listeners. Test across varied lighting, camera angles, skin tones, clothing, body shapes, mobility aids, occlusion, low resolution, motion blur, and video genres.

## Honest capability labels

The app must distinguish stages such as NOT_STARTED, PROCESSING, PARTIAL, COMPLETE, and FAILED. A complete data structure or checklist is not proof that a model actually recognized the content. Never label a video “fully understood” unless every required stage completed and the result passed the configured quality gates. Even then, communicate residual uncertainty: no AI system can guarantee perfect understanding of every frame or every hidden detail.


## Sexual-content and possible arousal-cue accessibility

Accessibility must not silently hide a relevant sexual or intimate scene merely because it is adult or private in nature. When permitted by applicable platform and safety rules, the analyzer should identify the scene and describe observable details that help a blind or low-vision listener understand what is happening. Keep descriptions factual, neutral, non-sensational, and proportionate to the selected detail level. Do not add erotic embellishment.

The analyzer may describe what is visibly established, such as nudity or clothing state, proximity, body positioning, kissing, touching, undressing, and other visible sexual behavior. Every claim must be tied to timestamps and supporting evidence. Describe anatomy only to the degree needed to accurately explain the scene; distinguish visible, partly visible, covered, occluded, out-of-frame, and unclear regions.

Arousal itself is an internal physiological and psychological state that cannot be reliably established from a video image alone. The system may report a directly visible bodily cue or an explicit spoken self-report, and may cautiously say that a cue *could be associated with* arousal when the evidence warrants it. It must not state that a person is aroused, desires sex, enjoys an act, or intends an act as a fact based only on facial expression, body shape, movement, nudity, or contact. If the cue is ambiguous, say that it is unclear. Do not infer consent from stillness, reciprocation, facial expression, or movement; report only the observable response and its uncertainty.

Do not infer adult status from appearance. If a participant's age is uncertain or the person may be under 18, do not produce explicit sexualized descriptions; use only a brief, non-graphic safety classification and follow applicable child-safety restrictions. Do not identify participants or infer their relationship, sexual orientation, gender identity, or private sexual history. User control over adult-content narration does not override these safety requirements.

The feature must be independently configurable so users can choose whether permitted adult-scene descriptions are included and how detailed narration should be. Turning the option off must not falsely report that no such content exists; the app may indicate that a category was omitted by the user's setting without exposing unnecessary detail. When enabled, report only evidence-backed observations and preserve uncertainty.

