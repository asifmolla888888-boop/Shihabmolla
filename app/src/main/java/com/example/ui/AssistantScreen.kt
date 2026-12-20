package com.example.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WavingHand
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.AttachmentHelper
import com.example.model.ActiveSheet
import com.example.model.ActiveTab
import com.example.model.AssistantSettings
import com.example.model.AssistantUiState
import com.example.model.GeminiVoiceProfile
import com.example.model.MessageAttachment
import com.example.model.VoicePreset
import com.example.ui.theme.SkyCanvasBottom
import com.example.ui.theme.SkyCanvasMid
import com.example.ui.theme.SkyCanvasTop
import com.example.ui.theme.SkyCardWhite
import com.example.ui.theme.SkyInk
import com.example.ui.theme.SkyInkMuted
import com.example.ui.theme.SkyInsetTrack
import com.example.ui.theme.SkyOutlineSoft
import com.example.ui.theme.SkyPrimaryBlue
import com.example.ui.theme.SkyPrimaryBlueDeep
import com.example.ui.theme.SkyPrimaryGlow
import com.example.ui.theme.SkyPrimarySoft
import com.example.ui.theme.SkyShadowDark

private data class QuickSuggestion(
    val labelRes: Int,
    val icon: ImageVector
)

@Composable
fun AssistantScreen(
    uiState: AssistantUiState,
    onSelectTab: (ActiveTab) -> Unit,
    onRefreshWeather: () -> Unit,
    onCycleMood: () -> Unit,
    onToggleTorch: () -> Unit,
    onSubmitQuery: (String) -> Unit,
    onStartVoiceInput: () -> Unit,
    onOpenCamera: () -> Unit,
    onPickPhoto: () -> Unit,
    onPickFile: () -> Unit,
    onRemoveAttachment: () -> Unit,
    onCameraCapture: (bitmap: Bitmap, rotationDegrees: Float, prompt: String) -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onSpeakToggle: (String, String) -> Unit,
    onStopSpeaking: () -> Unit,
    onOpenSheet: (ActiveSheet) -> Unit,
    onCloseSheet: () -> Unit,
    onPreviewVoice: (
        useGeminiVoice: Boolean,
        geminiProfile: GeminiVoiceProfile,
        voiceName: String,
        pitch: Float,
        speed: Float,
        langTag: String,
        sampleText: String
    ) -> Unit,
    onSaveSettings: (AssistantSettings) -> Unit,
    onAddNote: (String) -> Unit,
    onDeleteNote: (String) -> Unit,
    onClearAllNotes: () -> Unit,
    onClearChat: () -> Unit,
    onDismissBanner: () -> Unit,
    onCopyNotice: (String) -> Unit
) {
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current
    val copiedMsg = stringResource(R.string.msg_copied)

    val suggestions = remember {
        listOf(
            QuickSuggestion(R.string.chip_hello_mim, Icons.Rounded.WavingHand),
            QuickSuggestion(R.string.chip_open_camera, Icons.Rounded.PhotoCamera),
            QuickSuggestion(R.string.chip_time, Icons.Rounded.AccessTime),
            QuickSuggestion(R.string.chip_date, Icons.Rounded.CalendarToday),
            QuickSuggestion(R.string.chip_calc, Icons.Rounded.Calculate),
            QuickSuggestion(R.string.chip_note, Icons.Rounded.EditNote),
            QuickSuggestion(R.string.chip_list_notes, Icons.Rounded.EditNote),
            QuickSuggestion(R.string.chip_open_youtube, Icons.AutoMirrored.Rounded.OpenInNew),
            QuickSuggestion(R.string.chip_search, Icons.Rounded.Search),
            QuickSuggestion(R.string.chip_ai_tip, Icons.Rounded.AutoAwesome)
        )
    }

    LaunchedEffect(uiState.statusBanner) {
        val banner = uiState.statusBanner
        if (!banner.isNullOrBlank()) {
            snackbarHostState.showSnackbar(banner)
            onDismissBanner()
        }
    }

    LaunchedEffect(uiState.messages.size, uiState.messages.lastOrNull()?.text?.length, uiState.activeTab) {
        if (uiState.activeTab == ActiveTab.CHAT && uiState.messages.isNotEmpty()) {
            listState.animateScrollToItem(uiState.messages.lastIndex)
        }
    }

    if (uiState.activeTab == ActiveTab.CHAT && uiState.activeSheet == ActiveSheet.NONE) {
        BackHandler {
            onSelectTab(ActiveTab.HOME)
        }
    }

    val skyGradient = remember {
        Brush.verticalGradient(
            colors = listOf(
                SkyCanvasTop,
                SkyCanvasMid,
                SkyCanvasBottom
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(skyGradient)
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(bottom = 148.dp)
                )
            },
            modifier = Modifier.fillMaxSize()
        ) { innerPadding ->
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 680.dp)
                        .statusBarsPadding()
                ) {
                    // Main Content Body: HOME Dashboard or CHAT View
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        if (uiState.activeTab == ActiveTab.HOME) {
                            MimHomeScreen(
                                uiState = uiState,
                                onMenuClick = { onOpenSheet(ActiveSheet.SETTINGS) },
                                onWakeBellClick = { onToggleWakeWord(!uiState.settings.wakeWordEnabled) },
                                onOrbClick = onStartVoiceInput,
                                onMusicClick = { onSubmitQuery("গান চালাও") },
                                onStudyClick = { onSubmitQuery("আজকের পড়াশোনায় সাহায্য করো") },
                                onDiaryClick = { onOpenSheet(ActiveSheet.NOTES) },
                                onWeatherClick = onRefreshWeather,
                                onDateClick = { onSubmitQuery("আজকের তারিখ") },
                                onMoodClick = onCycleMood,
                                onBatteryPillClick = {
                                    if (uiState.isTorchOn) {
                                        onToggleTorch()
                                    } else {
                                        onSubmitQuery("ব্যাটারি কত")
                                    }
                                },
                                onStopSpeaking = onStopSpeaking,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Column(modifier = Modifier.fillMaxSize()) {
                                ChatTopBar(
                                    uiState = uiState,
                                    onBackHome = { onSelectTab(ActiveTab.HOME) },
                                    onWakeToggle = { onToggleWakeWord(!uiState.settings.wakeWordEnabled) },
                                    onNotesClick = { onOpenSheet(ActiveSheet.NOTES) },
                                    onClearClick = onClearChat,
                                    onSettingsClick = { onOpenSheet(ActiveSheet.SETTINGS) }
                                )

                                // Status Pill in Chat
                                AnimatedVisibility(
                                    visible = uiState.isGeneratingVoice ||
                                        uiState.isSpeaking ||
                                        uiState.isAwaitingWakeCommand ||
                                        uiState.settings.wakeWordEnabled,
                                    enter = fadeIn() + slideInVertically { it / 2 },
                                    exit = fadeOut() + slideOutVertically { it / 2 }
                                ) {
                                    ChatLiveStatusPill(
                                        uiState = uiState,
                                        onStopSpeaking = onStopSpeaking,
                                        onDisableWake = { onToggleWakeWord(false) }
                                    )
                                }

                                // Messages or empty chat helper
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                ) {
                                    if (uiState.messages.isEmpty()) {
                                        EmptyChatHint(
                                            suggestions = suggestions,
                                            onSuggestionClick = onSubmitQuery,
                                            onTorchClick = onToggleTorch,
                                            onWeatherClick = { onSubmitQuery("আবহাওয়া কেমন") },
                                            onBatteryClick = { onSubmitQuery("ব্যাটারি কত") },
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        LazyColumn(
                                            state = listState,
                                            contentPadding = PaddingValues(top = 6.dp, bottom = 10.dp),
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .testTag("conversation_list")
                                        ) {
                                            items(uiState.messages, key = { it.id }) { message ->
                                                MessageBubbleItem(
                                                    message = message,
                                                    isSpeakingThis = uiState.isSpeaking && uiState.speakingMessageId == message.id,
                                                    ttsReady = uiState.ttsReady,
                                                    onSpeakToggle = {
                                                        if ((uiState.isSpeaking || uiState.isGeneratingVoice) &&
                                                            uiState.speakingMessageId == message.id
                                                        ) {
                                                            onStopSpeaking()
                                                        } else {
                                                            onSpeakToggle(message.id, message.text)
                                                        }
                                                    },
                                                    onCopy = {
                                                        clipboardManager.setText(AnnotatedString(message.text))
                                                        onCopyNotice(copiedMsg)
                                                    },
                                                    onRetry = message.retryPrompt?.let { prompt ->
                                                        { onSubmitQuery(prompt) }
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }

                                // Compact quick chips row in active chat
                                AnimatedVisibility(visible = uiState.messages.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                            .padding(horizontal = 14.dp, vertical = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        suggestions.forEach { item ->
                                            val chipLabel = stringResource(item.labelRes)
                                            QuickChatChip(
                                                label = chipLabel,
                                                icon = item.icon,
                                                onClick = { onSubmitQuery(chipLabel) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Pending image/file preview above composer
                    AnimatedVisibility(visible = uiState.pendingAttachment != null) {
                        uiState.pendingAttachment?.let { attachment ->
                            PendingAttachmentPreview(
                                attachment = attachment,
                                onRemove = onRemoveAttachment,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // Shared soft-inset composer pill (matches screenshot)
                    InsetComposerPill(
                        inputText = inputText,
                        onInputChange = { inputText = it },
                        onSend = {
                            val trimmed = inputText.trim()
                            if (trimmed.isNotEmpty() || uiState.pendingAttachment != null) {
                                inputText = ""
                                onSubmitQuery(trimmed)
                            }
                        },
                        onPickPhoto = onPickPhoto,
                        onPickFile = onPickFile,
                        onCameraClick = onOpenCamera,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    )

                    // Floating Bottom Nav Capsule with glowing center Mic FAB
                    FloatingBottomNavBar(
                        activeTab = uiState.activeTab,
                        notesCount = uiState.notes.size,
                        isProcessing = uiState.isProcessing || uiState.isSpeaking || uiState.isGeneratingVoice,
                        onHomeClick = { onSelectTab(ActiveTab.HOME) },
                        onScanClick = onOpenCamera,
                        onMicClick = onStartVoiceInput,
                        onMemoriesClick = { onOpenSheet(ActiveSheet.NOTES) },
                        onChatClick = { onSelectTab(ActiveTab.CHAT) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(horizontal = 14.dp)
                            .padding(top = 6.dp, bottom = 10.dp)
                    )
                }
            }
        }

        when (uiState.activeSheet) {
            ActiveSheet.SETTINGS -> {
                SettingsBottomSheet(
                    currentSettings = uiState.settings,
                    availableVoices = uiState.availableVoices,
                    ttsReady = uiState.ttsReady,
                    onPreviewVoice = onPreviewVoice,
                    onSave = onSaveSettings,
                    onDismiss = onCloseSheet
                )
            }

            ActiveSheet.NOTES -> {
                NotesBottomSheet(
                    notes = uiState.notes,
                    onAddNote = onAddNote,
                    onDeleteNote = onDeleteNote,
                    onCopyNote = { text ->
                        clipboardManager.setText(AnnotatedString(text))
                        onCopyNotice(copiedMsg)
                    },
                    onClearAll = onClearAllNotes,
                    onDismiss = onCloseSheet
                )
            }

            ActiveSheet.CAMERA -> {
                LiveCameraOverlay(
                    onCapture = onCameraCapture,
                    onError = { err -> onCopyNotice(err) },
                    onDismiss = onCloseSheet
                )
            }

            ActiveSheet.NONE -> Unit
        }
    }
}

@Composable
private fun ChatTopBar(
    uiState: AssistantUiState,
    onBackHome: () -> Unit,
    onWakeToggle: () -> Unit,
    onNotesClick: () -> Unit,
    onClearClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    val voiceLabel = resolveActiveVoiceChipLabel(uiState.settings)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 6.dp, top = 6.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBackHome,
            modifier = Modifier.testTag("back_home_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.cd_back_home),
                tint = SkyInk
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.assistant_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = SkyInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(SkyPrimaryBlue)
                )
                Text(
                    text = voiceLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = SkyInkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        IconButton(
            onClick = onWakeToggle,
            modifier = Modifier.testTag("wake_toggle_top_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Hearing,
                contentDescription = stringResource(R.string.cd_wake_word_toggle),
                tint = if (uiState.settings.wakeWordEnabled) SkyPrimaryBlue else SkyInkMuted
            )
        }

        IconButton(
            onClick = onNotesClick,
            modifier = Modifier.testTag("notes_button")
        ) {
            BadgedBox(
                badge = {
                    if (uiState.notes.isNotEmpty()) {
                        Badge(
                            containerColor = SkyPrimaryBlue,
                            contentColor = Color.White
                        ) {
                            Text("${uiState.notes.size}")
                        }
                    }
                }
            ) {
                Icon(
                    imageVector = Icons.Rounded.EditNote,
                    contentDescription = stringResource(R.string.cd_notes_button),
                    tint = SkyInk
                )
            }
        }

        if (uiState.messages.isNotEmpty()) {
            IconButton(
                onClick = onClearClick,
                modifier = Modifier.testTag("clear_chat_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteSweep,
                    contentDescription = stringResource(R.string.cd_clear_chat_button),
                    tint = SkyInkMuted
                )
            }
        }

        IconButton(
            onClick = onSettingsClick,
            modifier = Modifier.testTag("settings_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Settings,
                contentDescription = stringResource(R.string.cd_settings_button),
                tint = SkyInk
            )
        }
    }
}

@Composable
private fun ChatLiveStatusPill(
    uiState: AssistantUiState,
    onStopSpeaking: () -> Unit,
    onDisableWake: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.Center
    ) {
        when {
            uiState.isGeneratingVoice -> {
                Surface(
                    onClick = onStopSpeaking,
                    shape = RoundedCornerShape(99.dp),
                    color = SkyCardWhite.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, SkyPrimaryBlue.copy(alpha = 0.35f)),
                    modifier = Modifier.testTag("generating_voice_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = SkyPrimaryBlue,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(R.string.status_generating_voice),
                            style = MaterialTheme.typography.labelLarge,
                            color = SkyPrimaryBlueDeep
                        )
                    }
                }
            }

            uiState.isSpeaking -> {
                Surface(
                    onClick = onStopSpeaking,
                    shape = RoundedCornerShape(99.dp),
                    color = SkyPrimarySoft,
                    border = BorderStroke(1.dp, SkyPrimaryBlue.copy(alpha = 0.45f)),
                    modifier = Modifier.testTag("stop_speaking_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AnimatedVoiceBars(
                            color = SkyPrimaryBlue,
                            modifier = Modifier.size(width = 20.dp, height = 13.dp)
                        )
                        Text(
                            text = stringResource(R.string.status_speaking),
                            style = MaterialTheme.typography.labelLarge,
                            color = SkyPrimaryBlueDeep
                        )
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = stringResource(R.string.cd_stop_tts),
                            tint = SkyPrimaryBlueDeep,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            uiState.settings.wakeWordEnabled -> {
                val pillLabel = if (uiState.isAwaitingWakeCommand) {
                    stringResource(R.string.status_wake_awaiting_command)
                } else {
                    stringResource(R.string.status_wake_listening)
                }
                Surface(
                    onClick = onDisableWake,
                    shape = RoundedCornerShape(99.dp),
                    color = SkyCardWhite.copy(alpha = 0.9f),
                    border = BorderStroke(1.dp, SkyPrimaryBlue.copy(alpha = 0.35f)),
                    modifier = Modifier.testTag("wake_listening_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Hearing,
                            contentDescription = stringResource(R.string.cd_wake_word_toggle),
                            tint = SkyPrimaryBlue,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = pillLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = SkyInk
                        )
                        if (uiState.isWakeListening || uiState.isAwaitingWakeCommand) {
                            AnimatedVoiceBars(
                                color = SkyPrimaryBlue,
                                modifier = Modifier.size(width = 16.dp, height = 11.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyChatHint(
    suggestions: List<QuickSuggestion>,
    onSuggestionClick: (String) -> Unit,
    onTorchClick: () -> Unit,
    onWeatherClick: () -> Unit,
    onBatteryClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .padding(horizontal = 20.dp)
            .padding(top = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.RecordVoiceOver,
            contentDescription = null,
            tint = SkyPrimaryBlue,
            modifier = Modifier.size(44.dp)
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.welcome_headline),
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = SkyInk,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.settings_voice_commands_desc),
            style = MaterialTheme.typography.bodySmall,
            color = SkyInkMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 360.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuickChatChip(
                label = "টর্চ",
                icon = Icons.Rounded.FlashlightOn,
                onClick = onTorchClick
            )
            QuickChatChip(
                label = "আবহাওয়া",
                icon = Icons.Rounded.WbSunny,
                onClick = onWeatherClick
            )
            QuickChatChip(
                label = "ব্যাটারি",
                icon = Icons.Rounded.BatteryChargingFull,
                onClick = onBatteryClick
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            suggestions.forEach { item ->
                val chipLabel = stringResource(item.labelRes)
                QuickChatChip(
                    label = chipLabel,
                    icon = item.icon,
                    onClick = { onSuggestionClick(chipLabel) }
                )
            }
        }
    }
}

@Composable
private fun QuickChatChip(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(99.dp),
        color = SkyCardWhite.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.9f)),
        modifier = Modifier
            .shadow(4.dp, RoundedCornerShape(99.dp), ambientColor = SkyShadowDark.copy(alpha = 0.35f))
            .testTag("quick_chip_${label.hashCode()}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = SkyPrimaryBlueDeep,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = SkyInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun InsetComposerPill(
    inputText: String,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onPickPhoto: () -> Unit,
    onPickFile: () -> Unit,
    onCameraClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showAttachMenu by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(32.dp),
        color = SkyInsetTrack.copy(alpha = 0.85f),
        border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.82f)),
        modifier = modifier
            .height(58.dp)
            .shadow(
                elevation = 2.dp,
                shape = RoundedCornerShape(32.dp),
                ambientColor = SkyShadowDark.copy(alpha = 0.3f)
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 6.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                IconButton(
                    onClick = { showAttachMenu = true },
                    modifier = Modifier.testTag("attach_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AttachFile,
                        contentDescription = stringResource(R.string.cd_attach_button),
                        tint = SkyInkMuted,
                        modifier = Modifier.size(22.dp)
                    )
                }
                DropdownMenu(
                    expanded = showAttachMenu,
                    onDismissRequest = { showAttachMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_pick_photo)) },
                        leadingIcon = { Icon(Icons.Rounded.Image, contentDescription = null) },
                        onClick = {
                            showAttachMenu = false
                            onPickPhoto()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_pick_file)) },
                        leadingIcon = { Icon(Icons.Rounded.Description, contentDescription = null) },
                        onClick = {
                            showAttachMenu = false
                            onPickFile()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.chip_open_camera)) },
                        leadingIcon = { Icon(Icons.Rounded.PhotoCamera, contentDescription = null) },
                        onClick = {
                            showAttachMenu = false
                            onCameraClick()
                        }
                    )
                }
            }

            TextField(
                value = inputText,
                onValueChange = onInputChange,
                placeholder = {
                    Text(
                        text = stringResource(R.string.home_input_placeholder),
                        style = MaterialTheme.typography.bodyLarge,
                        color = SkyInkMuted.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = SkyInk),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSend() }),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    disabledContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    cursorColor = SkyPrimaryBlue
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("message_input")
            )

            Spacer(modifier = Modifier.width(4.dp))

            // Elevated circular Send button on right (matches reference screenshot)
            Surface(
                onClick = onSend,
                shape = CircleShape,
                color = SkyCardWhite,
                border = BorderStroke(1.dp, Color.White),
                modifier = Modifier
                    .size(48.dp)
                    .shadow(
                        elevation = 6.dp,
                        shape = CircleShape,
                        ambientColor = SkyShadowDark.copy(alpha = 0.5f),
                        spotColor = SkyShadowDark.copy(alpha = 0.5f)
                    )
                    .testTag("send_button")
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = stringResource(R.string.cd_send_button),
                        tint = if (inputText.isNotBlank()) SkyPrimaryBlue else SkyInkMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingBottomNavBar(
    activeTab: ActiveTab,
    notesCount: Int,
    isProcessing: Boolean,
    onHomeClick: () -> Unit,
    onScanClick: () -> Unit,
    onMicClick: () -> Unit,
    onMemoriesClick: () -> Unit,
    onChatClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val micScale by animateFloatAsState(
        targetValue = if (isProcessing) 0.94f else 1f,
        animationSpec = spring(),
        label = "bottom_mic_scale"
    )

    Box(
        modifier = modifier.height(78.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        // White Floating Nav Capsule
        Surface(
            shape = RoundedCornerShape(34.dp),
            color = SkyCardWhite.copy(alpha = 0.96f),
            border = BorderStroke(1.2.dp, Color.White),
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .shadow(
                    elevation = 14.dp,
                    shape = RoundedCornerShape(34.dp),
                    ambientColor = SkyShadowDark.copy(alpha = 0.52f),
                    spotColor = SkyShadowDark.copy(alpha = 0.52f)
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                BottomNavItem(
                    label = stringResource(R.string.nav_home),
                    icon = Icons.Rounded.Home,
                    selected = activeTab == ActiveTab.HOME,
                    testTag = "nav_home_button",
                    onClick = onHomeClick,
                    modifier = Modifier.weight(1f)
                )
                BottomNavItem(
                    label = stringResource(R.string.nav_scan),
                    icon = Icons.Rounded.CenterFocusStrong,
                    selected = false,
                    testTag = "nav_scan_button",
                    onClick = onScanClick,
                    modifier = Modifier.weight(1f)
                )

                // Space reserved for raised glowing center Mic button
                Spacer(modifier = Modifier.width(74.dp))

                BottomNavItem(
                    label = stringResource(R.string.nav_memories),
                    icon = Icons.Rounded.Psychology,
                    selected = false,
                    badgeCount = notesCount,
                    testTag = "nav_memories_button",
                    onClick = onMemoriesClick,
                    modifier = Modifier.weight(1f)
                )
                BottomNavItem(
                    label = stringResource(R.string.nav_chat),
                    icon = Icons.Rounded.ChatBubble,
                    selected = activeTab == ActiveTab.CHAT,
                    testTag = "nav_chat_button",
                    onClick = onChatClick,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Raised Glowing Blue Center Mic Ring + Inner White Circle (matches screenshot)
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = (-2).dp)
                .size(72.dp)
                .scale(micScale)
                .shadow(
                    elevation = 16.dp,
                    shape = CircleShape,
                    ambientColor = SkyPrimaryBlue.copy(alpha = 0.55f),
                    spotColor = SkyPrimaryBlue.copy(alpha = 0.65f)
                )
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(SkyPrimaryGlow, SkyPrimaryBlue, SkyPrimaryBlueDeep)
                    )
                )
                .clickable(onClick = onMicClick)
                .testTag("mic_button"),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = stringResource(R.string.cd_mic_button),
                    tint = SkyPrimaryBlueDeep,
                    modifier = Modifier.size(27.dp)
                )
            }
        }
    }
}

@Composable
private fun BottomNavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeCount: Int = 0
) {
    Box(
        modifier = modifier
            .height(54.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(
                if (selected) {
                    Brush.verticalGradient(colors = listOf(SkyPrimaryGlow, SkyPrimaryBlue))
                } else {
                    Brush.verticalGradient(colors = listOf(Color.Transparent, Color.Transparent))
                }
            )
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (badgeCount > 0 && !selected) {
                BadgedBox(
                    badge = {
                        Badge(
                            containerColor = SkyPrimaryBlue,
                            contentColor = Color.White
                        ) {
                            Text("$badgeCount")
                        }
                    }
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = SkyInkMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (selected) SkyInk else SkyInkMuted,
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (selected) SkyInk else SkyInkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PendingAttachmentPreview(
    attachment: MessageAttachment,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SkyCardWhite,
        border = BorderStroke(1.dp, SkyPrimaryBlue.copy(alpha = 0.4f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val bitmap = attachment.previewBitmap
            if (attachment.isImage && bitmap != null) {
                val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
                Image(
                    bitmap = imageBitmap,
                    contentDescription = attachment.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SkyPrimarySoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Description,
                        contentDescription = null,
                        tint = SkyPrimaryBlue,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = attachment.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SkyInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (attachment.sizeBytes > 0L) {
                    Text(
                        text = AttachmentHelper.formatFileSize(attachment.sizeBytes),
                        style = MaterialTheme.typography.labelSmall,
                        color = SkyInkMuted
                    )
                }
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.testTag("remove_attachment_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.cd_remove_attachment),
                    tint = SkyInkMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun resolveActiveVoiceChipLabel(settings: AssistantSettings): String {
    return if (settings.useGeminiVoice) {
        when (settings.geminiVoiceProfile) {
            GeminiVoiceProfile.AOEDE -> stringResource(R.string.gemini_voice_aoede)
            GeminiVoiceProfile.LEDA -> stringResource(R.string.gemini_voice_leda)
            GeminiVoiceProfile.ZEPHYR -> stringResource(R.string.gemini_voice_zephyr)
            GeminiVoiceProfile.KORE -> stringResource(R.string.gemini_voice_kore)
            GeminiVoiceProfile.PUCK -> stringResource(R.string.gemini_voice_puck)
            GeminiVoiceProfile.CHARON -> stringResource(R.string.gemini_voice_charon)
        }
    } else {
        when (settings.voicePreset) {
            VoicePreset.SWEET_FEMALE -> stringResource(R.string.voice_preset_sweet_female)
            VoicePreset.NATURAL_FEMALE -> stringResource(R.string.voice_preset_natural_female)
            VoicePreset.SOFT_CALM -> stringResource(R.string.voice_preset_soft_calm)
            VoicePreset.CHEERFUL -> stringResource(R.string.voice_preset_cheerful)
            VoicePreset.DEEP -> stringResource(R.string.voice_preset_deep)
            VoicePreset.CUSTOM -> stringResource(R.string.voice_preset_custom)
        }
    }
}
