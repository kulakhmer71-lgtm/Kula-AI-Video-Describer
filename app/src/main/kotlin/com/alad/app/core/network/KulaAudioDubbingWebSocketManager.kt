package com.kula.audiodubbing.core.network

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

/**
 * Owns one Gemini Live connection and recovers it when the server or network closes it.
 * The latest session-resumption handle is retained and used for automatic reconnection.
 */
class KulaAudioDubbingWebSocketManager(private val client: OkHttpClient) {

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
        private const val MAX_PENDING_AUDIO_CHUNKS = 25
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
    private var retryAttempt = 0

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
        reconnectJob?.cancel()
        reconnectJob = null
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
                // If a resume handle is rejected, retry with a clean session.
                if (code == 1007) sessionResumptionHandle = null
                webSocket = null
                isSetupComplete = false
                if (!manualDisconnect) scheduleReconnect("server closed: $code $reason")
            }

            override fun onFailure(socket: WebSocket, t: Throwable, response: Response?) {
                if (!isCurrent(socket)) return
                Log.e(TAG, "WebSocket failure", t)
                webSocket = null
                isSetupComplete = false
                val httpCode = response?.code ?: -1
                if (httpCode in 400..499) {
                    // Invalid credentials, unsupported model, and quota/client errors will not
                    // recover by retrying the same request. Wait for the user to correct settings.
                    manualDisconnect = true
                    onStatusChanged?.invoke("Gemini API request rejected (HTTP $httpCode). Check API key, model access, and quota.")
                } else if (!manualDisconnect) {
                    scheduleReconnect("network failure: ${t.message}")
                }
            }
        })
        webSocket = newSocket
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
                Log.d(TAG, "Gemini setup complete; audio streaming is ready")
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
                    onTextMessageReceived?.invoke(it)
                }

                val inputTranscription = serverContent.optJSONObject("inputTranscription")
                    ?: serverContent.optJSONObject("input_transcription")
                inputTranscription?.optString("text", "")?.takeIf { it.isNotBlank() }?.let {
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
                            onBinaryMessageReceived?.invoke(Base64.decode(base64Data, Base64.DEFAULT))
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
                Log.e(TAG, "Gemini API error: $message")
                onStatusChanged?.invoke("Error: $message")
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
        onStatusChanged?.invoke("Reconnecting...")
        reconnectJob = reconnectScope.launch {
            delay(delayMs)
            if (manualDisconnect) return@launch
            val oldSocket = webSocket
            webSocket = null
            isSetupComplete = false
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
            You are a precise, low-latency live speech translator and voice dubber.
            $sourceLanguageInstruction
            Translate all audible speech into the requested target language: $targetLangCode.
            Preserve the speaker's exact meaning and intent. Do not summarize, paraphrase freely,
            omit words, invent details, or add explanations. Keep names, places, numbers, dates,
            amounts, negation, questions, and important technical terms accurate.
            Use natural, grammatically correct spoken language and the correct writing system
            for the target language. Keep each phrase faithful to the source and avoid mixing
            unrelated languages. If a short phrase is unclear, use the most likely meaning from
            the immediate context without fabricating content. Start translating as soon as a
            coherent phrase is available; do not wait for the speaker to finish a long passage.
            Speak clearly at a natural pace. $dialectInstruction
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
        val encoded = Base64.encodeToString(pcmData, Base64.NO_WRAP)
        val socketToUse: WebSocket?
        synchronized(audioLock) {
            socketToUse = webSocket
            if (!isSetupComplete || socketToUse == null) {
                // Retain at most about one second of recent playback while Live reconnects.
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
        }
    }

    fun disconnect() {
        manualDisconnect = true
        reconnectJob?.cancel()
        reconnectJob = null
        isSetupComplete = false
        sessionResumptionHandle = null
        synchronized(audioLock) { pendingAudio.clear() }
        val oldSocket = webSocket
        webSocket = null
        oldSocket?.close(1000, "User requested stop")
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
