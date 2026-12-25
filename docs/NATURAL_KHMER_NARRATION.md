# Natural Khmer narration engine

## Goal
Turn evidence-backed scene/action observations into natural spoken Khmer that a blind or low-vision listener can follow comfortably. This is a language-generation stage, not a visual analyzer: it must not invent evidence or claim to have inspected frames it was not given.

## Language quality requirements
- Khmer is the only user-facing narration language, even when the source video contains English, Japanese, Thai, Chinese, or mixed speech.
- Write natural, conversational standard Khmer, not word-for-word translation and not stiff machine-style captions.
- Use natural Khmer sentence order, clear pronoun/reference handling, concise transitions, and varied sentence openings.
- Preserve names, numbers, places, technical terms, negation, chronology, and speaker distinctions.
- Avoid repetitive descriptions, filler, unnecessary formal wording, and restating dialogue as visual narration.
- Maintain a per-video glossary for recurring names and terms.
- Adapt detail to brief, balanced, and deep modes. Deep mode must preserve all supplied meaningful action events rather than compressing them into a generic summary.
- Describe observable cues directly. Phrase uncertain interpretation cautiously and never turn a guess into fact.
- If a person/object cannot be identified consistently, use a stable neutral description such as “the person in the white shirt” rather than inventing a name or relationship.
- Describe body movement, posture, interaction, clothing changes, and visible body-part visibility in neutral, non-graphic language. Do not infer consent, desire, relationship status, identity, or exact age.
- Do not fabricate dialogue, sound effects, emotions, causes, or events that are absent from the evidence.

## Narration planning
1. Receive timestamped observations from the visual/audio/OCR analyzers.
2. Validate chronological ordering, event IDs, timestamps, confidence, and input size.
3. Carry forward only concise scene context and terms needed to resolve references.
4. Suppress already narrated events and avoid duplicate descriptions.
5. Generate Khmer paragraphs that follow the source timeline.
6. Keep narration short enough for listening, but do not omit important action transitions in deep mode.
7. Return only Khmer narration to the playback layer; keep confidence/evidence metadata separate for accessible details-on-demand.

## Implementation
The backend endpoint `POST /v1/narration/compose` accepts validated event observations and uses the OpenAI Responses API from the server. The API key never enters the APK. Requests require bearer authentication and explicit per-request cloud-processing consent using the current notice version. The Responses request sets `store=false`. The model name is configurable using `OPENAI_NARRATION_MODEL`; the default is documented in the code and can be overridden on the server.

The endpoint does not analyze raw video. It is ready to compose narration only after a real analyzer supplies grounded events. Video scene recognition, action recognition, character tracking, OCR, and long-video job orchestration remain separate implementation milestones. A generated narration result is not proof that the underlying visual analysis is correct.
