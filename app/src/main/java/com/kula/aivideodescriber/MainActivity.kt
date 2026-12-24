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

class MainActivity : Activity() {

    private lateinit var statusView: TextView
    private val requestVideo = 1001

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

        statusView = TextView(this).apply {
            text = getString(R.string.status_ready)
            textSize = 16f
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            setPadding(0, 28, 0, 0)
        }

        root.addView(heading)
        root.addView(description)
        root.addView(selectButton)
        root.addView(statusView)
        setContentView(root)

        handleIncomingIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun openVideoPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "video/*"
        }
        startActivityForResult(intent, requestVideo)
    }

    @Deprecated("Uses the platform activity-result callback for the initial foundation.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == requestVideo && resultCode == RESULT_OK) {
            val uri: Uri = data?.data ?: return
            try {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
                // Some document providers grant only temporary access.
            }
            updateStatus(getString(R.string.status_selected))
        }
    }

    private fun handleIncomingIntent(incoming: Intent?) {
        when (incoming?.action) {
            Intent.ACTION_SEND, Intent.ACTION_VIEW -> {
                val sharedUri = incoming.data ?: getSharedStreamUri(incoming)
                if (sharedUri != null) {
                    updateStatus(getString(R.string.status_shared))
                }
            }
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
