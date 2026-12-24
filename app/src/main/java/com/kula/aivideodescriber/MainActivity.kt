package com.kula.aivideodescriber

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.VideoView
import android.widget.Switch

class MainActivity : Activity() {

    private lateinit var statusView: TextView
    private lateinit var videoPreview: VideoView
    private lateinit var playVideoButton: Button
    private lateinit var pauseVideoButton: Button
    private var selectedVideoUri: Uri? = null

    companion object {
        private const val REQUEST_VIDEO = 1001
        private const val STATE_SELECTED_VIDEO_URI = "selected_video_uri"
        private const val PREFS_NAME = "video_describer_settings"
        private const val PREF_ADULT_SCENE_DESCRIPTIONS = "describe_adult_scenes"
        private const val PREF_CLOUD_PROCESSING_ALLOWED = "cloud_processing_allowed"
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

        statusView = TextView(this).apply {
            text = getString(R.string.status_ready)
            textSize = 16f
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            setPadding(0, 28, 0, 0)
        }

        root.addView(heading)
        root.addView(description)
        root.addView(selectButton)
        root.addView(videoPreview, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            (200 * resources.displayMetrics.density).toInt()
        ))
        root.addView(playVideoButton)
        root.addView(pauseVideoButton)
        root.addView(cloudProcessingSetting)
        root.addView(cloudProcessingHelp)
        root.addView(adultSceneSetting)
        root.addView(adultSceneHelp)
        root.addView(statusView)
        setContentView(root)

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
        super.onDestroy()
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
        if (videoPreview.isPlaying) videoPreview.stopPlayback()
        videoPreview.visibility = View.VISIBLE
        playVideoButton.isEnabled = true
        pauseVideoButton.isEnabled = true
        videoPreview.setVideoURI(uri)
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

    private fun updateStatus(message: String) {
        statusView.text = message
        statusView.sendAccessibilityEvent(AccessibilityEvent.TYPE_ANNOUNCEMENT)
    }
}
