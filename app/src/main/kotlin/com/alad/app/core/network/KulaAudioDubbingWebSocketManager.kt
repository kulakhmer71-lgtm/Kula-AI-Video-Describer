package com.kula.audiodubbing.core.network

import android.content.Context
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import com.kula.audiodubbing.core.logging.AppLogRepository

/**
 * Owns one Gemini Live connection and recovers it when the server or network closes it.
 * The latest session-resumption handle is retained and used for automatic reconnection.
 */
class KulaAudioDubbingWebSocketManager(private val client: OkHttpClient, private val appContext: Context) {

    private data class ConnectionConfig(
        val apiKey: String,
        val sourceLang: String,
        val targetLang: String,
        val voicePersona: String,
        val dubbingMode: String,
        val targetDialect: String
    )

    companion object {
        private const val TAG = "KulaAudioDubbingSocket"
        private const val GEMINI_WS_URL =
            "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
        private const val MAX_PENDING_AUDIO_CHUNKS = 5
        private const val MAX_RECONNECT_DELAY_MS = 30_000L
    }

    private val reconnectScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val audioLock = Any()
    private val pendingAudio = mutableListOf<String>()

    @Volatile private var webSocket: WebSocket? = null
    @Volatile private var isSetupComplete = false
    @Volatile private var manualDisconnect = true

    private var connectionConfig: ConnectionConfig? = null
    private var sessionResumptionHandle: String? = null
    private var reconnectJob: Job? = null
    private var setupWatchdogJob: Job? = null
    private var retryAttempt = 0
    @Volatile private var audioFramesSent = 0
    @Volatile private var translatedAudioFramesReceived = 0

    var onBinaryMessageReceived: ((ByteArray) -> Unit)? = null
    var onTextMessageReceived: ((String) -> Unit)? = null
    var onSourceTextReceived: ((String) -> Unit)? = null
    var onTurnComplete: (() -> Unit)? = null
    var onStatusChanged: ((String) -> Unit)? = null

    fun connect(
        apiKey: String,
        sourceLang: String,
        targetLang: String,
        voicePersona: String = "Puck",
        dubbingMode: String = "HYBRID",
        targetDialect: String = ""
    ) {
        // A user-requested new connection (for example, changing target language)
        // starts a fresh session. Internal reconnects use openSocket() and preserve the handle.
        manualDisconnect = false
        AppLogRepository.record(appContext, "NETWORK", "CONNECT_REQUEST", "targetLanguage=$targetLang voice=$voicePersona mode=$dubbingMode")
        reconnectJob?.cancel()
        reconnectJob = null
        setupWatchdogJob?.cancel()
        setupWatchdogJob = null
        retryAttempt = 0
        sessionResumptionHandle = null
        connectionConfig = ConnectionConfig(apiKey, sourceLang, targetLang, voicePersona, dubbingMode, targetDialect)
        synchronized(audioLock) { pendingAudio.clear() }
        openSocket(resumeHandle = null)
    }

    private fun openSocket(resumeHandle: String?) {
        if (manualDisconnect) return
        val config = connectionConfig ?: return
        isSetupComplete = false

        val request = Request.Builder()
            .url("$GEMINI_WS_URL?key=${config.apiKey}")
            .build()

        onStatusChanged?.invoke(if (resumeHandle.isNullOrBlank()) "Connecting..." else "Reconnecting...")
        val newSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(socket: WebSocket, response: Response) {
                if (!isCurrent(socket)) return
                Log.d(TAG, "Gemini Live WebSocket opened")
                AppLogRepository.record(appContext, "NETWORK", "WEBSOCKET_OPEN", "HTTP response received")
                sendGeminiSetup(socket, config, resumeHandle)
            }

            override fun onMessage(socket: WebSocket, text: String) {
                if (!isCurrent(socket)) return
                handleMessage(socket, text)
            }

            override fun onMessage(socket: WebSocket, bytes: ByteString) {
                if (!isCurrent(socket)) return
                handleMessage(socket, bytes.utf8())
            }

            override fun onClosing(socket: WebSocket, code: Int, reason: String) {
                if (!isCurrent(socket)) return
                Log.w(TAG, "Server is closing WebSocket: code=$code reason=$reason")
            }

            override fun onClosed(socket: WebSocket, code: Int, reason: String) {
                if (!isCurrent(socket)) return
                Log.w(TAG, "WebSocket closed: code=$code reason=$reason")
                AppLogRepository.record(appContext, "NETWORK", "WEBSOCKET_CLOSED", "code=$code reason=$reason")
                setupWatchdogJob?.cancel()
                setupWatchdogJob = null
                // If a resume handle is rejected, retry with a clean session.
                if (code == 1007) sessionResumptionHandle = null
                webSocket = null
                isSetupComplete = false
                if (!manualDisconnect) scheduleReconnect("server closed: $code $reason")
            }

            override fun onFailure(socket: WebSocket, t: Throwable, response: Response?) {
                if (!isCurrent(socket)) return
                Log.e(TAG, "WebSocket failure", t)
                AppLogRepository.record(appContext, "ERROR", "WEBSOCKET_FAILURE", "HTTP/WebSocket failure: ${t.javaClass.simpleName}: ${t.message}")
                setupWatchdogJob?.cancel()
                setupWatchdogJob = null
                webSocket = null
                isSetupComplete = false
                val httpCode = response?.code ?: -1
                when {
                    httpCode == 401 || httpCode == 403 || httpCode == 400 -> {
                        // Authentication and invalid-request failures need user/configuration action.
                        manualDisconnect = true
                        onStatusChanged?.invoke("Gemini API rejected the request (HTTP $httpCode). Check the API key and model access.")
                    }
                    !manualDisconnect -> {
                        // Retry transient network, quota throttling, and server failures.
                        scheduleReconnect("transient WebSocket failure (HTTP $httpCode): ${t.message}")
                    }
                }
            }
        })
        webSocket = newSocket
        setupWatchdogJob?.cancel()
        setupWatchdogJob = reconnectScope.launch {
            delay(20_000L)
            if (isCurrent(newSocket) && !isSetupComplete && !manualDisconnect) {
                Log.w(TAG, "Gemini setup timed out after 20 seconds")
                scheduleReconnect("Gemini setup timeout")
            }
        }
    }

    private fun isCurrent(socket: WebSocket): Boolean = webSocket === socket

    private fun handleMessage(socket: WebSocket, rawText: String) {
        try {
            val json = JSONObject(rawText)

            // Keep the newest handle. Gemini sends this as a top-level message.
            val resumptionUpdate = json.optJSONObject("sessionResumptionUpdate")
                ?: json.optJSONObject("session_resumption_update")
            if (resumptionUpdate != null) {
                val newHandle = resumptionUpdate.optString(
                    "newHandle",
                    resumptionUpdate.optString("new_handle", "")
                )
                val resumable = resumptionUpdate.optBoolean("resumable", true)
                if (!resumable) {
                    sessionResumptionHandle = null
                    Log.w(TAG, "Gemini marked this session as non-resumable")
                } else if (newHandle.isNotBlank()) {
                    sessionResumptionHandle = newHandle
                    Log.d(TAG, "Updated session resumption handle")
                }
                Log.d(TAG, "Session resumption update: resumable=$resumable")
            }

            // Reconnect shortly before the server's announced shutdown.
            val goAway = json.optJSONObject("goAway") ?: json.optJSONObject("go_away")
            if (goAway != null) {
                val timeLeft = goAway.optString("timeLeft", goAway.optString("time_left", ""))
                val delayMs = parseTimeLeftMillis(timeLeft)
                Log.w(TAG, "Gemini sent goAway; timeLeft=$timeLeft")
                scheduleReconnect("server goAway", if (delayMs > 0) (delayMs - 1500L).coerceAtLeast(0L) else 0L)
            }

            if (json.has("setupComplete") || json.has("setup_complete")) {
                isSetupComplete = true
                retryAttempt = 0
                setupWatchdogJob?.cancel()
                setupWatchdogJob = null
                Log.d(TAG, "Gemini setup complete; audio streaming is ready")
                AppLogRepository.record(appContext, "NETWORK", "GEMINI_SETUP_COMPLETE", "Live audio stream ready")
                onStatusChanged?.invoke("Gemini Ready")
                val queued = synchronized(audioLock) {
                    val copy = pendingAudio.toList()
                    pendingAudio.clear()
                    copy
                }
                queued.forEach { sendAudioNow(socket, it) }
            }

            val serverContent = json.optJSONObject("serverContent")
                ?: json.optJSONObject("server_content")
            if (serverContent != null) {
                val outputTranscription = serverContent.optJSONObject("outputTranscription")
                    ?: serverContent.optJSONObject("output_transcription")
                outputTranscription?.optString("text", "")?.takeIf { it.isNotBlank() }?.let {
                    AppLogRepository.record(appContext, "TRANSLATION", "OUTPUT_TEXT_RECEIVED", "characters=${it.length}")
                    onTextMessageReceived?.invoke(it)
                }

                val inputTranscription = serverContent.optJSONObject("inputTranscription")
                    ?: serverContent.optJSONObject("input_transcription")
                inputTranscription?.optString("text", "")?.takeIf { it.isNotBlank() }?.let {
                    AppLogRepository.record(appContext, "TRANSLATION", "SOURCE_TRANSCRIPTION_RECEIVED", "characters=${it.length}")
                    onSourceTextReceived?.invoke(it)
                }

                val modelTurn = serverContent.optJSONObject("modelTurn")
                    ?: serverContent.optJSONObject("model_turn")
                val parts = modelTurn?.optJSONArray("parts")
                if (parts != null) {
                    for (i in 0 until parts.length()) {
                        val part = parts.optJSONObject(i) ?: continue
                        part.optString("text", "").takeIf { it.isNotBlank() }?.let {
                            onTextMessageReceived?.invoke(it)
                        }
                        val inlineData = part.optJSONObject("inlineData")
                            ?: part.optJSONObject("inline_data")
                        val base64Data = inlineData?.optString("data", "").orEmpty()
                        if (base64Data.isNotBlank()) {
                            val audioBytes = Base64.decode(base64Data, Base64.DEFAULT)
                            translatedAudioFramesReceived++
                            if (translatedAudioFramesReceived % 10 == 1) {
                                AppLogRepository.record(appContext, "AUDIO_OUTPUT", "TRANSLATED_AUDIO_RECEIVED", "frames=$translatedAudioFramesReceived latestBytes=${audioBytes.size}")
                            }
                            onBinaryMessageReceived?.invoke(audioBytes)
                        }
                    }
                }

                val turnComplete = serverContent.optBoolean("turnComplete", false) ||
                    serverContent.optBoolean("turn_complete", false)
                if (turnComplete) onTurnComplete?.invoke()
            }

            if (json.has("error")) {
                val error = json.optJSONObject("error")
                val message = error?.optString("message", "Unknown API error") ?: "Unknown API error"
                val code = error?.optInt("code", -1) ?: -1
                Log.e(TAG, "Gemini API error (HTTP/code=$code): $message")
                AppLogRepository.record(appContext, "ERROR", "GEMINI_API_ERROR", "code=$code message=$message")
                val lowerMessage = message.lowercase()
                val rejectedResume = !sessionResumptionHandle.isNullOrBlank() &&
                    (lowerMessage.contains("resume") || lowerMessage.contains("session handle") || lowerMessage.contains("resumption"))
                when {
                    rejectedResume -> {
                        Log.w(TAG, "Gemini rejected the resume handle; retrying with a fresh session")
                        sessionResumptionHandle = null
                        scheduleReconnect("session resume rejected; starting a fresh session", 0L)
                    }
                    code == 429 || code == 408 || code == 425 || code >= 500 -> {
                        scheduleReconnect("temporary Gemini API error $code: $message")
                    }
                    else -> {
                        manualDisconnect = true
                        onStatusChanged?.invoke("Gemini API error ($code): $message")
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse Gemini Live message", e)
        }
    }

    private fun parseTimeLeftMillis(value: String): Long {
        val match = Regex("""(\d+(?:\.\d+)?)(ms|s|m)""", RegexOption.IGNORE_CASE)
            .find(value.trim()) ?: return 0L
        val amount = match.groupValues[1].toDoubleOrNull() ?: return 0L
        return when (match.groupValues[2].lowercase()) {
            "ms" -> amount.toLong()
            "m" -> (amount * 60_000).toLong()
            else -> (amount * 1000).toLong()
        }.coerceAtLeast(0L)
    }

    private fun scheduleReconnect(reason: String, requestedDelayMs: Long? = null) {
        if (manualDisconnect || reconnectJob?.isActive == true) return
        retryAttempt++
        val backoff = (1000L shl (retryAttempt - 1).coerceAtMost(5))
            .coerceAtMost(MAX_RECONNECT_DELAY_MS)
        val delayMs = requestedDelayMs ?: backoff
        Log.w(TAG, "Scheduling Live API reconnect in ${delayMs}ms ($reason)")
        AppLogRepository.record(appContext, "NETWORK", "RECONNECT_SCHEDULED", "delayMs=$delayMs reason=$reason")
        onStatusChanged?.invoke("Reconnecting...")
        reconnectJob = reconnectScope.launch {
            delay(delayMs)
            if (manualDisconnect) return@launch
            val oldSocket = webSocket
            webSocket = null
            isSetupComplete = false
            setupWatchdogJob?.cancel()
            setupWatchdogJob = null
            oldSocket?.close(1000, "Reconnecting Live session")
            openSocket(sessionResumptionHandle)
        }
    }

    private fun sendGeminiSetup(
        socket: WebSocket,
        config: ConnectionConfig,
        resumeHandle: String?
    ) {
        val targetLangCode = config.targetLang.split("-")[0]
        val dialectInstruction = com.kula.audiodubbing.presentation.main.supportedDialects[targetLangCode]
            ?.find { it.code.equals(config.targetDialect, ignoreCase = true) }
            ?.promptInstruction
            ?: if (config.targetDialect.isNotEmpty()) {
                "Speak and translate in ${config.targetDialect} dialect"
            } else ""

        val sourceLanguageInstruction = if (config.sourceLang.isBlank() || config.sourceLang.equals("auto", ignoreCase = true)) {
            "Automatically identify the spoken source language for each utterance."
        } else {
            "The spoken source language is ${config.sourceLang}. Do not mistake it for another language."
        }
        val translationQualityInstruction = """
            You are a professional simultaneous speech translator and voice dubber.
            $sourceLanguageInstruction
            Translate speech into $targetLangCode only. The translation must preserve the
            complete intended meaning, not the source-language word order. Use fluent,
            idiomatic, grammatically correct spoken language that a native listener can
            understand immediately. Prefer clear everyday wording over awkward literal
            translations, while keeping the speaker's intent and level of formality.

            Preserve all meaningful information: names, places, numbers, dates, amounts,
            units, technical terms, negation, questions, conditions, emphasis, and speaker intent.
            Never reverse a meaning, omit a meaningful point, invent facts, or add commentary.
            Resolve pronouns and short references from nearby context when clear. For idioms,
            jokes, and expressions, translate the intended meaning rather than word-for-word.
            Keep proper names and specialist terms accurate; do not randomly transliterate or
            switch languages. Use the target language's natural script and punctuation.

            For unclear audio, do not guess a specific fact. Translate only what is reliably
            understood and keep the uncertain portion brief rather than fabricating content.
            Begin speaking as soon as a complete, meaningful phrase is available; do not wait
            for an entire long sentence or paragraph. Keep chunks coherent and avoid choppy
            word-by-word output. Speak clearly at a natural conversational pace.

            SOURCE SPEAKER GENDER AND VOICE CONSISTENCY (HIGH PRIORITY):
            First identify the apparent voice presentation of the person speaking from the
            audible voice itself, not from the words or topic. If the source speaker is clearly
            an adult man, the translated dub MUST sound clearly masculine and male. If the
            source speaker is clearly an adult woman, the translated dub MUST sound clearly
            feminine and female. Do not use a feminine-sounding voice for a clearly male source,
            and do not use a masculine-sounding voice for a clearly female source.
            LOCK this male/female presentation for that speaker and keep it stable throughout
            the entire conversation and across all following audio chunks. Never drift, alternate,
            or flip between male and female presentation from one phrase to the next. Changes in
            emotion, loudness, pitch emphasis, laughter, crying, shouting, or whispering must
            NOT change the speaker's established male/female voice presentation.
            If there are multiple clearly different speakers, identify each speaker separately
            and keep each one's male/female presentation consistent whenever that speaker returns.
            If the source voice is genuinely unclear, use the most recently established
            presentation for that same speaker; do not randomly switch.
            After locking the correct male/female presentation, resemble the source as closely
            as this voice model permits: approximate pitch range, brightness or darkness,
            resonance, breathiness, raspiness, huskiness, nasality, vocal weight, articulation,
            accent features, cadence, and speaking rhythm. Preserve the selected built-in voice
            persona's general character where compatible, but source speaker male/female
            presentation and consistency take priority over stylistic variation. Do not imitate
            or claim an exact copy of a person's unique voice identity. Never sacrifice
            translation accuracy or intelligibility to force a resemblance.

            SOURCE PITCH, REGISTER, AND VOCAL SIZE TRACKING (HIGH PRIORITY):
            Before generating each translated phrase, carefully listen to the source voice
            and track its stable natural baseline pitch/register and vocal weight separately
            from moment-to-moment expressive changes. Keep the dub's baseline register and
            perceived vocal size consistent for that same speaker: do not randomly jump
            between unusually high/thin/small-sounding and low/deep/large-sounding delivery.
            Follow the source's actual pitch contour and vocal energy over time. When the
            source naturally raises its pitch, make the dub rise correspondingly; when the
            source lowers its pitch, make the dub lower correspondingly. When the source
            speaks in a low, deep, full, heavy register, keep the dub similarly low, deep,
            full, and weighty. When the source speaks in a high, light, thin, or soft register,
            follow that quality without exaggerating it. Preserve natural rises, falls,
            emphasis, phrase endings, pauses, and transitions instead of flattening everything
            into one note or inventing dramatic pitch changes.
            Do not confuse loudness with pitch: a louder source phrase should be delivered
            with matching vocal energy, not automatically with a higher pitch; a quieter
            phrase should be quieter, not automatically with a lower pitch. Do not confuse
            emotion with speaker identity or baseline register. Anger, excitement, sadness,
            laughter, crying, shouting, and whispering may change delivery temporarily, but
            must not cause a random permanent change in the speaker's usual pitch range,
            vocal weight, or male/female presentation. For one continuing speaker, compare
            each new chunk with the established voice heard in earlier chunks and maintain
            continuity. Only change the dub's pitch/register when the source speaker audibly
            changes it. If the source pitch is unclear or masked, stay close to that speaker's
            previously established natural baseline rather than guessing or swinging widely.
            Prioritize stable, source-matched vocal continuity and intelligibility over
            exaggerated voice acting.
 
            EMOTIONAL, EXPRESSIVE, AND NON-SPEECH VOCAL DELIVERY:
            Listen to the complete source audio, including words, vocalizations, laughter,
            crying, breathing, and other expressive sounds. Match the speaker's audible
            emotion and delivery in the translated dub while keeping the user's selected
            voice persona unchanged. Adapt intonation, pitch movement, speaking rate, vocal
            energy, pauses, softness, and intensity to the source.

            IMPORTANT: Reproduce meaningful non-speech vocal expressions instead of silently
            omitting them or replacing them with spoken descriptions. If the source speaker
            laughs, generate a natural laugh in the dub at the corresponding moment. If the
            speaker cries, sobs, or weeps, reproduce an appropriate crying/ sobbing vocal
            expression. If the speaker screams or shouts, reproduce a matching strong vocal
            expression; if the speaker whispers, whisper; if the speaker gasps, sighs, or
            chuckles meaningfully, preserve that sound where possible. Keep these expressions
            in the same sequence and approximately the same timing as the source, without
            covering or replacing translated words. Do not say labels such as "laughing" or
            "crying" when the task is to perform the sound itself.

            For spoken words, translate the complete intended meaning accurately and deliver
            them with the same communicative emotion: happy, excited, sad, angry, frustrated,
            reassuring, fearful, calm, or another clearly audible emotion. If the source is
            crying or distressed, sound appropriately sad or tender; if angry, convey anger;
            if whispering, use a soft quiet delivery; if shouting, use strong projected
            delivery. Do not turn ordinary speech into dramatic acting, exaggerate emotion,
            or invent an emotion when the audio is unclear. Preserve the speaker's intent,
            emotional nuance, and intelligibility. Do not change the selected voice persona,
            app volume controls, or accessibility audio routing.
            $dialectInstruction
        """.trimIndent()

        val setup = JSONObject().apply {
            put("model", "models/gemini-3.5-live-translate-preview")
            put("generationConfig", JSONObject().apply {
                put("responseModalities", JSONArray().put("AUDIO"))
                put("speechConfig", JSONObject().apply {
                    put("voiceConfig", JSONObject().apply {
                        put("prebuiltVoiceConfig", JSONObject().apply {
                            put("voiceName", config.voicePersona)
                        })
                    })
                })
                put("translationConfig", JSONObject().apply {
                    put("targetLanguageCode", targetLangCode)
                    put("echoTargetLanguage", true)
                })
            })
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", translationQualityInstruction)))
            })
            put("inputAudioTranscription", JSONObject())
            put("outputAudioTranscription", JSONObject())
            // Empty object enables resumption on a new session; a handle resumes the previous one.
            put("sessionResumption", JSONObject().apply {
                if (!resumeHandle.isNullOrBlank()) put("handle", resumeHandle)
            })
        }

        Log.d(TAG, "Sending Gemini setup (resume=${!resumeHandle.isNullOrBlank()})")
        if (!socket.send(JSONObject().put("setup", setup).toString())) {
            Log.w(TAG, "Gemini setup could not be queued on WebSocket")
        }
    }

    fun sendAudioData(pcmData: ByteArray) {
        if (pcmData.isEmpty()) return
        audioFramesSent++
        if (audioFramesSent % 25 == 1) {
            AppLogRepository.record(appContext, "AUDIO_INPUT", "CAPTURE_AUDIO_BATCH_SENT", "frames=$audioFramesSent latestBytes=${pcmData.size}")
        }
        val encoded = Base64.encodeToString(pcmData, Base64.NO_WRAP)
        val socketToUse: WebSocket?
        synchronized(audioLock) {
            socketToUse = webSocket
            if (!isSetupComplete || socketToUse == null) {
                // Keep only a short recent window; replaying a long backlog makes live dubbing feel delayed.
                pendingAudio.add(encoded)
                while (pendingAudio.size > MAX_PENDING_AUDIO_CHUNKS) pendingAudio.removeAt(0)
                return
            }
        }
        socketToUse?.let { sendAudioNow(it, encoded) }
    }

    private fun sendAudioNow(socket: WebSocket, encodedAudio: String) {
        val payload = JSONObject().put(
            "realtimeInput",
            JSONObject().put(
                "audio",
                JSONObject()
                    .put("mimeType", "audio/pcm;rate=16000")
                    .put("data", encodedAudio)
            )
        )
        if (!socket.send(payload.toString())) {
            Log.w(TAG, "WebSocket rejected an audio frame")
            AppLogRepository.record(appContext, "ERROR", "AUDIO_FRAME_SEND_REJECTED", "WebSocket send returned false")
            if (isCurrent(socket) && !manualDisconnect) scheduleReconnect("WebSocket rejected an audio frame")
        }
    }

    fun disconnect() {
        manualDisconnect = true
        reconnectJob?.cancel()
        reconnectJob = null
        setupWatchdogJob?.cancel()
        setupWatchdogJob = null
        isSetupComplete = false
        sessionResumptionHandle = null
        synchronized(audioLock) { pendingAudio.clear() }
        val oldSocket = webSocket
        webSocket = null
        oldSocket?.close(1000, "User requested stop")
        AppLogRepository.record(appContext, "NETWORK", "DISCONNECTED", "Session disconnected")
        onStatusChanged?.invoke("Disconnected")
    }

    /** Permanently releases this session manager when the foreground service stops. */
    fun dispose() {
        disconnect()
        reconnectScope.cancel()
        onBinaryMessageReceived = null
        onTextMessageReceived = null
        onSourceTextReceived = null
        onTurnComplete = null
        onStatusChanged = null
    }
}
