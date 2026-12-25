import { onCall, HttpsError, CallableRequest } from "firebase-functions/v2/https";
import { defineSecret } from "firebase-functions/params";

const translateEndpoint = defineSecret("KULA_TRANSLATE_ENDPOINT");
const translateApiKey = defineSecret("KULA_TRANSLATE_API_KEY");
const ttsEndpoint = defineSecret("KULA_TTS_ENDPOINT");
const ttsApiKey = defineSecret("KULA_TTS_API_KEY");

type JsonObject = Record<string, unknown>;

function requiredString(data: JsonObject, key: string, maxLength: number): string {
  const value = data[key];
  if (typeof value !== "string" || value.trim().length === 0 || value.length > maxLength) {
    throw new HttpsError("invalid-argument", `Invalid ${key}.`);
  }
  return value.trim();
}

async function postProvider(
  endpoint: string,
  apiKey: string,
  payload: JsonObject
): Promise<JsonObject> {
  if (!endpoint) {
    throw new HttpsError("failed-precondition", "The cloud provider is not configured yet.");
  }
  let response: Response;
  try {
    response = await fetch(endpoint, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        ...(apiKey ? { Authorization: `Bearer ${apiKey}` } : {})
      },
      body: JSON.stringify(payload),
      signal: AbortSignal.timeout(55_000)
    });
  } catch {
    throw new HttpsError("unavailable", "The speech service could not be reached.");
  }
  if (!response.ok) {
    throw new HttpsError("unavailable", `The speech provider returned HTTP ${response.status}.`);
  }
  let result: unknown;
  try {
    result = await response.json();
  } catch {
    throw new HttpsError("data-loss", "The speech provider returned invalid JSON.");
  }
  if (!result || typeof result !== "object" || Array.isArray(result)) {
    throw new HttpsError("data-loss", "The speech provider returned an unexpected response.");
  }
  return result as JsonObject;
}

/**
 * Firebase callable proxy matching the observed DubMog request/response shape.
 * This is our own adapter; it does not call or depend on DubMog's private backend.
 */
export const proxyTranslate = onCall(
  { region: "us-central1", timeoutSeconds: 60, memory: "256MiB",
    secrets: [translateEndpoint, translateApiKey] },
  async (request: CallableRequest<JsonObject>) => {
    const text = requiredString(request.data ?? {}, "text", 20_000);
    const targetLanguage = requiredString(request.data ?? {}, "targetLanguage", 32);
    const engine = typeof request.data?.engine === "string" ? request.data.engine : "auto";
    if (targetLanguage.toLowerCase() !== "km" && targetLanguage.toLowerCase() !== "km-kh") {
      throw new HttpsError("invalid-argument", "Kula Dubbing currently translates to Khmer only.");
    }
    const result = await postProvider(translateEndpoint.value(), translateApiKey.value(), {
      text, targetLanguage: "km-KH", engine
    });
    const translation = result.translation;
    if (typeof translation !== "string" || !translation.trim()) {
      throw new HttpsError("data-loss", "The translation provider did not return Khmer text.");
    }
    return { translation: translation.trim() };
  }
);

export const proxyTTS = onCall(
  { region: "us-central1", timeoutSeconds: 120, memory: "512MiB",
    secrets: [ttsEndpoint, ttsApiKey] },
  async (request: CallableRequest<JsonObject>) => {
    const text = requiredString(request.data ?? {}, "text", 10_000);
    const languageCode = requiredString(request.data ?? {}, "languageCode", 32);
    const voiceName = typeof request.data?.voiceName === "string" ? request.data.voiceName : "default";
    const speakingRate = typeof request.data?.speakingRate === "number"
      ? Math.min(2, Math.max(0.5, request.data.speakingRate)) : 1.0;
    if (!languageCode.toLowerCase().startsWith("km")) {
      throw new HttpsError("invalid-argument", "Kula Dubbing TTS output must be Khmer.");
    }
    const result = await postProvider(ttsEndpoint.value(), ttsApiKey.value(), {
      text, languageCode: "km-KH", voiceName, speakingRate
    });
    const audioContent = result.audioContent;
    if (typeof audioContent !== "string" || !audioContent.trim()) {
      throw new HttpsError("data-loss", "The TTS provider did not return audio content.");
    }
    return {
      audioContent,
      audioEncoding: typeof result.audioEncoding === "string" ? result.audioEncoding : "MP3",
      sampleRateHertz: typeof result.sampleRateHertz === "number" ? result.sampleRateHertz : null
    };
  }
);
