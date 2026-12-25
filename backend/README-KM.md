# Kula Dubbing Cloud Backend

នេះជាស្រទាប់ Cloud Backend របស់ Kula Dubbing ដែលសរសេរដោយឯករាជ្យ ដោយយកគំនិត Firebase Callable Functions របស់ DubMog ជាគំរូប៉ុណ្ណោះ។ វាមិនប្រើ Server ឯកជន ឬ API Key របស់ DubMog ទេ។

## ស្ថាបត្យកម្មដែលបានដាក់ក្នុង Source Code

- **Firebase Cloud Functions v2** នៅ `us-central1` ជាស្រទាប់ Backend។
- **`proxyTranslate`** ហៅ Google Cloud Translation Advanced v3 ហើយបកប្រែទៅ Khmer (`km`)។
- **`proxyTTS`** ហៅ Vertex AI Gemini 3.8 Flash TTS ហើយត្រឡប់សំឡេង WAV (24 kHz, mono)។
- Google Cloud credentials ទទួលតាម Application Default Credentials របស់ service account របស់ Cloud Function។ គ្មាន API Key ត្រូវដាក់ក្នុង APK ឬ GitHub។

## ភាសាដែលបានកំណត់សម្រាប់ជំហានដំបូង

Thai (`th`), Chinese (`zh`, `zh-CN`, `zh-TW`), Korean (`ko`), Japanese (`ja`), English (`en`, `en-US`) និង Lao (`lo`) ទៅ Khmer (`km`)។ ប្រសិនបើមិនផ្ញើ `sourceLanguage` នោះ Cloud Translation អាចរកឃើញភាសាប្រភពដោយស្វ័យប្រវត្តិ។

## តម្រូវការមុន Deploy

1. បង្កើត ឬជ្រើសរើស Google Cloud/Firebase Project។
2. ភ្ជាប់ Billing (Firebase Cloud Functions production deployment ត្រូវការ Blaze) និងដាក់ Budget alerts។
3. បើក APIs៖
   - `cloudfunctions.googleapis.com`
   - `cloudbuild.googleapis.com`
   - `artifactregistry.googleapis.com`
   - `translation.googleapis.com`
   - `aiplatform.googleapis.com`
4. ផ្តល់ IAM roles ដល់ Cloud Functions runtime service account៖
   - `roles/cloudtranslate.user`
   - `roles/aiplatform.user`
5. Deploy ពី project ដែលភ្ជាប់រួច៖

```bash
firebase use YOUR_FIREBASE_PROJECT_ID
cd backend
firebase deploy --only functions
```

មិនត្រូវដាក់ Service Account JSON ឬ API Key ក្នុង Git repository ឡើយ។ ប្រើ service account ដែលភ្ជាប់ទៅ Cloud Functions និង IAM roles តាមគោលការណ៍ least privilege។

## Callable API

Firebase callable request មាន envelope `{ "data": { ... } }`។

### proxyTranslate

Request៖

```json
{
  "data": {
    "text": "Hello",
    "targetLanguage": "km",
    "sourceLanguage": "en"
  }
}
```

Response result មាន `translation` និង `detectedSourceLanguage`។

### proxyTTS

Request៖

```json
{
  "data": {
    "text": "សួស្តី",
    "languageCode": "km-KH",
    "voiceName": "Kore",
    "style": "Speak clearly and naturally in Khmer."
  }
}
```

Response result មាន `audioContent` ជា Base64 WAV, `audioEncoding: "WAV"`, `sampleRateHertz: 24000` និង model ID។ Gemini 3.8 Flash TTS ត្រូវបានប្រើសម្រាប់ការបង្កើតសំឡេង; ស្ទីល/voice អាចកែតម្រូវនៅពេលសាកល្បងសំឡេងខ្មែរ។

## សំខាន់អំពីសំឡេងច្រើនតួអង្គ

Gemini 3.8 TTS គាំទ្រ multi-speaker dialogue ពីរតួអង្គក្នុង request មួយ។ API បច្ចុប្បន្ន `proxyTTS` គឺ single-speaker request មួយៗ ដើម្បីឱ្យ app អាចរក្សា voice ID ដាច់ដោយឡែកតាម speaker ហើយសំយោគជាបំណែកៗ។ Multi-speaker batch endpoint និងការតម្រឹម timeline នឹងជាជំហានបន្ទាប់។

## សុវត្ថិភាព និងដែនកំណត់

- កុំដាក់ API keys ឬ service-account credentials ក្នុង APK/GitHub។
- កំណត់ Firebase App Check, authentication, quota និង rate limits មុនបើកប្រើជាសាធារណៈ។
- កំណត់ budget alerts និង max instances; Cloud APIs អាចគិតថ្លៃតាមការប្រើប្រាស់។
- Cloud Functions callable endpoints គឺ request/response; Live Voice ត្រូវការស្រទាប់ streaming/WebSocket ដាច់ដោយឡែក។
- ការគាំទ្រភាសាខ្មែរតាមឯកសារម៉ូដែលមិនជំនួសការសាកល្បងសំឡេងជាក់ស្តែងទេ។ ត្រូវសាកល្បងការបញ្ចេញសំឡេងខ្មែរ និងគុណភាពមុនចេញ APK សម្រាប់អ្នកប្រើ។
