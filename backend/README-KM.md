# Kula Dubbing Cloud Backend

នេះជាស្រទាប់ Cloud Backend របស់ Kula Dubbing ដែលសរសេរដោយឯករាជ្យ។ វាប្រើ Firebase Callable Functions និង Google Gemini តាម Vertex AI ដោយមិនប្រើ Server, API key ឬ credentials ឯកជនរបស់ DubMog ឡើយ។

## ម៉ាស៊ីន AI ដែលកូដបច្ចុប្បន្នកំណត់

- Translation: Gemini 3.8 Flash (`gemini-3.8-flash`) បកប្រែអត្ថបទប្រភពទៅជាភាសាខ្មែរ។
- TTS: Gemini 3.8 Flash TTS (`gemini-3.8-flash-tts`) បង្កើតសំឡេង WAV 24 kHz mono ដោយប្រើ voice, style និង speaking rate ដែលបានជ្រើស។
- Backend: Firebase Cloud Functions v2 នៅ `us-central1`; Gemini requests ប្រើ Vertex AI global endpoint និង Application Default Credentials របស់ service account។
- Android: ហៅ `proxyTranslate` និង `proxyTTS`; មិនបង្កប់ API key ឬ service-account credentials ក្នុង APK ទេ។

ការជ្រើស Gemini 3.8 នៅទីនេះអនុវត្តតាមការណែនាំច្បាស់លាស់របស់ម្ចាស់គម្រោង Kula។ វាមិនមែនជាភស្តុតាងថា DubMog ប្រើម៉ូដែល ឬ Provider ដូចគ្នានោះទេ។ Provider ខាង server របស់ DubMog មិនអាចផ្ទៀងផ្ទាត់ពី APK បាន។

## Callable API

### proxyTranslate

Request fields: `text`, `targetLanguage` (`km`), `sourceLanguage` (BCP-47 locale ឬ `auto`) និង `engine` (`gemini-3.8-flash`)។ Response result មាន `translation`, `detectedSourceLanguage` និង `model`។

### proxyTTS

Request fields: `text`, `languageCode` (`km-KH`), `voiceName`, `style` និង `speakingRate` (0.5–2.0)។ Response result មាន `audioContent` (Base64 WAV), `mimeType`, `audioEncoding`, `sampleRateHertz` និង `model`។ Gemini TTS unary response ផ្ដល់ WAV PCM 16-bit, 24 kHz, mono។

Gemini TTS មានសមត្ថភាព multi-speaker សម្រាប់ request ពីរតួអង្គ។ Kula បច្ចុប្បន្នសំយោគមួយ segment ក្នុងមួយ request ដើម្បីរក្សា voice ដាច់ដោយឡែកសម្រាប់ Speaker A/B/C និងការតម្រឹម timeline។ នេះនៅត្រូវសាកល្បងជាមួយសំឡេងខ្មែរពិត។

## តម្រូវការមុន Deploy

1. បង្កើត ឬជ្រើសរើស Firebase/Google Cloud Project។
2. ភ្ជាប់ Billing និងកំណត់ Budget alerts មុនប្រើ Cloud APIs។
3. បើក APIs: `cloudfunctions.googleapis.com`, `cloudbuild.googleapis.com`, `artifactregistry.googleapis.com`, `aiplatform.googleapis.com`។
4. ផ្តល់ IAM role សមស្របដល់ Cloud Functions runtime service account ដើម្បីហៅ Vertex AI (ឧ. `roles/aiplatform.user`)។
5. បង្កើត Android Firebase app សម្រាប់ package `com.kula.dubbing`, ដាក់ `google-services.json` ក្នុង app project និង Deploy៖

```bash
firebase use YOUR_FIREBASE_PROJECT_ID
cd backend
firebase deploy --only functions
```

6. កំណត់ GitHub Actions repository variable/secret `KULA_FUNCTIONS_BASE_URL` ជា Functions base URL។ កុំដាក់ API key ឬ service-account JSON ក្នុង APK/GitHub។

## សុវត្ថិភាព និងការគិតថ្លៃ

- App Check ត្រូវបានបង្ខំឱ្យប្រើ (`enforceAppCheck: true`)។
- ត្រូវមាន Firebase Authentication user មុនប្រើ Cloud services; Android client រៀបចំ Anonymous Auth។
- Per-instance burst limits: Translation 60 requests/minute និង TTS 30 requests/minute ក្នុងមួយ user។ វាមិនមែនជា global quota ទេ។
- កំណត់ Vertex AI quotas, Billing budget alerts, monitoring និង global rate limiting មុន production។
- Gemini requests គិតថ្លៃតាម model និងការប្រើប្រាស់ជាក់ស្តែង។ ត្រូវពិនិត្យតម្លៃ/quotas ផ្លូវការនៅ Google Cloud Console មុនបើកប្រើប្រាស់ជាសាធារណៈ។

## ស្ថានភាព

កូដ adapter Gemini Translation និង Gemini TTS ត្រូវបានអនុវត្តក្នុង source។ ប៉ុន្តែ Firebase project, `google-services.json`, deployment, IAM/App Check setup និងការសាកល្បងសំឡេងខ្មែរពិតនៅមិនទាន់រួច។ ដូច្នេះ Cloud មិនទាន់អាចប្រើបានក្នុង APK បច្ចុប្បន្ន រហូតដល់ការកំណត់ទាំងនេះបញ្ចប់ និងសាកល្បងបានជោគជ័យ។
