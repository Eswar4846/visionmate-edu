package com.visionmate.edu.ui.home

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.visionmate.edu.ocr.AnyFilePickContract
import com.visionmate.edu.ocr.PageImageLoader
import com.visionmate.edu.BuildConfig
import com.visionmate.edu.R
import com.visionmate.edu.speech.language.AppLanguage
import com.visionmate.edu.speech.tts.SpeechRate
import com.visionmate.edu.ui.theme.VisionMateCyan
import com.visionmate.edu.ui.theme.VisionMateGold

@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val headingDescription = stringResource(R.string.home_heading)
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startListening()
        } else {
            viewModel.onMicrophonePermissionDenied()
        }
    }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.openLiveCamera()
        } else {
            viewModel.onCameraPermissionDenied()
        }
    }
    fun onPickedUri(uri: android.net.Uri?) {
        if (uri == null) {
            viewModel.onPagePickCancelled()
            return
        }
        val bytes = PageImageLoader.readAllBytes(context, uri)
        if (bytes != null) {
            viewModel.onPageBytesReady(bytes)
        } else {
            viewModel.onPageBitmapReady(PageImageLoader.loadFromUri(context, uri))
        }
    }
    var filePickFromGallery by remember { mutableStateOf(false) }
    val anyFilePicker = rememberLauncherForActivityResult(AnyFilePickContract()) { uri ->
        val fromGallery = filePickFromGallery
        filePickFromGallery = false
        if (uri == null) {
            if (!fromGallery) {
                viewModel.onPagePickCancelled()
            }
            return@rememberLauncherForActivityResult
        }
        viewModel.closeDeviceGallery()
        onPickedUri(uri)
    }
    val photosPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        viewModel.openDeviceGallery()
    }
    val openPageGallery: () -> Unit = {
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) {
            viewModel.openDeviceGallery()
        } else {
            photosPermissionLauncher.launch(permission)
        }
    }
    LaunchedEffect(uiState.needsPageImage) {
        if (uiState.needsPageImage) {
            viewModel.onPageImageRequestConsumed()
            openPageGallery()
        }
    }
    LaunchedEffect(uiState.needsLiveCamera) {
        if (uiState.needsLiveCamera) {
            viewModel.onLiveCameraRequestConsumed()
            if (
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
            ) {
                viewModel.openLiveCamera()
            } else {
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.displaySmall,
                color = VisionMateGold,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics {
                    heading()
                    contentDescription = headingDescription
                }
            )
            Text(
                text = stringResource(R.string.app_tagline),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp)
            )
            Text(
                text = stringResource(R.string.app_version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp)
            )
            if (!uiState.isOnline) {
                Text(
                    text = stringResource(R.string.status_offline_banner),
                    style = MaterialTheme.typography.bodyLarge,
                    color = VisionMateGold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                )
            }
            Text(
                text = stringResource(R.string.voice_first_hint),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 12.dp)
            )
            val languageSummary = stringResource(
                R.string.languages_summary,
                stringResource(languageNameRes(uiState.inputLanguage)),
                stringResource(languageNameRes(uiState.outputLanguage))
            )
            Text(
                text = languageSummary,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.secondary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .semantics { contentDescription = languageSummary }
            )
            Text(
                text = stringResource(R.string.reply_language_heading),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 12.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppLanguage.entries.forEach { language ->
                    LanguageChip(
                        language = language,
                        selected = uiState.outputLanguage == language,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.onOutputLanguageSelected(language)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            OutlinedButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.swapLanguages()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .height(56.dp),
                border = BorderStroke(2.dp, VisionMateGold)
            ) {
                Text(
                    text = stringResource(R.string.swap_languages_button),
                    style = MaterialTheme.typography.labelLarge,
                    color = VisionMateGold
                )
            }
            if (uiState.selectedMode == EducationMode.LIVE_TRANSLATE) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.onClassroomRoleSelected(ClassroomRole.TEACHER)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp),
                        border = BorderStroke(
                            width = if (uiState.classroomRole == ClassroomRole.TEACHER) 3.dp else 2.dp,
                            color = if (uiState.classroomRole == ClassroomRole.TEACHER) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                VisionMateGold
                            }
                        )
                    ) {
                        Text(
                            text = stringResource(R.string.teacher_speaking_button),
                            style = MaterialTheme.typography.labelLarge,
                            color = VisionMateGold,
                            textAlign = TextAlign.Center
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.onClassroomRoleSelected(ClassroomRole.STUDENT)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp),
                        border = BorderStroke(
                            width = if (uiState.classroomRole == ClassroomRole.STUDENT) 3.dp else 2.dp,
                            color = if (uiState.classroomRole == ClassroomRole.STUDENT) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                VisionMateGold
                            }
                        )
                    ) {
                        Text(
                            text = stringResource(R.string.student_speaking_button),
                            style = MaterialTheme.typography.labelLarge,
                            color = VisionMateGold,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.onClassroomTurnTakingToggled()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .height(56.dp),
                    border = BorderStroke(2.dp, VisionMateGold)
                ) {
                    Text(
                        text = stringResource(
                            if (uiState.classroomTurnTaking) {
                                R.string.classroom_turns_on_button
                            } else {
                                R.string.classroom_turns_off_button
                            }
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = VisionMateGold
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = uiState.statusMessage,
                style = MaterialTheme.typography.bodyLarge,
                color = VisionMateGold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium
                    )
                    .padding(16.dp)
                    .semantics {
                        liveRegion = LiveRegionMode.Polite
                        traversalIndex = 1f
                    }
            )

            Spacer(modifier = Modifier.height(28.dp))

            val micDescription = stringResource(
                when {
                    uiState.isBusy -> R.string.mic_button_thinking
                    uiState.isListening -> R.string.mic_button_listening
                    else -> R.string.mic_button
                }
            )
            FilledTonalButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (uiState.isListening) {
                        viewModel.onMicrophoneToggled()
                    } else if (
                        ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                    ) {
                        viewModel.startListening()
                    } else {
                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                shape = CircleShape,
                modifier = Modifier
                    .size(168.dp)
                    .semantics {
                        contentDescription = micDescription
                        role = Role.Button
                        traversalIndex = 0f
                        stateDescription = micDescription
                    },
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = if (uiState.isListening) VisionMateCyan else VisionMateGold,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                contentPadding = PaddingValues(0.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = if (uiState.isListening) Icons.Filled.Stop else Icons.Filled.Mic,
                        contentDescription = null,
                        modifier = Modifier.size(72.dp)
                    )
                    Text(
                        text = stringResource(
                            if (uiState.isListening) {
                                R.string.mic_label_listening
                            } else {
                                R.string.mic_label
                            }
                        ),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            EducationMode.entries.chunked(2).forEach { rowModes ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    rowModes.forEach { mode ->
                        ModeButton(
                            mode = mode,
                            selected = uiState.selectedMode == mode,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.onModeSelected(mode)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (rowModes.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.onRepeatRequested()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp),
                    border = BorderStroke(2.dp, VisionMateGold)
                ) {
                    Text(
                        text = stringResource(R.string.repeat_button),
                        style = MaterialTheme.typography.labelLarge,
                        color = VisionMateGold
                    )
                }
                OutlinedButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (uiState.speechRate == SpeechRate.SLOW) {
                            viewModel.onSpeakNormalRequested()
                        } else {
                            viewModel.onSpeakSlowRequested()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp),
                    border = BorderStroke(2.dp, VisionMateGold)
                ) {
                    Text(
                        text = stringResource(
                            if (uiState.speechRate == SpeechRate.SLOW) {
                                R.string.speak_normal_button
                            } else {
                                R.string.speak_slow_button
                            }
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = VisionMateGold
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (
                uiState.selectedMode == EducationMode.LEARN ||
                uiState.selectedMode == EducationMode.ASK
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.onMakeEasier()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp),
                        border = BorderStroke(2.dp, VisionMateGold)
                    ) {
                        Text(
                            text = stringResource(R.string.make_easier_button),
                            style = MaterialTheme.typography.labelLarge,
                            color = VisionMateGold
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.onMakeHarder()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp),
                        border = BorderStroke(2.dp, VisionMateGold)
                    ) {
                        Text(
                            text = stringResource(R.string.make_harder_button),
                            style = MaterialTheme.typography.labelLarge,
                            color = VisionMateGold
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.onAnotherExample()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp),
                        border = BorderStroke(2.dp, VisionMateGold)
                    ) {
                        Text(
                            text = stringResource(R.string.another_example_button),
                            style = MaterialTheme.typography.labelLarge,
                            color = VisionMateGold
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.onTestMeAgain()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp),
                        border = BorderStroke(2.dp, VisionMateGold)
                    ) {
                        Text(
                            text = stringResource(R.string.test_me_again_button),
                            style = MaterialTheme.typography.labelLarge,
                            color = VisionMateGold
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (uiState.selectedMode == EducationMode.QUIZ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.onQuizNext()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp),
                        border = BorderStroke(2.dp, VisionMateGold)
                    ) {
                        Text(
                            text = stringResource(R.string.quiz_next_button),
                            style = MaterialTheme.typography.labelLarge,
                            color = VisionMateGold
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.onQuizStop()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp),
                        border = BorderStroke(2.dp, VisionMateGold)
                    ) {
                        Text(
                            text = stringResource(R.string.quiz_stop_button),
                            style = MaterialTheme.typography.labelLarge,
                            color = VisionMateGold
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            OutlinedButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.requestLiveCamera()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                border = BorderStroke(2.dp, VisionMateGold)
            ) {
                Text(
                    text = stringResource(R.string.take_page_photo_button),
                    style = MaterialTheme.typography.labelLarge,
                    color = VisionMateGold
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.requestTranslate()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                border = BorderStroke(2.dp, VisionMateGold)
            ) {
                Text(
                    text = stringResource(R.string.translate_page_button),
                    style = MaterialTheme.typography.labelLarge,
                    color = VisionMateGold
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.prepareGalleryPick()
                    openPageGallery()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                border = BorderStroke(2.dp, VisionMateGold)
            ) {
                Text(
                    text = stringResource(R.string.choose_page_button),
                    style = MaterialTheme.typography.labelLarge,
                    color = VisionMateGold
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    anyFilePicker.launch(Unit)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                border = BorderStroke(2.dp, VisionMateGold)
            ) {
                Text(
                    text = stringResource(R.string.choose_any_file_button),
                    style = MaterialTheme.typography.labelLarge,
                    color = VisionMateGold
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.showPrivacy()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                border = BorderStroke(2.dp, VisionMateGold)
            ) {
                Text(
                    text = stringResource(R.string.privacy_button),
                    style = MaterialTheme.typography.labelLarge,
                    color = VisionMateGold
                )
            }
        }

        if (uiState.showLiveCamera) {
            LiveCameraScreen(
                captureRequested = uiState.captureLiveFrame,
                isListening = uiState.isListening,
                isBusy = uiState.isBusy,
                mathMode = uiState.liveCameraMathMode,
                onCaptureConsumed = viewModel::onLiveCaptureConsumed,
                onFrameCaptured = viewModel::onLiveFrameCaptured,
                onCaptureFailed = viewModel::onLiveCaptureFailed,
                onReadPage = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.requestReadCapture()
                },
                onExplainDiagram = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.requestDiagram()
                },
                onSolveMath = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.requestMath()
                },
                onSpeak = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (
                        ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                    ) {
                        viewModel.onMicrophoneToggled()
                    } else {
                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                onClose = viewModel::closeLiveCamera
            )
        }

        if (uiState.showDeviceGallery) {
            DeviceGalleryScreen(
                images = uiState.galleryImages,
                loading = uiState.galleryLoading,
                onImageSelected = { image ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.onGalleryImageSelected(image)
                },
                onChooseAnyFile = {
                    filePickFromGallery = true
                    anyFilePicker.launch(Unit)
                },
                onClose = viewModel::closeDeviceGallery
            )
        }

            if (uiState.showTranslateLanguagePicker) {
                AlertDialog(
                    onDismissRequest = viewModel::hideTranslateLanguagePicker,
                    title = { Text(stringResource(R.string.translate_language_title)) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(stringResource(R.string.translate_language_body))
                            AppLanguage.entries.forEach { language ->
                                OutlinedButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.onTranslateLanguagePicked(language)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(56.dp),
                                    border = BorderStroke(2.dp, VisionMateGold)
                                ) {
                                    Text(
                                        text = stringResource(languageNameRes(language)),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = VisionMateGold
                                    )
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = viewModel::hideTranslateLanguagePicker) {
                            Text(stringResource(R.string.translate_language_cancel))
                        }
                    }
                )
            }

            if (uiState.showPrivacy) {
                AlertDialog(
                    onDismissRequest = viewModel::hidePrivacy,
                    title = { Text(stringResource(R.string.privacy_title)) },
                    text = { Text(stringResource(R.string.privacy_body)) },
                    confirmButton = {
                        TextButton(onClick = viewModel::hidePrivacy) {
                            Text(stringResource(R.string.privacy_close))
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun ModeButton(
    mode: EducationMode,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val description = stringResource(mode.contentDescriptionRes)
    val selectedLabel = stringResource(R.string.a11y_selected)
    val notSelectedLabel = stringResource(R.string.a11y_not_selected)
    OutlinedButton(
        onClick = onClick,
        modifier = modifier
            .height(72.dp)
            .semantics {
                contentDescription = description
                role = Role.Button
                stateDescription = if (selected) {
                    selectedLabel
                } else {
                    notSelectedLabel
                }
            },
        border = BorderStroke(
            width = if (selected) 3.dp else 2.dp,
            color = if (selected) MaterialTheme.colorScheme.secondary else VisionMateGold
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.surfaceVariant
            } else {
                MaterialTheme.colorScheme.surface
            },
            contentColor = MaterialTheme.colorScheme.onSurface
        )
    ) {
        Text(
            text = stringResource(mode.labelRes),
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun LanguageChip(
    language: AppLanguage,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val name = stringResource(languageNameRes(language))
    val description = stringResource(R.string.reply_language_choice, name)
    val selectedLabel = stringResource(R.string.a11y_selected)
    val notSelectedLabel = stringResource(R.string.a11y_not_selected)
    OutlinedButton(
        onClick = onClick,
        modifier = modifier
            .height(56.dp)
            .semantics {
                contentDescription = description
                role = Role.Button
                stateDescription = if (selected) selectedLabel else notSelectedLabel
            },
        border = BorderStroke(
            width = if (selected) 3.dp else 2.dp,
            color = if (selected) MaterialTheme.colorScheme.secondary else VisionMateGold
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.surfaceVariant
            } else {
                MaterialTheme.colorScheme.surface
            },
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        contentPadding = PaddingValues(horizontal = 4.dp)
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center
        )
    }
}

private fun languageNameRes(language: AppLanguage): Int = when (language) {
    AppLanguage.ENGLISH -> R.string.language_english
    AppLanguage.TELUGU -> R.string.language_telugu
    AppLanguage.TAMIL -> R.string.language_tamil
    AppLanguage.HINDI -> R.string.language_hindi
}
