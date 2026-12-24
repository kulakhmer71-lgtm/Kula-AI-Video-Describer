# Product requirements

## Purpose
Build an Android app that makes video content more understandable to blind and low-vision users by providing synchronized Khmer scene description, translated dialogue, and readable on-screen text.

## Core user journeys
1. Select a video stored on the device and start accessible playback/analysis.
2. Share a supported video or URL into the app and receive a clear compatibility result.
3. Enable or disable scene description, dialogue translation/dubbing, and OCR independently.
4. Listen in Khmer and adjust original-audio and Khmer-voice levels separately.
5. Choose a compatible output engine and voice mode; settings persist between sessions.
6. Use supported on-device features when offline and see which capabilities are unavailable or reduced.

## Functional requirements

### Video sources
- Support Android's system file picker for local video selection.
- Accept Android Sharesheet intents for supported media and URLs.
- Validate media type, source accessibility, and playback restrictions before processing.
- External-app capture is best-effort only. DRM, app policies, authentication, and Android capture restrictions may block it.

### Understanding and language
- Detect speech language automatically when possible.
- Handle multiple languages and language changes within one video.
- Transcribe speech, identify speaker turns, and translate supported speech into natural Khmer.
- Preserve names, places, numbers, technical terms, intent, and tone where context permits.
- Generate time-aligned descriptions of visible scenes, actions, setting, and meaningful changes.
- Describe visible people in detail when the video evidence supports it: face shape and visible facial features, hair, expression, body build, posture, movement, clothing, and the visibility of individual body parts.
- Track left/right body-part visibility, including head, face, torso, arms, hands, fingers, legs, feet, and toes; distinguish clearly visible, partly visible, occluded, out-of-frame, and unclear parts.
- Recognize a broad range of human postures and actions, including standing, sitting, kneeling, squatting, crouching, bending, lying down, walking, running, sprinting, jumping, hopping, crawling, climbing, falling, getting up, dancing, swimming, gestures, and object interactions.
- Track action sequences and posture transitions over time, with timestamps, confidence, involved body parts, and visual evidence.
- Recognize visible interactions between two tracked people, including approaching, holding hands, hugging, kissing, gentle touch/caressing, comforting, supporting, handshakes, high-fives, dancing together, helping, and conflict gestures; record both participants, timing, broad contact area, observable response cues, confidence, and supporting frames.
- Describe interactions as observable actions only; never infer romantic-partner status, love, intent, or consent from gestures alone. Use cautious wording when a response is unclear and avoid unnecessary graphic detail.
- If intimate regions are visible, handle them with privacy-aware, non-graphic content classification; do not produce unnecessary explicit detail or infer sex/gender from appearance.
- Use neutral descriptions of people; never infer sex/gender, identity, ethnicity, age, health, personality, or relationships from appearance.
- Read subtitles and other visible text with OCR; translate recognized text into Khmer.
- Mark low-confidence results and avoid inventing dialogue or visual details.
- Never infer a person's ethnicity or identity from appearance.
- Describe observable emotional cues (such as smiling, crying, raised voice, relaxed posture) separately from cautious estimates of apparent affect; support joy, sadness, melancholy, anger, fear, surprise, calm, confusion, excitement, affection, mixed, and unclear states.
- Describe interaction tone such as friendly, supportive, affectionate, playful, or possibly romantic only when contextual evidence supports it; never assert a relationship, love, or consent from appearance alone.
- If age estimation is useful, provide only a broad, uncertain visual age band (child, teenager, young adult, adult, older adult, unclear), never an exact age or verified legal-age claim.
- Do not infer sex or gender identity from appearance, voice, body shape, clothing, anatomy, or movement; use neutral wording unless relevant self-identification is explicitly present in the content.
- Do not diagnose mental-health conditions or treat apparent affect as a verified internal emotional state.

### Facial expression, body language, and apparent affect
- Analyze facial cues (for example, mouth/eyebrow/eye changes), gaze direction, posture, gestures, movement, interpersonal distance, observable responses, vocal prosody, and dialogue in timestamped context.
- Evaluate cues across multiple frames and modalities where available; do not assign an emotion from a single smile, tear, pose, or isolated facial movement.
- Store direct cues separately from an optional cautious affect interpretation. Use labels such as “appears tense” or “may be excited” only when multiple independent cues support them; otherwise report the visible cues and mark affect unclear.
- Treat excitement, agitation, surprise, fear, affection, and possible arousal as distinct uncertain interpretations, not interchangeable labels. Do not infer private desire, pleasure, consent, personality, diagnosis, or intent from expression or body language.
- Test expression and affect models across lighting, camera angle, motion blur, occlusion, skin tones, age bands, disability, neurodiversity, and cultural variation. If performance is not validated, show the feature as unavailable or uncertain rather than presenting it as reliable.

### Khmer audio
- Khmer is the target language for translated speech, descriptions, and translated OCR.
- Provide a standard Android TTS option when an installed engine supports Khmer.
- Provide an app-supported voice option when a compatible voice is available.
- Provide an enhanced AI voice pipeline only after voice, licensing, and API support are validated.
- Allow voice, rate, style, and volume controls only where the selected engine supports them.
- Keep a stable synthetic voice per detected speaker when possible; speaker and emotion classification are estimates, not facts.

### Audio mix
- Offer original speech audio: mute, reduce, equal, or custom level.
- Offer independent Khmer voice volume.
- Prefer Khmer dubbing as the prominent layer by default.
- Preserve background music/ambience when technically possible; dialogue/music separation is not guaranteed.
- Synchronize translated speech and descriptions with playback and avoid overlapping narration where possible.

### Accessibility
- TalkBack labels, roles, states, focus order, headings, and scalable text are required.
- Do not rely on color, animation, or visual-only status.
- Provide spoken or accessible status for processing, errors, and offline limitations.
- Avoid unexpectedly interrupting TalkBack audio.

### Online and offline
- Cloud mode may use multiple AI providers behind a secure orchestration backend.
- Use secondary model review selectively for ambiguous or high-impact segments rather than sending every segment to every provider.
- Offline mode should use locally available models for supported tasks such as OCR, limited speech recognition, basic scene processing, and TTS.
- Clearly distinguish full, reduced, and unavailable capabilities in offline mode.

## Non-functional requirements
- Protect user media and minimize retention.
- Require explicit consent before uploading private video/audio for cloud processing.
- Keep provider secrets on the server.
- Apply authentication, rate limits, quotas, abuse protection, and cost monitoring.
- Handle network loss and processing cancellation safely.
- Keep playback responsive and process media in bounded chunks.

## Acceptance principles
A feature is not complete merely because its UI exists. It must be implemented, tested on supported devices, verified with TalkBack, and documented with known limitations.


## Deep video understanding (required quality direction)

The app must aim to understand the meaning and purpose of a video, not merely list detected objects.

### Layered understanding
1. **Media inspection:** establish duration, frame rate, scene boundaries, audio tracks, subtitle tracks, orientation, and available metadata. Treat metadata as hints, not truth.
2. **Visual grounding:** sample frames adaptively around scene changes and meaningful motion. Identify visible objects, people as generic participants, actions, interactions, locations/settings, text, and changes over time. Ground every claim in visible evidence.
3. **Audio understanding:** detect speech segments, language per segment, speaker turns, non-speech sounds, music, and relevant environmental audio. Keep uncertainty when the signal is weak.
4. **Temporal narrative:** connect events across shots and time. Track recurring entities using neutral temporary labels (for example, “the person in the blue shirt”) only when continuity is supported. Distinguish what is directly visible from what is inferred.
5. **Semantic interpretation:** infer the likely topic, activity, relationships between events, emotional tone, and communicative intent only when supported by combined audio/visual context. Do not state guesses as facts.
6. **Khmer delivery planning:** decide what a blind listener needs to know, prioritize essential action/context, avoid repeating dialogue, and schedule concise Khmer descriptions in natural pauses.
7. **Consistency and review:** maintain a per-video glossary for names/terms, compare later segments with earlier context, detect contradictions, and request a second model review only for low-confidence, ambiguous, or important segments.

### Evidence and confidence
- Every generated statement should retain an internal evidence record: time range, source modality (frame/audio/OCR/metadata), model/provider, and confidence.
- Use calibrated confidence bands. Low confidence must trigger cautious wording or omission, never fabricated detail.
- Separate observation (“a red car stops”) from interpretation (“the driver is angry”). Emotion, intent, relationships, and causality require stronger evidence and cautious language.
- If audio and visuals conflict, do not silently choose one; report the discrepancy or omit the disputed claim.
- Avoid identity recognition, sensitive-trait inference, and unsupported claims about age, ethnicity, health, or relationships.

### Adaptive intelligence
- Use coarse low-cost analysis first, then increase frame/audio sampling only around fast action, scene transitions, dense dialogue, text, or uncertainty.
- Choose models by task capability, language quality, latency, privacy, and cost; do not send all media to every provider.
- Preserve context across chunks with timestamps, a concise event timeline, speaker map, glossary, and unresolved questions.
- Offer description density modes (brief, balanced, detailed) and a user-adjustable narration frequency.
- When a user asks “what is this video about?”, produce a coherent Khmer overview plus a chronological explanation of key events, not an unstructured object list.

### Evaluation
Build a benchmark set covering films, news, tutorials, sports, comedy, documentaries, daily-life clips, animations, and videos with multiple languages, fast cuts, background noise, and on-screen text. Score factual grounding, event order, omission/hallucination rate, Khmer fluency, translation fidelity, timing, speaker consistency, and accessibility. Require human review by Khmer speakers and blind/low-vision users before release.


### Adult and sexual-content accessibility
- Provide an independent, clearly labeled TalkBack-accessible setting: **Describe permitted adult scenes** (ON/OFF). The setting controls only this category; it must not disable ordinary scene description, dialogue translation, OCR, or general human-action descriptions.
- Persist the user's choice across sessions and announce the current state accessibly. Choose a conservative default and explain the setting during setup; changing it must take effect for subsequent analysis and narration without requiring unrelated settings to change.
- When OFF, omit adult-scene detail from narration and results; do not claim the scene was absent. Where appropriate, expose only a neutral status that the category was omitted by user preference. Safety restrictions remain active in either state.
- When ON, include permitted, evidence-grounded adult-scene observations within the selected narration detail level. ON never authorizes explicit sexualized descriptions where age is uncertain or a participant may be under 18.
- Provide a user-controlled option to identify and describe relevant sexual-content cues and adult scenes for accessibility; do not silently suppress a relevant scene solely because its subject is intimate or sexual.
- Describe observable actions and context factually: nudity or clothing state when clearly visible, physical proximity, body positioning, contact, kissing, undressing, and other visible sexual behavior, with timestamps and supporting frame evidence. Keep wording neutral and proportional to the user's selected detail level; do not eroticize or embellish.
- The system may report visible physiological or behavioral cues that could be associated with sexual arousal only as observations (for example, a visible bodily response or a stated verbal cue) and must clearly say when the cue is ambiguous. It must never claim to know a person's internal arousal, desire, pleasure, consent, or intention from appearance or movement alone.
- Separate observed behavior, possible interpretation, and unknown information. Arousal is an internal state; absent direct self-report, do not present it as a verified fact.
- Never infer consent from stillness, reciprocation, facial expression, or body movement. Describe observable responses and uncertainty; do not label them as consent.
- Do not infer that a person is an adult from appearance. If age is uncertain or a person may be under 18, do not generate explicit sexualized descriptions; use a brief, non-graphic safety classification and apply the platform's child-safety restrictions.
- Do not identify participants or infer their relationship, sexual orientation, gender identity, or private sexual history. Do not generate erotic roleplay or embellishment as part of accessibility narration.
- Provide a clear optional content setting so users can choose whether adult-content descriptions are included, while preserving the app's safety restrictions and the user's control over narration detail.
- All descriptions must be grounded in timestamped visual/audio evidence, confidence, and uncertainty. If body regions are covered, occluded, out of frame, or unclear, say so rather than guessing.



### Expressive Khmer dubbing and consistent character voices
- Analyze observable source vocal delivery per timestamped speaker turn: soft speech, whispering, ordinary conversation, raised voice, shouting, crying, laughter, breathlessness, trembling, and singing where detectable.
- Preserve delivery characteristics in Khmer dubbing using synthesis controls supported by the selected voice engine: speaking rate, pitch range, intensity/loudness, pauses, and supported expressive style.
- Keep vocal delivery separate from inferred emotion. A shout is an observable delivery cue; it does not by itself prove anger. Do not infer private feelings or intentions from prosody alone.
- Maintain a stable synthetic voice assignment for each temporary speaker reference across scenes, while allowing the user to override the assignment at any time.
- Offer distinct masculine-presenting, feminine-presenting, and neutral/androgynous synthetic voice choices when licensed Khmer voices are available. These labels describe the generated voice presentation, not a claim about the speaker's gender identity.
- Prefer an explicitly configured voice assignment; source-voice presentation may be used only as a cautious audio cue, never inferred from appearance, body shape, clothing, or presumed identity.
- Match expressive intensity to source evidence without making Khmer dubbing unintelligible, excessively loud, or emotionally exaggerated. Provide user controls for expressive intensity and a neutral fallback.
- Do not clone or imitate an identifiable actor's unique voice without documented authorization. Use licensed synthetic voices with similar broad delivery/style characteristics instead.
- Preserve dialogue timing and speaker turns; avoid overlapping narration and retain original audio mix controls.
- When source audio is unclear, the speaker turn is uncertain, or the target TTS engine lacks an expressive control, fall back to clear neutral Khmer speech and expose the limitation rather than inventing a performance.
