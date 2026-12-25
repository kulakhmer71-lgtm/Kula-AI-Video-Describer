import { onCall, HttpsError, CallableRequest } from "firebase-functions/v2/https";
import { GoogleAuth } from "google-auth-library";

type JsonObject = Record<string, unknown>;
const googleAuth = new GoogleAuth({ scopes: ["https://www.googleapis.com/auth/cloud-platform"] });

const ALLOWED_SOURCE_LANGUAGES = new Set(["th", "zh", "zh-CN", "zh-TW", "ko", "ja", "en", "en-US", "lo"]);

function requiredString(data: JsonObject, key: string, maxLength: number): string {
  const value = data[key];
  if (typeof value !== "string" || value.trim().length === 0 || value.length > maxLength) {
    throw new HttpsError("invalid-argument", `Invalid ${key}.`);
  }
  return value.trim();
}

function optionalString(data: JsonObject, key: string, fallback: string, maxLength: number): string {
  const value = data[key];
  if (value === undefined || value === null || value === "") return fallback;
  if (typeof value !== "string" || value.length > maxLength) {
    throw new HttpsError("invalid-argument", `Invalid ${key}.`);
  }
  return value.trim();
}

async function googleRequest(url: string, payload: JsonObject, timeoutMs = 55_000): Promise<JsonObject> {
  let token: string | null | undefined;
  try {
    const client = await googleAuth.getClient();
    const access = await client.getAccessToken();
    token = access.token;
  } catch {
    throw new HttpsError("failed-precondition", "Google Cloud credentials are not available to this function.");
  }
  if (!token) throw new HttpsError("failed-precondition", "Google Cloud access token could not be obtained.");

  let response: Response;
  try {
    response = await fetch(url, {
      method: "POST",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: JSON.stringify(payload),
      signal: AbortSignal.timeout(timeoutMs)
    });
  } catch {
    throw new HttpsError("unavailable", "Google Cloud service could not be reached.");
  }
  if (!response.ok) {
    const detail = (await response.text()).slice(0, 500);
    console.error("Google API error", response.status, detail);
    if (response.status === 401 || response.status === 403) {
      throw new HttpsError("permission-denied", "Google Cloud API is not enabled or the function service account lacks permission.");
    }
    if (response.status === 429) throw new HttpsError("resource-exhausted", "Google Cloud quota was reached. Please try again later.");
    throw new HttpsError("unavailable", `Google Cloud returned HTTP ${response.status}.`);
  }
  try {
    const result: unknown = await response.json();
    if (!result || typeof result !== "object" || Array.isArray(result)) {
      throw new Error("Unexpected JSON response");
    }
    return result as JsonObject;
  } catch {
    throw new HttpsError("data-loss", "Google Cloud returned an invalid response.");
  }
}

async function projectId(): Promise<string> {
  try {
    const id = await googleAuth.getProjectId();
    if (id) return id;
  } catch { /* handled below */ }
  throw new HttpsError("failed-precondition", "Firebase project ID could not be detected.");
}

/**
 * Kula-owned Firebase callable adapter.
 * Translation uses Cloud Translation Advanced v3; no DubMog private endpoint is used.
 */
export const proxyTranslate = onCall(
  { region: "us-central1", timeoutSeconds: 60, memory: "256MiB", maxInstances: 3 },
  async (request: CallableRequest<JsonObject>) => {
    const data = request.data ?? {};
    const text = requiredString(data, "text", 20_000);
    const targetLanguage = requiredString(data, "targetLanguage", 32).toLowerCase();
    const sourceLanguage = optionalString(data, "sourceLanguage", "", 16);
    if (targetLanguage !== "km" && targetLanguage !== "km-kh") {
      throw new HttpsError("invalid-argument", "Kula Dubbing currently translates to Khmer only.");
    }
    if (sourceLanguage && !ALLOWED_SOURCE_LANGUAGES.has(sourceLanguage)) {
      throw new HttpsError("invalid-argument", "This source language is not enabled in the first release.");
    }
    const id = await projectId();
    const payload: JsonObject = {
      contents: [text],
      targetLanguageCode: "km",
      mimeType: "text/plain"
    };
    if (sourceLanguage) payload.sourceLanguageCode = sourceLanguage;
    const result = await googleRequest(
      `https://translation.googleapis.com/v3/projects/${encodeURIComponent(id)}/locations/global:translateText`,
      payload
    );
    const translations = result.translations;
    const first = Array.isArray(translations) ? translations[0] as JsonObject | undefined : undefined;
    const translation = first?.translatedText;
    if (typeof translation !== "string" || !translation.trim()) {
      throw new HttpsError("data-loss", "Cloud Translation did not return Khmer text.");
    }
    return { translation: translation.trim(), detectedSourceLanguage: first?.detectedLanguageCode ?? null };
  }
);

/**
 * Kula-owned Firebase callable adapter for Gemini 3.8 Flash TTS.
 * The API returns a complete WAV payload (16-bit PCM, 24 kHz, mono by default).
 */
export const proxyTTS = onCall(
  { region: "us-central1", timeoutSeconds: 120, memory: "1GiB", maxInstances: 3 },
  async (request: CallableRequest<JsonObject>) => {
    const data = request.data ?? {};
    const text = requiredString(data, "text", 10_000);
    const languageCode = requiredString(data, "languageCode", 32).toLowerCase();
    const voiceName = optionalString(data, "voiceName", "Kore", 128);
    const style = optionalString(data, "style", "Speak clearly and naturally in Khmer.", 500);
    if (!languageCode.startsWith("km")) {
      throw new HttpsError("invalid-argument", "Kula Dubbing TTS output must be Khmer.");
    }
    const id = await projectId();
    const result = await googleRequest(
      `https://aiplatform.googleapis.com/v1/projects/${encodeURIComponent(id)}/locations/global/publishers/google/models/gemini-3.8-flash-tts:generateContent`,
      {
        contents: [{
          role: "user",
          parts: [{ text, speechMetadata: { style } }]
        }],
        generationConfig: {
          responseModalities: ["AUDIO"],
          speechConfig: { voiceConfig: { voice: voiceName } }
        }
      },
      110_000
    );
    const candidates = result.candidates;
    const candidate = Array.isArray(candidates) ? candidates[0] as JsonObject | undefined : undefined;
    const content = candidate?.content as JsonObject | undefined;
    const parts = content?.parts;
    const audioPart = Array.isArray(parts)
      ? parts.find((part) => !!part && typeof part === "object" && !!(part as JsonObject).inlineData) as JsonObject | undefined
      : undefined;
    const inlineData = audioPart?.inlineData as JsonObject | undefined;
    const audioContent = inlineData?.data;
    if (typeof audioContent !== "string" || !audioContent.trim()) {
      throw new HttpsError("data-loss", "Gemini TTS did not return audio data.");
    }
    return {
      audioContent,
      audioEncoding: "WAV",
      sampleRateHertz: 24000,
      mimeType: typeof inlineData?.mimeType === "string" ? inlineData.mimeType : "audio/wav",
      model: "gemini-3.8-flash-tts"
    };
  }
);
