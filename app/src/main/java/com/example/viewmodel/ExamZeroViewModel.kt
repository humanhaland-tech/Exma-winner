package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.GeminiAiRepository
import com.example.data.StudyPackRepository
import com.example.model.ExamZeroScreen
import com.example.model.GradeReport
import com.example.model.LanguageMode
import com.example.model.ScanUiState
import com.example.model.StudyPack
import com.example.model.SurvivalFeedback
import com.example.model.SurvivalOutcome
import com.example.model.SurvivalQuestion
import com.example.model.SurvivalSessionState
import com.example.model.UiState
import com.example.model.UserProgressStats
import com.example.model.VivaOutcomeGrade
import com.example.model.VivaSessionState
import com.example.util.ImageCompressor
import com.example.util.PdfSummaryExporter
import com.example.util.StudioAudioEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "ExamZeroViewModel"

class ExamZeroViewModel(
    private val studyPackRepository: StudyPackRepository,
    private val geminiAiRepository: GeminiAiRepository,
    val audioEngine: StudioAudioEngine
) : ViewModel() {

    // --- Local Room Observed State ---
    val studyPacksState: StateFlow<UiState<List<StudyPack>>> = studyPackRepository.observeStudyPacks()
        .map<List<StudyPack>, UiState<List<StudyPack>>> { UiState.Success(it) }
        .catch { error ->
            if (error is CancellationException) throw error
            Log.e(TAG, "Study packs observer failed", error)
            emit(UiState.Error(error.message ?: "Failed to load saved chapters."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val userStats: StateFlow<UserProgressStats> = studyPackRepository.observeUserStats()
        .catch { error ->
            if (error is CancellationException) throw error
            Log.e(TAG, "Stats observer failed", error)
            emit(UserProgressStats())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UserProgressStats()
        )

    // --- Navigation & Shell State ---
    private val _currentScreen = MutableStateFlow(ExamZeroScreen.SCAN_HUB)
    val currentScreen: StateFlow<ExamZeroScreen> = _currentScreen.asStateFlow()

    private val _audioMuted = MutableStateFlow(false)
    val audioMuted: StateFlow<Boolean> = _audioMuted.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()
    private var toastJob: Job? = null

    private val _exportingPdf = MutableStateFlow(false)
    val exportingPdf: StateFlow<Boolean> = _exportingPdf.asStateFlow()

    // --- Active Study Pack ---
    private val _activePackId = MutableStateFlow<String?>(null)
    private val _localFallbackPack = MutableStateFlow<StudyPack?>(null)

    val activePack: StateFlow<StudyPack?> = combine(
        _activePackId,
        studyPacksState,
        _localFallbackPack
    ) { packId, packsUi, fallback ->
        val list = (packsUi as? UiState.Success)?.data.orEmpty()
        list.firstOrNull { it.id == packId } ?: fallback
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = null
    )

    // --- Screen 1: Scan Hub State ---
    private val _selectedImageUris = MutableStateFlow<List<Uri>>(emptyList())
    val selectedImageUris: StateFlow<List<Uri>> = _selectedImageUris.asStateFlow()

    private val _pastedNotes = MutableStateFlow("")
    val pastedNotes: StateFlow<String> = _pastedNotes.asStateFlow()

    private val _usePasteTab = MutableStateFlow(false)
    val usePasteTab: StateFlow<Boolean> = _usePasteTab.asStateFlow()

    private val _languageMode = MutableStateFlow(LanguageMode.AUTO)
    val languageMode: StateFlow<LanguageMode> = _languageMode.asStateFlow()

    private val _scanState = MutableStateFlow<ScanUiState>(ScanUiState.Idle)
    val scanState: StateFlow<ScanUiState> = _scanState.asStateFlow()

    private var scanJob: Job? = null
    private var scanTimerJob: Job? = null

    // --- Mode 1: Strict Grader State ---
    private val _graderQuestionIndex = MutableStateFlow(0)
    val graderQuestionIndex: StateFlow<Int> = _graderQuestionIndex.asStateFlow()

    private val _graderHandwrittenUri = MutableStateFlow<Uri?>(null)
    val graderHandwrittenUri: StateFlow<Uri?> = _graderHandwrittenUri.asStateFlow()

    private val _graderTypedAnswer = MutableStateFlow("")
    val graderTypedAnswer: StateFlow<String> = _graderTypedAnswer.asStateFlow()

    private val _graderLoading = MutableStateFlow(false)
    val graderLoading: StateFlow<Boolean> = _graderLoading.asStateFlow()

    private val _graderReport = MutableStateFlow<GradeReport?>(null)
    val graderReport: StateFlow<GradeReport?> = _graderReport.asStateFlow()

    private val _graderError = MutableStateFlow<String?>(null)
    val graderError: StateFlow<String?> = _graderError.asStateFlow()

    // --- Mode 2: 60s Voice Viva State ---
    private val _vivaState = MutableStateFlow(VivaSessionState())
    val vivaState: StateFlow<VivaSessionState> = _vivaState.asStateFlow()

    private val _vivaSpeakEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val vivaSpeakEvents: SharedFlow<String> = _vivaSpeakEvents.asSharedFlow()

    private var vivaTimerJob: Job? = null
    private var vivaEvalJob: Job? = null

    // --- Mode 3: 3-Strike Survival State ---
    private val _survivalState = MutableStateFlow(SurvivalSessionState())
    val survivalState: StateFlow<SurvivalSessionState> = _survivalState.asStateFlow()
    private var survivalAdvanceJob: Job? = null

    // --- Global Actions ---
    fun toggleMute() {
        val next = !_audioMuted.value
        _audioMuted.value = next
        audioEngine.muted = next
        if (!next) audioEngine.playClick()
    }

    fun showToast(message: String) {
        toastJob?.cancel()
        _toastMessage.value = message
        toastJob = viewModelScope.launch {
            delay(2800L)
            _toastMessage.value = null
        }
    }

    fun navigateTo(screen: ExamZeroScreen) {
        audioEngine.playClick()
        if (_currentScreen.value == ExamZeroScreen.VOICE_VIVA && screen != ExamZeroScreen.VOICE_VIVA) {
            stopVivaTimers()
        }
        _currentScreen.value = screen
    }

    fun navigateBack() {
        audioEngine.playClick()
        when (_currentScreen.value) {
            ExamZeroScreen.STRICT_GRADER,
            ExamZeroScreen.VOICE_VIVA,
            ExamZeroScreen.SURVIVAL -> {
                stopVivaTimers()
                _currentScreen.value = ExamZeroScreen.MODE_HUB
            }
            ExamZeroScreen.MODE_HUB,
            ExamZeroScreen.HISTORY -> {
                _currentScreen.value = ExamZeroScreen.SCAN_HUB
            }
            ExamZeroScreen.SCAN_HUB -> Unit
        }
    }

    fun openStudyPack(pack: StudyPack) {
        audioEngine.playClick()
        _activePackId.value = pack.id
        _localFallbackPack.value = pack
        resetGraderForPack()
        _currentScreen.value = ExamZeroScreen.MODE_HUB
    }

    // --- Scan Hub Actions ---
    fun setUsePasteTab(paste: Boolean) {
        audioEngine.playClick()
        _usePasteTab.value = paste
    }

    fun setLanguageMode(mode: LanguageMode) {
        audioEngine.playClick()
        _languageMode.value = mode
    }

    fun updatePastedNotes(text: String) {
        _pastedNotes.value = text
    }

    fun addScanImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        audioEngine.playClick()
        _selectedImageUris.update { current ->
            (current + uris).distinct().take(3)
        }
        _usePasteTab.value = false
    }

    fun removeScanImage(uri: Uri) {
        audioEngine.playClick()
        _selectedImageUris.update { it.filterNot { item -> item == uri } }
    }

    fun cancelScan() {
        audioEngine.playClick()
        scanJob?.cancel()
        scanTimerJob?.cancel()
        _scanState.value = ScanUiState.Idle
        showToast("Scan cancelled")
    }

    fun analyzeNotes(context: Context) {
        val uris = _selectedImageUris.value
        val pasted = _pastedNotes.value.trim()

        if (uris.isEmpty() && pasted.isBlank()) {
            showToast("Upload a photo of your notes or paste text first.")
            return
        }

        audioEngine.playClick()
        scanJob?.cancel()
        scanTimerJob?.cancel()

        val startTimeMs = System.currentTimeMillis()
        _scanState.value = ScanUiState.Analyzing(
            stepIndex = 0,
            stepLabel = if (uris.isNotEmpty()) "Compressing image..." else "Preparing notes...",
            elapsedSeconds = 0
        )

        scanTimerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                val current = _scanState.value
                if (current is ScanUiState.Analyzing) {
                    val elapsed = ((System.currentTimeMillis() - startTimeMs) / 1000L).toInt()
                    _scanState.value = current.copy(elapsedSeconds = elapsed)
                } else {
                    break
                }
            }
        }

        scanJob = viewModelScope.launch {
            val bitmaps = mutableListOf<android.graphics.Bitmap>()
            try {
                // Step 1: Compress images on background IO thread (max 1200px width, JPEG 78%)
                for (uri in uris) {
                    bitmaps.add(ImageCompressor.compressUriToBitmap(context, uri))
                }

                // Step 2: Extract key concepts & questions via Gemini
                updateScanStep(1, "Extracting key concepts...")
                val generated = geminiAiRepository.analyzeNotes(
                    bitmaps = bitmaps,
                    pastedNotes = pasted,
                    languageMode = _languageMode.value,
                    onBuildingStage = {
                        updateScanStep(2, "Building exam pack...")
                    }
                )

                // Step 3: Persist locally to Room
                updateScanStep(2, "Building exam pack...")
                val saveResult = studyPackRepository.saveStudyPack(generated)
                val finalPack = saveResult.getOrElse { err ->
                    Log.w(TAG, "Local save warning: ${err.message}")
                    showToast("Pack built (local save warning: ${err.localizedMessage ?: "storage error"})")
                    generated
                }

                scanTimerJob?.cancel()
                _scanState.value = ScanUiState.Idle
                _selectedImageUris.value = emptyList()
                _pastedNotes.value = ""

                audioEngine.playSuccessChime()
                openStudyPack(finalPack)
            } catch (e: TimeoutCancellationException) {
                scanTimerJob?.cancel()
                audioEngine.playWrongThud()
                _scanState.value = ScanUiState.Error(
                    "Analysis timed out. Check your connection or try a sharper photo."
                )
            } catch (e: CancellationException) {
                scanTimerJob?.cancel()
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Note analysis failed", e)
                scanTimerJob?.cancel()
                audioEngine.playWrongThud()
                _scanState.value = ScanUiState.Error(
                    e.localizedMessage ?: "Could not analyze notes. Please retry."
                )
            } finally {
                bitmaps.forEach { if (!it.isRecycled) it.recycle() }
            }
        }
    }

    private fun updateScanStep(stepIndex: Int, label: String) {
        val current = _scanState.value
        val elapsed = (current as? ScanUiState.Analyzing)?.elapsedSeconds ?: 0
        _scanState.value = ScanUiState.Analyzing(stepIndex, label, elapsed)
    }

    // --- History, Bookmarks & PDF Export ---
    fun toggleBookmark(pack: StudyPack) {
        if (pack.id.isBlank()) return
        audioEngine.playClick()
        val next = !pack.bookmarked
        viewModelScope.launch {
            val result = studyPackRepository.toggleBookmark(pack.id, next)
            if (result.isSuccess) {
                if (_localFallbackPack.value?.id == pack.id) {
                    _localFallbackPack.value = _localFallbackPack.value?.copy(bookmarked = next)
                }
                showToast(if (next) "Bookmarked chapter" else "Removed bookmark")
            } else {
                showToast("Could not update bookmark")
            }
        }
    }

    fun deleteStudyPack(pack: StudyPack) {
        if (pack.id.isBlank()) return
        audioEngine.playClick()
        viewModelScope.launch {
            val result = studyPackRepository.deleteStudyPack(pack.id)
            if (result.isSuccess) {
                if (_activePackId.value == pack.id) {
                    _activePackId.value = null
                    _localFallbackPack.value = null
                }
                showToast("Deleted \"${pack.title}\"")
            } else {
                showToast("Failed to delete chapter")
            }
        }
    }

    fun exportChapterPdf(context: Context, pack: StudyPack) {
        if (_exportingPdf.value) return
        audioEngine.playClick()
        _exportingPdf.value = true
        viewModelScope.launch {
            try {
                val uri = PdfSummaryExporter.generateChapterPdfUri(context, pack)
                PdfSummaryExporter.sharePdf(context, uri, pack.title)
                showToast("Printable PDF summary ready")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "PDF export failed", e)
                showToast("PDF export failed: ${e.localizedMessage ?: "error"}")
            } finally {
                _exportingPdf.value = false
            }
        }
    }

    // --- Mode 1: Strict Exam Grader ---
    private fun resetGraderForPack() {
        _graderQuestionIndex.value = 0
        _graderHandwrittenUri.value = null
        _graderTypedAnswer.value = ""
        _graderReport.value = null
        _graderError.value = null
        _graderLoading.value = false
    }

    fun openStrictGrader() {
        resetGraderForPack()
        navigateTo(ExamZeroScreen.STRICT_GRADER)
    }

    fun selectGraderQuestion(index: Int) {
        val pack = activePack.value ?: return
        if (pack.writtenQuestions.isEmpty()) return
        audioEngine.playClick()
        _graderQuestionIndex.value = index.coerceIn(0, pack.writtenQuestions.lastIndex)
        _graderHandwrittenUri.value = null
        _graderTypedAnswer.value = ""
        _graderReport.value = null
        _graderError.value = null
    }

    fun nextGraderQuestion() {
        val pack = activePack.value ?: return
        if (pack.writtenQuestions.isEmpty()) return
        val next = (_graderQuestionIndex.value + 1) % pack.writtenQuestions.size
        selectGraderQuestion(next)
    }

    fun setGraderHandwrittenUri(uri: Uri?) {
        audioEngine.playClick()
        _graderHandwrittenUri.value = uri
    }

    fun updateGraderTypedAnswer(text: String) {
        _graderTypedAnswer.value = text
    }

    fun submitWrittenAnswer(context: Context) {
        val pack = activePack.value ?: return
        val question = pack.writtenQuestions.getOrNull(_graderQuestionIndex.value) ?: return
        val photoUri = _graderHandwrittenUri.value
        val typed = _graderTypedAnswer.value.trim()

        if (photoUri == null && typed.isBlank()) {
            showToast("Snap your handwritten answer or type it below.")
            return
        }

        audioEngine.playClick()
        _graderLoading.value = true
        _graderError.value = null
        _graderReport.value = null

        viewModelScope.launch {
            var bitmap: android.graphics.Bitmap? = null
            try {
                if (photoUri != null) {
                    bitmap = ImageCompressor.compressUriToBitmap(context, photoUri)
                }
                val report = geminiAiRepository.gradeWrittenAnswer(
                    pack = pack,
                    question = question,
                    handwrittenBitmap = bitmap,
                    typedAnswer = typed
                )

                if (!report.isLegible) {
                    audioEngine.playWrongThud()
                    _graderReport.value = report.copy(xpAwarded = 0)
                    _graderLoading.value = false
                    return@launch
                }

                val ratio = if (report.maxMarks > 0) report.score / report.maxMarks else 0.0
                val xp = if (ratio >= 0.8) 40 else 25
                if (ratio >= 0.6) audioEngine.playSuccessChime() else audioEngine.playWrongThud()

                _graderReport.value = report.copy(xpAwarded = xp)
                _graderLoading.value = false

                // Record daily streak + XP and store missed keywords as weak spots
                recordTrainingCompletion(xp, pack, report.missingKeywords.map { "Missing keyword: $it" })
            } catch (e: TimeoutCancellationException) {
                audioEngine.playWrongThud()
                _graderLoading.value = false
                _graderError.value = "Grading timed out. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Strict grading failed", e)
                audioEngine.playWrongThud()
                _graderLoading.value = false
                _graderError.value = e.localizedMessage ?: "Failed to grade answer."
            } finally {
                bitmap?.let { if (!it.isRecycled) it.recycle() }
            }
        }
    }

    // --- Mode 2: 60-Second Voice Viva ---
    fun openVoiceViva() {
        val pack = activePack.value ?: return
        stopVivaTimers()
        val openingQuestion = buildOpeningVivaQuestion(pack)
        _vivaState.value = VivaSessionState(
            running = true,
            finished = false,
            secondsLeft = 60,
            readinessPercent = 50,
            currentQuestion = openingQuestion,
            lastVerdict = "",
            askedQuestions = listOf(openingQuestion)
        )
        navigateTo(ExamZeroScreen.VOICE_VIVA)
        _vivaSpeakEvents.tryEmit(openingQuestion)
        startVivaCountdown()
    }

    private fun buildOpeningVivaQuestion(pack: StudyPack): String {
        val firstDef = pack.strictDefinitions.firstOrNull()
        if (firstDef != null) {
            return "Quickly define ${firstDef.term} and state its key condition."
        }
        val firstConcept = pack.keyConcepts.firstOrNull()
        if (firstConcept != null) {
            return "Explain $firstConcept from ${pack.title} in one clear sentence."
        }
        return pack.writtenQuestions.firstOrNull()?.prompt
            ?: "Summarize the core principle of ${pack.title}."
    }

    private fun startVivaCountdown() {
        vivaTimerJob?.cancel()
        vivaTimerJob = viewModelScope.launch {
            while (_vivaState.value.running && _vivaState.value.secondsLeft > 0) {
                delay(1000L)
                val snapshot = _vivaState.value
                // Fair timer: pause countdown while examiner is speaking or evaluating
                if (snapshot.speaking || snapshot.evaluating) continue
                val nextSeconds = (snapshot.secondsLeft - 1).coerceAtLeast(0)
                _vivaState.update { it.copy(secondsLeft = nextSeconds) }
                if (nextSeconds in 1..10) {
                    audioEngine.playVivaTick(urgent = true)
                }
                if (nextSeconds == 0) {
                    finishVoiceViva()
                    break
                }
            }
        }
    }

    fun finishVoiceViva() {
        val current = _vivaState.value
        if (current.finished) return
        stopVivaTimers()

        val xp = when (current.finalGrade) {
            VivaOutcomeGrade.EXAM_READY -> 55
            VivaOutcomeGrade.BORDERLINE -> 40
            VivaOutcomeGrade.NOT_READY -> 30
        }
        if (current.finalGrade == VivaOutcomeGrade.EXAM_READY) {
            audioEngine.playVictory()
        } else {
            audioEngine.playSuccessChime()
        }

        _vivaState.update {
            it.copy(
                running = false,
                finished = true,
                listening = false,
                speaking = false,
                evaluating = false,
                xpAwarded = xp
            )
        }

        activePack.value?.let { pack ->
            recordTrainingCompletion(xp, pack, current.weakSpots)
        }
    }

    fun updateVivaDraftText(text: String) {
        _vivaState.update { it.copy(draftTextAnswer = text) }
    }

    fun setVivaListening(listening: Boolean) {
        _vivaState.update { it.copy(listening = listening, errorMessage = if (listening) null else it.errorMessage) }
    }

    fun setVivaSpeaking(speaking: Boolean) {
        _vivaState.update { it.copy(speaking = speaking) }
    }

    fun setVivaVoiceLevel(level: Float) {
        _vivaState.update { it.copy(voiceLevel = level) }
    }

    fun setVivaError(message: String?) {
        _vivaState.update { it.copy(errorMessage = message) }
    }

    fun submitVivaAnswer(rawAnswer: String) {
        val pack = activePack.value ?: return
        val current = _vivaState.value
        if (!current.running || current.finished || current.evaluating) return

        val answer = rawAnswer.trim()
        if (answer.isBlank()) {
            showToast("Speak or type your answer first.")
            return
        }

        audioEngine.playClick()
        _vivaState.update {
            it.copy(
                evaluating = true,
                listening = false,
                draftTextAnswer = "",
                errorMessage = null
            )
        }

        vivaEvalJob?.cancel()
        vivaEvalJob = viewModelScope.launch {
            try {
                val eval = geminiAiRepository.evaluateVivaAnswer(
                    pack = pack,
                    currentQuestion = current.currentQuestion,
                    studentAnswer = answer,
                    previouslyAsked = current.askedQuestions
                )

                if (!_vivaState.value.running || _vivaState.value.finished) return@launch

                if (eval.scoreDelta >= 0) {
                    audioEngine.playSuccessChime()
                } else {
                    audioEngine.playWrongThud()
                }

                val updatedReadiness = (_vivaState.value.readinessPercent + eval.scoreDelta).coerceIn(0, 100)
                val updatedWeakSpots = if (eval.weakSpot.isNotBlank()) {
                    (_vivaState.value.weakSpots + eval.weakSpot).distinct()
                } else {
                    _vivaState.value.weakSpots
                }

                _vivaState.update {
                    it.copy(
                        evaluating = false,
                        readinessPercent = updatedReadiness,
                        lastVerdict = eval.verdict,
                        currentQuestion = eval.followUpQuestion,
                        turnCount = it.turnCount + 1,
                        weakSpots = updatedWeakSpots,
                        askedQuestions = it.askedQuestions + eval.followUpQuestion
                    )
                }

                _vivaSpeakEvents.tryEmit("${eval.verdict} ${eval.followUpQuestion}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Viva evaluation failed", e)
                audioEngine.playWrongThud()
                _vivaState.update {
                    it.copy(
                        evaluating = false,
                        errorMessage = e.localizedMessage ?: "Examiner connection hiccup. Try answering again."
                    )
                }
            }
        }
    }

    private fun stopVivaTimers() {
        vivaTimerJob?.cancel()
        vivaEvalJob?.cancel()
    }

    // --- Mode 3: 3-Strike Survival ---
    fun openSurvival(mistakesOnly: Boolean = false) {
        val pack = activePack.value ?: return
        survivalAdvanceJob?.cancel()

        val sourceQuestions: List<SurvivalQuestion> = if (mistakesOnly) {
            val missed = _survivalState.value.missedIds
            val filtered = pack.survivalQuestions.filter { it.id in missed }
            filtered.ifEmpty { pack.survivalQuestions }
        } else {
            pack.survivalQuestions
        }

        _survivalState.value = SurvivalSessionState(
            heartsLeft = 3,
            queue = sourceQuestions,
            clearedIds = emptySet(),
            missedIds = emptySet(),
            totalUniqueCount = sourceQuestions.size,
            streak = 0,
            totalAttempts = 0,
            correctAttempts = 0,
            feedback = null,
            outcome = SurvivalOutcome.PLAYING
        )
        navigateTo(ExamZeroScreen.SURVIVAL)
    }

    fun selectSurvivalOption(optionIndex: Int) {
        val current = _survivalState.value
        if (current.outcome != SurvivalOutcome.PLAYING || current.feedback != null) return
        val question = current.currentQuestion ?: return

        val isCorrect = optionIndex == question.correctIndex
        val remaining = current.queue.drop(1)

        if (isCorrect) {
            audioEngine.playSuccessChime()
            val newCleared = current.clearedIds + question.id
            _survivalState.update {
                it.copy(
                    clearedIds = newCleared,
                    streak = it.streak + 1,
                    totalAttempts = it.totalAttempts + 1,
                    correctAttempts = it.correctAttempts + 1,
                    feedback = SurvivalFeedback(
                        selectedOptionIndex = optionIndex,
                        correct = true,
                        correction = ""
                    )
                )
            }

            survivalAdvanceJob?.cancel()
            survivalAdvanceJob = viewModelScope.launch {
                delay(520L)
                if (remaining.isEmpty()) {
                    val hearts = _survivalState.value.heartsLeft
                    val xp = 50 + (hearts * 10)
                    audioEngine.playVictory()
                    _survivalState.update {
                        it.copy(
                            queue = emptyList(),
                            feedback = null,
                            outcome = SurvivalOutcome.SURVIVED,
                            xpAwarded = xp
                        )
                    }
                    activePack.value?.let { pack ->
                        val missedTexts = pack.survivalQuestions
                            .filter { q -> q.id in _survivalState.value.missedIds }
                            .map { q -> q.correction }
                        recordTrainingCompletion(xp, pack, missedTexts)
                    }
                } else {
                    _survivalState.update {
                        it.copy(queue = remaining, feedback = null)
                    }
                }
            }
        } else {
            audioEngine.playHeartBreak()
            val newHearts = (current.heartsLeft - 1).coerceAtLeast(0)
            val newMissed = current.missedIds + question.id

            // Re-queue missed question 2 slots later with SHUFFLED options (remapping correctIndex)
            val shuffledQuestion = shuffleSurvivalOptions(question)
            val requeued = remaining.toMutableList()
            val insertAt = minOf(2, requeued.size)
            requeued.add(insertAt, shuffledQuestion)

            _survivalState.update {
                it.copy(
                    heartsLeft = newHearts,
                    missedIds = newMissed,
                    streak = 0,
                    totalAttempts = it.totalAttempts + 1,
                    shakeCounter = it.shakeCounter + 1,
                    feedback = SurvivalFeedback(
                        selectedOptionIndex = optionIndex,
                        correct = false,
                        correction = question.correction
                    )
                )
            }

            survivalAdvanceJob?.cancel()
            survivalAdvanceJob = viewModelScope.launch {
                delay(1650L)
                if (newHearts == 0) {
                    val xp = 15
                    _survivalState.update {
                        it.copy(
                            feedback = null,
                            outcome = SurvivalOutcome.KNOCKOUT,
                            xpAwarded = xp
                        )
                    }
                    activePack.value?.let { pack ->
                        val missedTexts = pack.survivalQuestions
                            .filter { q -> q.id in _survivalState.value.missedIds }
                            .map { q -> q.correction }
                        recordTrainingCompletion(xp, pack, missedTexts)
                    }
                } else {
                    _survivalState.update {
                        it.copy(queue = requeued, feedback = null)
                    }
                }
            }
        }
    }

    private fun shuffleSurvivalOptions(question: SurvivalQuestion): SurvivalQuestion {
        if (question.options.size < 2) return question
        val indexed = question.options.mapIndexed { idx, text -> idx to text }.shuffled()
        val newCorrectIdx = indexed.indexOfFirst { (origIdx, _) -> origIdx == question.correctIndex }
            .coerceIn(0, indexed.lastIndex)
        return question.copy(
            options = indexed.map { it.second },
            correctIndex = newCorrectIdx
        )
    }

    private fun recordTrainingCompletion(
        xpAwarded: Int,
        pack: StudyPack,
        newWeakSpots: List<String>
    ) {
        viewModelScope.launch {
            val statsResult = studyPackRepository.recordTrainingActivity(xpAwarded)
            statsResult.onSuccess { updated ->
                showToast("+$xpAwarded XP • ${updated.currentStreak}-day streak!")
            }
            if (pack.id.isNotBlank() && newWeakSpots.isNotEmpty()) {
                val mergedResult = studyPackRepository.appendWeakSpots(
                    packId = pack.id,
                    existingWeakSpots = pack.weakSpots,
                    newWeakSpots = newWeakSpots
                )
                mergedResult.onSuccess { merged ->
                    if (_localFallbackPack.value?.id == pack.id) {
                        _localFallbackPack.value = _localFallbackPack.value?.copy(weakSpots = merged)
                    }
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopVivaTimers()
        scanJob?.cancel()
        scanTimerJob?.cancel()
        survivalAdvanceJob?.cancel()
        audioEngine.release()
    }
}
