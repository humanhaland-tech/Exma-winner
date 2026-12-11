package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.example.model.GradeReport
import com.example.model.LanguageMode
import com.example.model.StrictDefinition
import com.example.model.StudyPack
import com.example.model.SurvivalQuestion
import com.example.model.VivaEvaluation
import com.example.model.WrittenExamQuestion
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "ExamZeroGemini"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val VIVA_TIMEOUT_MS = 14_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class GeminiAiRepository {

    private val studyPackSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short descriptive chapter or topic title from the scanned notes"),
            "detectedLanguage" to Schema.string(description = "Detected language name of the notes, e.g. English, Spanish, Hindi, Malayalam"),
            "detectedLanguageCode" to Schema.string(description = "Strict BCP-47 locale tag matching the output language, e.g. en-US, hi-IN, ml-IN, es-ES, fr-FR"),
            "extractedReferenceNotes" to Schema.string(description = "Compact 400 to 800 word structured reference summary capturing all definitions, formulas, conditions, and key facts from the scanned pages so later grading and viva stay grounded"),
            "keyConcepts" to Schema.array(
                items = Schema.string(),
                description = "6 to 10 concise key concepts/facts extracted strictly from the notes"
            ),
            "strictDefinitions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "term" to Schema.string(description = "Technical term, law, or formula name"),
                        "definition" to Schema.string(description = "Strict, exam-grade 1-2 sentence definition or formula condition")
                    )
                ),
                description = "4 to 8 strict exam definitions from the notes"
            ),
            "writtenQuestions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "prompt" to Schema.string(description = "High-probability formal exam question grounded strictly in the notes"),
                        "marks" to Schema.integer(description = "Either 3 or 5"),
                        "markingKeywords" to Schema.array(
                            items = Schema.string(),
                            description = "4 to 6 exact official marking keywords/phrases required for full marks"
                        )
                    )
                ),
                description = "Exactly 3 written exam questions (mix of 3 and 5 marks)"
            ),
            "survivalQuestions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "question" to Schema.string(description = "Sharp, rapid-fire active recall question strictly from the notes"),
                        "options" to Schema.array(
                            items = Schema.string(),
                            description = "Exactly 4 plausible concise options"
                        ),
                        "correctIndex" to Schema.integer(description = "0-based index (0 to 3) of the single correct option"),
                        "correction" to Schema.string(description = "Punchy 1-line examiner correction explaining the exact right fact")
                    )
                ),
                description = "Exactly 8 active recall survival questions"
            )
        )
    )

    private val gradeReportSchema = Schema.obj(
        properties = mapOf(
            "isLegible" to Schema.boolean(description = "False ONLY if an uploaded handwritten photo is too blurry, dark, cropped, or unreadable to grade fairly; true otherwise"),
            "score" to Schema.double(description = "Strict score awarded between 0 and maxMarks in 0.5 increments"),
            "keywordsHit" to Schema.array(
                items = Schema.string(),
                description = "Official marking keywords or concepts the student clearly got right"
            ),
            "missingKeywords" to Schema.array(
                items = Schema.string(),
                description = "Exact marking terms or conditions missing that cost marks"
            ),
            "examinerRedPen" to Schema.string(description = "1 to 2 direct, ruthless, no-nonsense examiner sentences explaining why marks were deducted or awarded"),
            "fullMarksFix" to Schema.string(description = "Exact 1 to 2 missing sentences the student should add to turn this into a full-marks answer")
        )
    )

    private val vivaEvalSchema = Schema.obj(
        properties = mapOf(
            "scoreDelta" to Schema.integer(description = "Readiness score change from -15 to +20 based on answer accuracy and precision"),
            "verdict" to Schema.string(description = "Punchy 1-sentence oral examiner reaction (max 22 words)"),
            "weakSpot" to Schema.string(description = "Concise 3-8 word weak spot exposed if answer was incomplete/wrong, or empty string if strong"),
            "followUpQuestion" to Schema.string(description = "Next sharp 1-sentence conceptual oral exam question strictly from the notes (max 22 words)")
        )
    )

    private fun studyPackConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = studyPackSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private fun graderConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = gradeReportSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private fun vivaConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = vivaEvalSchema
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryPackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = studyPackConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackPackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = studyPackConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val primaryGraderModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = graderConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackGraderModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = graderConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val fastVivaModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = vivaConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val backupVivaModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = vivaConfig(ThinkingLevel.LOW)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun streamJsonWithFailover(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        primaryTimeoutMs: Long,
        fallbackTimeoutMs: Long,
        prompt: Content
    ): String {
        try {
            return withTimeout(primaryTimeoutMs) {
                val buffer = StringBuilder()
                primary.generateContentStream(prompt).collect { chunk ->
                    val text = chunk.text
                    if (!text.isNullOrEmpty()) {
                        buffer.append(text)
                    }
                }
                buffer.toString()
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${primaryTimeoutMs}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; failing over", e)
        }

        return withTimeout(fallbackTimeoutMs) {
            val buffer = StringBuilder()
            fallback.generateContentStream(prompt).collect { chunk ->
                val text = chunk.text
                if (!text.isNullOrEmpty()) {
                    buffer.append(text)
                }
            }
            buffer.toString()
        }
    }

    suspend fun analyzeNotes(
        bitmaps: List<Bitmap>,
        pastedNotes: String,
        languageMode: LanguageMode,
        onBuildingStage: () -> Unit = {}
    ): StudyPack {
        val languageDirective = if (languageMode == LanguageMode.AUTO) {
            "LANGUAGE RULE: Detect the exact language written in the uploaded photo/notes and produce ALL output text (title, sourceSnippet, keyConcepts, strictDefinitions, writtenQuestions, markingKeywords, survivalQuestions, options, corrections) in that EXACT SAME language."
        } else {
            "LANGUAGE RULE: Produce ALL output text in clear academic English regardless of the language of the notes."
        }

        val instruction = """
            You are EXAMZERO, an elite strict exam trainer.
            Analyze the provided textbook/notes images and/or pasted notes ONLY. Do NOT invent unrelated syllabus topics.
            $languageDirective
            Requirements:
            1. Extract a crisp chapter title, exact BCP-47 detectedLanguageCode (e.g. en-US, hi-IN, ml-IN, es-ES), 6-10 key concepts, and 4-8 strict exam-grade definitions (term + exact definition/condition).
            2. Create extractedReferenceNotes: a compact 400-800 word structured summary capturing all core facts, definitions, formulas, boundary conditions, and causal steps from the notes so future Strict Grader & Voice Viva sessions stay 100% grounded.
            3. Generate EXACTLY 3 high-probability written exam questions (mix of 3 marks and 5 marks) with 4-6 exact official markingKeywords each.
            4. Generate EXACTLY 8 sharp 4-option multiple choice survival questions (correctIndex 0..3) with a 1-line examiner correction each.
        """.trimIndent()

        val prompt = content {
            text(instruction)
            bitmaps.forEach { bitmap -> image(bitmap) }
            if (pastedNotes.isNotBlank()) {
                text("STUDENT PASTED NOTES:\n${pastedNotes.trim().take(10000)}")
            }
        }

        val jsonString = streamJsonWithFailover(
            primary = primaryPackModel,
            fallback = fallbackPackModel,
            primaryTimeoutMs = PRIMARY_TIMEOUT_MS,
            fallbackTimeoutMs = FALLBACK_TIMEOUT_MS,
            prompt = prompt
        )

        onBuildingStage()
        if (jsonString.isBlank()) {
            throw IllegalStateException("Gemini returned an empty response while analyzing notes.")
        }

        val root = JSONObject(jsonString)
        val title = root.optString("title", "Scanned Chapter").trim().ifBlank { "Scanned Chapter" }
        val detectedLanguage = root.optString("detectedLanguage", "English").trim().ifBlank { "English" }
        val rawLangCode = root.optString("detectedLanguageCode", "en-US").trim().ifBlank { "en-US" }
        val detectedLanguageCode = if (languageMode == LanguageMode.ENGLISH) "en-US" else rawLangCode
        val extractedReferenceNotes = root.optString("extractedReferenceNotes", "").trim()

        val keyConceptsArray = root.optJSONArray("keyConcepts")
        val keyConcepts = buildList {
            if (keyConceptsArray != null) {
                for (i in 0 until keyConceptsArray.length()) {
                    val item = keyConceptsArray.optString(i).trim()
                    if (item.isNotEmpty()) add(item)
                }
            }
        }

        val defsArray = root.optJSONArray("strictDefinitions")
        val strictDefinitions = buildList {
            if (defsArray != null) {
                for (i in 0 until defsArray.length()) {
                    val obj = defsArray.optJSONObject(i) ?: continue
                    val term = obj.optString("term").trim()
                    val definition = obj.optString("definition").trim()
                    if (term.isNotEmpty() && definition.isNotEmpty()) {
                        add(StrictDefinition(term = term, definition = definition))
                    }
                }
            }
        }

        val writtenArray = root.optJSONArray("writtenQuestions")
        val writtenQuestions = buildList {
            if (writtenArray != null) {
                for (i in 0 until writtenArray.length()) {
                    val obj = writtenArray.optJSONObject(i) ?: continue
                    val promptText = obj.optString("prompt").trim()
                    val marks = if (obj.optInt("marks", 5) == 3) 3 else 5
                    val kwArray = obj.optJSONArray("markingKeywords")
                    val keywords = buildList {
                        if (kwArray != null) {
                            for (j in 0 until kwArray.length()) {
                                val kw = kwArray.optString(j).trim()
                                if (kw.isNotEmpty()) add(kw)
                            }
                        }
                    }
                    if (promptText.isNotEmpty()) {
                        add(
                            WrittenExamQuestion(
                                id = "wq_${i + 1}",
                                prompt = promptText,
                                marks = marks,
                                markingKeywords = keywords
                            )
                        )
                    }
                }
            }
        }

        val survivalArray = root.optJSONArray("survivalQuestions")
        val survivalQuestions = buildList {
            if (survivalArray != null) {
                for (i in 0 until survivalArray.length()) {
                    val obj = survivalArray.optJSONObject(i) ?: continue
                    val qText = obj.optString("question").trim()
                    val optArray = obj.optJSONArray("options")
                    val options = buildList {
                        if (optArray != null) {
                            for (j in 0 until optArray.length()) {
                                val opt = optArray.optString(j).trim()
                                if (opt.isNotEmpty()) add(opt)
                            }
                        }
                    }
                    val correctIdx = obj.optInt("correctIndex", 0).coerceIn(0, (options.size - 1).coerceAtLeast(0))
                    val correction = obj.optString("correction").trim()
                    if (qText.isNotEmpty() && options.size == 4) {
                        add(
                            SurvivalQuestion(
                                id = "sq_${i + 1}",
                                question = qText,
                                options = options,
                                correctIndex = correctIdx,
                                correction = correction.ifBlank { "Correct answer: ${options[correctIdx]}" }
                            )
                        )
                    }
                }
            }
        }

        if (writtenQuestions.isEmpty() || survivalQuestions.isEmpty()) {
            throw IllegalStateException("Could not extract enough structured exam questions from the scan. Try clearer notes.")
        }

        return StudyPack(
            title = title,
            languageMode = languageMode.name,
            detectedLanguage = detectedLanguage,
            detectedLanguageCode = detectedLanguageCode,
            extractedReferenceNotes = extractedReferenceNotes,
            keyConcepts = keyConcepts,
            strictDefinitions = strictDefinitions,
            writtenQuestions = writtenQuestions.take(3),
            survivalQuestions = survivalQuestions.take(8),
            weakSpots = emptyList(),
            bookmarked = false
        )
    }

    suspend fun gradeWrittenAnswer(
        pack: StudyPack,
        question: WrittenExamQuestion,
        handwrittenBitmap: Bitmap?,
        typedAnswer: String
    ): GradeReport {
        val targetLang = if (LanguageMode.fromRaw(pack.languageMode) == LanguageMode.AUTO) {
            pack.detectedLanguage.ifBlank { "English" }
        } else {
            "English"
        }

        val prompt = content {
            text(
                """
                You are a ruthless, zero-mercy official board exam grader.
                Grade the student's written/handwritten answer strictly against the source notes and official marking keywords.
                Respond ENTIRELY in $targetLang.
                - If the student uploaded a handwritten photo and the handwriting is too blurry, out-of-focus, dark, or unreadable to grade fairly, set isLegible = false and explain briefly in examinerRedPen what is unclear. Otherwise set isLegible = true.
                - Be fair but strict: deduct marks for missing conditions, imprecise terminology, or vague phrasing.
                - Score must be between 0.0 and ${question.marks}.0 in 0.5 increments.
                - examinerRedPen: 1-2 direct, no-nonsense sentences explaining why marks were cut or earned.
                - fullMarksFix: exact 1-2 missing sentences the student should add to get ${question.marks}/${question.marks}.

                CHAPTER: ${pack.title}
                GROUNDED REFERENCE NOTES:
                ${pack.extractedReferenceNotes}

                QUESTION (${question.marks} MARKS):
                ${question.prompt}

                OFFICIAL MARKING KEYWORDS:
                ${question.markingKeywords.joinToString(", ")}
                """.trimIndent()
            )
            if (handwrittenBitmap != null) {
                text("STUDENT HANDWRITTEN ANSWER PHOTO:")
                image(handwrittenBitmap)
            }
            if (typedAnswer.isNotBlank()) {
                text("STUDENT TYPED ANSWER:\n${typedAnswer.trim()}")
            }
        }

        val jsonString = streamJsonWithFailover(
            primary = primaryGraderModel,
            fallback = fallbackGraderModel,
            primaryTimeoutMs = PRIMARY_TIMEOUT_MS,
            fallbackTimeoutMs = FALLBACK_TIMEOUT_MS,
            prompt = prompt
        )

        if (jsonString.isBlank()) {
            throw IllegalStateException("Grader returned an empty response.")
        }

        val root = JSONObject(jsonString)
        val isLegible = root.optBoolean("isLegible", true)
        val rawScore = root.optDouble("score", 0.0)
        val clampedScore = (Math.round(rawScore * 2.0) / 2.0).coerceIn(0.0, question.marks.toDouble())

        val hitArray = root.optJSONArray("keywordsHit")
        val keywordsHit = buildList {
            if (hitArray != null) {
                for (i in 0 until hitArray.length()) {
                    val v = hitArray.optString(i).trim()
                    if (v.isNotEmpty()) add(v)
                }
            }
        }

        val missArray = root.optJSONArray("missingKeywords")
        val missingKeywords = buildList {
            if (missArray != null) {
                for (i in 0 until missArray.length()) {
                    val v = missArray.optString(i).trim()
                    if (v.isNotEmpty()) add(v)
                }
            }
        }

        return GradeReport(
            isLegible = isLegible,
            score = clampedScore,
            maxMarks = question.marks,
            keywordsHit = keywordsHit,
            missingKeywords = missingKeywords,
            examinerRedPen = root.optString("examinerRedPen").trim()
                .ifBlank { "Review the missing marking keywords and tighten your definitions." },
            fullMarksFix = root.optString("fullMarksFix").trim()
                .ifBlank { "Include the exact missing keywords directly tied to the core mechanism." }
        )
    }

    suspend fun evaluateVivaAnswer(
        pack: StudyPack,
        currentQuestion: String,
        studentAnswer: String,
        previouslyAsked: List<String>
    ): VivaEvaluation {
        val targetLang = if (LanguageMode.fromRaw(pack.languageMode) == LanguageMode.AUTO) {
            pack.detectedLanguage.ifBlank { "English" }
        } else {
            "English"
        }

        val prompt = content {
            text(
                """
                You are conducting a tense, rapid-fire 60-second oral exam (Voice Viva) strictly based on the chapter below.
                Respond ENTIRELY in $targetLang. Keep both verdict and followUpQuestion razor-sharp (max 20 words each).
                CHAPTER: ${pack.title}
                GROUNDED REFERENCE NOTES: ${pack.extractedReferenceNotes.take(4000)}
                KEY CONCEPTS: ${pack.keyConcepts.joinToString("; ")}
                PREVIOUSLY ASKED: ${previouslyAsked.takeLast(6).joinToString(" | ")}

                CURRENT QUESTION ASKED: $currentQuestion
                STUDENT SPOKEN ANSWER: ${studentAnswer.ifBlank { "(No answer / skipped)" }}

                Evaluate immediately:
                - scoreDelta: integer -15 to +20.
                - verdict: crisp 1-sentence oral examiner reaction (e.g. "Spot on formula, but you missed the boundary condition.").
                - weakSpot: short 3-7 word gap if wrong/incomplete, else empty string "".
                - followUpQuestion: brand-new sharp 1-sentence conceptual question from the notes not yet asked.
                """.trimIndent()
            )
        }

        val jsonString = streamJsonWithFailover(
            primary = fastVivaModel,
            fallback = backupVivaModel,
            primaryTimeoutMs = VIVA_TIMEOUT_MS,
            fallbackTimeoutMs = PRIMARY_TIMEOUT_MS,
            prompt = prompt
        )

        if (jsonString.isBlank()) {
            throw IllegalStateException("Viva examiner returned an empty response.")
        }

        val root = JSONObject(jsonString)
        return VivaEvaluation(
            scoreDelta = root.optInt("scoreDelta", 0).coerceIn(-15, 20),
            verdict = root.optString("verdict").trim().ifBlank { "Noted. Moving on quickly." },
            weakSpot = root.optString("weakSpot").trim(),
            followUpQuestion = root.optString("followUpQuestion").trim()
                .ifBlank { "State one essential condition for ${pack.keyConcepts.firstOrNull() ?: pack.title}." }
        )
    }
}
