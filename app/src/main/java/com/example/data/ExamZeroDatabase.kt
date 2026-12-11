package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.model.StrictDefinition
import com.example.model.StudyPack
import com.example.model.SurvivalQuestion
import com.example.model.UserProgressStats
import com.example.model.WrittenExamQuestion
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

@Entity(tableName = "study_packs")
data class StudyPackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val languageMode: String,
    val detectedLanguage: String,
    val detectedLanguageCode: String,
    val extractedReferenceNotes: String,
    val keyConceptsJson: String,
    val strictDefinitionsJson: String,
    val writtenQuestionsJson: String,
    val survivalQuestionsJson: String,
    val weakSpotsJson: String,
    val bookmarked: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val lastStudiedAtMillis: Long
)

@Entity(tableName = "user_stats")
data class UserStatsEntity(
    @PrimaryKey val id: Int = 1,
    val totalXp: Int = 0,
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    val lastActiveDate: String = "",
    val activeDatesJson: String = "[]",
    val sessionsCompleted: Int = 0,
    val updatedAtMillis: Long = 0L
)

@Dao
interface ExamZeroDao {
    @Query("SELECT * FROM study_packs ORDER BY createdAtMillis DESC")
    fun observeStudyPacks(): Flow<List<StudyPackEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStudyPack(entity: StudyPackEntity)

    @Query("UPDATE study_packs SET bookmarked = :bookmarked, updatedAtMillis = :updatedAtMillis WHERE id = :packId")
    suspend fun updateBookmark(packId: String, bookmarked: Boolean, updatedAtMillis: Long)

    @Query("UPDATE study_packs SET weakSpotsJson = :weakSpotsJson, lastStudiedAtMillis = :updatedAtMillis, updatedAtMillis = :updatedAtMillis WHERE id = :packId")
    suspend fun updateWeakSpots(packId: String, weakSpotsJson: String, updatedAtMillis: Long)

    @Query("DELETE FROM study_packs WHERE id = :packId")
    suspend fun deleteStudyPack(packId: String)

    @Query("SELECT * FROM user_stats WHERE id = 1 LIMIT 1")
    fun observeUserStats(): Flow<UserStatsEntity?>

    @Query("SELECT * FROM user_stats WHERE id = 1 LIMIT 1")
    suspend fun getUserStatsOnce(): UserStatsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUserStats(entity: UserStatsEntity)
}

@Database(
    entities = [StudyPackEntity::class, UserStatsEntity::class],
    version = 1,
    exportSchema = false
)
abstract class ExamZeroDatabase : RoomDatabase() {
    abstract fun examZeroDao(): ExamZeroDao

    companion object {
        @Volatile
        private var INSTANCE: ExamZeroDatabase? = null

        fun getInstance(context: Context): ExamZeroDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ExamZeroDatabase::class.java,
                    "examzero_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

internal object ExamZeroEntityMapper {

    fun toEntity(pack: StudyPack): StudyPackEntity {
        return StudyPackEntity(
            id = pack.id,
            title = pack.title,
            languageMode = pack.languageMode,
            detectedLanguage = pack.detectedLanguage,
            detectedLanguageCode = pack.detectedLanguageCode,
            extractedReferenceNotes = pack.extractedReferenceNotes,
            keyConceptsJson = encodeStringList(pack.keyConcepts),
            strictDefinitionsJson = encodeDefinitions(pack.strictDefinitions),
            writtenQuestionsJson = encodeWrittenQuestions(pack.writtenQuestions),
            survivalQuestionsJson = encodeSurvivalQuestions(pack.survivalQuestions),
            weakSpotsJson = encodeStringList(pack.weakSpots),
            bookmarked = pack.bookmarked,
            createdAtMillis = pack.createdAtMillis,
            updatedAtMillis = pack.updatedAtMillis,
            lastStudiedAtMillis = pack.lastStudiedAtMillis
        )
    }

    fun toDomain(entity: StudyPackEntity): StudyPack {
        return StudyPack(
            id = entity.id,
            title = entity.title,
            languageMode = entity.languageMode,
            detectedLanguage = entity.detectedLanguage,
            detectedLanguageCode = entity.detectedLanguageCode,
            extractedReferenceNotes = entity.extractedReferenceNotes,
            keyConcepts = decodeStringList(entity.keyConceptsJson),
            strictDefinitions = decodeDefinitions(entity.strictDefinitionsJson),
            writtenQuestions = decodeWrittenQuestions(entity.writtenQuestionsJson),
            survivalQuestions = decodeSurvivalQuestions(entity.survivalQuestionsJson),
            weakSpots = decodeStringList(entity.weakSpotsJson),
            bookmarked = entity.bookmarked,
            createdAtMillis = entity.createdAtMillis,
            updatedAtMillis = entity.updatedAtMillis,
            lastStudiedAtMillis = entity.lastStudiedAtMillis
        )
    }

    fun toDomain(entity: UserStatsEntity?): UserProgressStats {
        if (entity == null) return UserProgressStats()
        return UserProgressStats(
            totalXp = entity.totalXp,
            currentStreak = entity.currentStreak,
            longestStreak = entity.longestStreak,
            lastActiveDate = entity.lastActiveDate,
            activeDates = decodeStringList(entity.activeDatesJson),
            sessionsCompleted = entity.sessionsCompleted,
            updatedAtMillis = entity.updatedAtMillis
        )
    }

    fun encodeStringList(list: List<String>): String {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        return arr.toString()
    }

    fun decodeStringList(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { index -> arr.optString(index, "") }.filter { it.isNotEmpty() }
        }.getOrDefault(emptyList())
    }

    private fun encodeDefinitions(list: List<StrictDefinition>): String {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject()
                    .put("term", item.term)
                    .put("definition", item.definition)
            )
        }
        return arr.toString()
    }

    private fun decodeDefinitions(raw: String): List<StrictDefinition> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val obj = arr.getJSONObject(i)
                StrictDefinition(
                    term = obj.optString("term", ""),
                    definition = obj.optString("definition", "")
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeWrittenQuestions(list: List<WrittenExamQuestion>): String {
        val arr = JSONArray()
        list.forEach { q ->
            val kwArr = JSONArray()
            q.markingKeywords.forEach { kwArr.put(it) }
            arr.put(
                JSONObject()
                    .put("id", q.id)
                    .put("prompt", q.prompt)
                    .put("marks", q.marks)
                    .put("markingKeywords", kwArr)
            )
        }
        return arr.toString()
    }

    private fun decodeWrittenQuestions(raw: String): List<WrittenExamQuestion> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val obj = arr.getJSONObject(i)
                val kwArr = obj.optJSONArray("markingKeywords")
                val keywords = if (kwArr != null) {
                    List(kwArr.length()) { k -> kwArr.optString(k, "") }.filter { it.isNotEmpty() }
                } else {
                    emptyList()
                }
                WrittenExamQuestion(
                    id = obj.optString("id", "wq_${i + 1}"),
                    prompt = obj.optString("prompt", ""),
                    marks = obj.optInt("marks", 5),
                    markingKeywords = keywords
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeSurvivalQuestions(list: List<SurvivalQuestion>): String {
        val arr = JSONArray()
        list.forEach { q ->
            val optArr = JSONArray()
            q.options.forEach { optArr.put(it) }
            arr.put(
                JSONObject()
                    .put("id", q.id)
                    .put("question", q.question)
                    .put("options", optArr)
                    .put("correctIndex", q.correctIndex)
                    .put("correction", q.correction)
            )
        }
        return arr.toString()
    }

    private fun decodeSurvivalQuestions(raw: String): List<SurvivalQuestion> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val obj = arr.getJSONObject(i)
                val optArr = obj.optJSONArray("options")
                val options = if (optArr != null) {
                    List(optArr.length()) { o -> optArr.optString(o, "") }
                } else {
                    emptyList()
                }
                SurvivalQuestion(
                    id = obj.optString("id", "sq_${i + 1}"),
                    question = obj.optString("question", ""),
                    options = options,
                    correctIndex = obj.optInt("correctIndex", 0),
                    correction = obj.optString("correction", "")
                )
            }
        }.getOrDefault(emptyList())
    }
}
