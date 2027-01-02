package com.kula.audiodubbing.core.service

import android.app.Notification
import com.kula.audiodubbing.R
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import com.kula.audiodubbing.core.audio.AudioCaptureManager
import com.kula.audiodubbing.core.audio.AudioPlayerManager
import com.kula.audiodubbing.core.audio.AudioUtils
import com.kula.audiodubbing.core.network.KulaAudioDubbingWebSocketManager
import com.kula.audiodubbing.core.logging.AppLogRepository
import com.kula.audiodubbing.data.repository.DubbingSessionRepository
import com.kula.audiodubbing.data.repository.UserPreferencesRepository
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancel
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AudioDubbingForegroundService : Service() {

    companion object {
        private const val CHANNEL_ID = "kula_audio_dubbing_channel"
        private const val NOTIFICATION_ID = 101

        const val ACTION_START = "ACTION_START"
        const val ACTION_STOP = "ACTION_STOP"
        const val EXTRA_RESULT_CODE = "EXTRA_RESULT_CODE"
        const val EXTRA_RESULT_DATA = "EXTRA_RESULT_DATA"
        private const val TAG = "KulaAudioDubbingService"

        // Delegated to DubbingSessionRepository for backward compatibility
        val isRunning: StateFlow<Boolean> get() = DubbingSessionRepository.isDubbingRunning
        val audioAmplitude: StateFlow<Float> get() = DubbingSessionRepository.audioAmplitude
    }

    private val coroutineExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e(TAG, "Unhandled exception in serviceScope", throwable)
    }

    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob() + coroutineExceptionHandler)

    private var mediaProjection: MediaProjection? = null
    private var audioCaptureManager: AudioCaptureManager? = null
    @Volatile private var audioPlayerManager: AudioPlayerManager? = null
    private var webSocketManager: KulaAudioDubbingWebSocketManager? = null
    private var activeOkHttpClient: OkHttpClient? = null
    private var settingsObservationJob: Job? = null
    private val captureMonitorHandler = Handler(Looper.getMainLooper())
    @Volatile private var hasReceivedAudio = false
    @Volatile private var activeDubbingMode = UserPreferencesRepository.MODE_HYBRID
    @Volatile private var capturedAudioFrames = 0
    @Volatile private var playedTranslatedAudioFrames = 0
    private val noAudioRunnable = Runnable {
        if (DubbingSessionRepository.isDubbingRunning.value) {
            DubbingSessionRepository.setConnectionStatus(getString(R.string.capture_no_audio))
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        AppLogRepository.record(applicationContext, "SERVICE", "SERVICE_COMMAND", "action=$action")

        when (action) {
            ACTION_START -> {
                val notification = createNotification()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                    } else {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                    }
                    startForeground(NOTIFICATION_ID, notification, serviceType)
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }

                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
                val data = intent.getParcelableExtra<Intent>(EXTRA_RESULT_DATA)

                if (resultCode != 0 && data != null) {
                    startDubbing(resultCode, data)
                }
            }
            ACTION_STOP -> {
                stopDubbing()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }

        return START_NOT_STICKY
    }

    private fun startDubbing(resultCode: Int, data: Intent) {
        if (DubbingSessionRepository.isDubbingRunning.value) {
            Log.w(TAG, "Ignoring duplicate start request; a dubbing session is already active")
            return
        }
        DubbingSessionRepository.setDubbingRunning(true)
        AppLogRepository.record(applicationContext, "SERVICE", "DUBBING_START", "Foreground dubbing session starting")
        capturedAudioFrames = 0
        playedTranslatedAudioFrames = 0
        DubbingSessionRepository.setConnectionStatus("Initializing...")
        DubbingSessionRepository.clearSubtitle()

        val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = projectionManager.getMediaProjection(resultCode, data)
        if (projection == null) {
            Log.e(TAG, "Failed to get MediaProjection! ResultCode: $resultCode")
            DubbingSessionRepository.setConnectionStatus("Capture Denied")
            DubbingSessionRepository.setDubbingRunning(false)
            return
        }

        // CRITICAL FOR ANDROID 14 (API 34): Register MediaProjection.Callback before starting capture
        val projectionCallback = object : MediaProjection.Callback() {
            override fun onStop() {
                Log.d(TAG, "MediaProjection stopped by system")
                serviceScope.launch(Dispatchers.Main) {
                    try {
                        stopDubbing()
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    } catch (e: Exception) {
                        Log.e(TAG, "Error stopping dubbing from projection callback", e)
                    }
                }
            }
        }
        projection.registerCallback(projectionCallback, Handler(Looper.getMainLooper()))
        mediaProjection = projection

        serviceScope.launch {
            try {
                val repository = UserPreferencesRepository(applicationContext)
                repository.migrateApiKeyToEncryptedStorage()

                val apiKey = repository.apiKeyFlow.first()
                if (apiKey.isBlank()) throw IllegalStateException("Gemini API Key is missing. Add it in Settings.")
                val targetLang = repository.targetLangFlow.first()
                val targetDialect = repository.targetDialectFlow.first()
                val volumeRatio = repository.volumeRatioFlow.first()
                val isDubbingMuted = repository.isDubbingMutedFlow.first()
                val originalVolume = repository.originalVolumeFlow.first()
                val isOriginalMuted = repository.isOriginalMutedFlow.first()
                val voicePersona = repository.voicePersonaFlow.first()
                val dubbingMode = repository.dubbingModeFlow.first()
                val showDualSubtitles = repository.showDualSubtitlesFlow.first()

                // Sync repository values into the active session
                DubbingSessionRepository.setDubbingVolume(volumeRatio)
                DubbingSessionRepository.setDubbingMuted(isDubbingMuted)
                DubbingSessionRepository.setOriginalVolumeRatio(originalVolume)
                DubbingSessionRepository.setOriginalMuted(isOriginalMuted)
                DubbingSessionRepository.setShowDualSubtitles(showDualSubtitles)

                val sessionClient = OkHttpClient.Builder()
                    .connectTimeout(20, TimeUnit.SECONDS)
                    .pingInterval(20, TimeUnit.SECONDS)
                    .retryOnConnectionFailure(true)
                    .build()
                activeOkHttpClient = sessionClient
                webSocketManager = KulaAudioDubbingWebSocketManager(sessionClient, applicationContext)

                configureAudioPlayer(dubbingMode, voicePersona, volumeRatio, isDubbingMuted, originalVolume, isOriginalMuted)

                webSocketManager?.onStatusChanged = { status ->
                    AppLogRepository.record(applicationContext, "NETWORK", "CONNECTION_STATUS", status)
                    DubbingSessionRepository.setConnectionStatus(status)
                }

                webSocketManager?.onTextMessageReceived = { textDelta ->
                    DubbingSessionRepository.appendSubtitleText(textDelta)
                }

                webSocketManager?.onSourceTextReceived = { sourceChunk ->
                    DubbingSessionRepository.appendSourceSubtitleText(sourceChunk)
                }

                webSocketManager?.onTurnComplete = {
                    AppLogRepository.record(applicationContext, "TRANSLATION", "TURN_COMPLETE", "Translation response turn completed")
                    DubbingSessionRepository.onTurnComplete()
                }

                webSocketManager?.onBinaryMessageReceived = { audioChunk ->
                    if (activeDubbingMode != UserPreferencesRepository.MODE_SUBTITLE_ONLY) {
                        playedTranslatedAudioFrames++
                        if (playedTranslatedAudioFrames % 10 == 1) {
                            AppLogRepository.record(applicationContext, "AUDIO_OUTPUT", "TRANSLATED_AUDIO_QUEUED_FOR_PLAYBACK", "frames=$playedTranslatedAudioFrames latestBytes=${audioChunk.size}")
                        }
                        audioPlayerManager?.playAudioData(audioChunk)
                    }
                }

                webSocketManager?.connect(
                    apiKey = apiKey,
                    sourceLang = "",
                    targetLang = targetLang,
                    voicePersona = voicePersona,
                    dubbingMode = dubbingMode,
                    targetDialect = targetDialect
                )

                // Dynamic observation for audio controls and settings
                settingsObservationJob?.cancel()
                settingsObservationJob = serviceScope.launch {
                    // 1. Reactive dubbing volume updates
                    launch {
                        kotlinx.coroutines.flow.combine(
                            DubbingSessionRepository.dubbingVolume,
                            DubbingSessionRepository.isDubbingMuted
                        ) { vol, muted -> Pair(vol, muted) }.collect { (vol, muted) ->
                            audioPlayerManager?.setDubbingAudio(vol, muted)
                        }
                    }

                    // 2. Reactive original media volume & ducking updates
                    launch {
                        kotlinx.coroutines.flow.combine(
                            DubbingSessionRepository.originalVolumeRatio,
                            DubbingSessionRepository.isOriginalMuted
                        ) { ratio, muted -> Pair(ratio, muted) }.collect { (ratio, muted) ->
                            audioPlayerManager?.setOriginalMediaAudio(ratio, muted)
                        }
                    }

                    // 3. Apply audio mode changes immediately, creating or releasing the player as needed.
                    launch {
                        repository.dubbingModeFlow.collect { newMode ->
                            configureAudioPlayer(
                                newMode,
                                repository.voicePersonaFlow.first(),
                                DubbingSessionRepository.dubbingVolume.value,
                                DubbingSessionRepository.isDubbingMuted.value,
                                DubbingSessionRepository.originalVolumeRatio.value,
                                DubbingSessionRepository.isOriginalMuted.value
                            )
                        }
                    }

                    // 4. Voice, language, dialect, and API-key changes update the actual Gemini session.
                    launch {
                        var activeKey = apiKey
                        var activeLang = targetLang
                        var activeDialect = targetDialect
                        var activeVoice = voicePersona
                        kotlinx.coroutines.flow.combine(
                            repository.apiKeyFlow,
                            repository.targetLangFlow,
                            repository.targetDialectFlow,
                            repository.voicePersonaFlow
                        ) { key, lang, dialect, voice -> listOf(key, lang, dialect, voice) }
                            .collect { values ->
                                val newKey = values[0]
                                val newLang = values[1]
                                val newDialect = values[2]
                                val newVoice = values[3]
                                audioPlayerManager?.setVoicePersona(newVoice)
                                if (newKey != activeKey || newLang != activeLang ||
                                    newDialect != activeDialect || newVoice != activeVoice) {
                                    activeKey = newKey
                                    activeLang = newLang
                                    activeDialect = newDialect
                                    activeVoice = newVoice
                                    if (newKey.isBlank()) {
                                        webSocketManager?.disconnect()
                                        DubbingSessionRepository.setConnectionStatus("Gemini API Key is missing. Add it in Settings.")
                                    } else {
                                        webSocketManager?.disconnect()
                                        webSocketManager?.connect(
                                            apiKey = newKey,
                                            sourceLang = "",
                                            targetLang = newLang,
                                            voicePersona = newVoice,
                                            dubbingMode = activeDubbingMode,
                                            targetDialect = newDialect
                                        )
                                    }
                                }
                            }
                    }
                }

                audioCaptureManager = AudioCaptureManager()
                val appUid = applicationInfo.uid
                hasReceivedAudio = false
                DubbingSessionRepository.setConnectionStatus(getString(R.string.capture_waiting_audio))
                AppLogRepository.record(applicationContext, "AUDIO_INPUT", "WAITING_FOR_SOURCE_AUDIO", "Playback capture initialized")

                val projectionForCapture = mediaProjection
                    ?: throw IllegalStateException("Android playback capture permission is no longer active")
                val captureStarted = audioCaptureManager?.startCapture(
                    projectionForCapture,
                    appUid,
                    onAudioData = { pcmData ->
                        capturedAudioFrames++
                        if (capturedAudioFrames % 25 == 1) {
                            AppLogRepository.record(applicationContext, "AUDIO_INPUT", "SOURCE_AUDIO_CAPTURED", "frames=$capturedAudioFrames latestBytes=${pcmData.size}")
                        }
                        captureMonitorHandler.removeCallbacks(noAudioRunnable)
                        val receivingStatus = getString(R.string.capture_receiving_audio)
                        val noAudioStatus = getString(R.string.capture_no_audio)
                        if (!hasReceivedAudio || DubbingSessionRepository.connectionStatus.value == noAudioStatus) {
                            hasReceivedAudio = true
                            captureMonitorHandler.post {
                                if (DubbingSessionRepository.isDubbingRunning.value) {
                                    DubbingSessionRepository.setConnectionStatus(receivingStatus)
                                }
                            }
                        }
                        captureMonitorHandler.postDelayed(noAudioRunnable, 8000L)

                        webSocketManager?.sendAudioData(pcmData)
                        val currentAmp = DubbingSessionRepository.audioAmplitude.value
                        val newAmp = AudioUtils.processPcmAmplitude(pcmData, currentAmp)
                        DubbingSessionRepository.setAudioAmplitude(newAmp)
                    },
                    onCaptureError = { reason ->
                        Log.e(TAG, "Playback capture stopped: $reason")
                        AppLogRepository.record(applicationContext, "ERROR", "PLAYBACK_CAPTURE_ERROR", reason)
                        captureMonitorHandler.post {
                            if (DubbingSessionRepository.isDubbingRunning.value) {
                                stopDubbing()
                                DubbingSessionRepository.setConnectionStatus(getString(R.string.capture_error))
                                stopForeground(STOP_FOREGROUND_REMOVE)
                                stopSelf()
                            }
                        }
                    }
                ) ?: false

                if (!captureStarted) {
                    throw IllegalStateException(getString(R.string.capture_error))
                }
                captureMonitorHandler.postDelayed(noAudioRunnable, 8000L)
            } catch (e: Exception) {
                Log.e(TAG, "Error during dubbing session startup", e)
                AppLogRepository.record(applicationContext, "ERROR", "DUBBING_START_ERROR", "${e.javaClass.simpleName}: ${e.message}")
                // Do not leave a failed initialization marked as an active session.
                stopDubbing()
                DubbingSessionRepository.setConnectionStatus("Error: ${e.message}")
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    @Synchronized
    private fun configureAudioPlayer(
        mode: String,
        voice: String,
        dubbingVolume: Float,
        dubbingMuted: Boolean,
        originalVolume: Float,
        originalMuted: Boolean
    ) {
        activeDubbingMode = mode
        if (mode == UserPreferencesRepository.MODE_SUBTITLE_ONLY) {
            audioPlayerManager?.stop()
            audioPlayerManager = null
            return
        }
        if (audioPlayerManager == null) {
            audioPlayerManager = AudioPlayerManager(applicationContext).also { it.start() }
        }
        audioPlayerManager?.setVoicePersona(voice)
        audioPlayerManager?.setDubbingAudio(dubbingVolume, dubbingMuted)
        audioPlayerManager?.setOriginalMediaAudio(originalVolume, originalMuted)
    }

    private fun stopDubbing() {
        AppLogRepository.record(applicationContext, "SERVICE", "DUBBING_STOP", "CapturedFrames=$capturedAudioFrames playedFrames=$playedTranslatedAudioFrames")
        captureMonitorHandler.removeCallbacks(noAudioRunnable)
        hasReceivedAudio = false
        DubbingSessionRepository.resetSession()

        audioCaptureManager?.stopCapture()
        audioCaptureManager = null

        audioPlayerManager?.stop()
        audioPlayerManager = null

        webSocketManager?.dispose()
        webSocketManager = null

        activeOkHttpClient?.let { client ->
            try {
                client.dispatcher.cancelAll()
                client.connectionPool.evictAll()
                client.dispatcher.executorService.shutdown()
            } catch (e: Exception) {
                Log.w(TAG, "Error releasing network client", e)
            }
        }
        activeOkHttpClient = null

        settingsObservationJob?.cancel()
        settingsObservationJob = null

        mediaProjection?.stop()
        mediaProjection = null
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    override fun onDestroy() {
        captureMonitorHandler.removeCallbacks(noAudioRunnable)
        if (DubbingSessionRepository.isDubbingRunning.value || mediaProjection != null || audioCaptureManager != null || audioPlayerManager != null || webSocketManager != null) {
            stopDubbing()
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = getString(R.string.notification_channel_name)
            val descriptionText = getString(R.string.notification_channel_description)
            val importance = NotificationManager.IMPORTANCE_LOW
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
            }
            val notificationManager: NotificationManager =
                getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun createNotification(): Notification {
        val intent = Intent(this, com.kula.audiodubbing.MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = android.app.PendingIntent.getActivity(
            this, 0, intent, android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = Intent(this, AudioDubbingForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = android.app.PendingIntent.getService(
            this, 1, stopIntent, android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name_full))
            .setContentText(getString(R.string.notification_dubbing_active))
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, getString(R.string.notification_disconnect), stopPendingIntent)
            .setOngoing(true)
            .build()
        }
}
