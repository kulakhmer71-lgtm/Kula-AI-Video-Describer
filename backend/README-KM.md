# Kula Dubbing Cloud Backend

នេះជាស្រទាប់ Cloud Backend របស់ Kula Dubbing ដែលសរសេរដោយឯករាជ្យ ដោយយកគំនិត Firebase Callable Functions របស់ DubMog ជាគំរូប៉ុណ្ណោះ។ វាមិនប្រើ Server ឯកជន ឬ API Key របស់ DubMog ទេ។

## ស្ថាបត្យកម្មដែលបានដាក់ក្នុង Source Code

- **Firebase Cloud Functions v2** នៅ `us-central1` ជាស្រទាប់ Backend។
- **`proxyTranslate`** ហៅ Google Cloud Translation Advanced v3 ហើយបកប្រែទៅ Khmer (`km`)។
- **`proxyTTS`** ហៅ Vertex AI Gemini 3.8 Flash TTS ហើយត្រឡប់សំឡេង WAV (24 kHz, mono)។
- Google Cloud credentials ទទួលតាម Application Default Credentials របស់ service account របស់ Cloud Function។ គ្មាន API Key ត្រូវដាក់ក្នុង APK ឬ GitHub។

## API Key និងការរក្សាសម្ងាត់

- កម្មវិធី Android របស់ Kula មិនត្រូវមាន Google Cloud API Key ឬ Service Account JSON ទេ។ វាហៅ Firebase Callable endpoint របស់ Kula ប៉ុណ្ណោះ។
- `proxyTTS` និង `proxyTranslate` ប្រើ `GoogleAuth` នៅខាង Cloud Function ដើម្បីទទួល OAuth access token ពី Application Default Credentials របស់ runtime service account។ នេះជាការផ្ទៀងផ្ទាត់ខាង Server មិនមែន API Key ដែលបង្កប់ក្នុង APK ទេ។
- Firebase project ID, function URL និង client configuration (បើមាន) គឺព័ត៌មានកំណត់ទីតាំង/សម្គាល់គម្រោង មិនមែនជំនួស credentials របស់ Google Cloud service account ទេ។
- ការត្រួតពិនិត្យ APK ដែលបានវិភាគរបស់ DubMog រកឃើញការហៅ `proxyTTS` ប៉ុន្តែមិនបានបញ្ជាក់ API Key សម្ងាត់របស់ TTS នៅក្នុង APK ឡើយ។ Backend របស់ DubMog មិនមាននៅក្នុង APK ដូច្នេះមិនអាចដឹងថា credentials របស់វាត្រូវបានរក្សាទុកនៅទីណា។
- មិនត្រូវដាក់ key, token ឬ service-account file ក្នុង source code, GitHub ឬ APK ឡើយ។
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

បានបន្ថែមការការពារទៅក្នុង callable functions រួច៖
- `enforceAppCheck: true` សម្រាប់ទាំង `proxyTTS` និង `proxyTranslate`។ Request ដែលគ្មាន App Check token ត្រឹមត្រូវ នឹងត្រូវបដិសេធមុនចូល handler។
- ត្រូវមាន Firebase Authentication user (`request.auth.uid`) មុនអាចប្រើ cloud functions។
- មាន burst limit ក្នុងមួយ function instance៖ Translation 60 requests/minute និង TTS 30 requests/minute ក្នុងមួយ user។
- `maxInstances` ត្រូវបានកំណត់ត្រឹម 2 សម្រាប់ function នីមួយៗ។

**ចំណុចសំខាន់៖** rate limit ក្នុង memory នេះជាការការពារបន្ថែមប៉ុណ្ណោះ មិនមែន global/distributed quota ទេ។ ត្រូវកំណត់ Google Cloud quotas, Firebase App Check enforcement, billing budget alerts និង monitoring មុន production។

**ស្ថានភាព Android client៖** បានបន្ថែម Firebase Authentication និង App Check SDK ទៅ Android រួចហើយ។ កម្មវិធីនឹងបង្កើត Anonymous Firebase user ដោយស្វ័យប្រវត្តិ ហើយផ្ញើ Firebase ID token តាម `Authorization: Bearer` និង App Check token តាម `X-Firebase-AppCheck` ក្នុងរាល់ callable request។ អ្នកប្រើមិនចាំបាច់ចុះឈ្មោះ ឬបញ្ចូលព័ត៌មានផ្ទាល់ខ្លួនទេ។

- Debug build ប្រើ Firebase App Check Debug Provider សម្រាប់ការសាកល្បង។ ត្រូវចុះឈ្មោះ debug token ដែល SDK បង្ហាញក្នុង logcat នៅ Firebase Console។ កុំចែករំលែក ឬ commit debug token ទៅ GitHub។
- Release build ប្រើ Play Integrity provider។ ត្រូវចុះឈ្មោះ app ក្នុង Firebase App Check និងកំណត់ Play Integrity/ស្នាមម្រាមដៃ signing certificate ត្រឹមត្រូវ។
- Firebase Android app configuration (`google-services.json`) និង Firebase project មិនទាន់មានក្នុង repository ទេ។ ដូច្នេះ Firebase SDK នឹងមិន initialize ហើយ Cloud calls នឹងត្រឡប់សារ `FIREBASE_NOT_CONFIGURED` រហូតដល់បង្កើត project និងបន្ថែម config file។

- កុំដាក់ API keys ឬ service-account credentials ក្នុង APK/GitHub។
- បើក Anonymous Authentication (ឬជ្រើសរើសវិធី sign-in ដែលមានសុវត្ថិភាពជាងនេះ) និងចុះឈ្មោះ Android app ក្នុង Firebase App Check ដោយប្រើ Play Integrity សម្រាប់ production។
- កំណត់ budget alerts និង max instances; Cloud APIs អាចគិតថ្លៃតាមការប្រើប្រាស់។
- Cloud Functions callable endpoints គឺ request/response; Live Voice ត្រូវការស្រទាប់ streaming/WebSocket ដាច់ដោយឡែក។
- ការគាំទ្រភាសាខ្មែរតាមឯកសារម៉ូដែលមិនជំនួសការសាកល្បងសំឡេងជាក់ស្តែងទេ។ ត្រូវសាកល្បងការបញ្ចេញសំឡេងខ្មែរ និងគុណភាពមុនចេញ APK សម្រាប់អ្នកប្រើ។
