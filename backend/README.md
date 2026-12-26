# Kula Dubbing — Firebase and Gemini setup

This backend is managed by Firebase Cloud Functions (2nd gen). No self-managed server is required.

## Android app identity

- Android application ID: `com.kula.dubbing`
- Firebase Authentication: Anonymous sign-in
- Firebase App Check: Play Integrity for release builds; debug provider for local debug builds
- Callable functions: `proxyTranslate`, `proxyTTS`
- Functions region: `us-central1`
- Gemini location: `global`

## One-time Firebase project setup

1. Open the Firebase Console and select the Firebase project you already own.
2. In Project settings → Your apps, add an Android app with package name exactly `com.kula.dubbing`.
3. Download that app's `google-services.json` and place it at the repository path `app/google-services.json`. Do not rename it. Do not send it in chat or commit it to a public repository.
4. In Firebase Authentication → Sign-in method, enable **Anonymous**.
5. In App Check, register the Android app with **Play Integrity**. Add the SHA-256 signing certificate fingerprint used by the release APK. Keep debug App Check tokens restricted to local development.
6. In Google Cloud Console for the same project, enable the Vertex AI API (`aiplatform.googleapis.com`) and ensure billing is enabled.
7. Ensure the Cloud Functions runtime service account has the **Vertex AI User** role (`roles/aiplatform.user`) on this project.

## Deploy the backend

Run these commands in Firebase Cloud Shell or another environment where Firebase CLI is authenticated to the project:

```bash
cd backend/functions
npm install
npm run build
cd ..
firebase deploy --only functions --project YOUR_FIREBASE_PROJECT_ID
```

Replace `YOUR_FIREBASE_PROJECT_ID` with the Project ID shown in Firebase Project settings (not the project display name).

After deployment, the two HTTPS callable function URLs should follow this pattern:

```
https://us-central1-YOUR_FIREBASE_PROJECT_ID.cloudfunctions.net/proxyTranslate
https://us-central1-YOUR_FIREBASE_PROJECT_ID.cloudfunctions.net/proxyTTS
```

The Android client base URL is the common prefix:

```
https://us-central1-YOUR_FIREBASE_PROJECT_ID.cloudfunctions.net
```

## Connect GitHub Actions to the deployed functions

In the GitHub repository settings, add an Actions repository secret:

- Name: `KULA_FUNCTIONS_BASE_URL`
- Value: `https://us-central1-YOUR_FIREBASE_PROJECT_ID.cloudfunctions.net`

The Android CI workflow reads this secret as a Gradle project property when it builds the APK. If the secret is absent, the APK intentionally has cloud dubbing disabled.

## Security and cost notes

- Never put Gemini API keys, service-account JSON keys, or access tokens in Android source code, APK resources, or public GitHub files.
- The current backend uses the Cloud Functions runtime identity through Application Default Credentials; it does not require a Gemini API key in the Android app.
- App Check and Firebase Authentication are required by the callable endpoints.
- Gemini / Vertex AI usage, Cloud Functions invocations, networking, and storage may incur charges according to the Google Cloud project billing and quotas. No ads or Pro subscription are added to Kula Dubbing, but cloud processing is not inherently free.
- The in-memory request limiter is best-effort per running function instance; it is not a project-wide billing cap. Configure Google Cloud budgets and quotas separately.

## Validation checklist

- [ ] Android app is registered with package `com.kula.dubbing`.
- [ ] `app/google-services.json` is present locally and is not committed.
- [ ] Anonymous Authentication is enabled.
- [ ] Play Integrity App Check is registered and configured.
- [ ] Vertex AI API is enabled and billing is active.
- [ ] Function runtime identity has `roles/aiplatform.user`.
- [ ] Both callable functions deploy successfully.
- [ ] GitHub Actions secret `KULA_FUNCTIONS_BASE_URL` is set.
- [ ] A fresh APK is built after the secret is set.
- [ ] Real-device tests confirm authentication, App Check, Khmer translation, Khmer WAV synthesis, playback, and export.

A successful build alone does not prove the cloud pipeline works. Complete the real-device checks before calling the app ready.
