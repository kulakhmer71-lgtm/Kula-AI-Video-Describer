# Offline human-pose and movement analysis plan

## Product requirement

The video describer must explain observable human activity in chronological Khmer, not merely list static objects in isolated frames. It should report evidence-supported posture and body-position changes, for example:
- a person is standing, sitting, bending, or lying down when the landmarks support that posture;
- an arm or hand rises, lowers, extends, or changes position;
- the person's torso or body center changes position across frames;
- multiple people approach, move apart, or make visible contact only when the sampled evidence supports it.

Do not infer intent, relationships, identity, or internal emotion from pose alone. Do not call an arm movement a wave, greeting, threat, or other specific gesture unless additional visual evidence supports that interpretation.

## Leading on-device pose candidate

Evaluate Google's MediaPipe Tasks Vision Pose Landmarker, starting with the Lite model. Official Android usage is Kotlin/Java through `com.google.mediapipe:tasks-vision`. The model estimates 33 body landmarks with normalized image coordinates and 3D world coordinates, including shoulders, elbows, wrists, hips, knees, ankles, heels, and feet.

- Android sample: https://github.com/google-ai-edge/mediapipe-samples/tree/main/examples/pose_landmarker/android
- Official guide: https://developers.google.com/edge/mediapipe/solutions/vision/pose_landmarker
- Lite model bundle: `pose_landmarker_lite.task`
- The current upstream sample requires Android API 28+; this app's minimum remains API 26, so the feature must be capability-gated and must not break the rest of the app on Android 8/8.1.
- Verify the exact Maven artifact's native ABI coverage before adding it. The app currently packages ARM32 and ARM64. If the published runtime is ARM64-only, keep pose analysis optional on ARM64 and retain the existing VLM/other functions on ARM32.

## Temporal processing design

1. Extract bounded chronological frames with their original presentation timestamps.
2. Feed frames in timestamp order to Pose Landmarker in VIDEO mode where supported, not as unrelated IMAGE calls, so the task can use its video tracking behavior.
3. Request a bounded number of poses per frame; start with a small cap and measure crowded scenes before increasing it.
4. Keep only landmarks with adequate visibility/presence confidence. Missing or occluded joints are unknown, not zero-position joints.
5. Normalize joint positions relative to body scale (for example shoulder width and torso length) so movement thresholds are less sensitive to distance from the camera.
6. Associate a person across adjacent frames only when the match is unambiguous. If multiple people cross or association confidence is low, break the track rather than assigning the wrong person's action.
7. Derive conservative observations from landmark changes: raised/lowered arm, bent/straightened elbow, torso inclination change, vertical body-center change, and approximate displacement.
8. Aggregate observations over a time window and require persistence across multiple samples before narrating an action. Suppress one-frame spikes and low-confidence transitions.
9. Supply structured, timestamped pose observations to the multimodal event timeline and Khmer narration composer. The VLM should add scene context, not override the measured pose evidence.
10. Keep the original frame descriptions as a fallback if pose inference is unavailable or fails.

## Important limitations

Pose landmarks are estimates, not a full action-recognition model. Sparse samples can miss brief gestures and cannot prove continuous motion between frames. The Lite pose model is intended for visible human bodies; it can fail with occlusion, small/distant people, unusual camera angles, partial bodies, fast movement, or multiple overlapping people.

Pose landmarks alone do not reliably identify fine finger gestures, facial expression, gaze, or emotion. Those require separate hand/face analysis and their own confidence/evaluation gates. Never claim that the system understands every action in every video.

## Validation

Create annotated clips with one person, multiple people, occlusion, seated/standing transitions, walking, arm raising/lowering, object interaction, fast movement, and camera motion. Include different body sizes, clothing, lighting, and camera angles. Evaluate:
- person-track identity switches and missed detections;
- landmark visibility and jitter;
- precision/recall for each narrated movement event;
- timestamp error and minimum detectable gesture duration;
- false action claims during camera movement or occlusion;
- CPU/GPU latency, peak memory, heat, and battery on ARM64 devices;
- graceful fallback on ARM32 and Android API 26–27.

Do not mark action recognition complete until representative clips have been evaluated and false-positive rates are acceptable.
## Dependency compatibility check (2026-12-25)

The current MediaPipe Tasks Android setup guide documents Android SDK 28+ as its supported minimum, while the published tasks-vision:1.1.1 and tasks-core:1.1.1 AAR manifests declare minSdk 24. The app remains minSdk 26, so the integration must be capability-gated to API 28+ unless Google confirms API 26–27 support; do not raise the whole app minimum just for this optional feature.

Inspection of the published tasks-core:1.1.1 AAR inventory confirms native JNI binaries for both arm64-v8a and armeabi-v7a (as well as x86 variants). This resolves the earlier ARM32 ABI uncertainty for that exact version. However, the AAR is approximately 28.3 MB, so its effect on APK size must be measured before adoption.

The published tasks-vision:1.1.1 dependency metadata also lists litertlm-android:0.18.0, while this app currently uses LiteRT-LM 0.19.0. Gradle's selected runtime version and binary compatibility must be verified; do not blindly add the dependency or downgrade the existing VLM runtime. Keep the dependency version pinned rather than using latest.release.

References:
- Google Android setup guide: https://developers.google.com/edge/mediapipe/solutions/setup_android
- Google Pose Landmarker guide: https://developers.google.com/edge/mediapipe/solutions/vision/pose_landmarker
- Published tasks-vision 1.1.1 AAR metadata: https://www.mavenpackages.com/packages/com.google.mediapipe/tasks-vision/1.1.1/analyze
- Published tasks-core 1.1.1 AAR inventory: https://www.mavenpackages.com/packages/com.google.mediapipe/tasks-core/1.1.1/analyze
A smaller compatibility candidate is the pinned tasks-vision:0.10.35 / tasks-core:0.10.35 pair. Its tasks-core AAR is about 20.35 MB and includes both arm64-v8a and armeabi-v7a JNI binaries; its published dependency list does not include LiteRT-LM. This avoids the known 0.18.0 versus 0.19.0 runtime conflict, but the AAR is still large and API 26–27 remain outside the current official guide's documented support floor. Compare the final APK size and run a native smoke test before choosing between 0.10.35 and 1.1.1.
- Published tasks-core 0.10.35 AAR inventory and dependencies: https://www.mavenpackages.com/packages/com.google.mediapipe/tasks-core/0.10.35/analyze
- Published tasks-vision 0.10.35 dependency metadata: https://www.mavenpackages.com/packages/com.google.mediapipe/tasks-vision/0.10.35
## Lightweight ONNX alternative to benchmark

Because the MediaPipe Tasks native runtime adds roughly 20–28 MB before the pose model, benchmark a MoveNet ONNX path using the app's existing ONNX Runtime Android dependency before selecting the final detector:
- Xenova MoveNet SinglePose Lightning quantized ONNX candidate: 2.79 MB, Apache-2.0, 17 COCO body keypoints. It is single-person only; it cannot independently support multi-person interaction descriptions.
- Xenova MoveNet MultiPose Lightning quantized ONNX candidate: 5.26 MB, Apache-2.0. Its output tensor contract, person-box/keypoint decoding, maximum people, and tracking association must be verified before adoption.
- Pin the full upstream revision and exact SHA-256 for whichever file is selected. Verify ONNX input/output names and shapes, RGB preprocessing, coordinate order, and confidence interpretation on Android before connecting the model to the temporal reducer.
- Map the 17-keypoint output into the reducer's canonical shoulder/wrist/hip landmarks only after the output contract is verified. Do not infer missing elbows, fingers, feet, or facial cues.
- The ONNX candidates are promising size/runtime alternatives, not yet validated app dependencies or proof of multi-person tracking.

References:
- MoveNet SinglePose Lightning quantized ONNX (2.79 MB, Apache-2.0): https://huggingface.co/Xenova/movenet-singlepose-lightning/blob/main/onnx/model_quantized.onnx
- MoveNet MultiPose Lightning quantized ONNX (5.26 MB, Apache-2.0): https://huggingface.co/Xenova/movenet-multipose-lightning/blob/main/onnx/model_quantized.onnx
## Pinned multi-person ONNX candidate and decoder contract (2026-12-25)

Selected for the first multi-person adapter prototype: Xenova/movenet-multipose-lightning `onnx/model_quantized.onnx`, pinned to repository revision `733c0edc75baf80c4a301dfb42cf07753a85b6b4`.
- File size: 5,263,565 bytes.
- SHA-256: `dbbc2a5eed8dde08c469d9e1702d299964055d0f7012d663a9f246d1b1310f5c`.
- Model repository declares Apache-2.0.
- Documented output: float32 `[1, 6, 56]`; each detection contains 17 `(y, x, score)` triples followed by `(yMin, xMin, yMax, xMax, boxScore)`. COCO-17 order is nose, eyes, ears, shoulders, elbows, wrists, hips, knees, ankles. Up to six people may be returned.
- The pure Kotlin decoder validates shape, confidence, finite coordinates, and box geometry, and maps the COCO shoulder/elbow/wrist/hip subset to the canonical MediaPipe-33 landmark slots used by the temporal reducer.
- The separate lightweight tracker uses mutual-best box overlap/center similarity and refuses ambiguous matches; it starts a new track rather than silently swapping identities. It is not person re-identification and may lose continuity during crossings or long occlusion.
- The ONNX input tensor name/type/shape and exact resize/padding preprocessing have not yet been verified from the actual ONNX graph. Do not connect inference or mark pose detection complete until these are inspected and tested on Android.
- The decoder and tracker are pure Kotlin components with unit tests; they do not yet load the model or analyze extracted video frames.

References:
- Pinned model file and checksum: https://huggingface.co/Xenova/movenet-multipose-lightning/blob/733c0edc75baf80c4a301dfb42cf07753a85b6b4/onnx/model_quantized.onnx
- Model output tensor contract and six-person limit: https://storage.googleapis.com/movenet/MoveNet.MultiPose%20Model%20Card.pdf
- Official TensorFlow.js MoveNet output parser: https://github.com/tensorflow/tfjs-models/blob/master/pose-detection/src/movenet/detector.ts
## On-device adapter implementation progress

Source code now includes:
- `OfflineMoveNetModelStore`: on-demand download into app-private storage, bounded resumable transfer, exact expected file-size check, and SHA-256 verification for the pinned ONNX model.
- `OfflineMoveNetPoseEngine`: ONNX Runtime CPU session, runtime inspection of input/output names, tensor element types and shapes, bounded aspect-preserving letterbox preprocessing, RGB tensor construction for UINT8 or INT32 NHWC inputs, output validation, and decoder handoff.
- Decoder coordinate restoration from centered letterbox padding back into original-frame normalized coordinates.
- `detectAndTrack` helper that passes timestamped detections through the conservative tracker.

Important: the model has not yet been loaded by an Android runtime in this environment, and no real video frame has been passed through this engine. Runtime graph inspection is intentionally strict: an unexpected tensor name/type/layout/shape fails clearly rather than guessing. The exact ONNX graph input contract and image preprocessing must still be confirmed by an actual model load and inference smoke test. The new code is not yet wired into the existing video frame extraction job or Khmer narration pipeline.

Next validation gates:
1. CI unit tests and APK build for the new pure Kotlin and engine/store code.
2. Load the pinned model on an ARM64 Android device; confirm its actual input signature is accepted and that one still frame yields plausible keypoints and boxes.
3. Verify ARM32 runtime availability and memory/latency; if it cannot run within limits, preserve existing ARM32 functions and expose pose analysis as unsupported there.
4. Connect bounded timestamped frame extraction to the engine, tracker, and temporal movement reducer; only then evaluate action-event precision/recall on annotated clips.
## Bounded video-pipeline connection

`OfflinePoseVideoAnalyzer` now connects the existing `AndroidVideoFrameExtractor` and `VideoFrameSamplingPlan` to the new MoveNet engine, multi-person tracker, and temporal arm-event reducer. It processes one bounded frame at a time, preserves source timestamps, recycles frames through the extractor's ownership contract, reports progress even when no people are detected, and stops between frames on cancellation.

This is a callable pipeline component, not yet connected to the app's main analysis button or result/narration UI. It currently reports only conservative arm raise/lower events; it does not yet describe walking, posture transitions, object interaction, detailed hand gestures, or scene semantics. The existing SmolVLM2 analyzer and audio ASR pipeline are not fused with these events yet.
## App UI integration progress

The main Android screen now exposes an accessible experimental MoveNet section with:
- live-region model status;
- download, safe cancellation/resume, and delete controls for the 5.3 MB pinned model;
- an analyze action enabled only when a video is selected and the model passes SHA-256 verification;
- between-frame analysis cancellation;
- timestamped event output and a TalkBack-accessible spoken-result action using the device TTS.

The UI text explicitly limits the current result to left/right arm raising and lowering, warns that other actions may be missed, and states that the video is processed locally. This is not yet a complete video description and does not fuse scene descriptions, dialogue, OCR, or Khmer dubbing.
