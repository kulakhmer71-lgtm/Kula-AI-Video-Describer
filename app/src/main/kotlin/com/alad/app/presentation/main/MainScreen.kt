package com.kula.audiodubbing.presentation.main

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kula.audiodubbing.R
import com.kula.audiodubbing.core.service.OverlayWidgetService
import com.kula.audiodubbing.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: MainViewModel,
    currentHour: Int,
    onNavigateToSettings: () -> Unit,
    onConnectClicked: () -> Unit,
    onDisconnectClicked: () -> Unit
) {
    val isConnected by viewModel.isConnected.collectAsState()
    val statusMessage by viewModel.statusMessage.collectAsState()
    val audioAmplitude by viewModel.audioAmplitude.collectAsState()
    val liveSubtitleText by viewModel.liveSubtitleText.collectAsState()
    val liveSourceSubtitleText by viewModel.liveSourceSubtitleText.collectAsState()
    val showDualSubtitles by viewModel.showDualSubtitles.collectAsState()
    val dubbingMode by viewModel.dubbingMode.collectAsState()
    val targetLang by viewModel.targetLang.collectAsState()
    val targetDialect by viewModel.targetDialect.collectAsState()
    val dubbingVol by viewModel.dubbingVolume.collectAsState()
    val isDubbingMuted by viewModel.isDubbingMuted.collectAsState()
    val originalVol by viewModel.originalVolumeRatio.collectAsState()
    val isOriginalMuted by viewModel.isOriginalMuted.collectAsState()
    val widgetActive by OverlayWidgetService.isWidgetActive.collectAsState()

    val context = LocalContext.current
    var languageExpanded by remember { mutableStateOf(false) }
    var dialectExpanded by remember { mutableStateOf(false) }
    var languageSearch by remember { mutableStateOf("") }

    val languageName = supportedLanguages.firstOrNull { it.first == targetLang }?.second ?: targetLang
    val dialects = supportedDialects[targetLang.substringBefore("-")] ?: emptyList()
    val dialectName = dialects.firstOrNull { it.code.equals(targetDialect, true) }?.displayName
        ?: stringResource(R.string.standard_dialect)

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.foundation.Image(
                            painter = painterResource(R.drawable.ic_kula_audio_dubbing),
                            contentDescription = null,
                            modifier = Modifier.size(38.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(stringResource(R.string.app_name), fontWeight = FontWeight.Bold)
                            Text(
                                stringResource(R.string.app_tagline),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = onNavigateToSettings,
                        modifier = Modifier.semantics { contentDescription = context.getString(R.string.settings) }
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = null)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = Color.Transparent
                )
            )
        },
        containerColor = Color.Transparent
    ) { insets ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val welcomeResource = when (currentHour) {
                in 5..11 -> R.string.welcome_morning
                12 -> R.string.welcome_noon
                in 13..17 -> R.string.welcome_afternoon
                in 18..20 -> R.string.welcome_evening
                else -> R.string.welcome_night
            }
            Text(
                text = stringResource(welcomeResource),
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
                    .semantics { heading() },
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.system_status),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() }
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            color = if (isConnected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                if (isConnected) stringResource(R.string.status_live) else stringResource(R.string.status_idle),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            if (isConnected) statusMessage.ifBlank { stringResource(R.string.status_connected) }
                            else stringResource(R.string.status_disconnected),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.semantics {
                                liveRegion = LiveRegionMode.Polite
                            }
                        )
                    }
                    if (isConnected) {
                        val levelPercent = (audioAmplitude.coerceIn(0f, 1f) * 100f).toInt()
                        Text(
                            stringResource(R.string.audio_input_level, levelPercent),
                            modifier = Modifier.semantics {
                                contentDescription = context.getString(R.string.audio_input_level, levelPercent)
                                heading()
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                        LinearProgressIndicator(
                            progress = audioAmplitude.coerceIn(0f, 1f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics {
                                    contentDescription = context.getString(R.string.audio_input_level, levelPercent)
                                    progressBarRangeInfo = ProgressBarRangeInfo(audioAmplitude.coerceIn(0f, 1f), 0f..1f)
                                }
                        )
                    }
                }
            }

            if (isConnected && dubbingMode != com.kula.audiodubbing.data.repository.UserPreferencesRepository.MODE_AUDIO_ONLY && (liveSubtitleText.isNotBlank() || (showDualSubtitles && liveSourceSubtitleText.isNotBlank()))) {
                ElevatedCard(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            stringResource(R.string.live_subtitles),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.semantics { heading() }
                        )
                        if (showDualSubtitles && liveSourceSubtitleText.isNotBlank()) {
                            Text(liveSourceSubtitleText, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (liveSubtitleText.isNotBlank()) {
                            Text(
                                liveSubtitleText,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                            )
                        }
                    }
                }
            }

            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        stringResource(R.string.target_dubbing_language),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() }
                    )
                    ExposedDropdownMenuBox(
                        expanded = languageExpanded,
                        onExpandedChange = { languageExpanded = it }
                    ) {
                        OutlinedTextField(
                            value = if (languageExpanded) languageSearch else languageName,
                            onValueChange = { languageSearch = it },
                            readOnly = false,
                            singleLine = true,
                            label = { Text(stringResource(R.string.select_language)) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = languageExpanded) },
                            modifier = Modifier.menuAnchor().fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors()
                        )
                        ExposedDropdownMenu(
                            expanded = languageExpanded,
                            onDismissRequest = {
                                languageExpanded = false
                                languageSearch = ""
                            }
                        ) {
                            val matches = supportedLanguages.filter {
                                it.second.contains(languageSearch, ignoreCase = true) ||
                                    it.first.equals(languageSearch, ignoreCase = true)
                            }
                            if (matches.isEmpty()) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.no_results_found)) },
                                    onClick = { languageExpanded = false }
                                )
                            } else {
                                matches.forEach { (code, name) ->
                                    DropdownMenuItem(
                                        text = { Text(name) },
                                        onClick = {
                                            viewModel.updateTargetLang(code)
                                            languageExpanded = false
                                            languageSearch = ""
                                        },
                                        modifier = Modifier.semantics {
                                            if (code == targetLang) selected = true
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (dialects.isNotEmpty()) {
                        ExposedDropdownMenuBox(
                            expanded = dialectExpanded,
                            onExpandedChange = { dialectExpanded = it }
                        ) {
                            OutlinedTextField(
                                value = dialectName,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text(stringResource(R.string.select_dialect)) },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dialectExpanded) },
                                modifier = Modifier.menuAnchor().fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = dialectExpanded,
                                onDismissRequest = { dialectExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.standard_dialect)) },
                                    onClick = {
                                        viewModel.updateTargetDialect("")
                                        dialectExpanded = false
                                    }
                                )
                                dialects.forEach { dialect ->
                                    DropdownMenuItem(
                                        text = { Text(dialect.displayName) },
                                        onClick = {
                                            viewModel.updateTargetDialect(dialect.code)
                                            dialectExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(R.string.audio_mixer),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(stringResource(R.string.volume_description), style = MaterialTheme.typography.bodySmall)
                    VolumeControl(
                        label = stringResource(R.string.dubbed_voice_volume),
                        value = dubbingVol,
                        muted = isDubbingMuted,
                        muteLabel = stringResource(if (isDubbingMuted) R.string.unmute_dubbing else R.string.mute_dubbing),
                        onValueChange = viewModel::setDubbingVolume,
                        onMute = viewModel::toggleDubbingMute
                    )
                    HorizontalDivider()
                    VolumeControl(
                        label = stringResource(R.string.original_media_volume),
                        value = originalVol,
                        muted = isOriginalMuted,
                        muteLabel = stringResource(if (isOriginalMuted) R.string.unmute_original else R.string.mute_original),
                        onValueChange = viewModel::setOriginalVolumeRatio,
                        onMute = viewModel::toggleOriginalMute
                    )
                }
            }

            ElevatedCard(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            stringResource(R.string.floating_widget),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            if (Settings.canDrawOverlays(context)) stringResource(R.string.enable_overlay)
                            else stringResource(R.string.grant_permission_widget),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = widgetActive,
                        onCheckedChange = {
                            if (!Settings.canDrawOverlays(context)) {
                                val intent = Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                )
                                context.startActivity(intent)
                            } else {
                                val intent = Intent(context, OverlayWidgetService::class.java)
                                if (widgetActive) context.stopService(intent)
                                else context.startService(intent)
                            }
                        },
                        modifier = Modifier.semantics {
                            contentDescription = context.getString(R.string.floating_widget)
                        }
                    )
                }
            }

            Button(
                onClick = if (isConnected) onDisconnectClicked else onConnectClicked,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isConnected) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            ) {
                Icon(
                    if (isConnected) Icons.Default.Stop else Icons.Default.PlayArrow,
                    contentDescription = null
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    if (isConnected) stringResource(R.string.btn_stop) else stringResource(R.string.btn_start),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun VolumeControl(
    label: String,
    value: Float,
    muted: Boolean,
    muteLabel: String,
    onValueChange: (Float) -> Unit,
    onMute: () -> Unit
) {
    val accessibleState = if (muted) stringResource(R.string.muted_state) else stringResource(R.string.volume_percent, (value * 100).toInt())
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
            Text(if (muted) "0%" else "${(value * 100).toInt()}%", fontWeight = FontWeight.Bold)
            IconButton(
                onClick = onMute,
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .semantics {
                        contentDescription = muteLabel
                        stateDescription = accessibleState
                    }
            ) {
                Icon(
                    if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = null
                )
            }
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = 0f..1f,
            modifier = Modifier.fillMaxWidth().semantics {
                contentDescription = label
                stateDescription = accessibleState
            }
        )
    }
}
