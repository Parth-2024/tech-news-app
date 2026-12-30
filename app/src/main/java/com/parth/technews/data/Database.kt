package com.parth.technews.data

import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** A downloaded edition, kept as the file's text. [date] is like 2026-12-29, so text order is date order. */
@Entity(tableName = "editions")
data class EditionRow(@PrimaryKey val date: String, val json: String)

@Entity(tableName = "guide")
data class GuideRow(@PrimaryKey val key: Int = 0, val json: String)

@Entity(tableName = "saved", primaryKeys = ["id"])
data class SavedRow(@Embedded val story: StoryColumns, val savedAt: Long)

data class StoryColumns(
    val id: String,
    val headline: String,
    val summary: String,
    val why: String,
    val topic: String,
    val source: String,
    val url: String,
    val publishedAt: String,
    val image: String?,
    /** The sources as JSON. */
    @ColumnInfo(defaultValue = "[]") val sources: String,
    val audio: String?,
    val audioSeconds: Int?,
    /** The explained words as JSON. */
    @ColumnInfo(defaultValue = "[]") val terms: String,
    /** The stories it continues as JSON. */
    @ColumnInfo(defaultValue = "[]") val earlier: String,
)

/** The [GuideRow.key] of the weekly recap. */
const val WEEK_KEY = 1

/** How many editions stay on the phone. */
const val KEPT_DAYS = 14

@Dao
interface NewsDao {
    @Query("SELECT * FROM editions ORDER BY date DESC")
    fun editions(): Flow<List<EditionRow>>

    @Upsert suspend fun putEdition(row: EditionRow)

    @Query("DELETE FROM editions WHERE date NOT IN (SELECT date FROM editions ORDER BY date DESC LIMIT $KEPT_DAYS)")
    suspend fun dropOldEditions()

    @Query("SELECT json FROM guide WHERE `key` = 0")
    fun guide(): Flow<String?>

    @Upsert suspend fun putGuide(row: GuideRow)

    /** The weekly recap, next to the guide. */
    @Query("SELECT json FROM guide WHERE `key` = $WEEK_KEY")
    fun week(): Flow<String?>

    @Query("SELECT * FROM saved ORDER BY savedAt DESC")
    fun saved(): Flow<List<SavedRow>>

    @Upsert suspend fun save(row: SavedRow)

    @Query("UPDATE saved SET audio = :audio, audioSeconds = :seconds WHERE id = :id")
    suspend fun addRecording(id: String, audio: String, seconds: Int?)

    @Query("DELETE FROM saved WHERE id = :id")
    suspend fun unsave(id: String)
}

@Database(entities = [EditionRow::class, GuideRow::class, SavedRow::class], version = 5, autoMigrations = [AutoMigration(1, 2), AutoMigration(2, 3), AutoMigration(3, 4), AutoMigration(4, 5)])
abstract class NewsDatabase : RoomDatabase() {
    abstract fun dao(): NewsDao
}
