package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.SpeedMode
import com.example.ui.components.AcousticOrb
import com.example.ui.components.VoiceHistoryList
import com.example.ui.components.VoiceHistorySheet
import com.example.ui.components.VoiceSettingsSheet
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.DeepSlate
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldPulse
import com.example.ui.theme.GlassCard
import com.example.ui.theme.IndigoAura
import com.example.ui.theme.OfflineAmber
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.VoidObsidian
import com.example.voice.VoiceAiViewModel
import com.example.voice.VoiceDashboardState
import com.example.voice.VoiceStageState

private val QUICK_PROMPTS = listOf(
    "What time is it?" to true,
    "15% of 240" to true,
    "72°F to C" to true,
    "Explain black holes fast" to false,
    "Box breathing" to true
)

@Composable
fun VoiceStudioScreen(
    viewModel: VoiceAiViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current

    var showHistorySheet by rememberSaveable { mutableStateOf(false) }
    var showSettingsSheet by rememberSaveable { mutableStateOf(false) }
    var showKeyboardInput by rememberSaveable { mutableStateOf(false) }
    var showMicRationale by rememberSaveable { mutableStateOf(false) }
    var typedPrompt by rememberSaveable { mutableStateOf("") }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            showMicRationale = false
            viewModel.startListening()
        } else {
            showMicRationale = true
            showKeyboardInput = true
        }
    }

    val launchVoiceCapture: () -> Unit = {
        val hasAudioPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (hasAudioPermission) {
            viewModel.startListening()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    DisposableEffect(viewModel) {
        viewModel.startVoiceCaptureIfPermitted = {
            val hasAudioPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasAudioPermission) {
                viewModel.startListening()
            }
        }
        onDispose {
            viewModel.startVoiceCaptureIfPermitted = null
        }
    }

    val handleOrbTap: () -> Unit = {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        when {
            state.stage is VoiceStageState.Listening -> viewModel.stopListening()
            state.isSpeaking ||
                state.stage is VoiceStageState.Streaming ||
                state.stage is VoiceStageState.Thinking -> {
                viewModel.stopSpeakingOrCancel()
                launchVoiceCapture()
            }
            else -> launchVoiceCapture()
        }
    }

    val auraColor = when {
        state.stage is VoiceStageState.Error -> CoralAlert
        state.stage is VoiceStageState.Listening -> ElectricCyan
        state.isSpeaking || state.stage is VoiceStageState.Streaming -> EmeraldPulse
        !state.isOnline -> OfflineAmber
        else -> IndigoAura
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = VoidObsidian,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            auraColor.copy(alpha = 0.16f),
                            DeepSlate.copy(alpha = 0.85f),
                            VoidObsidian
                        ),
                        radius = 1200f
                    )
                )
        ) {
            val isWideScreen = maxWidth >= 760.dp

            Row(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    TopStudioHeader(
                        state = state,
                        isWideScreen = isWideScreen,
                        onToggleOffline = {
                            viewModel.setForceOfflineMode(!state.settings.forceOfflineMode)
                        },
                        onToggleSpeedMode = {
                            val next = if (state.settings.speedMode == SpeedMode.ULTRA_FAST) {
                                SpeedMode.BALANCED
                            } else {
                                SpeedMode.ULTRA_FAST
                            }
                            viewModel.setSpeedMode(next)
                        },
                        onOpenHistory = { showHistorySheet = true },
                        onOpenSettings = { showSettingsSheet = true }
                    )

                    AnimatedVisibility(visible = showMicRationale || state.statusBanner != null) {
                        val bannerMsg = if (showMicRationale) {
                            stringResource(R.string.mic_permission_rationale)
                        } else {
                            state.statusBanner.orEmpty()
                        }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 580.dp)
                                .padding(top = 8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = bannerMsg,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                if (showMicRationale) {
                                    TextButton(
                                        onClick = {
                                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    ) {
                                        Text(stringResource(R.string.mic_permission_grant))
                                    }
                                } else {
                                    TextButton(onClick = { viewModel.dismissBanner() }) {
                                        Text("OK")
                                    }
                                }
                            }
                        }
                    }

                    // Center stage: Orb + Live Transcript/Reply
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Spacer(modifier = Modifier.height(8.dp))

                        AcousticOrb(
                            stage = state.stage,
                            isOnline = state.isOnline,
                            isSpeaking = state.isSpeaking,
                            amplitude = state.amplitude,
                            onOrbClick = handleOrbTap,
                            orbSize = if (showKeyboardInput) 168.dp else 212.dp
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        LiveStageStatusPill(state = state)

                        Spacer(modifier = Modifier.height(14.dp))

                        LiveConversationCard(
                            state = state,
                            onReplay = { turn -> viewModel.replayTurn(turn) },
                            onStop = { viewModel.stopSpeakingOrCancel() },
                            onRetryOnline = { prompt -> viewModel.submitPrompt(prompt) }
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    // Quick starter chips + Bottom Dock
                    QuickPromptStrip(
                        isOnline = state.isOnline,
                        onSelectPrompt = { prompt ->
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.submitPrompt(prompt)
                        }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    AnimatedVisibility(
                        visible = showKeyboardInput,
                        enter = slideInVertically { it / 2 } + fadeIn(),
                        exit = slideOutVertically { it / 2 } + fadeOut()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 600.dp)
                                .padding(bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = typedPrompt,
                                onValueChange = { typedPrompt = it },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("prompt_text_input"),
                                placeholder = {
                                    Text(
                                        text = stringResource(R.string.hint_type_prompt),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(24.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = ElectricCyan,
                                    unfocusedBorderColor = OutlineSubtle,
                                    focusedContainerColor = DeepSlate,
                                    unfocusedContainerColor = DeepSlate
                                ),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(
                                    onSend = {
                                        if (typedPrompt.isNotBlank()) {
                                            viewModel.submitPrompt(typedPrompt)
                                            typedPrompt = ""
                                        }
                                    }
                                )
                            )
                            Surface(
                                shape = CircleShape,
                                color = ElectricCyan,
                                modifier = Modifier.size(52.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        if (typedPrompt.isNotBlank()) {
                                            viewModel.submitPrompt(typedPrompt)
                                            typedPrompt = ""
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .testTag("send_prompt_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = stringResource(R.string.cd_send_prompt),
                                        tint = VoidObsidian
                                    )
                                }
                            }
                        }
                    }

                    BottomVoiceDock(
                        isListening = state.stage is VoiceStageState.Listening,
                        isSpeakingOrActive = state.isSpeaking ||
                            state.stage is VoiceStageState.Streaming ||
                            state.stage is VoiceStageState.Thinking,
                        speakReplies = state.settings.speakReplies,
                        showKeyboardInput = showKeyboardInput,
                        onToggleKeyboard = { showKeyboardInput = !showKeyboardInput },
                        onMainMicClick = handleOrbTap,
                        onToggleVoiceOutput = { viewModel.toggleSpeakReplies() }
                    )
                }

                // Canonical two-pane side panel on Expanded / Tablet screens
                if (isWideScreen) {
                    Column(
                        modifier = Modifier
                            .width(340.dp)
                            .fillMaxHeight()
                            .background(DeepSlate.copy(alpha = 0.72f))
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.history_title),
                                style = MaterialTheme.typography.titleLarge
                            )
                            if (state.history.isNotEmpty()) {
                                TextButton(onClick = { viewModel.clearHistory() }) {
                                    Text("Clear")
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        VoiceHistoryList(
                            history = state.history,
                            isOnline = state.isOnline,
                            onReplay = { viewModel.replayTurn(it) },
                            onAskOnline = { viewModel.submitPrompt(it.userText) },
                            onDelete = { viewModel.deleteTurn(it) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }

    if (showHistorySheet) {
        VoiceHistorySheet(
            history = state.history,
            isOnline = state.isOnline,
            onDismiss = { showHistorySheet = false },
            onReplay = { viewModel.replayTurn(it) },
            onAskOnline = { viewModel.submitPrompt(it.userText) },
            onDelete = { viewModel.deleteTurn(it) },
            onClearAll = { viewModel.clearHistory() }
        )
    }

    if (showSettingsSheet) {
        VoiceSettingsSheet(
            settings = state.settings,
            onDismiss = { showSettingsSheet = false },
            onSpeedModeChange = { viewModel.setSpeedMode(it) },
            onSpeakRepliesChange = { viewModel.toggleSpeakReplies() },
            onSpeechRateChange = { viewModel.setSpeechRate(it) },
            onContinuousChange = { viewModel.setContinuousConversation(it) },
            onForceOfflineChange = { viewModel.setForceOfflineMode(it) }
        )
    }
}

@Composable
private fun TopStudioHeader(
    state: VoiceDashboardState,
    isWideScreen: Boolean,
    onToggleOffline: () -> Unit,
    onToggleSpeedMode: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
    ) {
        // Top row: Brand mark on left, "Made by Viraj Kumar Sinha" signature badge in the top-right corner
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (state.isOnline) EmeraldPulse else OfflineAmber)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            Surface(
                color = GlassCard.copy(alpha = 0.85f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .border(
                        width = 1.dp,
                        color = ElectricCyan.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(10.dp)
                    )
                    .testTag("creator_signature")
            ) {
                Text(
                    text = "Made by Viraj Kumar Sinha",
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Controls & telemetry pills
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val statusColor = if (state.isOnline) EmeraldPulse else OfflineAmber
                val statusText = when {
                    !state.isOnline -> stringResource(R.string.status_offline_local)
                    state.settings.speedMode == SpeedMode.ULTRA_FAST ->
                        stringResource(R.string.status_online_fast)
                    else -> stringResource(R.string.status_online_balanced)
                }

                Surface(
                    color = statusColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onToggleOffline)
                        .testTag("network_status_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (!state.isOnline) {
                                Icons.Rounded.CloudOff
                            } else if (state.settings.speedMode == SpeedMode.ULTRA_FAST) {
                                Icons.Rounded.Bolt
                            } else {
                                Icons.Rounded.AutoAwesome
                            },
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor
                        )
                    }
                }

                if (state.isOnline) {
                    Surface(
                        color = GlassCard,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onToggleSpeedMode)
                            .testTag("speed_toggle_pill")
                    ) {
                        Text(
                            text = if (state.settings.speedMode == SpeedMode.ULTRA_FAST) "0-Think" else "Balanced",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!isWideScreen) {
                    IconButton(
                        onClick = onOpenHistory,
                        modifier = Modifier.testTag("history_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = stringResource(R.string.cd_history),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = stringResource(R.string.cd_settings),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveStageStatusPill(state: VoiceDashboardState) {
    val label = when (val stage = state.stage) {
        is VoiceStageState.Idle -> stringResource(R.string.state_idle)
        is VoiceStageState.Listening -> stringResource(R.string.state_listening)
        is VoiceStageState.Thinking -> stringResource(R.string.state_thinking)
        is VoiceStageState.Streaming -> "STREAMING • TTFT ${stage.ttftMs}ms • ${stage.engineLabel}"
        is VoiceStageState.Ready -> {
            if (state.isSpeaking) {
                "${stringResource(R.string.state_speaking)} • ${stage.turn.ttftMs}ms"
            } else {
                "${stage.turn.sourceEngine} • TTFT ${stage.turn.ttftMs}ms • ${stage.turn.totalMs}ms total"
            }
        }
        is VoiceStageState.Error -> "ERROR • TAP ORB TO RETRY"
    }

    val accent = when (state.stage) {
        is VoiceStageState.Listening -> ElectricCyan
        is VoiceStageState.Streaming -> EmeraldPulse
        is VoiceStageState.Ready -> if (state.stage.turn.sourceEngine == "OFFLINE") OfflineAmber else EmeraldPulse
        is VoiceStageState.Error -> CoralAlert
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        color = accent.copy(alpha = 0.12f),
        shape = RoundedCornerShape(20.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = accent,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun LiveConversationCard(
    state: VoiceDashboardState,
    onReplay: (com.example.data.local.VoiceTurnEntity) -> Unit,
    onStop: () -> Unit,
    onRetryOnline: (String) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = OutlineSubtle.copy(alpha = 0.7f),
                shape = RoundedCornerShape(24.dp)
            ),
        color = DeepSlate.copy(alpha = 0.9f),
        shape = RoundedCornerShape(24.dp)
    ) {
        AnimatedContent(
            targetState = state.stage,
            transitionSpec = { fadeIn(tweenSpec()) togetherWith fadeOut(tweenSpec()) },
            label = "stage_card"
        ) { stage ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (stage) {
                    is VoiceStageState.Idle -> {
                        Text(
                            text = if (state.isOnline) {
                                "Ready for instant voice replies"
                            } else {
                                "Offline Local Engine Ready"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (state.isOnline) {
                                "Tap the orb and speak. PulseVoice streams tokens directly into speech synthesis on the first completed clause."
                            } else {
                                "Zero-latency offline answers active for time, date, math, unit conversions, battery, breathing exercises, and saved voice memory."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    is VoiceStageState.Listening -> {
                        Text(
                            text = "YOU",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan
                        )
                        Text(
                            text = stage.partialText.ifBlank { "Speak now…" },
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    is VoiceStageState.Thinking -> {
                        Text(
                            text = stage.userPrompt,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Connecting low-latency stream…",
                            style = MaterialTheme.typography.bodyLarge,
                            color = ElectricCyan
                        )
                    }

                    is VoiceStageState.Streaming -> {
                        Text(
                            text = stage.userPrompt,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${stage.partialReply} ▍",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = onStop) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Stop")
                            }
                        }
                    }

                    is VoiceStageState.Ready -> {
                        Text(
                            text = stage.turn.userText,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stage.turn.assistantText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (stage.turn.isOfflineQueued && state.isOnline) {
                                Button(
                                    onClick = { onRetryOnline(stage.turn.userText) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ElectricCyan,
                                        contentColor = VoidObsidian
                                    ),
                                    contentPadding = ButtonDefaults.TextButtonContentPadding
                                ) {
                                    Text(
                                        text = "Ask Gemini Online",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.width(1.dp))
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (state.isSpeaking) {
                                    TextButton(onClick = onStop) {
                                        Icon(
                                            imageVector = Icons.Rounded.Stop,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Stop")
                                    }
                                } else {
                                    IconButton(
                                        onClick = { onReplay(stage.turn) },
                                        modifier = Modifier.testTag("replay_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Replay,
                                            contentDescription = stringResource(R.string.cd_replay_reply),
                                            tint = ElectricCyan
                                        )
                                    }
                                }
                            }
                        }
                    }

                    is VoiceStageState.Error -> {
                        Text(
                            text = stage.userPrompt,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stage.message,
                            style = MaterialTheme.typography.bodyLarge,
                            color = CoralAlert
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { onRetryOnline(stage.userPrompt) }) {
                                Text("Retry", color = ElectricCyan)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun <T> tweenSpec() = androidx.compose.animation.core.tween<T>(durationMillis = 180)

@Composable
private fun QuickPromptStrip(
    isOnline: Boolean,
    onSelectPrompt: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        QUICK_PROMPTS.forEach { (prompt, worksOffline) ->
            val accent = if (!isOnline && worksOffline) OfflineAmber else ElectricCyan
            AssistChip(
                onClick = { onSelectPrompt(prompt) },
                label = {
                    Text(
                        text = prompt,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = GlassCard,
                    labelColor = MaterialTheme.colorScheme.onSurface
                ),
                border = AssistChipDefaults.assistChipBorder(
                    enabled = true,
                    borderColor = accent.copy(alpha = 0.35f)
                )
            )
        }
    }
}

@Composable
private fun BottomVoiceDock(
    isListening: Boolean,
    isSpeakingOrActive: Boolean,
    speakReplies: Boolean,
    showKeyboardInput: Boolean,
    onToggleKeyboard: () -> Unit,
    onMainMicClick: () -> Unit,
    onToggleVoiceOutput: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 420.dp)
            .padding(bottom = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            color = if (showKeyboardInput) ElectricCyan.copy(alpha = 0.2f) else GlassCard,
            shape = CircleShape,
            modifier = Modifier.size(52.dp)
        ) {
            IconButton(
                onClick = onToggleKeyboard,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("toggle_keyboard_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Keyboard,
                    contentDescription = stringResource(R.string.cd_toggle_keyboard),
                    tint = if (showKeyboardInput) ElectricCyan else MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Surface(
            color = when {
                isListening -> CoralAlert
                isSpeakingOrActive -> EmeraldPulse
                else -> ElectricCyan
            },
            shape = CircleShape,
            shadowElevation = 10.dp,
            modifier = Modifier.size(68.dp)
        ) {
            IconButton(
                onClick = onMainMicClick,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("dock_mic_button")
            ) {
                Icon(
                    imageVector = if (isListening || isSpeakingOrActive) {
                        Icons.Rounded.Stop
                    } else {
                        Icons.Rounded.Mic
                    },
                    contentDescription = stringResource(R.string.cd_voice_orb),
                    tint = VoidObsidian,
                    modifier = Modifier.size(30.dp)
                )
            }
        }

        Surface(
            color = if (speakReplies) GlassCard else CoralAlert.copy(alpha = 0.18f),
            shape = CircleShape,
            modifier = Modifier.size(52.dp)
        ) {
            IconButton(
                onClick = onToggleVoiceOutput,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("toggle_tts_button")
            ) {
                Icon(
                    imageVector = if (speakReplies) {
                        Icons.AutoMirrored.Rounded.VolumeUp
                    } else {
                        Icons.AutoMirrored.Rounded.VolumeOff
                    },
                    contentDescription = stringResource(R.string.cd_toggle_voice_output),
                    tint = if (speakReplies) ElectricCyan else CoralAlert
                )
            }
        }
    }
}
