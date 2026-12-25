package com.kula.aivideodescriber

import android.app.Activity
import android.content.Intent
import android.content.Context
import android.net.Uri
import android.os.Build
import android.media.MediaMetadataRetriever
import android.os.Bundle
import android.content.res.Configuration
import android.view.Gravity
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.VideoView
import android.widget.Switch
import android.speech.tts.TextToSpeech
import com.kula.aivideodescriber.model.VideoFrameSamplingPlan
import com.kula.aivideodescriber.model.VideoTimeline
import com.kula.aivideodescriber.audio.AndroidPcmAudioDecoder
import com.kula.aivideodescriber.audio.AudioDecodeLimits
import com.kula.aivideodescriber.audio.PcmAudioNormalizer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var statusView: TextView
    private lateinit var videoPreview: VideoView
    private lateinit var playVideoButton: Button
    private lateinit var pauseVideoButton: Button
    private lateinit var offlineScanButton: Button
    private var offlineOcrButton: Button? = null
    private lateinit var offlineOcrCancelButton: Button
    @Volatile private var offlineOcrCancelled = false
    private var offlineOcrReady = false
    private var offlineOcrStatusView: TextView? = null
    private var offlineOcrDiagnosticsButton: Button? = null
    private lateinit var asrModelStatus: TextView
    private lateinit var asrDownloadButton: Button
    private lateinit var asrRunButton: Button
    private lateinit var asrCancelButton: Button
    @Volatile private var offlineAsrCancelled = false
    private var offlineAsrReady = false
    private lateinit var translationModelStatus: TextView
    private lateinit var translationDownloadButton: Button
    private lateinit var offlineTranslateButton: Button
    private lateinit var offlineTranslationCancelButton: Button
    private var offlineTranslationReady = false
    private var lastOfflineAsrSegments: List<OfflineKarnaAsrEngine.Segment> = emptyList()
    @Volatile private var offlineTranslationCancelled = false
    private lateinit var visionModelStatus: TextView
    private lateinit var visionDownloadButton: Button
    private lateinit var visionCancelButton: Button
    private lateinit var visionDeleteButton: Button
    private lateinit var visionAnalyzeButton: Button
    private lateinit var visionAnalysisCancelButton: Button
    @Volatile private var visionDownloadCancelled = false
    @Volatile private var visionAnalysisCancelled = false
    private lateinit var poseModelStatus: TextView
    private lateinit var poseDownloadButton: Button
    private lateinit var poseDownloadCancelButton: Button
    private lateinit var poseDeleteButton: Button
    private lateinit var poseAnalyzeButton: Button
    private lateinit var poseAnalysisCancelButton: Button
    @Volatile private var poseDownloadCancelled = false
    @Volatile private var poseAnalysisCancelled = false
    private var selectedVideoUri: Uri? = null
    private lateinit var backendUrlInput: EditText
    private lateinit var backendTokenInput: EditText
    private lateinit var cloudJobConsent: CheckBox
    private lateinit var transcribeButton: Button
    private lateinit var translateTranscriptButton: Button
    private lateinit var translationConsent: CheckBox
    private lateinit var transcriptView: TextView
    private var lastTranscriptResponse: String? = null
    private lateinit var speakTranscriptButton: Button
    private lateinit var stopSpeechButton: Button
    private var systemTts: TextToSpeech? = null
    private var systemTtsReady = false

    companion object {
        private const val REQUEST_VIDEO = 1001
        private const val STATE_SELECTED_VIDEO_URI = "selected_video_uri"
        private const val PREFS_NAME = "video_describer_settings"
        private const val PREF_ADULT_SCENE_DESCRIPTIONS = "describe_adult_scenes"
        private const val PREF_DIRECT_DESCRIPTIONS = "direct_descriptions_enabled"
        private const val PREF_EXPLICIT_WORDING = "explicit_wording_enabled"
        private const val PREF_CLOUD_PROCESSING_ALLOWED = "cloud_processing_allowed"
        private const val PREF_APP_LANGUAGE = "app_language"
        private const val CLOUD_CONSENT_NOTICE_VERSION = "2026-12-24"
        private const val CLOUD_SAMPLE_RATE_HZ = 16_000
        private const val MAX_CLOUD_AUDIO_DURATION_MS = 60_000L
        private const val MAX_CLOUD_COMPRESSED_BYTES = 64L * 1024 * 1024
        private const val MAX_CLOUD_PCM_BYTES = 4L * 1024 * 1024
        private const val MAX_OFFLINE_ASR_DURATION_MS = 300_000L
        private const val MAX_OFFLINE_ASR_COMPRESSED_BYTES = 256L * 1024 * 1024
        private const val MAX_OFFLINE_ASR_PCM_BYTES = 16L * 1024 * 1024
    }

    private fun preferredLanguage(context: Context): String {
        val saved = context.getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .getString(PREF_APP_LANGUAGE, null)
        if (saved == "km" || saved == "en") return saved
        return if (Locale.getDefault().language == "km") "km" else "en"
    }

    override fun attachBaseContext(newBase: Context) {
        val language = preferredLanguage(newBase)
        val locale = if (language == "km") Locale.forLanguageTag("km-KH") else Locale.ENGLISH
        val configuration = Configuration(newBase.resources.configuration)
        configuration.setLocale(locale)
        super.attachBaseContext(newBase.createConfigurationContext(configuration))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.TOP
            setPadding(32, 40, 32, 32)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        }

        val heading = TextView(this).apply {
            text = getString(R.string.welcome_title)
            textSize = 26f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                isAccessibilityHeading = true
            }
        }

        val languageButton = Button(this).apply {
            text = getString(R.string.language_toggle)
            contentDescription = getString(R.string.language_toggle)
            setOnClickListener {
                val preferences = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                val current = preferredLanguage(this@MainActivity)
                preferences.edit().putString(PREF_APP_LANGUAGE, if (current == "km") "en" else "km").apply()
                recreate()
            }
        }

        val description = TextView(this).apply {
            text = getString(R.string.welcome_message)
            textSize = 18f
            setPadding(0, 24, 0, 28)
        }

        val selectButton = Button(this).apply {
            text = getString(R.string.select_video)
            contentDescription = getString(R.string.select_video)
            setOnClickListener { openVideoPicker() }
        }

        videoPreview = VideoView(this).apply {
            contentDescription = getString(R.string.video_preview_accessibility)
            visibility = View.GONE
            setOnPreparedListener {
                updateStatus(getString(R.string.status_preview_ready))
            }
            setOnCompletionListener {
                updateStatus(getString(R.string.status_playback_complete))
            }
            setOnErrorListener { _, _, _ ->
                updateStatus(getString(R.string.status_preview_error))
                true
            }
        }

        playVideoButton = Button(this).apply {
            text = getString(R.string.play_video)
            contentDescription = getString(R.string.play_video_accessibility)
            isEnabled = false
            setOnClickListener {
                if (selectedVideoUri != null) {
                    runCatching { videoPreview.start() }
                        .onFailure { updateStatus(getString(R.string.status_preview_error)) }
                }
            }
        }

        pauseVideoButton = Button(this).apply {
            text = getString(R.string.pause_video)
            contentDescription = getString(R.string.pause_video_accessibility)
            isEnabled = false
            setOnClickListener {
                if (videoPreview.isPlaying) videoPreview.pause()
            }
        }

        offlineScanButton = Button(this).apply {
            text = getString(R.string.offline_scan_button)
            contentDescription = getString(R.string.offline_scan_accessibility)
            isEnabled = false
            setOnClickListener { runOfflineMediaScan() }
        }

        val ocrHeading = TextView(this).apply {
            text = getString(R.string.offline_ocr_heading)
            textSize = 20f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) isAccessibilityHeading = true
            setPadding(0, 24, 0, 8)
        }

        val ocrHelp = TextView(this).apply {
            text = getString(R.string.offline_ocr_help)
            textSize = 14f
        }

        val ocrModelStatus = TextView(this).apply {
            text = getString(R.string.offline_ocr_not_downloaded)
            textSize = 16f
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            setPadding(0, 8, 0, 8)
        }
        offlineOcrStatusView = ocrModelStatus

        val ocrLoadTestButton = Button(this).apply {
            text = getString(R.string.offline_ocr_test_button)
            contentDescription = getString(R.string.offline_ocr_test_accessibility)
            isEnabled = false
            setOnClickListener {
                isEnabled = false
                ocrModelStatus.text = getString(R.string.offline_ocr_testing_models)
                Thread {
                    val result = runCatching {
                        OfflineOcrModelDiagnostics.inspect(this@MainActivity)
                    }
                    runOnUiThread {
                        result.onSuccess { report ->
                            ocrModelStatus.text = getString(R.string.offline_ocr_models_load_success) +
                                "\n" + report
                            updateStatus(getString(R.string.offline_ocr_models_load_success))
                        }.onFailure { error ->
                            ocrModelStatus.text = getString(
                                R.string.offline_ocr_models_load_failed_detail,
                                error.message ?: error.javaClass.simpleName
                            )
                            updateStatus(getString(R.string.offline_ocr_models_load_failed))
                        }
                        isEnabled = true
                    }
                }.start()
            }
        }

        offlineOcrDiagnosticsButton = ocrLoadTestButton

        val ocrRunButton = Button(this).apply {
            text = getString(R.string.offline_ocr_run_button)
            contentDescription = getString(R.string.offline_ocr_run_accessibility)
            isEnabled = false
            setOnClickListener {
                val uri = selectedVideoUri ?: run {
                    updateStatus(getString(R.string.backend_no_video))
                    return@setOnClickListener
                }
                offlineOcrCancelled = false
                isEnabled = false
                offlineOcrCancelButton.isEnabled = true
                ocrModelStatus.text = getString(R.string.offline_ocr_running)
                Thread {
                    val result = runCatching {
                        val retriever = MediaMetadataRetriever()
                        try {
                            retriever.setDataSource(this@MainActivity, uri)
                            val durationMs = retriever.extractMetadata(
                                MediaMetadataRetriever.METADATA_KEY_DURATION
                            )?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                            val sampleCount = if (durationMs <= 0L) 1 else 8
                            val timestampsMs = (0 until sampleCount).map { index ->
                                if (sampleCount == 1) 0L
                                else (durationMs * index / (sampleCount - 1)).coerceIn(0L, durationMs)
                            }.distinct()
                            OfflineKhmerOcrEngine(this@MainActivity).use { engine ->
                                val seen = linkedSetOf<String>()
                                val observations = mutableListOf<String>()
                                timestampsMs.forEach { timestampMs ->
                                    if (offlineOcrCancelled) throw java.util.concurrent.CancellationException("OCR cancelled by user.")
                                    val frame = retriever.getFrameAtTime(
                                        timestampMs * 1_000L,
                                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                                    ) ?: return@forEach
                                    try {
                                        engine.recognize(frame, maxLines = 20).forEach { line ->
                                            val normalized = line.text.trim().replace(Regex("\\s+"), " ")
                                            if (normalized.isNotEmpty() && seen.add(normalized.lowercase(Locale.ROOT))) {
                                                val seconds = timestampMs / 1_000L
                                                observations += String.format(
                                                    Locale.ROOT,
                                                    "[%02d:%02d] %s (%d%%)",
                                                    seconds / 60L,
                                                    seconds % 60L,
                                                    normalized,
                                                    (line.confidence * 100).toInt()
                                                )
                                            }
                                        }
                                    } finally {
                                        frame.recycle()
                                    }
                                }
                                observations.ifEmpty { listOf(getString(R.string.offline_ocr_no_text)) }
                                    .joinToString("\n")
                            }
                        } finally {
                            retriever.release()
                        }
                    }
                    runOnUiThread {
                        result.onSuccess { recognized ->
                            ocrModelStatus.text = getString(R.string.offline_ocr_result, recognized)
                            updateStatus(getString(R.string.offline_ocr_complete))
                        }.onFailure { error ->
                            val cancelled = error is java.util.concurrent.CancellationException
                            ocrModelStatus.text = getString(
                                if (cancelled) R.string.offline_ocr_cancelled
                                else R.string.offline_ocr_run_failed_detail,
                                error.message ?: error.javaClass.simpleName
                            )
                            updateStatus(
                                getString(if (cancelled) R.string.offline_ocr_cancelled else R.string.offline_ocr_run_failed)
                            )
                        }
                        isEnabled = offlineOcrReady && selectedVideoUri != null
                        offlineOcrCancelButton.isEnabled = false
                    }
                }.start()
            }
        }
        offlineOcrButton = ocrRunButton

        offlineOcrCancelButton = Button(this).apply {
            text = getString(R.string.offline_ocr_cancel_button)
            contentDescription = getString(R.string.offline_ocr_cancel_accessibility)
            isEnabled = false
            setOnClickListener {
                offlineOcrCancelled = true
                isEnabled = false
                ocrModelStatus.text = getString(R.string.offline_ocr_cancelling)
                updateStatus(getString(R.string.offline_ocr_cancelling))
            }
        }

        val ocrDownloadButton = Button(this).apply {
            text = getString(R.string.offline_ocr_download_button)
            contentDescription = getString(R.string.offline_ocr_download_accessibility)
            setOnClickListener {
                isEnabled = false
                ocrModelStatus.text = getString(R.string.offline_ocr_downloading)
                Thread {
                    val result = runCatching {
                        val lastPercentByFile = mutableMapOf<String, Int>()
                        OfflineOcrModelStore.download(this@MainActivity) { fileName, downloaded, total ->
                            val fileIndex = OfflineOcrModelStore.requiredFiles.indexOfFirst {
                                it.fileName == fileName
                            } + 1
                            val percent = if (total > 0L) {
                                ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                            } else -1
                            val previousPercent = lastPercentByFile[fileName] ?: -5
                            if (percent < 0 || percent == 100 || percent >= previousPercent + 5) {
                                lastPercentByFile[fileName] = percent
                                runOnUiThread {
                                    ocrModelStatus.text = if (percent >= 0) {
                                        getString(R.string.offline_ocr_progress, fileIndex, percent)
                                    } else {
                                        getString(R.string.offline_ocr_progress_unknown, fileIndex)
                                    }
                                }
                            }
                        }
                        check(OfflineOcrModelStore.isInstalled(this@MainActivity)) {
                            getString(R.string.offline_ocr_verification_failed)
                        }
                    }
                    runOnUiThread {
                        result.onSuccess {
                            ocrModelStatus.text = getString(R.string.offline_ocr_download_complete)
                            ocrLoadTestButton.isEnabled = true
                            offlineOcrReady = true
                            ocrRunButton.isEnabled = selectedVideoUri != null
                            updateStatus(getString(R.string.offline_ocr_download_complete))
                        }.onFailure { error ->
                            ocrModelStatus.text = getString(
                                R.string.offline_ocr_download_failed_detail,
                                error.message ?: error.javaClass.simpleName
                            )
                            updateStatus(getString(R.string.offline_ocr_download_failed))
                        }
                        isEnabled = true
                    }
                }.start()
            }
        }

        val visionHeading = TextView(this).apply {
            text = getString(R.string.offline_vision_heading)
            textSize = 20f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) isAccessibilityHeading = true
            setPadding(0, 24, 0, 8)
        }

        val visionHelp = TextView(this).apply {
            text = getString(R.string.offline_vision_help)
            textSize = 14f
        }

        visionModelStatus = TextView(this).apply {
            text = getString(R.string.offline_vision_checking)
            textSize = 16f
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            setPadding(0, 8, 0, 8)
        }

        visionDownloadButton = Button(this).apply {
            text = getString(R.string.offline_vision_download_button)
            contentDescription = getString(R.string.offline_vision_download_accessibility)
            isEnabled = false
            setOnClickListener {
                if (!OfflineVisionModelStore.supportsRuntimeAbi()) {
                    visionModelStatus.text = getString(R.string.offline_vision_unsupported_abi)
                    updateStatus(getString(R.string.offline_vision_unsupported_abi))
                    return@setOnClickListener
                }
                visionDownloadCancelled = false
                isEnabled = false
                visionCancelButton.isEnabled = true
                visionModelStatus.text = getString(R.string.offline_vision_downloading)
                Thread {
                    val result = runCatching {
                        var lastAnnouncedPercent = -5
                        OfflineVisionModelStore.download(
                            this@MainActivity,
                            { visionDownloadCancelled }
                        ) { progress ->
                            val percent = progress.percent
                            if (percent == 100 || percent >= lastAnnouncedPercent + 5) {
                                lastAnnouncedPercent = percent
                                runOnUiThread {
                                    visionModelStatus.text = getString(
                                        R.string.offline_vision_progress,
                                        percent
                                    )
                                }
                            }
                        }
                        check(OfflineVisionModelStore.isInstalled(this@MainActivity)) {
                            getString(R.string.offline_vision_verification_failed)
                        }
                    }
                    runOnUiThread {
                        visionCancelButton.isEnabled = false
                        result.onSuccess {
                            visionModelStatus.text = getString(R.string.offline_vision_download_complete)
                            visionDeleteButton.isEnabled = OfflineVisionModelStore.supportsRuntimeAbi()
                            visionAnalyzeButton.isEnabled = OfflineVisionModelStore.supportsRuntimeAbi() && selectedVideoUri != null
                            updateStatus(getString(R.string.offline_vision_download_complete))
                        }.onFailure { error ->
                            visionModelStatus.text = getString(
                                if (error is java.util.concurrent.CancellationException)
                                    R.string.offline_vision_cancelled
                                else R.string.offline_vision_download_failed_detail,
                                error.message ?: error.javaClass.simpleName
                            )
                            updateStatus(getString(R.string.offline_vision_download_failed))
                        }
                        isEnabled = !OfflineVisionModelStore.isInstalled(this@MainActivity)
                    }
                }.start()
            }
        }

        visionCancelButton = Button(this).apply {
            text = getString(R.string.offline_vision_cancel_button)
            contentDescription = getString(R.string.offline_vision_cancel_accessibility)
            isEnabled = false
            setOnClickListener {
                visionDownloadCancelled = true
                isEnabled = false
                visionModelStatus.text = getString(R.string.offline_vision_cancelling)
            }
        }

        visionDeleteButton = Button(this).apply {
            text = getString(R.string.offline_vision_delete_button)
            contentDescription = getString(R.string.offline_vision_delete_accessibility)
            isEnabled = false
            setOnClickListener {
                isEnabled = false
                Thread {
                    val result = runCatching {
                        OfflineVisionModelStore.delete(this@MainActivity)
                    }
                    runOnUiThread {
                        result.onSuccess {
                            visionModelStatus.text = getString(R.string.offline_vision_not_downloaded)
                            visionDownloadButton.isEnabled = OfflineVisionModelStore.supportsRuntimeAbi()
                            visionAnalyzeButton.isEnabled = false
                            updateStatus(getString(R.string.offline_vision_deleted))
                        }.onFailure { error ->
                            visionModelStatus.text = getString(
                                R.string.offline_vision_delete_failed,
                                error.message ?: error.javaClass.simpleName
                            )
                            isEnabled = true
                        }
                    }
                }.start()
            }
        }

        visionAnalyzeButton = Button(this).apply {
            text = getString(R.string.offline_vision_analyze_button)
            contentDescription = getString(R.string.offline_vision_analyze_accessibility)
            isEnabled = false
            setOnClickListener {
                val uri = selectedVideoUri ?: run {
                    updateStatus(getString(R.string.backend_no_video))
                    return@setOnClickListener
                }
                if (!OfflineVisionModelStore.supportsRuntimeAbi()) {
                    visionModelStatus.text = getString(R.string.offline_vision_unsupported_abi)
                    updateStatus(getString(R.string.offline_vision_unsupported_abi))
                    return@setOnClickListener
                }
                if (!OfflineVisionModelStore.isInstalled(this@MainActivity)) {
                    visionModelStatus.text = getString(R.string.offline_vision_not_downloaded)
                    return@setOnClickListener
                }

                visionAnalysisCancelled = false
                visionAnalyzeButton.isEnabled = false
                visionDeleteButton.isEnabled = false
                visionAnalysisCancelButton.isEnabled = true
                visionModelStatus.text = getString(R.string.offline_vision_analyzing)
                transcriptView.text = getString(R.string.offline_vision_analyzing)
                updateStatus(getString(R.string.offline_vision_analyzing))

                Thread {
                    val result = runCatching {
                        OfflineVisionVideoAnalyzer.analyze(
                            context = this@MainActivity,
                            uri = uri,
                            outputLanguage = preferredLanguage(this@MainActivity),
                            describeAdultScenes = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                                .getBoolean(PREF_ADULT_SCENE_DESCRIPTIONS, false),
                            isCancelled = { visionAnalysisCancelled }
                        ) { completed, total, timestampMs ->
                            runOnUiThread {
                                visionModelStatus.text = getString(
                                    R.string.offline_vision_analysis_progress,
                                    completed,
                                    total,
                                    timestampMs / 1000.0
                                )
                            }
                        }
                    }

                    runOnUiThread {
                        visionAnalysisCancelButton.isEnabled = false
                        result.onSuccess { analysis ->
                            transcriptView.text = buildString {
                                append(getString(R.string.offline_vision_result_title))
                                analysis.frames.forEachIndexed { index, frame ->
                                    append("\n\n")
                                    append(getString(
                                        R.string.offline_vision_frame_label,
                                        index + 1,
                                        frame.timestampMs / 1000.0
                                    ))
                                    append("\n")
                                    append(
                                        if (!frame.frameDecoded) {
                                            getString(R.string.offline_vision_frame_unavailable)
                                        } else {
                                            frame.description.ifBlank {
                                                getString(R.string.offline_vision_no_description)
                                            }
                                        }
                                    )
                                }
                                if (analysis.wasTruncated) {
                                    append("\n\n")
                                    append(getString(R.string.offline_vision_truncated_note))
                                }
                                append("\n\n")
                                append(getString(R.string.offline_vision_result_limitations))
                            }
                            visionModelStatus.text = getString(R.string.offline_vision_analysis_complete)
                            updateStatus(getString(R.string.offline_vision_analysis_complete))
                            speakTranscriptButton.isEnabled = systemTtsReady
                        }.onFailure { error ->
                            val cancelled = error is java.util.concurrent.CancellationException
                            visionModelStatus.text = getString(
                                if (cancelled) R.string.offline_vision_analysis_cancelled
                                else R.string.offline_vision_analysis_failed_detail,
                                error.message ?: error.javaClass.simpleName
                            )
                            if (cancelled) {
                                transcriptView.text = getString(R.string.offline_vision_analysis_cancelled)
                            }
                            updateStatus(
                                getString(
                                    if (cancelled) R.string.offline_vision_analysis_cancelled
                                    else R.string.offline_vision_analysis_failed
                                )
                            )
                        }
                        visionDeleteButton.isEnabled =
                            OfflineVisionModelStore.supportsRuntimeAbi() &&
                            OfflineVisionModelStore.isInstalled(this@MainActivity)
                        visionAnalyzeButton.isEnabled =
                            OfflineVisionModelStore.supportsRuntimeAbi() &&
                            OfflineVisionModelStore.isInstalled(this@MainActivity) &&
                            selectedVideoUri != null
                    }
                }.start()
            }
        }

        visionAnalysisCancelButton = Button(this).apply {
            text = getString(R.string.offline_vision_analysis_cancel_button)
            contentDescription = getString(R.string.offline_vision_analysis_cancel_accessibility)
            isEnabled = false
            setOnClickListener {
                visionAnalysisCancelled = true
                isEnabled = false
                visionModelStatus.text = getString(R.string.offline_vision_analysis_cancelling)
                updateStatus(getString(R.string.offline_vision_analysis_cancelling))
            }
        }


        val poseHeading = TextView(this).apply {
            text = getString(R.string.offline_pose_heading)
            textSize = 20f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) isAccessibilityHeading = true
            setPadding(0, 24, 0, 8)
        }
        val poseHelp = TextView(this).apply {
            text = getString(R.string.offline_pose_help)
            textSize = 14f
        }
        poseModelStatus = TextView(this).apply {
            text = getString(R.string.offline_pose_checking)
            textSize = 16f
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            setPadding(0, 8, 0, 8)
        }
        poseDownloadButton = Button(this).apply {
            text = getString(R.string.offline_pose_download_button)
            contentDescription = getString(R.string.offline_pose_download_accessibility)
            isEnabled = false
            setOnClickListener {
                poseDownloadCancelled = false
                isEnabled = false
                poseDownloadCancelButton.isEnabled = true
                poseModelStatus.text = getString(R.string.offline_pose_downloading)
                Thread {
                    val result = runCatching {
                        var lastPercent = -5
                        OfflineMoveNetModelStore.download(
                            this@MainActivity,
                            isCancelled = { poseDownloadCancelled }
                        ) { progress ->
                            val percent = ((progress.downloadedBytes * 100L) /
                                progress.totalBytes.coerceAtLeast(1L)).toInt().coerceIn(0, 100)
                            if (percent == 100 || percent >= lastPercent + 5) {
                                lastPercent = percent
                                runOnUiThread {
                                    poseModelStatus.text = getString(R.string.offline_pose_progress, percent)
                                }
                            }
                        }
                        check(OfflineMoveNetModelStore.isInstalled(this@MainActivity)) {
                            getString(R.string.offline_pose_verification_failed)
                        }
                    }
                    runOnUiThread {
                        poseDownloadCancelButton.isEnabled = false
                        result.onSuccess {
                            poseModelStatus.text = getString(R.string.offline_pose_download_complete)
                            poseDeleteButton.isEnabled = true
                            poseAnalyzeButton.isEnabled = selectedVideoUri != null
                            updateStatus(getString(R.string.offline_pose_download_complete))
                        }.onFailure { error ->
                            val cancelled = error is java.util.concurrent.CancellationException
                            poseModelStatus.text = getString(
                                if (cancelled) R.string.offline_pose_download_cancelled
                                else R.string.offline_pose_download_failed_detail,
                                error.message ?: error.javaClass.simpleName
                            )
                            updateStatus(getString(
                                if (cancelled) R.string.offline_pose_download_cancelled
                                else R.string.offline_pose_download_failed
                            ))
                        }
                        poseDownloadButton.isEnabled = !OfflineMoveNetModelStore.isInstalled(this@MainActivity)
                    }
                }.start()
            }
        }
        poseDownloadCancelButton = Button(this).apply {
            text = getString(R.string.offline_pose_cancel_download_button)
            contentDescription = getString(R.string.offline_pose_cancel_download_accessibility)
            isEnabled = false
            setOnClickListener {
                poseDownloadCancelled = true
                isEnabled = false
                poseModelStatus.text = getString(R.string.offline_pose_cancelling_download)
            }
        }
        poseDeleteButton = Button(this).apply {
            text = getString(R.string.offline_pose_delete_button)
            contentDescription = getString(R.string.offline_pose_delete_accessibility)
            isEnabled = false
            setOnClickListener {
                isEnabled = false
                poseAnalyzeButton.isEnabled = false
                Thread {
                    val result = runCatching { OfflineMoveNetModelStore.delete(this@MainActivity) }
                    runOnUiThread {
                        result.onSuccess {
                            poseModelStatus.text = getString(R.string.offline_pose_not_downloaded)
                            poseDownloadButton.isEnabled = true
                            updateStatus(getString(R.string.offline_pose_deleted))
                        }.onFailure { error ->
                            poseModelStatus.text = getString(
                                R.string.offline_pose_delete_failed,
                                error.message ?: error.javaClass.simpleName
                            )
                            isEnabled = true
                        }
                    }
                }.start()
            }
        }
        poseAnalyzeButton = Button(this).apply {
            text = getString(R.string.offline_pose_analyze_button)
            contentDescription = getString(R.string.offline_pose_analyze_accessibility)
            isEnabled = false
            setOnClickListener { runOfflinePoseAnalysis() }
        }
        poseAnalysisCancelButton = Button(this).apply {
            text = getString(R.string.offline_pose_cancel_analysis_button)
            contentDescription = getString(R.string.offline_pose_cancel_analysis_accessibility)
            isEnabled = false
            setOnClickListener {
                poseAnalysisCancelled = true
                isEnabled = false
                poseModelStatus.text = getString(R.string.offline_pose_cancelling_analysis)
                updateStatus(getString(R.string.offline_pose_cancelling_analysis))
            }
        }

        val asrHeading = TextView(this).apply {
            text = getString(R.string.offline_asr_heading)
            textSize = 20f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) isAccessibilityHeading = true
            setPadding(0, 24, 0, 8)
        }

        val asrHelp = TextView(this).apply {
            text = getString(R.string.offline_asr_help)
            textSize = 14f
        }

        asrModelStatus = TextView(this).apply {
            text = getString(R.string.offline_asr_checking)
            textSize = 16f
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            setPadding(0, 8, 0, 8)
        }

        // Model checksum verification can read hundreds of megabytes; never do it on the UI thread.
        offlineAsrReady = false

        asrDownloadButton = Button(this).apply {
            text = getString(R.string.offline_asr_download_button)
            contentDescription = getString(R.string.offline_asr_download_accessibility)
            setOnClickListener {
                isEnabled = false
                asrModelStatus.text = getString(R.string.offline_asr_downloading)
                Thread {
                    val result = runCatching {
                        OfflineAsrModelStore.download(this@MainActivity) { progress ->
                            val percent = if (progress.totalBytes > 0L) {
                                ((progress.downloadedBytes * 100L) / progress.totalBytes)
                                    .toInt().coerceIn(0, 100)
                            } else -1
                            if (percent < 0 || percent == 100 || progress.downloadedBytes % (8L * 1024L * 1024L) < 64L * 1024L) {
                                runOnUiThread {
                                    asrModelStatus.text = if (percent >= 0) {
                                        getString(R.string.offline_asr_progress, progress.fileName, percent)
                                    } else {
                                        getString(R.string.offline_asr_progress_unknown, progress.fileName)
                                    }
                                }
                            }
                        }
                    }
                    runOnUiThread {
                        result.onSuccess {
                            offlineAsrReady = true
                            asrModelStatus.text = getString(R.string.offline_asr_download_complete)
                            asrRunButton.isEnabled = selectedVideoUri != null
                            updateStatus(getString(R.string.offline_asr_download_complete))
                        }.onFailure { error ->
                            offlineAsrReady = false
                            asrModelStatus.text = getString(
                                R.string.offline_asr_download_failed_detail,
                                error.message ?: error.javaClass.simpleName
                            )
                            updateStatus(getString(R.string.offline_asr_download_failed))
                        }
                        isEnabled = true
                    }
                }.start()
            }
        }

        asrRunButton = Button(this).apply {
            text = getString(R.string.offline_asr_run_button)
            contentDescription = getString(R.string.offline_asr_run_accessibility)
            isEnabled = false
            setOnClickListener { runOfflineKarnaAsr() }
        }

        asrCancelButton = Button(this).apply {
            text = getString(R.string.offline_asr_cancel_button)
            contentDescription = getString(R.string.offline_asr_cancel_accessibility)
            isEnabled = false
            setOnClickListener {
                offlineAsrCancelled = true
                isEnabled = false
                asrModelStatus.text = getString(R.string.offline_asr_cancelling)
                updateStatus(getString(R.string.offline_asr_cancelling))
            }
        }

        val translationHeading = TextView(this).apply {
            text = getString(R.string.offline_translation_heading)
            textSize = 20f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) isAccessibilityHeading = true
            setPadding(0, 24, 0, 8)
        }

        val translationHelp = TextView(this).apply {
            text = getString(R.string.offline_translation_help)
            textSize = 14f
        }

        translationModelStatus = TextView(this).apply {
            text = getString(R.string.offline_translation_checking)
            textSize = 16f
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            setPadding(0, 8, 0, 8)
        }

        translationDownloadButton = Button(this).apply {
            text = getString(R.string.offline_translation_download_button)
            contentDescription = getString(R.string.offline_translation_download_accessibility)
            isEnabled = true
            setOnClickListener {
                isEnabled = false
                translationModelStatus.text = getString(R.string.offline_translation_downloading)
                updateStatus(getString(R.string.offline_translation_downloading))
                Thread {
                    val result = runCatching {
                        var lastPercent = -5
                        OfflineNetraTranslationModelStore.download(this@MainActivity) { progress ->
                            val percent = if (progress.totalBytes > 0L) {
                                ((progress.downloadedBytes * 100L) / progress.totalBytes)
                                    .toInt().coerceIn(0, 100)
                            } else -1
                            if (percent < 0 || percent == 100 || percent >= lastPercent + 5) {
                                lastPercent = percent
                                runOnUiThread {
                                    translationModelStatus.text = if (percent >= 0) {
                                        getString(R.string.offline_translation_progress, progress.fileName, percent)
                                    } else {
                                        getString(R.string.offline_translation_progress_unknown, progress.fileName)
                                    }
                                }
                            }
                        }
                    }
                    runOnUiThread {
                        result.onSuccess {
                            offlineTranslationReady = true
                            translationModelStatus.text = getString(R.string.offline_translation_download_complete)
                            offlineTranslateButton.isEnabled = lastOfflineAsrSegments.isNotEmpty()
                            updateStatus(getString(R.string.offline_translation_download_complete))
                        }.onFailure { error ->
                            offlineTranslationReady = false
                            translationModelStatus.text = getString(
                                R.string.offline_translation_download_failed_detail,
                                error.message ?: error.javaClass.simpleName
                            )
                            updateStatus(getString(R.string.offline_translation_download_failed))
                        }
                        isEnabled = !OfflineNetraTranslationModelStore.isInstalled(this@MainActivity)
                    }
                }.start()
            }
        }

        offlineTranslateButton = Button(this).apply {
            text = getString(R.string.offline_translation_run_button)
            contentDescription = getString(R.string.offline_translation_run_accessibility)
            isEnabled = false
            setOnClickListener { runOfflineNetraTranslation() }
        }

        offlineTranslationCancelButton = Button(this).apply {
            text = getString(R.string.offline_translation_cancel_button)
            contentDescription = getString(R.string.offline_translation_cancel_accessibility)
            isEnabled = false
            setOnClickListener {
                offlineTranslationCancelled = true
                isEnabled = false
                translationModelStatus.text = getString(R.string.offline_translation_cancelling)
                updateStatus(getString(R.string.offline_translation_cancelling))
            }
        }

        val settingsHeading = TextView(this).apply {
            text = getString(R.string.settings_heading)
            textSize = 20f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) isAccessibilityHeading = true
            setPadding(0, 24, 0, 8)
        }

        val cloudProcessingSetting = Switch(this).apply {
            text = getString(R.string.setting_cloud_processing)
            contentDescription = getString(R.string.setting_cloud_processing_accessibility)
            isChecked = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .getBoolean(PREF_CLOUD_PROCESSING_ALLOWED, false)
            setOnCheckedChangeListener { _, isChecked ->
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                    .putBoolean(PREF_CLOUD_PROCESSING_ALLOWED, isChecked)
                    .apply()
                updateStatus(
                    if (isChecked) getString(R.string.status_cloud_preference_on)
                    else getString(R.string.status_cloud_preference_off)
                )
            }
        }

        val cloudProcessingHelp = TextView(this).apply {
            text = getString(R.string.setting_cloud_processing_help)
            textSize = 14f
            setPadding(0, 8, 0, 20)
        }

        val directDescriptionSetting = Switch(this).apply {
            text = getString(R.string.setting_direct_descriptions)
            contentDescription = getString(R.string.setting_direct_descriptions_accessibility)
            isChecked = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .getBoolean(PREF_DIRECT_DESCRIPTIONS, true)
            setOnCheckedChangeListener { _, isChecked ->
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                    .putBoolean(PREF_DIRECT_DESCRIPTIONS, isChecked)
                    .apply()
            }
        }

        val directDescriptionHelp = TextView(this).apply {
            text = getString(R.string.setting_direct_descriptions_help)
            textSize = 14f
            setPadding(0, 8, 0, 20)
        }

        val explicitWordingSetting = Switch(this).apply {
            text = getString(R.string.setting_explicit_wording)
            contentDescription = getString(R.string.setting_explicit_wording_accessibility)
            isChecked = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .getBoolean(PREF_EXPLICIT_WORDING, false)
            setOnCheckedChangeListener { _, isChecked ->
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                    .putBoolean(PREF_EXPLICIT_WORDING, isChecked)
                    .apply()
            }
        }

        val explicitWordingHelp = TextView(this).apply {
            text = getString(R.string.setting_explicit_wording_help)
            textSize = 14f
            setPadding(0, 8, 0, 20)
        }

        val adultSceneSetting = Switch(this).apply {
            text = getString(R.string.setting_adult_scenes)
            contentDescription = getString(R.string.setting_adult_scenes_accessibility)
            isChecked = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .getBoolean(PREF_ADULT_SCENE_DESCRIPTIONS, false)
            setOnCheckedChangeListener { _, isChecked ->
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                    .putBoolean(PREF_ADULT_SCENE_DESCRIPTIONS, isChecked)
                    .apply()
            }
        }

        val adultSceneHelp = TextView(this).apply {
            text = getString(R.string.setting_adult_scenes_help)
            textSize = 14f
            setPadding(0, 8, 0, 20)
        }

        val backendHeading = TextView(this).apply {
            text = getString(R.string.backend_connection_heading)
            textSize = 20f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) isAccessibilityHeading = true
            setPadding(0, 24, 0, 8)
        }
        val backendHelp = TextView(this).apply { text = getString(R.string.backend_connection_help); textSize = 14f }
        backendUrlInput = EditText(this).apply {
            hint = getString(R.string.backend_url_hint)
            contentDescription = getString(R.string.backend_url_accessibility)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            isSingleLine = true
        }
        backendTokenInput = EditText(this).apply {
            hint = getString(R.string.backend_token_hint)
            contentDescription = getString(R.string.backend_token_accessibility)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            isSingleLine = true
            isSaveEnabled = false
        }
        cloudJobConsent = CheckBox(this).apply {
            text = getString(R.string.backend_job_consent)
            contentDescription = getString(R.string.backend_job_consent_accessibility)
            isChecked = false
        }
        transcribeButton = Button(this).apply {
            text = getString(R.string.backend_transcribe_button)
            contentDescription = getString(R.string.backend_transcribe_accessibility)
            isEnabled = false
            setOnClickListener { transcribeSelectedVideoAudio() }
        }
        translationConsent = CheckBox(this).apply {
            text = getString(R.string.backend_translation_consent)
            contentDescription = getString(R.string.backend_translation_consent_accessibility)
            isChecked = false
        }
        translateTranscriptButton = Button(this).apply {
            text = getString(R.string.backend_translate_button)
            contentDescription = getString(R.string.backend_translate_accessibility)
            isEnabled = false
            setOnClickListener { translateTranscriptToKhmer() }
        }
        transcriptView = TextView(this).apply {
            text = getString(R.string.backend_transcript_empty)
            textSize = 16f
            setPadding(0, 12, 0, 12)
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }

        speakTranscriptButton = Button(this).apply {
            text = getString(R.string.tts_read_button)
            contentDescription = getString(R.string.tts_read_accessibility)
            isEnabled = false
            setOnClickListener { speakCurrentResult() }
        }

        stopSpeechButton = Button(this).apply {
            text = getString(R.string.tts_stop_button)
            contentDescription = getString(R.string.tts_stop_accessibility)
            isEnabled = false
            setOnClickListener {
                systemTts?.stop()
                updateStatus(getString(R.string.tts_stopped))
                stopSpeechButton.isEnabled = false
            }
        }

        statusView = TextView(this).apply {            text = getString(R.string.status_ready)
            textSize = 16f
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            setPadding(0, 28, 0, 0)
        }

        root.addView(heading)
        root.addView(languageButton)
        root.addView(description)
        root.addView(settingsHeading)
        root.addView(directDescriptionSetting)
        root.addView(directDescriptionHelp)
        root.addView(explicitWordingSetting)
        root.addView(explicitWordingHelp)
        root.addView(adultSceneSetting)
        root.addView(adultSceneHelp)
        root.addView(selectButton)
        root.addView(videoPreview, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            (200 * resources.displayMetrics.density).toInt()
        ))
        root.addView(playVideoButton)
        root.addView(pauseVideoButton)
        // Keep only Offline controls that currently perform a real on-device operation.
        // Experimental diagnostics and cloud/backend controls stay out of the user interface
        // until their complete workflows are implemented and verified.
        root.addView(ocrHeading)
        root.addView(ocrHelp)
        root.addView(ocrModelStatus)
        root.addView(ocrDownloadButton)
        root.addView(ocrRunButton)
        root.addView(offlineOcrCancelButton)
        root.addView(visionHeading)
        root.addView(visionHelp)
        root.addView(visionModelStatus)
        root.addView(visionDownloadButton)
        root.addView(visionCancelButton)
        root.addView(visionDeleteButton)
        root.addView(visionAnalyzeButton)
        root.addView(visionAnalysisCancelButton)
        root.addView(poseHeading)
        root.addView(poseHelp)
        root.addView(poseModelStatus)
        root.addView(poseDownloadButton)
        root.addView(poseDownloadCancelButton)
        root.addView(poseDeleteButton)
        root.addView(poseAnalyzeButton)
        root.addView(poseAnalysisCancelButton)
        root.addView(asrHeading)
        root.addView(asrHelp)
        root.addView(asrModelStatus)
        root.addView(asrDownloadButton)
        root.addView(asrRunButton)
        root.addView(asrCancelButton)
        root.addView(translationHeading)
        root.addView(translationHelp)
        root.addView(translationModelStatus)
        root.addView(translationDownloadButton)
        root.addView(offlineTranslateButton)
        root.addView(offlineTranslationCancelButton)
        root.addView(transcriptView)
        root.addView(speakTranscriptButton)
        root.addView(stopSpeechButton)
        root.addView(statusView)
        setContentView(ScrollView(this).apply { isFillViewport = true; addView(root) })
        initializeSystemTts()
        Thread {
            // Verify optional model bundles off the UI thread and restore readiness after restart.
            val asrInstalled = OfflineAsrModelStore.isInstalled(this@MainActivity)
            val translationInstalled = OfflineNetraTranslationModelStore.isInstalled(this@MainActivity)
            val ocrInstalled = OfflineOcrModelStore.isInstalled(this@MainActivity)
            val visionInstalled = OfflineVisionModelStore.isInstalled(this@MainActivity)
            val poseInstalled = OfflineMoveNetModelStore.isInstalled(this@MainActivity)
            runOnUiThread {
                offlineAsrReady = asrInstalled
                asrModelStatus.text = getString(
                    if (asrInstalled) R.string.offline_asr_installed else R.string.offline_asr_not_downloaded
                )
                asrRunButton.isEnabled = asrInstalled && selectedVideoUri != null
                offlineTranslationReady = translationInstalled
                translationModelStatus.text = getString(
                    if (translationInstalled) R.string.offline_translation_installed
                    else R.string.offline_translation_not_downloaded
                )
                translationDownloadButton.isEnabled = !translationInstalled
                offlineTranslateButton.isEnabled = translationInstalled && lastOfflineAsrSegments.isNotEmpty()
                offlineOcrReady = ocrInstalled
                offlineOcrStatusView?.text = getString(
                    if (ocrInstalled) R.string.offline_ocr_download_complete else R.string.offline_ocr_not_downloaded
                )
                offlineOcrDiagnosticsButton?.isEnabled = ocrInstalled
                offlineOcrButton?.isEnabled = ocrInstalled && selectedVideoUri != null
                val visionAbiSupported = OfflineVisionModelStore.supportsRuntimeAbi()
                visionModelStatus.text = getString(
                    when {
                        !visionAbiSupported -> R.string.offline_vision_unsupported_abi
                        visionInstalled -> R.string.offline_vision_installed
                        else -> R.string.offline_vision_not_downloaded
                    }
                )
                visionDownloadButton.isEnabled = visionAbiSupported && !visionInstalled
                visionDeleteButton.isEnabled = visionAbiSupported && visionInstalled
                visionAnalyzeButton.isEnabled =
                    visionAbiSupported && visionInstalled && selectedVideoUri != null
                poseModelStatus.text = getString(
                    if (poseInstalled) R.string.offline_pose_installed else R.string.offline_pose_not_downloaded
                )
                poseDownloadButton.isEnabled = !poseInstalled
                poseDeleteButton.isEnabled = poseInstalled
                poseAnalyzeButton.isEnabled = poseInstalled && selectedVideoUri != null
            }
        }.start()

        val restoredUri = savedInstanceState?.getString(STATE_SELECTED_VIDEO_URI)
        if (restoredUri != null) {
            selectedVideoUri = Uri.parse(restoredUri)
            prepareVideoPreview(selectedVideoUri!!)
            updateStatus(getString(R.string.status_selected))
        } else {
            handleIncomingIntent(intent)
        }
    }

    override fun onPause() {
        if (::videoPreview.isInitialized && videoPreview.isPlaying) {
            videoPreview.pause()
        }
        super.onPause()
    }

    override fun onDestroy() {
        if (::videoPreview.isInitialized) {
            videoPreview.stopPlayback()
        }
        visionAnalysisCancelled = true
        visionDownloadCancelled = true
        poseAnalysisCancelled = true
        poseDownloadCancelled = true
        offlineTranslationCancelled = true
        systemTts?.stop()
        systemTts?.shutdown()
        systemTts = null
        systemTtsReady = false
        super.onDestroy()
    }

    private fun initializeSystemTts() {
        systemTts = TextToSpeech(this) { result ->
            if (result == TextToSpeech.SUCCESS) {
                val languageResult = systemTts?.setLanguage(Locale("km", "KH"))
                systemTtsReady = languageResult != null &&
                    languageResult >= TextToSpeech.LANG_AVAILABLE
                runOnUiThread {
                    speakTranscriptButton.isEnabled = systemTtsReady
                    updateStatus(
                        if (systemTtsReady) getString(R.string.tts_ready)
                        else getString(R.string.tts_khmer_unavailable)
                    )
                }
            } else {
                systemTtsReady = false
                runOnUiThread {
                    speakTranscriptButton.isEnabled = false
                    updateStatus(getString(R.string.tts_initialization_failed))
                }
            }
        }
    }

    private fun speakCurrentResult() {
        val text = transcriptView.text.toString().trim()
        if (text.isBlank() || text == getString(R.string.backend_transcript_empty)) {
            updateStatus(getString(R.string.tts_no_text))
            return
        }
        val engine = systemTts
        if (!systemTtsReady || engine == null) {
            updateStatus(getString(R.string.tts_khmer_unavailable))
            return
        }

        engine.stop()
        val maxLength = TextToSpeech.getMaxSpeechInputLength()
        val chunks = mutableListOf<String>()
        var remaining = text
        while (remaining.length > maxLength) {
            var splitAt = remaining.lastIndexOf(' ', maxLength)
            if (splitAt < maxLength / 2) splitAt = maxLength
            chunks += remaining.substring(0, splitAt).trim()
            remaining = remaining.substring(splitAt).trim()
        }
        if (remaining.isNotEmpty()) chunks += remaining

        chunks.forEachIndexed { index, chunk ->
            val queueMode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            engine.speak(chunk, queueMode, null, "kula_result_$index")
        }
        stopSpeechButton.isEnabled = true
        updateStatus(getString(R.string.tts_speaking))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        selectedVideoUri?.let { outState.putString(STATE_SELECTED_VIDEO_URI, it.toString()) }
        super.onSaveInstanceState(outState)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun openVideoPicker() {
        val pickerIntent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "video/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(pickerIntent, REQUEST_VIDEO)
    }

    @Deprecated("Kept for compatibility with the current minimal Android foundation.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_VIDEO || resultCode != RESULT_OK) return

        val uri = data?.data
        if (uri == null) {
            updateStatus(getString(R.string.status_invalid_video))
            return
        }

        if (!acceptVideoUri(uri, data.type)) return
        persistReadPermissionIfAvailable(uri, data.flags)
        selectedVideoUri = uri
        prepareVideoPreview(uri)
        updateStatus(getString(R.string.status_selected))
    }

    private fun handleIncomingIntent(incoming: Intent?) {
        if (incoming == null) return

        when (incoming.action) {
            Intent.ACTION_SEND -> {
                val sharedUri = getSharedStreamUri(incoming)
                if (sharedUri == null) {
                    updateStatus(getString(R.string.status_invalid_video))
                } else if (acceptVideoUri(sharedUri, incoming.type)) {
                    persistReadPermissionIfAvailable(sharedUri, incoming.flags)
                    selectedVideoUri = sharedUri
                    prepareVideoPreview(sharedUri)
                    updateStatus(getString(R.string.status_shared))
                }
            }

            Intent.ACTION_VIEW -> {
                val uri = incoming.data
                if (uri == null) {
                    updateStatus(getString(R.string.status_invalid_video))
                } else if (uri.scheme.equals("http", ignoreCase = true) ||
                    uri.scheme.equals("https", ignoreCase = true)
                ) {
                    updateStatus(getString(R.string.status_link_not_supported))
                } else if (acceptVideoUri(uri, incoming.type)) {
                    persistReadPermissionIfAvailable(uri, incoming.flags)
                    selectedVideoUri = uri
                    prepareVideoPreview(uri)
                    updateStatus(getString(R.string.status_shared))
                }
            }
        }
    }

    private fun prepareVideoPreview(uri: Uri) {
        offlineTranslationCancelled = true
        lastTranscriptResponse = null
        lastOfflineAsrSegments = emptyList()
        if (::offlineTranslateButton.isInitialized) offlineTranslateButton.isEnabled = false
        if (::translateTranscriptButton.isInitialized) translateTranscriptButton.isEnabled = false
        if (videoPreview.isPlaying) videoPreview.stopPlayback()
        videoPreview.visibility = View.VISIBLE
        playVideoButton.isEnabled = true
        pauseVideoButton.isEnabled = true
        offlineScanButton.isEnabled = true
        offlineOcrButton?.isEnabled = offlineOcrReady
        if (::asrRunButton.isInitialized) asrRunButton.isEnabled = offlineAsrReady
        if (::visionAnalyzeButton.isInitialized) {
            visionAnalyzeButton.isEnabled = OfflineVisionModelStore.supportsRuntimeAbi() &&
                OfflineVisionModelStore.isInstalled(this) && selectedVideoUri != null
        }
        if (::poseAnalyzeButton.isInitialized) {
            poseAnalyzeButton.isEnabled = OfflineMoveNetModelStore.isInstalled(this) && selectedVideoUri != null
        }
        transcribeButton.isEnabled = true
        videoPreview.setVideoURI(uri)
    }


    private fun runOfflinePoseAnalysis() {
        val uri = selectedVideoUri ?: run {
            updateStatus(getString(R.string.backend_no_video))
            return
        }
        if (!OfflineMoveNetModelStore.isInstalled(this)) {
            poseModelStatus.text = getString(R.string.offline_pose_not_downloaded)
            return
        }
        poseAnalysisCancelled = false
        poseAnalyzeButton.isEnabled = false
        poseDownloadButton.isEnabled = false
        poseDeleteButton.isEnabled = false
        poseAnalysisCancelButton.isEnabled = true
        poseModelStatus.text = getString(R.string.offline_pose_analyzing)
        transcriptView.text = getString(R.string.offline_pose_analyzing)
        updateStatus(getString(R.string.offline_pose_analyzing))

        Thread {
            val result = runCatching {
                val retriever = MediaMetadataRetriever()
                val durationMs = try {
                    retriever.setDataSource(this@MainActivity, uri)
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull()?.coerceAtLeast(0L)
                        ?: throw IllegalStateException("Could not read video duration.")
                } finally {
                    runCatching { retriever.release() }
                }
                require(durationMs > 0L) { "The selected video has no readable duration." }
                val maxSamples = OfflinePoseVideoAnalyzer.DEFAULT_MAX_FRAMES
                val intervalMs = maxOf(1_000L, (durationMs + maxSamples - 2L) / (maxSamples - 1L))
                val timeline = VideoTimeline.create(durationMs, emptyList())
                val plan = VideoFrameSamplingPlan.create(timeline, intervalMs, 0L, maxSamples, 5)
                OfflinePoseVideoAnalyzer().analyze(
                    context = this@MainActivity,
                    videoUri = uri,
                    plan = plan,
                    isCancelled = { poseAnalysisCancelled }
                ) { progress ->
                    runOnUiThread {
                        poseModelStatus.text = getString(
                            R.string.offline_pose_analysis_progress,
                            progress.completedFrames,
                            progress.requestedFrames,
                            progress.timestampMs / 1000.0
                        )
                    }
                }
            }
            runOnUiThread {
                poseAnalysisCancelButton.isEnabled = false
                result.onSuccess { analysis ->
                    transcriptView.text = buildString {
                        append(getString(R.string.offline_pose_result_title))
                        append("\n")
                        append(getString(
                            R.string.offline_pose_result_counts,
                            analysis.analyzedFrames,
                            analysis.distinctPersonTracks,
                            analysis.movementEvents.size
                        ))
                        if (analysis.movementEvents.isEmpty()) {
                            append("\n\n")
                            append(getString(R.string.offline_pose_no_clear_arm_events))
                        } else {
                            analysis.movementEvents.forEach { event ->
                                val label = when (event.type) {
                                    OfflinePoseMovementAnalyzer.EventType.LEFT_ARM_RAISED ->
                                        getString(R.string.offline_pose_left_arm_raised, event.trackId)
                                    OfflinePoseMovementAnalyzer.EventType.LEFT_ARM_LOWERED ->
                                        getString(R.string.offline_pose_left_arm_lowered, event.trackId)
                                    OfflinePoseMovementAnalyzer.EventType.RIGHT_ARM_RAISED ->
                                        getString(R.string.offline_pose_right_arm_raised, event.trackId)
                                    OfflinePoseMovementAnalyzer.EventType.RIGHT_ARM_LOWERED ->
                                        getString(R.string.offline_pose_right_arm_lowered, event.trackId)
                                }
                                append("\n\n")
                                append(String.format(
                                    Locale.US, "[%.1f–%.1f] %s",
                                    event.startedAtMs / 1000.0,
                                    event.confirmedAtMs / 1000.0,
                                    label
                                ))
                            }
                        }
                        append("\n\n")
                        append(getString(R.string.offline_pose_result_limitations))
                    }
                    poseModelStatus.text = getString(R.string.offline_pose_analysis_complete)
                    updateStatus(getString(R.string.offline_pose_analysis_complete))
                    speakTranscriptButton.isEnabled = systemTtsReady
                }.onFailure { error ->
                    val cancelled = error is java.util.concurrent.CancellationException
                    poseModelStatus.text = getString(
                        if (cancelled) R.string.offline_pose_analysis_cancelled
                        else R.string.offline_pose_analysis_failed_detail,
                        error.message ?: error.javaClass.simpleName
                    )
                    if (cancelled) transcriptView.text = getString(R.string.offline_pose_analysis_cancelled)
                    updateStatus(getString(
                        if (cancelled) R.string.offline_pose_analysis_cancelled
                        else R.string.offline_pose_analysis_failed
                    ))
                }
                val installed = OfflineMoveNetModelStore.isInstalled(this@MainActivity)
                poseDownloadButton.isEnabled = !installed
                poseDeleteButton.isEnabled = installed
                poseAnalyzeButton.isEnabled = installed && selectedVideoUri != null
            }
        }.start()
    }

    private fun runOfflineMediaScan() {
        lastTranscriptResponse = null
        if (::translateTranscriptButton.isInitialized) translateTranscriptButton.isEnabled = false
        val uri = selectedVideoUri ?: run {
            updateStatus(getString(R.string.backend_no_video))
            return
        }
        offlineScanButton.isEnabled = false
        transcriptView.text = getString(R.string.offline_scan_running)
        updateStatus(getString(R.string.offline_scan_running))
        Thread {
            val result = runCatching {
                val diagnostic = OfflineVideoDiagnostics.scan(this, uri)
                val timeline = OfflineFrameTimeline.analyze(this, uri)
                val audioTimeline = OfflineAudioTimeline.analyze(this, uri)
                diagnostic.toLocalizedText(this) + "\n\n" + timeline.toLocalizedText(this) +
                    "\n\n" + audioTimeline.toLocalizedText(this)
            }
            runOnUiThread {
                result.onSuccess { report ->
                    transcriptView.text = report
                    updateStatus(getString(R.string.offline_scan_complete))
                }.onFailure { error ->
                    transcriptView.text = getString(
                        R.string.offline_scan_failed_detail,
                        error.message ?: error.javaClass.simpleName
                    )
                    updateStatus(getString(R.string.offline_scan_failed))
                }
                offlineScanButton.isEnabled = selectedVideoUri != null
            }
        }.start()
    }

    private fun runOfflineKarnaAsr() {
        offlineTranslationCancelled = true
        lastOfflineAsrSegments = emptyList()
        if (::offlineTranslateButton.isInitialized) offlineTranslateButton.isEnabled = false
        lastTranscriptResponse = null
        if (::translateTranscriptButton.isInitialized) translateTranscriptButton.isEnabled = false
        val uri = selectedVideoUri ?: run {
            updateStatus(getString(R.string.backend_no_video))
            return
        }
        if (!offlineAsrReady) {
            asrRunButton.isEnabled = false
            updateStatus(getString(R.string.offline_asr_not_downloaded))
            return
        }

        offlineAsrCancelled = false
        asrRunButton.isEnabled = false
        asrCancelButton.isEnabled = true
        asrModelStatus.text = getString(R.string.offline_asr_running)
        updateStatus(getString(R.string.offline_asr_running))
        Thread {
            val result = runCatching {
                val pcmOutput = com.kula.aivideodescriber.audio.PcmTimelineAssembler(
                    CLOUD_SAMPLE_RATE_HZ,
                    MAX_OFFLINE_ASR_PCM_BYTES
                )
                val decodeResult = AndroidPcmAudioDecoder().decode(
                    this,
                    uri,
                    limits = AudioDecodeLimits(
                        maxDurationMs = MAX_OFFLINE_ASR_DURATION_MS,
                        maxCompressedBytes = MAX_OFFLINE_ASR_COMPRESSED_BYTES,
                        maxPcmBytes = MAX_OFFLINE_ASR_PCM_BYTES
                    ),
                    isCancelled = { offlineAsrCancelled || Thread.currentThread().isInterrupted }
                ) { chunk ->
                    pcmOutput.append(PcmAudioNormalizer.normalize(chunk, CLOUD_SAMPLE_RATE_HZ))
                }
                val pcm = pcmOutput.toByteArray()
                if (pcm.isEmpty()) throw IllegalStateException("No decodable audio was found.")
                OfflineKarnaAsrEngine(this).use { engine ->
                    engine.transcribePcm16(pcm) { offlineAsrCancelled } to decodeResult
                }
            }
            runOnUiThread {
                result.onSuccess { (transcript, decode) ->
                    val lines = transcript.segments.map { segment ->
                        val start = segment.startMs / 1000.0
                        val end = segment.endMs / 1000.0
                        String.format(Locale.US, "[%.1f–%.1f] %s", start, end, segment.text)
                    }
                    val transcriptSegments = JSONArray()
                    transcript.segments.forEachIndexed { index, segment ->
                        transcriptSegments.put(
                            JSONObject()
                                .put("start_ms", segment.startMs)
                                .put("end_ms", segment.endMs)
                                .put("text", segment.text)
                                .put("language", "und")
                        )
                    }
                    lastOfflineAsrSegments = transcript.segments
                    if (::offlineTranslateButton.isInitialized) {
                        offlineTranslateButton.isEnabled =
                            offlineTranslationReady && transcript.segments.isNotEmpty()
                    }
                    lastTranscriptResponse = if (transcript.segments.isNotEmpty()) {
                        JSONObject().put(
                            "transcript",
                            JSONObject()
                                .put("audio_duration_ms", transcript.processedDurationMs)
                                .put("detected_languages", JSONArray())
                                .put("segments", transcriptSegments)
                        ).toString()
                    } else null
                    translateTranscriptButton.isEnabled = lastTranscriptResponse != null
                    transcriptView.text = buildString {
                        append(getString(R.string.offline_asr_transcript_title))
                        append("\n\n")
                        append(if (lines.isEmpty()) getString(R.string.offline_asr_no_speech) else lines.joinToString("\n"))
                        append("\n\n")
                        append(getString(
                            if (decode.complete) R.string.offline_asr_complete_note
                            else R.string.offline_asr_partial_note,
                            transcript.processedDurationMs / 1000L,
                            decode.stopReason.name
                        ))
                        append("\n")
                        append(getString(R.string.offline_asr_privacy_note))
                    }
                    asrModelStatus.text = getString(R.string.offline_asr_recognition_complete)
                    updateStatus(getString(R.string.offline_asr_recognition_complete))
                }.onFailure { error ->
                    val cancelled = error is java.util.concurrent.CancellationException
                    asrModelStatus.text = getString(
                        if (cancelled) R.string.offline_asr_cancelled
                        else R.string.offline_asr_run_failed_detail,
                        error.message ?: error.javaClass.simpleName
                    )
                    updateStatus(
                        getString(if (cancelled) R.string.offline_asr_cancelled else R.string.offline_asr_run_failed)
                    )
                }
                asrRunButton.isEnabled = offlineAsrReady && selectedVideoUri != null
                asrCancelButton.isEnabled = false
            }
        }.start()
    }

    private fun runOfflineNetraTranslation() {
        val sourceSegments = lastOfflineAsrSegments
        if (sourceSegments.isEmpty()) {
            updateStatus(getString(R.string.offline_translation_no_transcript))
            return
        }
        if (!offlineTranslationReady || !OfflineNetraTranslationModelStore.isInstalled(this)) {
            updateStatus(getString(R.string.offline_translation_not_downloaded))
            return
        }

        offlineTranslationCancelled = false
        offlineTranslateButton.isEnabled = false
        offlineTranslationCancelButton.isEnabled = true
        translationDownloadButton.isEnabled = false
        translationModelStatus.text = getString(R.string.offline_translation_running)
        transcriptView.text = getString(R.string.offline_translation_running)
        updateStatus(getString(R.string.offline_translation_running))

        Thread {
            val result = runCatching {
                val input = sourceSegments.map {
                    OfflineNetraTranslationEngine.SourceSegment(
                        startMs = it.startMs,
                        endMs = it.endMs,
                        text = it.text
                    )
                }
                OfflineNetraTranslationEngine(this).use { engine ->
                    engine.translateSegments(input) { offlineTranslationCancelled }
                }
            }
            runOnUiThread {
                result.onSuccess { translated ->
                    transcriptView.text = buildString {
                        append(getString(R.string.offline_translation_result_title))
                        translated.forEach { segment ->
                            append("\n\n")
                            append(String.format(Locale.US, "[%.1f–%.1f]", segment.startMs / 1000.0, segment.endMs / 1000.0))
                            append("\n")
                            append(getString(R.string.offline_translation_source_label))
                            append(segment.sourceText)
                            append("\n")
                            append(getString(R.string.offline_translation_target_label))
                            append(segment.translatedText.ifBlank {
                                getString(R.string.offline_translation_empty_segment)
                            })
                        }
                        append("\n\n")
                        append(getString(R.string.offline_translation_privacy_note))
                    }
                    translationModelStatus.text = getString(R.string.offline_translation_complete)
                    updateStatus(getString(R.string.offline_translation_complete))
                    speakTranscriptButton.isEnabled = systemTtsReady
                }.onFailure { error ->
                    val cancelled = error is java.util.concurrent.CancellationException
                    translationModelStatus.text = getString(
                        if (cancelled) R.string.offline_translation_cancelled
                        else R.string.offline_translation_failed_detail,
                        error.message ?: error.javaClass.simpleName
                    )
                    if (cancelled) transcriptView.text = getString(R.string.offline_translation_cancelled)
                    updateStatus(
                        getString(
                            if (cancelled) R.string.offline_translation_cancelled
                            else R.string.offline_translation_failed
                        )
                    )
                }
                offlineTranslateButton.isEnabled =
                    offlineTranslationReady && lastOfflineAsrSegments.isNotEmpty()
                offlineTranslationCancelButton.isEnabled = false
                translationDownloadButton.isEnabled =
                    !OfflineNetraTranslationModelStore.isInstalled(this@MainActivity)
            }
        }.start()
    }

    private fun acceptVideoUri(uri: Uri, intentMimeType: String?): Boolean {
        val scheme = uri.scheme?.lowercase()
        if (scheme != "content" && scheme != "file") {
            updateStatus(getString(R.string.status_invalid_video))
            return false
        }

        val resolvedMimeType = runCatching { contentResolver.getType(uri) }.getOrNull()
        val mimeType = resolvedMimeType ?: intentMimeType
        if (mimeType.isNullOrBlank() || !mimeType.startsWith("video/", ignoreCase = true)) {
            updateStatus(getString(R.string.status_invalid_video))
            return false
        }
        return true
    }

    private fun persistReadPermissionIfAvailable(uri: Uri, intentFlags: Int) {
        val hasReadGrant = intentFlags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0
        val hasPersistableGrant = intentFlags and Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION != 0
        if (!hasReadGrant || !hasPersistableGrant) return

        runCatching {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun getSharedStreamUri(incoming: Intent): Uri? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            incoming.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            incoming.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
        }
    }

    private fun transcribeSelectedVideoAudio() {
        val uri = selectedVideoUri ?: run { updateStatus(getString(R.string.backend_no_video)); return }
        val cloudAllowed = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getBoolean(PREF_CLOUD_PROCESSING_ALLOWED, false)
        if (!cloudAllowed) { updateStatus(getString(R.string.backend_cloud_setting_required)); return }
        if (!cloudJobConsent.isChecked) { updateStatus(getString(R.string.backend_consent_required)); return }
        val baseUrl = backendUrlInput.text.toString().trim()
        val token = backendTokenInput.text.toString()
        backendTokenInput.text.clear()
        if (baseUrl.isBlank() || token.isBlank()) { updateStatus(getString(R.string.backend_credentials_required)); return }
        transcribeButton.isEnabled = false
        lastTranscriptResponse = null
        translateTranscriptButton.isEnabled = false
        cloudJobConsent.isChecked = false
        transcriptView.text = getString(R.string.backend_processing)
        updateStatus(getString(R.string.backend_extracting_audio))
        Thread {
            try {
                val pcmOutput = com.kula.aivideodescriber.audio.PcmTimelineAssembler(CLOUD_SAMPLE_RATE_HZ, MAX_CLOUD_PCM_BYTES)
                val decodeResult = AndroidPcmAudioDecoder().decode(
                    this, uri,
                    limits = AudioDecodeLimits(maxDurationMs = MAX_CLOUD_AUDIO_DURATION_MS, maxCompressedBytes = MAX_CLOUD_COMPRESSED_BYTES, maxPcmBytes = MAX_CLOUD_PCM_BYTES),
                    isCancelled = { Thread.currentThread().isInterrupted }
                ) { chunk ->
                    val normalized = PcmAudioNormalizer.normalize(chunk, CLOUD_SAMPLE_RATE_HZ)
                    pcmOutput.append(normalized)
                }
                val pcm = pcmOutput.toByteArray()
                if (pcm.isEmpty()) throw IllegalStateException("No decodable audio was found.")
                val wav = createMonoPcmWav(pcm, CLOUD_SAMPLE_RATE_HZ)
                val durationMs = pcm.size.toLong() * 1000L / (CLOUD_SAMPLE_RATE_HZ * 2L)
                val response = BackendSpeechClient.transcribe(baseUrl, token, wav, durationMs, CLOUD_CONSENT_NOTICE_VERSION)
                runOnUiThread {
                    lastTranscriptResponse = response
                    translateTranscriptButton.isEnabled = true
                    transcriptView.text = formatTranscriptResponse(response)
                    updateStatus(if (decodeResult.complete) getString(R.string.backend_complete) else getString(R.string.backend_partial_audio, decodeResult.stopReason.name))
                }
            } catch (error: Exception) {
                runOnUiThread {
                    transcriptView.text = getString(R.string.backend_failed_detail, error.message ?: "Unknown error")
                    updateStatus(getString(R.string.backend_failed))
                }
            } finally { runOnUiThread { transcribeButton.isEnabled = selectedVideoUri != null } }
        }.start()
    }

    private fun translateTranscriptToKhmer() {
        val rawTranscript = lastTranscriptResponse
            ?: run { updateStatus(getString(R.string.backend_translation_no_transcript)); return }
        val cloudAllowed = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .getBoolean(PREF_CLOUD_PROCESSING_ALLOWED, false)
        if (!cloudAllowed) {
            updateStatus(getString(R.string.backend_cloud_setting_required))
            return
        }
        if (!translationConsent.isChecked) {
            updateStatus(getString(R.string.backend_translation_consent_required))
            return
        }
        val baseUrl = backendUrlInput.text.toString().trim()
        val token = backendTokenInput.text.toString()
        backendTokenInput.text.clear()
        if (baseUrl.isBlank() || token.isBlank()) {
            updateStatus(getString(R.string.backend_credentials_required))
            return
        }
        translateTranscriptButton.isEnabled = false
        translationConsent.isChecked = false
        transcriptView.text = getString(R.string.backend_translation_processing)
        updateStatus(getString(R.string.backend_translation_processing))
        Thread {
            val result = runCatching {
                val transcript = JSONObject(rawTranscript).optJSONObject("transcript")
                    ?: throw IllegalArgumentException("No transcript data is available.")
                val explicitAllowed = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                    .getBoolean(PREF_EXPLICIT_WORDING, false)
                BackendTranslationClient.translate(
                    baseUrl = baseUrl,
                    bearerToken = token,
                    transcript = transcript,
                    consentNoticeVersion = CLOUD_CONSENT_NOTICE_VERSION,
                    neutralKhmer = true,
                    preserveExplicitLanguage = explicitAllowed
                )
            }
            runOnUiThread {
                result.onSuccess { response ->
                    transcriptView.text = formatKhmerTranslationResponse(response)
                    updateStatus(getString(R.string.backend_translation_complete))
                }.onFailure { error ->
                    transcriptView.text = getString(
                        R.string.backend_translation_failed_detail,
                        error.message ?: error.javaClass.simpleName
                    )
                    updateStatus(getString(R.string.backend_translation_failed))
                }
                translateTranscriptButton.isEnabled = lastTranscriptResponse != null
            }
        }.start()
    }

    private fun formatKhmerTranslationResponse(response: String): String {
        val root = JSONObject(response)
        check(root.optBoolean("translation_executed")) {
            "Backend did not confirm translation."
        }
        val segments = root.optJSONArray("translations")
            ?: throw IllegalStateException("No translated segments were returned.")
        val lines = mutableListOf<String>()
        for (index in 0 until segments.length()) {
            val segment = segments.optJSONObject(index) ?: continue
            val translated = segment.optString("translated_text").trim()
            if (translated.isNotEmpty()) {
                val seconds = segment.optLong("start_ms", 0L).coerceAtLeast(0L) / 1000L
                val minutes = seconds / 60L
                val remainingSeconds = seconds % 60L
                lines += String.format(Locale.ROOT, "[%02d:%02d] %s", minutes, remainingSeconds, translated)
            }
        }
        return lines.ifEmpty { listOf(getString(R.string.backend_no_speech_detected)) }
            .joinToString("\n")
    }

    private fun formatTranscriptResponse(response: String): String {
        return runCatching {
            val root = JSONObject(response)
            val transcript = root.optJSONObject("transcript")
                ?: return@runCatching response
            val segments = transcript.optJSONArray("segments")
            val lines = mutableListOf<String>()
            if (segments != null) {
                for (index in 0 until segments.length()) {
                    val segment = segments.optJSONObject(index) ?: continue
                    val text = segment.optString("text").trim()
                    if (text.isNotEmpty()) {
                        lines += text
                    }
                }
            }
            val languages = transcript.optJSONArray("detected_languages")
            val languageLabels = mutableListOf<String>()
            if (languages != null) {
                for (index in 0 until languages.length()) {
                    languages.optString(index).takeIf { it.isNotBlank() }?.let(languageLabels::add)
                }
            }
            buildString {
                append(getString(R.string.backend_chunk_timing_note))
                append("\n\n")
                if (languageLabels.isNotEmpty()) {
                    append(getString(R.string.backend_detected_languages, languageLabels.joinToString(", ")))
                    append("\n\n")
                }
                append(if (lines.isEmpty()) getString(R.string.backend_no_speech_detected) else lines.joinToString("\n"))
            }
        }.getOrElse { response }
    }

    private fun createMonoPcmWav(pcm: ByteArray, sampleRateHz: Int): ByteArray {
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII)); header.putInt(36 + pcm.size)
        header.put("WAVE".toByteArray(Charsets.US_ASCII)); header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16); header.putShort(1); header.putShort(1); header.putInt(sampleRateHz)
        header.putInt(sampleRateHz * 2); header.putShort(2); header.putShort(16)
        header.put("data".toByteArray(Charsets.US_ASCII)); header.putInt(pcm.size)
        return header.array() + pcm
    }

    private fun updateStatus(message: String) {
        statusView.text = message
        statusView.sendAccessibilityEvent(AccessibilityEvent.TYPE_ANNOUNCEMENT)
    }
}
