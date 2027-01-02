package com.kula.audiodubbing.presentation.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    val selectedVoice by viewModel.voicePersona.collectAsState()
    val selectedMode by viewModel.dubbingMode.collectAsState()
    val showDualSubtitles by viewModel.showDualSubtitles.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var apiKeyVisible by remember { mutableStateOf(false) }
    var expandedSection by remember { mutableStateOf("general") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.semantics { contentDescription = backLabel }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { insets ->
        Column(
            Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SettingsCategory(
                title = stringResource(R.string.settings_group_general),
                description = stringResource(R.string.settings_general_summary),
                expanded = expandedSection == "general",
                onClick = { expandedSection = if (expandedSection == "general") "" else "general" }
            ) {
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

            SettingsCategory(
                title = stringResource(R.string.settings_group_connection),
                description = stringResource(R.string.settings_connection_summary),
                expanded = expandedSection == "connection",
                onClick = { expandedSection = if (expandedSection == "connection") "" else "connection" }
            ) {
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

            SettingsCategory(
                title = stringResource(R.string.settings_group_audio),
                description = stringResource(R.string.settings_audio_summary),
                expanded = expandedSection == "audio",
                onClick = { expandedSection = if (expandedSection == "audio") "" else "audio" }
            ) {
                Text(stringResource(R.string.voice_persona), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
                Text(stringResource(R.string.voice_persona_desc), style = MaterialTheme.typography.bodySmall)
                listOf(
                    "Puck" to R.string.voice_puck,
                    "Charon" to R.string.voice_charon,
                    "Aoede" to R.string.voice_aoede,
                    "Fenrir" to R.string.voice_fenrir,
                    "Kore" to R.string.voice_kore
                ).forEach { (id, label) ->
                    ChoiceRow(stringResource(label), selectedVoice == id) { viewModel.updateVoicePersona(id) }
                }
            }

            SettingsCategory(
                title = stringResource(R.string.settings_group_translation),
                description = stringResource(R.string.settings_translation_summary),
                expanded = expandedSection == "translation",
                onClick = { expandedSection = if (expandedSection == "translation") "" else "translation" }
            ) {
                Text(stringResource(R.string.dubbing_mode), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
                listOf(
                    "HYBRID" to R.string.mode_hybrid,
                    "AUDIO_ONLY" to R.string.mode_audio_only,
                    "SUBTITLE_ONLY" to R.string.mode_subtitle_only
                ).forEach { (id, label) ->
                    ChoiceRow(stringResource(label), selectedMode == id) { viewModel.updateDubbingMode(id) }
                }
            }

            SettingsCategory(
                title = stringResource(R.string.settings_group_subtitles),
                description = stringResource(R.string.settings_subtitles_summary),
                expanded = expandedSection == "subtitles",
                onClick = { expandedSection = if (expandedSection == "subtitles") "" else "subtitles" }
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(R.string.dual_subtitles), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.dual_subtitles_desc), style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = showDualSubtitles, onCheckedChange = viewModel::updateShowDualSubtitles,
                        modifier = Modifier.semantics { contentDescription = dualSubtitleLabel })
                }
            }

            SettingsCategory(
                title = stringResource(R.string.settings_group_accessibility),
                description = stringResource(R.string.settings_accessibility_summary),
                expanded = expandedSection == "accessibility",
                onClick = { expandedSection = if (expandedSection == "accessibility") "" else "accessibility" }
            ) {
                Text(stringResource(R.string.settings_accessibility_content), style = MaterialTheme.typography.bodyLarge, lineHeight = 25.sp)
            }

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
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SettingsCategory(
    title: String,
    description: String,
    expanded: Boolean,
    onClick: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 76.dp).clickable(onClick = onClick)
                    .semantics(mergeDescendants = true) { role = Role.Button },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f).padding(start = 18.dp, top = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
                    Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onClick, modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)) {
                    Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = if (expanded) "Collapse $title" else "Expand $title")
                }
            }
            if (expanded) {
                HorizontalDivider()
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
            }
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
