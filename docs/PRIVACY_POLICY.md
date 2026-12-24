# Privacy policy and data protection

**Status:** This document defines the privacy requirements the product must implement before cloud processing is released. It is not a claim that all controls are already implemented in the current foundation build.

## Our privacy principles

Kula AI Video Describer is designed to help blind and low-vision users understand video content while giving users meaningful control over their media.

1. **No cloud upload without permission.** Before any video or audio is sent to an online AI service, the app must explain what will be sent, why it is needed, and request the user's explicit approval. Declining must not trigger an upload.
2. **Offline means on-device.** In Offline mode, user video, audio, transcripts, and OCR content must remain on the device. The app must not silently switch to cloud processing.
3. **Collect only what is needed.** Cloud processing should send only the media segments and data required for the selected features. Avoid collecting unrelated device or account information.
4. **Short-lived processing.** Uploaded media and temporary processing files must be deleted when processing no longer needs them. Any exception, retention period, or backup behavior must be explained before upload.
5. **User-controlled deletion.** Users must be able to cancel a job and request deletion of uploaded media, temporary files, and associated results held by our service.
6. **No model training by default.** User videos, audio, transcripts, and descriptions must not be used to train or improve AI models unless the user gives separate, explicit, informed consent.
7. **Protect data in transit and at rest.** Network transfers must use TLS. Stored media and sensitive job data must be protected with appropriate access controls and encryption.
8. **Keep provider credentials secret.** Gemini, OpenAI, Claude, or other provider credentials must be stored only in a secured backend secret store. They must never be embedded in the APK or committed to this repository.
9. **Minimize logs.** Do not log raw media, transcripts, personal content, access tokens, or signed upload URLs by default. Operational logs should use non-content identifiers and limited diagnostics.
10. **Respect voice and identity.** Use licensed or original synthetic voices. Do not clone an identifiable person's voice without permission.

## What online processing may involve

When a user approves cloud processing, the selected video/audio segments and the minimum supporting information may be sent to our backend and selected AI service providers to perform the requested tasks, such as speech recognition, language detection, Khmer translation, scene description, or OCR.

Before release, the app must identify the categories of data sent, the purpose, relevant service providers, retention behavior, and any applicable cross-border processing in the in-app consent notice and full privacy notice.

## User controls required before release

- Separate consent for cloud media processing.
- A clear Offline/Online mode indicator.
- A way to cancel active processing.
- A way to request deletion of cloud-held media and results.
- Clear warnings when a source app, DRM, or Android restriction prevents capture.
- A way to use supported local features without granting cloud consent.

## Current implementation status

The repository currently contains an Android foundation and product documentation. The complete backend, cloud consent workflow, deletion service, encryption controls, and offline processing pipeline are not yet implemented. These controls must be implemented and tested before the corresponding processing features are described as available.

## Contact and policy updates

The app must provide a reachable project contact and show the effective privacy policy version and date before public release. This document must be reviewed whenever processing providers, data categories, or retention practices change.
