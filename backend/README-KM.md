# Kula Dubbing Cloud Backend (Firebase)

នេះជាស្រទាប់ Backend ថ្មីរបស់ Kula Dubbing ដែលអនុវត្តតាមគំនិតស្ថាបត្យកម្មដែលបានសង្កេតឃើញក្នុង DubMog។ វាជាកូដឯករាជ្យរបស់ Kula Dubbing ហើយមិនភ្ជាប់ទៅ Server ឯកជនរបស់ DubMog ទេ។

## រចនាសម្ព័ន្ធ

- Firebase Cloud Functions v2, region `us-central1`
- `proxyTranslate`: ទទួលអត្ថបទ ហើយបញ្ជូនទៅសេវាបកប្រែដែលអាចបកប្រែទៅខ្មែរ។
- `proxyTTS`: ទទួលអត្ថបទខ្មែរ ហើយបញ្ជូនទៅសេវា TTS ដែលអាចបង្កើតសំឡេងខ្មែរ។
- API Key និង URL របស់ Provider រក្សាទុកជា Firebase Secret មិនដាក់ក្នុង APK។

## ស្ថានភាពសំខាន់

Backend នេះជាស្រទាប់ភ្ជាប់ និងការពារសោ API ប៉ុណ្ណោះ។ វាមិនទាន់បង្កើតសំឡេង ឬបកប្រែដោយខ្លួនឯងទេ។ មុន Deploy ត្រូវជ្រើសរើស Provider ដែលបានសាកល្បងបញ្ជាក់ថាគាំទ្រភាសាខ្មែរ និងកំណត់ URL/Secret របស់វា។ មិនមាន API Key ឬ Server របស់ DubMog ត្រូវបានប្រើទេ។

## កំណត់ Secret

ពីថត `backend/functions` បន្ទាប់ពីភ្ជាប់ Firebase Project រួច៖

```bash
firebase functions:secrets:set KULA_TRANSLATE_ENDPOINT
firebase functions:secrets:set KULA_TRANSLATE_API_KEY
firebase functions:secrets:set KULA_TTS_ENDPOINT
firebase functions:secrets:set KULA_TTS_API_KEY
```

ដាក់ URL endpoint របស់ Provider ដែលយើងបានជ្រើស។ បើ Provider មិនត្រូវការ API Key អាចកំណត់ Secret key ទទេបាន ប្រសិនបើ Firebase CLI អនុញ្ញាត។ កុំដាក់សោពិតក្នុង GitHub ឬ Source Code។

## Build និង Deploy

```bash
cd backend/functions
npm install
npm run build
cd ..
firebase deploy --only functions
```

ការដាក់ឱ្យដំណើរការត្រូវការ Firebase Project និង Billing Plan ដែលសមស្រប។ ត្រូវកំណត់ Budget alerts និងការកំណត់ quota មុនប្រើប្រាស់ជាសាធារណៈ។

## Callable API contract

Firebase Callable request body ប្រើ `{ "data": { ... } }`។

### proxyTranslate
Request fields: `text`, `targetLanguage` (ត្រូវជា `km` ឬ `km-KH`), `engine` (optional)។

Response: `{ "result": { "translation": "..." } }`។

Provider endpoint ត្រូវទទួល JSON `{text,targetLanguage,engine}` និងឆ្លើយតប JSON ដែលមាន `translation` ជាអត្ថបទខ្មែរ។

### proxyTTS
Request fields: `text`, `languageCode` (ត្រូវចាប់ផ្ដើមដោយ `km`), `voiceName`, `speakingRate`។

Response: `{ "result": { "audioContent": "...base64...", "audioEncoding": "MP3" } }`។

Provider endpoint ត្រូវទទួល JSON `{text,languageCode,voiceName,speakingRate}` និងឆ្លើយតប JSON ដែលមាន `audioContent` ជា Base64។

## សុវត្ថិភាព និងដែនកំណត់

- កុំដាក់ API Key ក្នុង Android APK។
- ត្រូវបន្ថែម Firebase App Check និងការកំណត់ quota/rate limit មុនបើកប្រើជាសាធារណៈ។
- កុំផ្ញើសំឡេង/អត្ថបទឯកជនទៅ Provider ដោយគ្មានការបង្ហាញដល់អ្នកប្រើ។
- មុខងារ Live Voice ត្រូវការផ្លូវ streaming/WebSocket ដាច់ដោយឡែក; callable endpoints ទាំងនេះគឺសម្រាប់ request/response និងការបកប្រែ/ TTS ជាដំណាក់កាល។
