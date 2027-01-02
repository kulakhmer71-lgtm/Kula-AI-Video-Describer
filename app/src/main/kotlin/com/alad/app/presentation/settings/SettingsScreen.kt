package com.kula.audiodubbing.presentation.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import com.kula.audiodubbing.R
import com.kula.audiodubbing.data.repository.UserPreferencesRepository
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit = {},
    onNavigateToAbout: () -> Unit = {}
) {
    val uriHandler = LocalUriHandler.current
    val savedMessage = stringResource(R.string.settings_saved)
    val backLabel = stringResource(R.string.back)
    val showKeyLabel = stringResource(R.string.show)
    val hideKeyLabel = stringResource(R.string.hide)
    val dualSubtitleLabel = stringResource(R.string.dual_subtitles)
    val apiKey by viewModel.userApiKey.collectAsState()
    val selectedMode by viewModel.dubbingMode.collectAsState()
    val showDualSubtitles by viewModel.showDualSubtitles.collectAsState()
    val selectedAiModel by viewModel.aiModel.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var apiKeyVisible by remember { mutableStateOf(false) }
    var selectedSection by rememberSaveable { mutableStateOf("") }

    val pageTitle = when (selectedSection) {
        "general" -> stringResource(R.string.settings_group_general)
        "connection" -> stringResource(R.string.settings_group_connection)
        "model" -> stringResource(R.string.settings_group_model)
        "audio" -> stringResource(R.string.settings_group_audio)
        "translation" -> stringResource(R.string.settings_group_translation)
        "subtitles" -> stringResource(R.string.settings_group_subtitles)
        else -> stringResource(R.string.settings)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(pageTitle, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(
                        onClick = { if (selectedSection.isNotEmpty()) selectedSection = "" else onBack() },
                        modifier = Modifier.semantics { contentDescription = backLabel }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = Color.Transparent
    ) { insets ->
        Column(
            Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (selectedSection.isEmpty()) {
                SettingsNavigationItem(stringResource(R.string.settings_group_general), stringResource(R.string.settings_general_summary)) { selectedSection = "general" }
                SettingsNavigationItem(stringResource(R.string.settings_group_connection), stringResource(R.string.settings_connection_summary)) { selectedSection = "connection" }
                SettingsNavigationItem(stringResource(R.string.settings_group_model), stringResource(R.string.settings_model_summary)) { selectedSection = "model" }
                SettingsNavigationItem(stringResource(R.string.settings_group_audio), stringResource(R.string.settings_audio_summary)) { selectedSection = "audio" }
                SettingsNavigationItem(stringResource(R.string.settings_group_translation), stringResource(R.string.settings_translation_summary)) { selectedSection = "translation" }
                SettingsNavigationItem(stringResource(R.string.settings_group_subtitles), stringResource(R.string.settings_subtitles_summary)) { selectedSection = "subtitles" }
                OutlinedButton(onClick = onNavigateToAbout, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)) {
                    Text(stringResource(R.string.about_app), fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = {
                        viewModel.saveSettings()
                        scope.launch { snackbarHostState.showSnackbar(savedMessage) }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                ) {
                    Text(stringResource(R.string.save_settings), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            } else {
                when (selectedSection) {
                    "general" -> {
                        Text(stringResource(R.string.app_language), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
                        Text(stringResource(R.string.app_language_desc), style = MaterialTheme.typography.bodySmall)
                        val appLanguage = AppCompatDelegate.getApplicationLocales().toLanguageTags().substringBefore('-').ifBlank { "system" }
                        AppLanguageChoice(stringResource(R.string.language_system), appLanguage == "system") {
                            AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
                        }
                        AppLanguageChoice(stringResource(R.string.language_khmer), appLanguage == "km") {
                            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("km"))
                        }
                        AppLanguageChoice(stringResource(R.string.language_english), appLanguage == "en") {
                            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("en"))
                        }
                    }
                    "connection" -> {
                        Text(stringResource(R.string.gemini_api_key), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
                        OutlinedTextField(
                            value = apiKey,
                            onValueChange = viewModel::updateApiKey,
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(stringResource(R.string.gemini_api_key)) },
                            placeholder = { Text(stringResource(R.string.api_key_hint)) },
                            singleLine = true,
                            visualTransformation = if (apiKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { apiKeyVisible = !apiKeyVisible }, modifier = Modifier.semantics {
                                    contentDescription = if (apiKeyVisible) hideKeyLabel else showKeyLabel
                                }) {
                                    Icon(if (apiKeyVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility, contentDescription = null)
                                }
                            }
                        )
                        Text(stringResource(R.string.api_key_guide), style = MaterialTheme.typography.bodyMedium)
                        OutlinedButton(onClick = { uriHandler.openUri("https://aistudio.google.com/app/apikey") }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Text(stringResource(R.string.get_api_key))
                        }
                    }
                    "model" -> {
                        Text(stringResource(R.string.ai_model), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
                        Text(stringResource(R.string.ai_model_desc), style = MaterialTheme.typography.bodyMedium)
                        ChoiceRow(
                            stringResource(R.string.ai_model_legacy),
                            selectedAiModel == UserPreferencesRepository.MODEL_GEMINI_35
                        ) { viewModel.updateAiModel(UserPreferencesRepository.MODEL_GEMINI_35) }
                        ChoiceRow(
                            stringResource(R.string.ai_model_latest),
                            selectedAiModel == UserPreferencesRepository.MODEL_GEMINI_4
                        ) { viewModel.updateAiModel(UserPreferencesRepository.MODEL_GEMINI_4) }
                    }
                    "audio" -> {
                        Text(stringResource(R.string.voice_persona), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
                        Text(stringResource(R.string.voice_persona_desc), style = MaterialTheme.typography.bodyMedium)
                    }
                    "translation" -> {
                        Text(stringResource(R.string.dubbing_mode), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
                        listOf(
                            "HYBRID" to R.string.mode_hybrid,
                            "AUDIO_ONLY" to R.string.mode_audio_only,
                            "SUBTITLE_ONLY" to R.string.mode_subtitle_only
                        ).forEach { (id, label) ->
                            ChoiceRow(stringResource(label), selectedMode == id) { viewModel.updateDubbingMode(id) }
                        }
                    }
                    "subtitles" -> {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(stringResource(R.string.dual_subtitles), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                Text(stringResource(R.string.dual_subtitles_desc), style = MaterialTheme.typography.bodySmall)
                            }
                            Switch(checked = showDualSubtitles, onCheckedChange = viewModel::updateShowDualSubtitles,
                                modifier = Modifier.semantics { contentDescription = dualSubtitleLabel })
                        }
                    }
                }
                Button(
                    onClick = {
                        viewModel.saveSettings()
                        scope.launch { snackbarHostState.showSnackbar(savedMessage) }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                ) {
                    Text(stringResource(R.string.save_settings), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SettingsNavigationItem(title: String, description: String, onClick: () -> Unit) {
    ElevatedCard(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {}
    ) {
        Column(
            Modifier.fillMaxWidth().heightIn(min = 76.dp).padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AppLanguageChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun ChoiceRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}
