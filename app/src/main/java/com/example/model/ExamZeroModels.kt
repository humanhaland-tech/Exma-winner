package com.example.model

enum class LanguageMode(val label: String) {
    AUTO("Auto (Match Notes)"),
    ENGLISH("English");

    companion object {
        fun fromRaw(raw: String?): LanguageMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: AUTO
    }
}

enum class TrainingModeType {
    STRICT_GRADER,
    VOICE_VIVA,
    SURVIVAL
}

enum class ExamZeroScreen {
    SCAN_HUB,
    HISTORY,
    MODE_HUB,
    STRICT_GRADER,
    VOICE_VIVA,
    SURVIVAL
}

data class StrictDefinition(
    val term: String = "",
    val definition: String = ""
)

data class WrittenExamQuestion(
    val id: String = "",
    val prompt: String = "",
    val marks: Int = 5,
    val markingKeywords: List<String> = emptyList()
)

data class SurvivalQuestion(
    val id: String = "",
    val question: String = "",
    val options: List<String> = emptyList(),
    val correctIndex: Int = 0,
    val correction: String = ""
)

data class StudyPack(
    val id: String = "",
    val title: String = "",
    val languageMode: String = LanguageMode.AUTO.name,
    val detectedLanguage: String = "English",
    val detectedLanguageCode: String = "en-US",
    val extractedReferenceNotes: String = "",
    val keyConcepts: List<String> = emptyList(),
    val strictDefinitions: List<StrictDefinition> = emptyList(),
    val writtenQuestions: List<WrittenExamQuestion> = emptyList(),
    val survivalQuestions: List<SurvivalQuestion> = emptyList(),
    val weakSpots: List<String> = emptyList(),
    val bookmarked: Boolean = false,
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L,
    val lastStudiedAtMillis: Long = 0L
)

data class UserProgressStats(
    val totalXp: Int = 0,
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    val lastActiveDate: String = "",
    val activeDates: List<String> = emptyList(),
    val sessionsCompleted: Int = 0,
    val updatedAtMillis: Long = 0L
) {
    val rankTitle: String
        get() = when {
            totalXp >= 1500 -> "ZERO-MERCY"
            totalXp >= 800 -> "EXAMINER"
            totalXp >= 400 -> "SCHOLAR"
            totalXp >= 150 -> "CHALLENGER"
            else -> "CANDIDATE"
        }

    val rankProgress: Float
        get() = when {
            totalXp >= 1500 -> 1f
            totalXp >= 800 -> (totalXp - 800) / 700f
            totalXp >= 400 -> (totalXp - 400) / 400f
            totalXp >= 150 -> (totalXp - 150) / 250f
            else -> totalXp / 150f
        }.coerceIn(0f, 1f)

    val nextRankXp: Int
        get() = when {
            totalXp >= 1500 -> 1500
            totalXp >= 800 -> 1500
            totalXp >= 400 -> 800
            totalXp >= 150 -> 400
            else -> 150
        }
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface ScanUiState {
    data object Idle : ScanUiState
    data class Analyzing(
        val stepIndex: Int,
        val stepLabel: String,
        val elapsedSeconds: Int
    ) : ScanUiState
    data class Error(val message: String) : ScanUiState
}

data class GradeReport(
    val isLegible: Boolean = true,
    val score: Double,
    val maxMarks: Int,
    val keywordsHit: List<String>,
    val missingKeywords: List<String>,
    val examinerRedPen: String,
    val fullMarksFix: String,
    val xpAwarded: Int = 0
)

data class VivaEvaluation(
    val scoreDelta: Int,
    val verdict: String,
    val weakSpot: String,
    val followUpQuestion: String
)

enum class VivaOutcomeGrade(val label: String) {
    EXAM_READY("EXAM READY"),
    BORDERLINE("BORDERLINE"),
    NOT_READY("NOT READY")
}

data class VivaSessionState(
    val running: Boolean = false,
    val finished: Boolean = false,
    val secondsLeft: Int = 60,
    val readinessPercent: Int = 50,
    val currentQuestion: String = "",
    val lastVerdict: String = "",
    val listening: Boolean = false,
    val speaking: Boolean = false,
    val evaluating: Boolean = false,
    val voiceLevel: Float = 0f,
    val draftTextAnswer: String = "",
    val turnCount: Int = 0,
    val weakSpots: List<String> = emptyList(),
    val askedQuestions: List<String> = emptyList(),
    val xpAwarded: Int = 0,
    val errorMessage: String? = null
) {
    val finalGrade: VivaOutcomeGrade
        get() = when {
            readinessPercent >= 75 -> VivaOutcomeGrade.EXAM_READY
            readinessPercent >= 45 -> VivaOutcomeGrade.BORDERLINE
            else -> VivaOutcomeGrade.NOT_READY
        }
}

enum class SurvivalOutcome {
    PLAYING,
    KNOCKOUT,
    SURVIVED
}

data class SurvivalFeedback(
    val selectedOptionIndex: Int,
    val correct: Boolean,
    val correction: String
)

data class SurvivalSessionState(
    val heartsLeft: Int = 3,
    val queue: List<SurvivalQuestion> = emptyList(),
    val clearedIds: Set<String> = emptySet(),
    val missedIds: Set<String> = emptySet(),
    val totalUniqueCount: Int = 0,
    val streak: Int = 0,
    val totalAttempts: Int = 0,
    val correctAttempts: Int = 0,
    val feedback: SurvivalFeedback? = null,
    val shakeCounter: Int = 0,
    val outcome: SurvivalOutcome = SurvivalOutcome.PLAYING,
    val xpAwarded: Int = 0
) {
    val currentQuestion: SurvivalQuestion?
        get() = queue.firstOrNull()

    val accuracyPercent: Int
        get() = if (totalAttempts == 0) 100 else ((correctAttempts * 100f) / totalAttempts).toInt().coerceIn(0, 100)
}
