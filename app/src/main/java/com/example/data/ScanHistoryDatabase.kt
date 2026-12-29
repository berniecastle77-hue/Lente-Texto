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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "scan_records")
data class ScanRecord(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val text: String,
  val sourceName: String,
  val wordCount: Int,
  val latencyMs: Long,
  val timestampMs: Long = System.currentTimeMillis(),
  val isPinned: Boolean = false,
  val tag: String = "",
)

@Dao
interface ScanRecordDao {
  @Query("SELECT * FROM scan_records ORDER BY isPinned DESC, timestampMs DESC")
  fun observeAll(): Flow<List<ScanRecord>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(record: ScanRecord): Long

  @Query("UPDATE scan_records SET isPinned = :pinned WHERE id = :id")
  suspend fun updatePinned(id: Long, pinned: Boolean)

  @Query("UPDATE scan_records SET tag = :tag WHERE id = :id")
  suspend fun updateTag(id: Long, tag: String)

  @Query("DELETE FROM scan_records WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM scan_records WHERE isPinned = 0")
  suspend fun deleteUnpinned()

  @Query("DELETE FROM scan_records")
  suspend fun deleteAll()
}

val MIGRATION_1_2 =
  object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
      db.execSQL("ALTER TABLE scan_records ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0")
      db.execSQL("ALTER TABLE scan_records ADD COLUMN tag TEXT NOT NULL DEFAULT ''")
    }
  }

@Database(entities = [ScanRecord::class], version = 2, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
  abstract fun scanRecordDao(): ScanRecordDao

  companion object {
    @Volatile private var instance: AppDatabase? = null

    fun get(context: Context): AppDatabase =
      instance
        ?: synchronized(this) {
          instance
            ?: Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "lente_texto_history.db",
              )
              .addMigrations(MIGRATION_1_2)
              .build()
              .also { instance = it }
        }
  }
}

class ScanHistoryRepository(private val dao: ScanRecordDao) {
  val records: Flow<List<ScanRecord>> = dao.observeAll()

  suspend fun save(
    text: String,
    sourceName: String,
    wordCount: Int,
    latencyMs: Long,
    tag: String = "",
  ) {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return
    dao.insert(
      ScanRecord(
        text = trimmed,
        sourceName = sourceName,
        wordCount = wordCount,
        latencyMs = latencyMs,
        tag = tag,
      )
    )
  }

  suspend fun setPinned(id: Long, pinned: Boolean) = dao.updatePinned(id, pinned)

  suspend fun setTag(id: Long, tag: String) = dao.updateTag(id, tag)

  suspend fun deleteById(id: Long) = dao.deleteById(id)

  suspend fun clearUnpinned() = dao.deleteUnpinned()

  suspend fun clearAll() = dao.deleteAll()
}
