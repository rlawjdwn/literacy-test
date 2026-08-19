package com.agentedu.fullnative.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase

@Entity(tableName = "subject_progress")
data class SubjectProgressEntity(
    @PrimaryKey val subject: String,
    val currentLevel: Int,
    val streakCorrect: Int = 0,
    val streakWrong: Int = 0,
    val totalCorrect: Int = 0,
    val totalAnswered: Int = 0,
    val updatedAt: Long,
)

@Entity(
    tableName = "questions",
    indices = [Index(value = ["subject", "mode"]), Index(value = ["answered"])]
)
data class QuestionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subject: String,
    val mode: String,
    val difficulty: Int,
    val title: String,
    val passage: String,
    val questionText: String,
    val optionsJson: String,
    val correctIndex: Int,
    val explanation: String,
    val source: String,
    val createdAt: Long,
    val answered: Boolean = false,
)

@Entity(
    tableName = "answers",
    indices = [Index(value = ["questionId"], unique = true), Index(value = ["createdAt"])]
)
data class AnswerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val questionId: Long,
    val selectedIndex: Int,
    val isCorrect: Boolean,
    val difficultyBefore: Int,
    val difficultyAfter: Int,
    val reason: String,
    val socraticFeedback: String,
    val socraticQuestion: String,
    val reasoningQuality: String,
    val createdAt: Long,
)

@Entity(tableName = "theory_notes", indices = [Index(value = ["date", "subject"], unique = true)])
data class TheoryNoteEntity(
    @PrimaryKey val key: String,
    val date: String,
    val subject: String,
    val content: String,
    val source: String,
    val updatedAt: Long,
)

data class AnswerWithQuestion(
    val answerId: Long,
    val createdAt: Long,
    val selectedIndex: Int,
    val isCorrect: Boolean,
    val reason: String,
    val socraticFeedback: String,
    val socraticQuestion: String,
    val reasoningQuality: String,
    val questionId: Long,
    val subject: String,
    val mode: String,
    val difficulty: Int,
    val title: String,
    val passage: String,
    val questionText: String,
    val optionsJson: String,
    val correctIndex: Int,
    val explanation: String,
)

@Dao
interface LearningDao {
    @Query("SELECT * FROM subject_progress WHERE subject = :subject LIMIT 1")
    suspend fun progress(subject: String): SubjectProgressEntity?

    @Query("SELECT * FROM subject_progress ORDER BY updatedAt DESC")
    suspend fun allProgress(): List<SubjectProgressEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveProgress(entity: SubjectProgressEntity)

    @Insert
    suspend fun insertQuestion(entity: QuestionEntity): Long

    @Query("SELECT * FROM questions WHERE id = :id LIMIT 1")
    suspend fun question(id: Long): QuestionEntity?

    @Query("SELECT * FROM questions WHERE subject = :subject AND mode = :mode AND answered = 0 ORDER BY createdAt DESC LIMIT 1")
    suspend fun pendingQuestion(subject: String, mode: String): QuestionEntity?

    @Query("SELECT * FROM questions WHERE subject = :subject AND mode = :mode ORDER BY createdAt DESC LIMIT :limit")
    suspend fun recentQuestions(subject: String, mode: String, limit: Int): List<QuestionEntity>

    @Query("UPDATE questions SET answered = 1 WHERE id = :questionId")
    suspend fun markAnswered(questionId: Long)

    @Query("SELECT * FROM answers WHERE questionId = :questionId LIMIT 1")
    suspend fun answerForQuestion(questionId: Long): AnswerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAnswer(entity: AnswerEntity): Long

    @Query("UPDATE answers SET socraticFeedback = :feedback, socraticQuestion = :question, reasoningQuality = :quality WHERE id = :answerId")
    suspend fun updateAnswerFeedback(answerId: Long, feedback: String, question: String, quality: String)

    @Query("""
        SELECT a.id AS answerId, a.createdAt, a.selectedIndex, a.isCorrect, a.reason,
               a.socraticFeedback, a.socraticQuestion, a.reasoningQuality,
               q.id AS questionId, q.subject, q.mode, q.difficulty, q.title, q.passage,
               q.questionText, q.optionsJson, q.correctIndex, q.explanation
        FROM answers a JOIN questions q ON q.id = a.questionId
        ORDER BY a.createdAt DESC LIMIT :limit
    """)
    suspend fun recentAnswers(limit: Int): List<AnswerWithQuestion>

    @Query("""
        SELECT a.id AS answerId, a.createdAt, a.selectedIndex, a.isCorrect, a.reason,
               a.socraticFeedback, a.socraticQuestion, a.reasoningQuality,
               q.id AS questionId, q.subject, q.mode, q.difficulty, q.title, q.passage,
               q.questionText, q.optionsJson, q.correctIndex, q.explanation
        FROM answers a JOIN questions q ON q.id = a.questionId
        WHERE a.createdAt >= :start AND a.createdAt < :end
        ORDER BY a.createdAt ASC
    """)
    suspend fun answersBetween(start: Long, end: Long): List<AnswerWithQuestion>

    @Query("""
        SELECT a.id AS answerId, a.createdAt, a.selectedIndex, a.isCorrect, a.reason,
               a.socraticFeedback, a.socraticQuestion, a.reasoningQuality,
               q.id AS questionId, q.subject, q.mode, q.difficulty, q.title, q.passage,
               q.questionText, q.optionsJson, q.correctIndex, q.explanation
        FROM answers a JOIN questions q ON q.id = a.questionId
        WHERE a.isCorrect = 1 ORDER BY a.createdAt DESC LIMIT :limit
    """)
    suspend fun correctAnswers(limit: Int): List<AnswerWithQuestion>

    @Query("SELECT * FROM theory_notes WHERE date = :date AND subject = :subject LIMIT 1")
    suspend fun theory(date: String, subject: String): TheoryNoteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveTheory(entity: TheoryNoteEntity)
}

@Database(
    entities = [SubjectProgressEntity::class, QuestionEntity::class, AnswerEntity::class, TheoryNoteEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun learningDao(): LearningDao

    companion object {
        fun create(context: Context): AppDatabase = Room.databaseBuilder(
            context.applicationContext,
            AppDatabase::class.java,
            "agent_edu.db",
        ).build()
    }
}
