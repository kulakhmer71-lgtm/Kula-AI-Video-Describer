import { onCall, HttpsError, CallableRequest } from "firebase-functions/v2/https";
import { GoogleAuth } from "google-auth-library";
type JsonObject = Record<string, unknown>;
const googleAuth = new GoogleAuth({ scopes: ["https://www.googleapis.com/auth/cloud-platform"] });
const GEMINI_TEXT_MODEL = "gemini-3.8-flash";
const GEMINI_TTS_MODEL = "gemini-3.8-flash-tts";
const GEMINI_LOCATION = "global";
const requestBuckets = new Map<string, number[]>();
function requireVerifiedUserAndLimit(request: CallableRequest<JsonObject>, operation: string, maxRequests: number, windowMs = 60_000): void {
 const uid=request.auth?.uid;
 if(!uid)throw new HttpsError("unauthenticated","Please sign in before using Kula cloud services.");
 const key=uid+":"+operation,now=Date.now();
 const recent=(requestBuckets.get(key)??[]).filter(timestamp=>now-timestamp<windowMs);
 if(recent.length>=maxRequests)throw new HttpsError("resource-exhausted","Too many requests. Please wait a minute and try again.");
 recent.push(now);requestBuckets.set(key,recent);
}
function requiredString(data: JsonObject,key: string,maxLength: number): string {
 const value=data[key];
 if(typeof value!=="string"||value.trim().length===0||value.length>maxLength) throw new HttpsError("invalid-argument","Invalid "+key+".");
 return value.trim();
}
function optionalString(data: JsonObject,key: string,fallback: string,maxLength: number): string {
 const value=data[key];
 if(value===undefined||value===null||value==="")return fallback;
 if(typeof value!=="string"||value.length>maxLength)throw new HttpsError("invalid-argument","Invalid "+key+".");
 return value.trim();
}
function validateSourceLocale(tag: string): string {
 if(!/^[A-Za-z]{2,3}(?:-[A-Za-z0-9]{2,8})*$/.test(tag))throw new HttpsError("invalid-argument","Invalid source language locale.");
 return tag;
}
async function googleRequest(url:string,payload:JsonObject,timeoutMs=55_000):Promise<JsonObject>{
 let token:string|null|undefined;
 try{const client=await googleAuth.getClient();const access=await client.getAccessToken();token=access.token;}
 catch{throw new HttpsError("failed-precondition","Google Cloud credentials are not available to this function.");}
 if(!token)throw new HttpsError("failed-precondition","Google Cloud access token could not be obtained.");
 let response:Response;
 try{response=await fetch(url,{method:"POST",headers:{Authorization:"Bearer "+token,"Content-Type":"application/json"},body:JSON.stringify(payload),signal:AbortSignal.timeout(timeoutMs)});}
 catch{throw new HttpsError("unavailable","Gemini service could not be reached.");}
 if(!response.ok){
  const detail=(await response.text()).slice(0,500);console.error("Gemini API error",response.status,detail);
  if(response.status===401||response.status===403)throw new HttpsError("permission-denied","Gemini API is not enabled or the function service account lacks permission.");
  if(response.status===429)throw new HttpsError("resource-exhausted","Gemini quota was reached. Please try again later.");
  throw new HttpsError("unavailable","Gemini returned HTTP "+response.status+".");
 }
 try{const result:unknown=await response.json();if(!result||typeof result!=="object"||Array.isArray(result))throw new Error("Unexpected JSON response");return result as JsonObject;}
 catch{throw new HttpsError("data-loss","Gemini returned an invalid JSON response.");}
}
async function projectId():Promise<string>{
 try{const id=await googleAuth.getProjectId();if(id)return id;}catch{}
 throw new HttpsError("failed-precondition","Firebase project ID could not be detected.");
}
function geminiUrl(project:string,model:string):string {
 return "https://aiplatform.googleapis.com/v1/projects/"+encodeURIComponent(project)+"/locations/"+GEMINI_LOCATION+"/publishers/google/models/"+model+":generateContent";
}
function candidates(result:JsonObject):JsonObject[]{
 const list=result.candidates;
 return Array.isArray(list)?list.filter((x):x is JsonObject=>!!x&&typeof x==="object"&&!Array.isArray(x)):[];
}
export const proxyTranslate=onCall({region:"us-central1",timeoutSeconds:90,memory:"256MiB",maxInstances:2,enforceAppCheck:true},async(request:CallableRequest<JsonObject>)=>{
 requireVerifiedUserAndLimit(request,"translate",60);
 const data=request.data??{},sourceText=requiredString(data,"text",20_000);
 const targetLanguage=requiredString(data,"targetLanguage",32).toLowerCase();
 const sourceLanguage=optionalString(data,"sourceLanguage","auto",32);
 const engine=optionalString(data,"engine",GEMINI_TEXT_MODEL,64);
 if(engine!==GEMINI_TEXT_MODEL)throw new HttpsError("invalid-argument","Unsupported translation engine.");
 if(targetLanguage!=="km"&&targetLanguage!=="km-kh")throw new HttpsError("invalid-argument","Kula Dubbing currently translates to Khmer only.");
 if(sourceLanguage!=="auto")validateSourceLocale(sourceLanguage);
 const id=await projectId();
 const sourceDescription=sourceLanguage==="auto"?"the detected source language":"source locale "+sourceLanguage;
 const payload:JsonObject={systemInstruction:{parts:[{text:"You are a professional audiovisual dubbing translator. Translate the user source text from "+sourceDescription+" into natural, accurate spoken Khmer used in Cambodia. Preserve meaning, names, numbers, dates, speaker intent and emotional nuance. Do not summarize, add explanations, labels, quotation marks, or invented details. Return only the Khmer translation."}]},contents:[{role:"user",parts:[{text:sourceText}]}],generationConfig:{thinkingConfig:{thinkingLevel:"LOW"}}};
 const result=await googleRequest(geminiUrl(id,GEMINI_TEXT_MODEL),payload,80_000);
 const first=candidates(result)[0];
 const content=first?.content as JsonObject|undefined;
 const parts=Array.isArray(content?.parts)?content!.parts as JsonObject[]:[];
 const translation=parts.map(p=>typeof p.text==="string"?p.text:"").join("").trim();
 if(!translation)throw new HttpsError("data-loss","Gemini did not return translated Khmer text.");
 return {translation,detectedSourceLanguage:sourceLanguage==="auto"?null:sourceLanguage,model:GEMINI_TEXT_MODEL};
});
export const proxyTTS=onCall({region:"us-central1",timeoutSeconds:240,memory:"512MiB",maxInstances:2,enforceAppCheck:true},async(request:CallableRequest<JsonObject>)=>{
 requireVerifiedUserAndLimit(request,"tts",30);
 const data=request.data??{},text=requiredString(data,"text",8_000);
 const languageCode=requiredString(data,"languageCode",32);
 const voiceName=requiredString(data,"voiceName",80);
 const style=optionalString(data,"style","Speak clearly and naturally.",1_000);
 const speakingRate=data.speakingRate;
 if(languageCode.toLowerCase()!=="km-kh")throw new HttpsError("invalid-argument","Gemini TTS target language must be km-KH.");
 if(typeof speakingRate!=="number"||!Number.isFinite(speakingRate)||speakingRate<0.5||speakingRate>2.0)throw new HttpsError("invalid-argument","Invalid speakingRate.");
 const id=await projectId();
 const styleWithRate=style+" Speak at approximately "+speakingRate.toFixed(2)+" times normal speaking speed."; 
 const payload:JsonObject={contents:[{role:"user",parts:[{text,speechMetadata:{style:styleWithRate}}]}],generationConfig:{responseModalities:["AUDIO"],speechConfig:{voiceConfig:{voice:voiceName}}}};
 const result=await googleRequest(geminiUrl(id,GEMINI_TTS_MODEL),payload,210_000);
 const first=candidates(result)[0];
 const content=first?.content as JsonObject|undefined;
 const parts=Array.isArray(content?.parts)?content!.parts as JsonObject[]:[];
 const audioPart=parts.find(p=>!!p.inlineData&&typeof p.inlineData==="object")?.inlineData as JsonObject|undefined;
 const audioContent=audioPart?.data;
 const mimeType=typeof audioPart?.mimeType==="string"?audioPart.mimeType:"audio/wav";
 if(typeof audioContent!=="string"||!audioContent)throw new HttpsError("data-loss","Gemini TTS did not return audio data.");
 if(!mimeType.toLowerCase().includes("wav"))throw new HttpsError("data-loss","Gemini TTS returned unsupported audio type: "+mimeType+".");
 return {audioContent,mimeType,audioEncoding:"WAV",sampleRateHertz:24000,model:GEMINI_TTS_MODEL};
});
