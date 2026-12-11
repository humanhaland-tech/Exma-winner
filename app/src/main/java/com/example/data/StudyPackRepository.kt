package com.example.data

import android.content.Context
import android.util.Log
import com.example.model.StrictDefinition
import com.example.model.StudyPack
import com.example.model.SurvivalQuestion
import com.example.model.UserProgressStats
import com.example.model.WrittenExamQuestion
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private const val TAG = "StudyPackRepository"

class StudyPackRepository(private val dao: ExamZeroDao) {

    constructor(context: Context) : this(
        ExamZeroDatabase.getInstance(context).examZeroDao()
    )

    fun observeStudyPacks(): Flow<List<StudyPack>> =
        dao.observeStudyPacks().map { entities ->
            entities.map(ExamZeroEntityMapper::toDomain)
        }

    fun observeUserStats(): Flow<UserProgressStats> =
        dao.observeUserStats().map(ExamZeroEntityMapper::toDomain)

    suspend fun saveStudyPack(pack: StudyPack): Result<StudyPack> {
        return try {
            val now = System.currentTimeMillis()
            val packId = pack.id.ifBlank { UUID.randomUUID().toString() }

            val sanitizedTitle = pack.title.trim().ifBlank { "Untitled Chapter" }.take(180)
            val sanitizedLanguageMode = if (pack.languageMode == "ENGLISH") "ENGLISH" else "AUTO"
            val sanitizedDetectedLang = pack.detectedLanguage.trim().ifBlank { "English" }.take(60)
            val sanitizedLangCode = pack.detectedLanguageCode.trim().ifBlank { "en-US" }.take(20)
            val sanitizedRefNotes = pack.extractedReferenceNotes.trim().take(16000)
            val sanitizedConcepts = pack.keyConcepts.map { it.trim() }.filter { it.isNotEmpty() }.take(24)
            val sanitizedDefs = pack.strictDefinitions.take(24).map { def ->
                StrictDefinition(
                    term = def.term.trim().take(120),
                    definition = def.definition.trim().take(500)
                )
            }
            val sanitizedWritten = pack.writtenQuestions.take(6).mapIndexed { index, q ->
                WrittenExamQuestion(
                    id = q.id.ifBlank { "wq_${index + 1}" },
                    prompt = q.prompt.trim().take(600),
                    marks = if (q.marks == 3) 3 else 5,
                    markingKeywords = q.markingKeywords.map { it.trim() }.filter { it.isNotEmpty() }.take(12)
                )
            }
            val sanitizedSurvival = pack.survivalQuestions.take(12).mapIndexed { index, q ->
                SurvivalQuestion(
                    id = q.id.ifBlank { "sq_${index + 1}" },
                    question = q.question.trim().take(400),
                    options = q.options.map { it.trim() }.take(4),
                    correctIndex = q.correctIndex.coerceIn(0, 3),
                    correction = q.correction.trim().take(400)
                )
            }
            val sanitizedWeakSpots = pack.weakSpots.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(40)

            require(sanitizedWritten.isNotEmpty()) { "Study pack must include written questions." }
            require(sanitizedSurvival.isNotEmpty()) { "Study pack must include survival questions." }

            val sanitizedPack = pack.copy(
                id = packId,
                title = sanitizedTitle,
                languageMode = sanitizedLanguageMode,
                detectedLanguage = sanitizedDetectedLang,
                detectedLanguageCode = sanitizedLangCode,
                extractedReferenceNotes = sanitizedRefNotes,
                keyConcepts = sanitizedConcepts,
                strictDefinitions = sanitizedDefs,
                writtenQuestions = sanitizedWritten,
                survivalQuestions = sanitizedSurvival,
                weakSpots = sanitizedWeakSpots,
                createdAtMillis = if (pack.createdAtMillis > 0L) pack.createdAtMillis else now,
                updatedAtMillis = now,
                lastStudiedAtMillis = now
            )

            dao.insertStudyPack(ExamZeroEntityMapper.toEntity(sanitizedPack))
            Result.success(sanitizedPack)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save study pack locally", e)
            Result.failure(e)
        }
    }

    suspend fun toggleBookmark(packId: String, bookmarked: Boolean): Result<Unit> {
        return try {
            require(packId.isNotBlank()) { "Study pack ID is required." }
            dao.updateBookmark(packId, bookmarked, System.currentTimeMillis())
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to update bookmark", e)
            Result.failure(e)
        }
    }

    suspend fun appendWeakSpots(
        packId: String,
        existingWeakSpots: List<String>,
        newWeakSpots: List<String>
    ): Result<List<String>> {
        return try {
            require(packId.isNotBlank()) { "Study pack ID is required." }
            val merged = (existingWeakSpots + newWeakSpots)
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .take(40)
            dao.updateWeakSpots(
                packId = packId,
                weakSpotsJson = ExamZeroEntityMapper.encodeStringList(merged),
                updatedAtMillis = System.currentTimeMillis()
            )
            Result.success(merged)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to update weak spots", e)
            Result.failure(e)
        }
    }

    suspend fun deleteStudyPack(packId: String): Result<Unit> {
        return try {
            require(packId.isNotBlank()) { "Study pack ID is required." }
            dao.deleteStudyPack(packId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to delete study pack", e)
            Result.failure(e)
        }
    }

    suspend fun recordTrainingActivity(xpAwarded: Int): Result<UserProgressStats> {
        return try {
            val safeXp = xpAwarded.coerceIn(0, 5000)
            val now = System.currentTimeMillis()
            val todayKey = formatDateKey(Date())
            val yesterdayKey = formatDateKey(
                Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }.time
            )

            val existing = ExamZeroEntityMapper.toDomain(dao.getUserStatsOnce())

            // Idempotent per-calendar-day streak increment: XP adds every session, streak increments at most once per day.
            val nextStreak = when (existing.lastActiveDate) {
                todayKey -> maxOf(1, existing.currentStreak)
                yesterdayKey -> existing.currentStreak + 1
                else -> 1
            }.coerceAtMost(10000)

            val nextLongest = maxOf(existing.longestStreak, nextStreak).coerceAtMost(10000)
            val nextTotalXp = (existing.totalXp + safeXp).coerceAtMost(10000000)
            val nextSessions = (existing.sessionsCompleted + 1).coerceAtMost(1000000)
            val nextDates = (existing.activeDates + todayKey).distinct().takeLast(365)

            val updatedEntity = UserStatsEntity(
                id = 1,
                totalXp = nextTotalXp,
                currentStreak = nextStreak,
                longestStreak = nextLongest,
                lastActiveDate = todayKey,
                activeDatesJson = ExamZeroEntityMapper.encodeStringList(nextDates),
                sessionsCompleted = nextSessions,
                updatedAtMillis = now
            )
            dao.upsertUserStats(updatedEntity)
            Result.success(ExamZeroEntityMapper.toDomain(updatedEntity))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to record training activity", e)
            Result.failure(e)
        }
    }

    companion object {
        fun formatDateKey(date: Date): String {
            return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(date)
        }
    }
}
