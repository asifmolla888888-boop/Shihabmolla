package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.ActiveSheet
import com.example.ui.AssistantScreen
import com.example.ui.theme.VoiceAssistantTheme
import com.example.viewmodel.AssistantViewModel

private enum class PendingMicAction {
    NONE,
    ONE_SHOT_SPEECH,
    ENABLE_WAKE_WORD
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI, ViewModels, or Firebase operations.
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            VoiceAssistantTheme {
                val context = LocalContext.current
                val lifecycleOwner = LocalLifecycleOwner.current
                val vm: AssistantViewModel = viewModel()
                val uiState by vm.uiState.collectAsStateWithLifecycle()
                var pendingMicAction by remember { mutableStateOf(PendingMicAction.NONE) }

                fun hasMicPermission(): Boolean = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED

                fun hasCameraPermission(): Boolean = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED

                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_RESUME -> vm.onAppResumed(hasMicPermission())
                            Lifecycle.Event.ON_PAUSE -> vm.onAppPaused()
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }

                // Zero-permission Android Photo Picker (Play Policy compliant)
                val photoPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickVisualMedia()
                ) { uri ->
                    uri?.let { vm.attachImageFromUri(it) }
                }

                // Zero-permission SAF Document Picker for PDF/text/image/audio files
                val filePickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    uri?.let { vm.attachFileFromUri(it) }
                }

                // Runtime CAMERA permission for in-app Live Camera Vision
                val cameraPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { granted ->
                    if (granted) {
                        vm.openSheet(ActiveSheet.CAMERA)
                    } else {
                        vm.showSystemNotice(getString(R.string.msg_camera_permission_needed))
                    }
                }

                fun openCameraWithPermission() {
                    if (hasCameraPermission()) {
                        vm.openSheet(ActiveSheet.CAMERA)
                    } else {
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                }

                LaunchedEffect(vm) {
                    vm.registerCameraPermissionRequester { openCameraWithPermission() }
                }

                val speechLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartActivityForResult()
                ) { result ->
                    val results = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                    val recognizedText = results?.firstOrNull()
                    if (!recognizedText.isNullOrBlank()) {
                        vm.submitQuery(recognizedText)
                    } else {
                        vm.resumeWakeAfterManualMic()
                    }
                }

                fun launchSpeechRecognizer() {
                    vm.pauseWakeForManualMic()
                    val langTag = uiState.settings.speechLangTag
                    val recognitionIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(
                            RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                        )
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, langTag)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, langTag)
                        putExtra(RecognizerIntent.EXTRA_PROMPT, getString(R.string.speech_prompt))
                    }
                    try {
                        speechLauncher.launch(recognitionIntent)
                    } catch (_: Exception) {
                        vm.showSystemNotice(getString(R.string.msg_speech_unavailable))
                        vm.resumeWakeAfterManualMic()
                    }
                }

                val micPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { granted ->
                    val action = pendingMicAction
                    pendingMicAction = PendingMicAction.NONE
                    if (granted) {
                        when (action) {
                            PendingMicAction.ONE_SHOT_SPEECH -> launchSpeechRecognizer()
                            PendingMicAction.ENABLE_WAKE_WORD -> vm.setWakeWordEnabled(
                                enabled = true,
                                notice = getString(R.string.msg_wake_enabled)
                            )
                            PendingMicAction.NONE -> Unit
                        }
                    } else {
                        vm.showSystemNotice(getString(R.string.msg_mic_permission_needed))
                    }
                }

                fun requestWakeWordToggle(enable: Boolean) {
                    if (!enable) {
                        vm.setWakeWordEnabled(
                            enabled = false,
                            notice = getString(R.string.msg_wake_disabled)
                        )
                        return
                    }
                    if (hasMicPermission()) {
                        vm.setWakeWordEnabled(
                            enabled = true,
                            notice = getString(R.string.msg_wake_enabled)
                        )
                    } else {
                        pendingMicAction = PendingMicAction.ENABLE_WAKE_WORD
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }

                AssistantScreen(
                    uiState = uiState,
                    onSelectTab = vm::selectTab,
                    onRefreshWeather = { vm.refreshWeather() },
                    onCycleMood = vm::cycleMood,
                    onToggleTorch = vm::toggleTorch,
                    onSubmitQuery = vm::submitQuery,
                    onStartVoiceInput = {
                        if (hasMicPermission()) {
                            launchSpeechRecognizer()
                        } else {
                            pendingMicAction = PendingMicAction.ONE_SHOT_SPEECH
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    onOpenCamera = ::openCameraWithPermission,
                    onPickPhoto = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onPickFile = {
                        filePickerLauncher.launch(
                            arrayOf(
                                "application/pdf",
                                "text/*",
                                "application/json",
                                "image/*",
                                "audio/*"
                            )
                        )
                    },
                    onRemoveAttachment = vm::clearPendingAttachment,
                    onCameraCapture = vm::submitCameraCapture,
                    onToggleWakeWord = ::requestWakeWordToggle,
                    onSpeakToggle = vm::speakMessage,
                    onStopSpeaking = vm::stopSpeaking,
                    onOpenSheet = vm::openSheet,
                    onCloseSheet = vm::closeSheet,
                    onPreviewVoice = vm::previewVoice,
                    onSaveSettings = { updated ->
                        val granted = hasMicPermission()
                        val shouldRequestPerm = updated.wakeWordEnabled && !granted
                        vm.saveSettings(updated, hasMicPermission = granted)
                        if (shouldRequestPerm) {
                            pendingMicAction = PendingMicAction.ENABLE_WAKE_WORD
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    onAddNote = vm::addNoteDirectly,
                    onDeleteNote = vm::deleteNote,
                    onClearAllNotes = vm::clearAllNotes,
                    onClearChat = vm::clearConversation,
                    onDismissBanner = vm::dismissBanner,
                    onCopyNotice = vm::showSystemNotice
                )
            }
        }
    }
}
