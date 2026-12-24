# Deploying the Kula AI Video Describer backend

The backend is a Python 3.11 FastAPI service. A generic Docker image is provided in this directory so it can be deployed to a container host that supports HTTPS ingress.

## Required server environment

Configure these values in the hosting provider's secret/environment settings. Do not commit real values to GitHub and do not paste secrets into ChatGPT.

- `BACKEND_API_TOKEN`: a long, random bearer token used by the Android app.
- `OPENAI_API_KEY`: optional until speech transcription is enabled; required for the current OpenAI transcription adapter.
- `CLOUD_CONSENT_NOTICE_VERSION`: optional; defaults to `2026-12-24`. Keep this equal to the consent notice version in the Android app.
- `PORT`: supplied by many container hosts; defaults to `8000`.

## Container build and local run

From the repository root:

```bash
docker build -t kula-video-describer-backend ./backend
docker run --rm -p 8000:8000 \
  -e BACKEND_API_TOKEN='your-local-test-token' \
  -e OPENAI_API_KEY='your-server-side-key' \
  -e CLOUD_CONSENT_NOTICE_VERSION='2026-12-24' \
  kula-video-describer-backend
```

The image runs as a non-root user. Put it behind the hosting provider's HTTPS ingress or a trusted TLS reverse proxy. Do not expose the service to the public internet over plain HTTP. Configure ingress request limits and timeouts to accommodate audio uploads, while keeping the application limit at 25,000,000 bytes.

## Verify after deployment

1. Open `https://YOUR_BACKEND_HOST/health`; expect a healthy response.
2. Configure the app's backend URL as `https://YOUR_BACKEND_HOST`.
3. Enter the bearer token directly in the app when testing. Never store it in source code.
4. Enable cloud processing in app settings, then explicitly approve the per-upload consent checkbox before sending audio.
5. Confirm the response contains transcript text. The current Android path submits only the first 60 seconds of extracted audio.

## Current limitations

- No backend deployment is performed by this repository change. A hosting account and its secrets must be configured by the project owner.
- The app has not yet been verified against a live deployed server or on a physical Android device.
- The current API transcribes a single bounded audio chunk. It does not yet process a full video, queue long-running jobs, diarize speakers, translate to Khmer, analyze scenes, run OCR, or synthesize/mix Khmer dubbing.
- The OpenAI adapter reports chunk-level timing, not word-level timestamps. Khmer recognition quality must be benchmarked before claiming production accuracy.
- Uploaded audio is processed per request and not stored as a durable media record; a full retention/deletion workflow is not yet implemented.
