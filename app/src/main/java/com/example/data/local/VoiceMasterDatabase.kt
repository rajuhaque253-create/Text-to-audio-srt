package com.example.data.local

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
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "voice_profiles")
data class VoiceProfileEntity(
    @PrimaryKey val voiceId: String,
    val name: String,
    val description: String,
    val languageCode: String,
    val gender: String,
    val engine: String,
    val isCloned: Boolean = false,
    val isCustom: Boolean = false,
    val isFavorite: Boolean = false,
    val sampleFilePath: String? = null,
    val consentVerified: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "generation_records")
data class GenerationRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val inputText: String,
    val languageCode: String,
    val voiceId: String,
    val voiceName: String,
    val engine: String,
    val format: String,
    val durationMs: Long,
    val speed: Float,
    val pitch: Float,
    val stability: Float,
    val similarity: Float,
    val audioFilePath: String,
    val srtContent: String,
    val srtMode: String,
    val fileSizeBytes: Long,
    val isPlaceholder: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "srt_exports")
data class SrtExportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val generationId: Long,
    val fileName: String,
    val languageCode: String,
    val srtMode: String,
    val cueCount: Int,
    val exportedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "daily_usage")
data class DailyUsageEntity(
    @PrimaryKey val dateKey: String,
    val usedSeconds: Long,
    val generationCount: Int,
    val updatedAt: Long = System.currentTimeMillis()
)

@Dao
interface VoiceProfileDao {
    @Query("SELECT * FROM voice_profiles ORDER BY isFavorite DESC, isCloned DESC, isCustom DESC, createdAt DESC")
    fun observeAll(): Flow<List<VoiceProfileEntity>>

    @Query("SELECT COUNT(*) FROM voice_profiles")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: VoiceProfileEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(profiles: List<VoiceProfileEntity>)

    @Query("UPDATE voice_profiles SET isFavorite = :favorite WHERE voiceId = :voiceId")
    suspend fun setFavorite(voiceId: String, favorite: Boolean)

    @Query("DELETE FROM voice_profiles WHERE voiceId = :voiceId")
    suspend fun deleteById(voiceId: String)
}

@Dao
interface GenerationRecordDao {
    @Query("SELECT * FROM generation_records ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<GenerationRecordEntity>>

    @Query("SELECT COALESCE(SUM(durationMs), 0) FROM generation_records")
    fun observeTotalDurationMs(): Flow<Long>

    @Query("SELECT * FROM generation_records WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): GenerationRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: GenerationRecordEntity): Long

    @Query("UPDATE generation_records SET srtContent = :srtContent, srtMode = :srtMode WHERE id = :id")
    suspend fun updateSrt(id: Long, srtContent: String, srtMode: String)

    @Query("DELETE FROM generation_records WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM generation_records")
    suspend fun clearAll()
}

@Dao
interface SrtExportDao {
    @Query("SELECT * FROM srt_exports ORDER BY exportedAt DESC")
    fun observeAll(): Flow<List<SrtExportEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(export: SrtExportEntity): Long

    @Query("DELETE FROM srt_exports")
    suspend fun clearAll()
}

@Dao
interface DailyUsageDao {
    @Query("SELECT * FROM daily_usage WHERE dateKey = :dateKey LIMIT 1")
    fun observeForDate(dateKey: String): Flow<DailyUsageEntity?>

    @Query("SELECT * FROM daily_usage WHERE dateKey = :dateKey LIMIT 1")
    suspend fun getForDate(dateKey: String): DailyUsageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(usage: DailyUsageEntity)
}

@Database(
    entities = [
        VoiceProfileEntity::class,
        GenerationRecordEntity::class,
        SrtExportEntity::class,
        DailyUsageEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class VoiceMasterDatabase : RoomDatabase() {
    abstract fun voiceProfileDao(): VoiceProfileDao
    abstract fun generationRecordDao(): GenerationRecordDao
    abstract fun srtExportDao(): SrtExportDao
    abstract fun dailyUsageDao(): DailyUsageDao

    companion object {
        @Volatile
        private var INSTANCE: VoiceMasterDatabase? = null

        fun getInstance(context: Context): VoiceMasterDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VoiceMasterDatabase::class.java,
                    "voicemaster_studio.db"
                ).fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }

        val defaultVoices: List<VoiceProfileEntity> = listOf(
            // Bengali voices
            VoiceProfileEntity(
                voiceId = "builtin_bn_female",
                name = "Ananya (বাংলা)",
                description = "Warm, clear Bengali female narrator ideal for stories and news.",
                languageCode = "bn",
                gender = "FEMALE",
                engine = "ON_DEVICE_TTS",
                isFavorite = true
            ),
            VoiceProfileEntity(
                voiceId = "builtin_bn_male",
                name = "Aarav (বাংলা)",
                description = "Steady, natural Bengali male studio voice for tutorials and explainers.",
                languageCode = "bn",
                gender = "MALE",
                engine = "ON_DEVICE_TTS"
            ),
            // Hindi voices
            VoiceProfileEntity(
                voiceId = "builtin_hi_female",
                name = "Kavya (हिन्दी)",
                description = "Expressive Hindi female presenter with balanced pacing.",
                languageCode = "hi",
                gender = "FEMALE",
                engine = "ON_DEVICE_TTS"
            ),
            VoiceProfileEntity(
                voiceId = "builtin_hi_male",
                name = "Rohan (हिन्दी)",
                description = "Deep Hindi male voice tuned for podcasts and documentaries.",
                languageCode = "hi",
                gender = "MALE",
                engine = "ON_DEVICE_TTS"
            ),
            // English voices
            VoiceProfileEntity(
                voiceId = "builtin_en_female",
                name = "Claire (English)",
                description = "Crisp, modern English female voice for product demos and learning.",
                languageCode = "en",
                gender = "FEMALE",
                engine = "ON_DEVICE_TTS"
            ),
            VoiceProfileEntity(
                voiceId = "builtin_en_male",
                name = "Daniel (English)",
                description = "Confident English male narrator suited for voiceovers and audiobooks.",
                languageCode = "en",
                gender = "MALE",
                engine = "ON_DEVICE_TTS"
            ),
            // Urdu voices
            VoiceProfileEntity(
                voiceId = "builtin_ur_female",
                name = "Zoya (اردو)",
                description = "Graceful Urdu female voice for poetry, education, and narration.",
                languageCode = "ur",
                gender = "FEMALE",
                engine = "ON_DEVICE_TTS"
            ),
            VoiceProfileEntity(
                voiceId = "builtin_ur_male",
                name = "Hamza (اردو)",
                description = "Authoritative Urdu male voice for journalism and commentary.",
                languageCode = "ur",
                gender = "MALE",
                engine = "ON_DEVICE_TTS"
            ),
            // Placeholder Gemini AI voices (require Firebase AI Logic)
            VoiceProfileEntity(
                voiceId = "gemini_aoede",
                name = "Aoede (Gemini Preview)",
                description = "Google AI Studio voice preview — requires Firebase AI Logic to synthesize.",
                languageCode = "en",
                gender = "FEMALE",
                engine = "GEMINI_AI"
            ),
            VoiceProfileEntity(
                voiceId = "gemini_charon",
                name = "Charon (Gemini Preview)",
                description = "Google AI Studio voice preview — requires Firebase AI Logic to synthesize.",
                languageCode = "bn",
                gender = "MALE",
                engine = "GEMINI_AI"
            )
        )
    }
}
