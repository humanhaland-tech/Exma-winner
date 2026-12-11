package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.GeminiAiRepository
import com.example.data.StudyPackRepository
import com.example.firebase.configureAppCheck
import com.example.model.ExamZeroScreen
import com.example.model.UiState
import com.example.ui.components.StudioTopHeader
import com.example.ui.screens.HistoryBookmarksScreen
import com.example.ui.screens.ModeHubScreen
import com.example.ui.screens.ScanHubScreen
import com.example.ui.screens.StrictGraderScreen
import com.example.ui.screens.SurvivalScreen
import com.example.ui.screens.VoiceVivaScreen
import com.example.ui.theme.ExamZeroTheme
import com.example.ui.theme.ExaminerGold
import com.example.ui.theme.StudioCardElevated
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.TextPrimary
import com.example.util.StudioAudioEngine
import com.example.viewmodel.ExamZeroViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1 (MANDATORY): Configure Firebase App Check with launch intent before UI/ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        setContent {
            ExamZeroTheme {
                ExamZeroShell()
            }
        }
    }
}

@Composable
private fun ExamZeroShell() {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val viewModel: ExamZeroViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                ExamZeroViewModel(
                    studyPackRepository = StudyPackRepository(appContext),
                    geminiAiRepository = GeminiAiRepository(),
                    audioEngine = StudioAudioEngine()
                )
            }
        }
    )

    val currentScreen by viewModel.currentScreen.collectAsStateWithLifecycle()
    val audioMuted by viewModel.audioMuted.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val exportingPdf by viewModel.exportingPdf.collectAsStateWithLifecycle()
    val studyPacksState by viewModel.studyPacksState.collectAsStateWithLifecycle()
    val userStats by viewModel.userStats.collectAsStateWithLifecycle()
    val activePack by viewModel.activePack.collectAsStateWithLifecycle()

    val selectedImages by viewModel.selectedImageUris.collectAsStateWithLifecycle()
    val pastedNotes by viewModel.pastedNotes.collectAsStateWithLifecycle()
    val usePasteTab by viewModel.usePasteTab.collectAsStateWithLifecycle()
    val languageMode by viewModel.languageMode.collectAsStateWithLifecycle()
    val scanState by viewModel.scanState.collectAsStateWithLifecycle()

    val graderQuestionIndex by viewModel.graderQuestionIndex.collectAsStateWithLifecycle()
    val graderHandwrittenUri by viewModel.graderHandwrittenUri.collectAsStateWithLifecycle()
    val graderTypedAnswer by viewModel.graderTypedAnswer.collectAsStateWithLifecycle()
    val graderLoading by viewModel.graderLoading.collectAsStateWithLifecycle()
    val graderReport by viewModel.graderReport.collectAsStateWithLifecycle()
    val graderError by viewModel.graderError.collectAsStateWithLifecycle()

    val vivaState by viewModel.vivaState.collectAsStateWithLifecycle()
    val survivalState by viewModel.survivalState.collectAsStateWithLifecycle()

    val savedPacks = (studyPacksState as? UiState.Success)?.data.orEmpty()

    BackHandler(enabled = currentScreen != ExamZeroScreen.SCAN_HUB) {
        viewModel.navigateBack()
    }

    val headerTitle = when (currentScreen) {
        ExamZeroScreen.SCAN_HUB -> "EXAMZERO"
        ExamZeroScreen.HISTORY -> "History & Bookmarks"
        ExamZeroScreen.MODE_HUB -> "Mode Selector"
        ExamZeroScreen.STRICT_GRADER -> "Strict Grader"
        ExamZeroScreen.VOICE_VIVA -> "60s Voice Viva"
        ExamZeroScreen.SURVIVAL -> "3-Strike Survival"
    }

    Scaffold(
        containerColor = StudioObsidian,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                StudioTopHeader(
                    title = headerTitle,
                    streakCount = userStats.currentStreak,
                    audioMuted = audioMuted,
                    onToggleMute = viewModel::toggleMute,
                    showBack = currentScreen != ExamZeroScreen.SCAN_HUB,
                    onBack = viewModel::navigateBack,
                    showHistoryButton = currentScreen == ExamZeroScreen.SCAN_HUB,
                    savedPackCount = savedPacks.size,
                    onOpenHistory = { viewModel.navigateTo(ExamZeroScreen.HISTORY) }
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    when (currentScreen) {
                        ExamZeroScreen.SCAN_HUB -> {
                            ScanHubScreen(
                                selectedImages = selectedImages,
                                pastedNotes = pastedNotes,
                                usePasteTab = usePasteTab,
                                languageMode = languageMode,
                                scanState = scanState,
                                userStats = userStats,
                                recentPacks = savedPacks,
                                onTogglePasteTab = viewModel::setUsePasteTab,
                                onSelectLanguage = viewModel::setLanguageMode,
                                onAddImages = viewModel::addScanImages,
                                onRemoveImage = viewModel::removeScanImage,
                                onPastedNotesChange = viewModel::updatePastedNotes,
                                onAnalyzeClick = { viewModel.analyzeNotes(context) },
                                onCancelScan = viewModel::cancelScan,
                                onOpenPack = viewModel::openStudyPack,
                                onOpenHistory = { viewModel.navigateTo(ExamZeroScreen.HISTORY) },
                                onShowMessage = viewModel::showToast
                            )
                        }

                        ExamZeroScreen.HISTORY -> {
                            HistoryBookmarksScreen(
                                studyPacksState = studyPacksState,
                                exportingPdf = exportingPdf,
                                onOpenPack = viewModel::openStudyPack,
                                onToggleBookmark = viewModel::toggleBookmark,
                                onExportPdf = { pack -> viewModel.exportChapterPdf(context, pack) },
                                onDeletePack = viewModel::deleteStudyPack
                            )
                        }

                        ExamZeroScreen.MODE_HUB -> {
                            val pack = activePack
                            if (pack != null) {
                                ModeHubScreen(
                                    pack = pack,
                                    exportingPdf = exportingPdf,
                                    onToggleBookmark = { viewModel.toggleBookmark(pack) },
                                    onExportPdf = { viewModel.exportChapterPdf(context, pack) },
                                    onLaunchGrader = viewModel::openStrictGrader,
                                    onLaunchViva = viewModel::openVoiceViva,
                                    onLaunchSurvival = { viewModel.openSurvival(mistakesOnly = false) }
                                )
                            }
                        }

                        ExamZeroScreen.STRICT_GRADER -> {
                            val pack = activePack
                            if (pack != null) {
                                StrictGraderScreen(
                                    pack = pack,
                                    questionIndex = graderQuestionIndex,
                                    handwrittenUri = graderHandwrittenUri,
                                    typedAnswer = graderTypedAnswer,
                                    isLoading = graderLoading,
                                    report = graderReport,
                                    errorMessage = graderError,
                                    onSelectQuestion = viewModel::selectGraderQuestion,
                                    onNextQuestion = viewModel::nextGraderQuestion,
                                    onSetHandwrittenUri = viewModel::setGraderHandwrittenUri,
                                    onTypedAnswerChange = viewModel::updateGraderTypedAnswer,
                                    onSubmitAnswer = { viewModel.submitWrittenAnswer(context) },
                                    onShowMessage = viewModel::showToast
                                )
                            }
                        }

                        ExamZeroScreen.VOICE_VIVA -> {
                            val pack = activePack
                            if (pack != null) {
                                VoiceVivaScreen(
                                    pack = pack,
                                    vivaState = vivaState,
                                    speakEvents = viewModel.vivaSpeakEvents,
                                    audioMuted = audioMuted,
                                    onSpeakingChanged = viewModel::setVivaSpeaking,
                                    onListeningChanged = viewModel::setVivaListening,
                                    onVoiceLevelChanged = viewModel::setVivaVoiceLevel,
                                    onSpeechError = viewModel::setVivaError,
                                    onDraftTextChange = viewModel::updateVivaDraftText,
                                    onSubmitAnswer = viewModel::submitVivaAnswer,
                                    onFinishEarly = viewModel::finishVoiceViva,
                                    onRestartViva = viewModel::openVoiceViva,
                                    onShowMessage = viewModel::showToast
                                )
                            }
                        }

                        ExamZeroScreen.SURVIVAL -> {
                            val pack = activePack
                            if (pack != null) {
                                SurvivalScreen(
                                    pack = pack,
                                    state = survivalState,
                                    onSelectOption = viewModel::selectSurvivalOption,
                                    onRetryMistakesOnly = { viewModel.openSurvival(mistakesOnly = true) },
                                    onRestartFull = { viewModel.openSurvival(mistakesOnly = false) },
                                    onShowMessage = viewModel::showToast
                                )
                            }
                        }
                    }
                }
            }

            // Floating bottom non-overlapping studio toast
            AnimatedVisibility(
                visible = toastMessage != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StudioCardElevated,
                    border = BorderStroke(1.dp, ExaminerGold.copy(alpha = 0.65f)),
                    shadowElevation = 6.dp
                ) {
                    Text(
                        text = toastMessage.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}
