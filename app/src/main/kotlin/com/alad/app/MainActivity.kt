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
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import java.util.Locale
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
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

class MainActivity : AppCompatActivity() {

    private lateinit var mainViewModel: MainViewModel
    
    private val screenCaptureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            startDubbingService(result.resultCode, result.data!!)
            mainViewModel.updateStatus("Connected")
        } else {
            Toast.makeText(this, getString(R.string.permission_capture_denied), Toast.LENGTH_SHORT).show()
            mainViewModel.updateStatus("Disconnected")
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val audioGranted = permissions[Manifest.permission.RECORD_AUDIO] == true
        if (audioGranted) {
            launchScreenCapture()
        } else {
            Toast.makeText(this, getString(R.string.permission_audio_required), Toast.LENGTH_SHORT).show()
            mainViewModel.updateStatus("Disconnected")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        val repository = UserPreferencesRepository(applicationContext)
        
        setContent {
            com.kula.audiodubbing.ui.theme.ALADTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    var currentScreen by remember { mutableStateOf("MAIN") }
                    
                    when (currentScreen) {
                        "MAIN" -> {
                            mainViewModel = viewModel(
                                factory = MainViewModelFactory(repository)
                            )
                            MainScreen(
                                viewModel = mainViewModel,
                                onNavigateToSettings = { currentScreen = "SETTINGS" },
                                onConnectClicked = { checkPermissionsAndConnect() },
                                onDisconnectClicked = { stopDubbingService() }
                            )
                        }
                        "SETTINGS" -> {
                            val settingsViewModel: SettingsViewModel = viewModel(
                                factory = SettingsViewModelFactory(repository)
                            )
                            val localeTag = AppCompatDelegate.getApplicationLocales().toLanguageTags()
                                .substringBefore(",").substringBefore("-")
                            val currentLanguage = localeTag.ifBlank {
                                if (Locale.getDefault().language == "km") "km" else "en"
                            }
                            SettingsScreen(
                                viewModel = settingsViewModel,
                                appLanguage = currentLanguage,
                                onAppLanguageChange = { language ->
                                    AppCompatDelegate.setApplicationLocales(
                                        LocaleListCompat.forLanguageTags(language)
                                    )
                                },
                                onBack = { currentScreen = "MAIN" }
                            )
                        }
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
