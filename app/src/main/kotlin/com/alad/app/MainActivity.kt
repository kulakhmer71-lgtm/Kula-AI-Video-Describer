package com.kula.audiodubbing

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.delay
import java.util.Calendar
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kula.audiodubbing.core.service.AudioDubbingForegroundService
import com.kula.audiodubbing.data.repository.UserPreferencesRepository
import com.kula.audiodubbing.presentation.main.MainScreen
import com.kula.audiodubbing.presentation.main.MainViewModel
import com.kula.audiodubbing.presentation.main.MainViewModelFactory
import com.kula.audiodubbing.presentation.settings.SettingsScreen
import com.kula.audiodubbing.presentation.settings.SettingsViewModel
import com.kula.audiodubbing.presentation.settings.SettingsViewModelFactory
import com.kula.audiodubbing.presentation.about.AboutScreen
import com.kula.audiodubbing.presentation.about.UsageGuideScreen
import com.kula.audiodubbing.presentation.about.DiagnosticLogScreen
import com.kula.audiodubbing.core.logging.AppLogRepository
import com.kula.audiodubbing.ui.theme.LocalTimePalette

class MainActivity : AppCompatActivity() {

    private lateinit var mainViewModel: MainViewModel
    
    private val screenCaptureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            AppLogRepository.record(applicationContext, "PERMISSION", "PLAYBACK_CAPTURE_PERMISSION_GRANTED", "Android MediaProjection permission granted")
            startDubbingService(result.resultCode, result.data!!)
            mainViewModel.updateStatus("Connected")
        } else {
            AppLogRepository.record(applicationContext, "PERMISSION", "PLAYBACK_CAPTURE_PERMISSION_DENIED", "Android MediaProjection permission denied")
            Toast.makeText(this, getString(R.string.permission_capture_denied), Toast.LENGTH_SHORT).show()
            mainViewModel.updateStatus("Disconnected")
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val audioGranted = permissions[Manifest.permission.RECORD_AUDIO] == true
        if (audioGranted) {
            AppLogRepository.record(applicationContext, "PERMISSION", "RECORD_AUDIO_PERMISSION_GRANTED", "Android permission granted")
            launchScreenCapture()
        } else {
            AppLogRepository.record(applicationContext, "PERMISSION", "RECORD_AUDIO_PERMISSION_DENIED", "Android permission denied")
            Toast.makeText(this, getString(R.string.permission_audio_required), Toast.LENGTH_SHORT).show()
            mainViewModel.updateStatus("Disconnected")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLogRepository.record(applicationContext, "APP", "APP_LAUNCH", "App started")
        
        val repository = UserPreferencesRepository(applicationContext)
        
        setContent {
            var currentHour by rememberSaveable { mutableIntStateOf(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) }
            var showExitDialog by rememberSaveable { mutableStateOf(false) }

            LaunchedEffect(Unit) {
                while (true) {
                    currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                    delay(30_000L)
                }
            }

            com.kula.audiodubbing.ui.theme.ALADTheme(hour = currentHour) {
                val timePalette = LocalTimePalette.current
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(timePalette.backgroundGradient)),
                    color = Color.Transparent
                ) {
                    var screenPath by rememberSaveable { mutableStateOf("MAIN") }
                    val backStack = screenPath.split("|")
                    val currentScreen = backStack.last()
                    BackHandler {
                        when {
                            backStack.size > 1 -> screenPath = screenPath.substringBeforeLast("|")
                            showExitDialog -> showExitDialog = false
                            else -> showExitDialog = true
                        }
                    }

                    if (showExitDialog) {
                        val goodbyeMessage = if (currentHour >= 21 || currentHour < 5) {
                            getString(R.string.goodbye_night)
                        } else {
                            getString(R.string.goodbye_day)
                        }
                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = { showExitDialog = false },
                            title = { androidx.compose.material3.Text(getString(R.string.thank_you_title)) },
                            text = { androidx.compose.material3.Text(goodbyeMessage) },
                            confirmButton = {
                                androidx.compose.material3.TextButton(onClick = {
                                    showExitDialog = false
                                    finish()
                                }) {
                                    androidx.compose.material3.Text(getString(R.string.exit_app))
                                }
                            },
                            dismissButton = {
                                androidx.compose.material3.TextButton(onClick = { showExitDialog = false }) {
                                    androidx.compose.material3.Text(getString(R.string.stay_in_app))
                                }
                            }
                        )
                    }
                    
                    when (currentScreen) {
                        "MAIN" -> {
                            mainViewModel = viewModel(
                                factory = MainViewModelFactory(repository)
                            )
                            MainScreen(
                                viewModel = mainViewModel,
                                currentHour = currentHour,
                                onNavigateToSettings = { if (backStack.lastOrNull() != "SETTINGS") screenPath = "$screenPath|SETTINGS" },
                                onConnectClicked = { checkPermissionsAndConnect() },
                                onDisconnectClicked = { stopDubbingService() }
                            )
                        }
                        "SETTINGS" -> {
                            val settingsViewModel: SettingsViewModel = viewModel(
                                factory = SettingsViewModelFactory(repository)
                            )
                            SettingsScreen(
                                viewModel = settingsViewModel,
                                onBack = { if (backStack.size > 1) screenPath = screenPath.substringBeforeLast("|") },
                                onNavigateToAbout = { if (backStack.lastOrNull() != "ABOUT") screenPath = "$screenPath|ABOUT" }
                            )
                        }
                        "ABOUT" -> AboutScreen(
                            onBack = { if (backStack.size > 1) screenPath = screenPath.substringBeforeLast("|") },
                            onOpenGuide = { if (backStack.lastOrNull() != "GUIDE") screenPath = "$screenPath|GUIDE" },
                            onOpenLogs = { if (backStack.lastOrNull() != "LOGS") screenPath = "$screenPath|LOGS" }
                        )
                        "LOGS" -> DiagnosticLogScreen(
                            onBack = { if (backStack.size > 1) screenPath = screenPath.substringBeforeLast("|") }
                        )
                        "GUIDE" -> UsageGuideScreen(
                            onBack = { if (backStack.size > 1) screenPath = screenPath.substringBeforeLast("|") }
                        )
                    }
                }
            }
        }
    }

    private fun checkPermissionsAndConnect() {
        val permissionsToRequest = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissionsToRequest.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        val missingPermissions = permissionsToRequest.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (missingPermissions.isEmpty()) {
            launchScreenCapture()
        } else {
            permissionLauncher.launch(missingPermissions.toTypedArray())
        }
    }

    private fun launchScreenCapture() {
        val mediaProjectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        screenCaptureLauncher.launch(mediaProjectionManager.createScreenCaptureIntent())
    }

    private fun startDubbingService(resultCode: Int, data: Intent) {
        val intent = Intent(this, AudioDubbingForegroundService::class.java).apply {
            action = AudioDubbingForegroundService.ACTION_START
            putExtra(AudioDubbingForegroundService.EXTRA_RESULT_CODE, resultCode)
            putExtra(AudioDubbingForegroundService.EXTRA_RESULT_DATA, data)
        }
        ContextCompat.startForegroundService(this, intent)
    }

    private fun stopDubbingService() {
        val intent = Intent(this, AudioDubbingForegroundService::class.java).apply {
            action = AudioDubbingForegroundService.ACTION_STOP
        }
        startService(intent) // stopService or passing ACTION_STOP is fine
        mainViewModel.updateStatus("Disconnected")
    }
}
