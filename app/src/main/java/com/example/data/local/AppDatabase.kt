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
import com.example.data.model.DownloadStatus
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val sourceUrl: String,
    val pageUrl: String,
    val qualityLabel: String,
    val format: String,
    val fileName: String,
    val savePathLabel: String,
    val localUri: String? = null,
    val localFilePath: String? = null,
    val systemDownloadId: Long? = null,
    val isHls: Boolean = false,
    val hlsSegmentIndex: Int = 0,
    val audioUrl: String? = null,
    val totalBytes: Long = 0L,
    val downloadedBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val status: String = DownloadStatus.PENDING.name,
    val errorMessage: String? = null,
    val posterUrl: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "browser_tabs")
data class BrowserTabEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val url: String,
    val isActive: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val url: String,
    val host: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "recent_sites")
data class RecentSiteEntity(
    @PrimaryKey val host: String,
    val title: String,
    val url: String,
    val visitedAt: Long = System.currentTimeMillis()
)

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): DownloadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: DownloadEntity): Long

    @Query(
        "UPDATE downloads SET status = :status, downloadedBytes = :downloadedBytes, " +
            "totalBytes = :totalBytes, speedBytesPerSec = :speed, " +
            "localUri = COALESCE(:localUri, localUri), " +
            "localFilePath = COALESCE(:localFilePath, localFilePath), " +
            "hlsSegmentIndex = :hlsSegmentIndex, " +
            "errorMessage = :error WHERE id = :id"
    )
    suspend fun updateProgress(
        id: Long,
        status: String,
        downloadedBytes: Long,
        totalBytes: Long,
        speed: Long,
        localUri: String? = null,
        localFilePath: String? = null,
        hlsSegmentIndex: Int = 0,
        error: String? = null
    )

    @Query("UPDATE downloads SET status = :status, speedBytesPerSec = 0 WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String)

    @Query("UPDATE downloads SET format = :format, fileName = :fileName WHERE id = :id")
    suspend fun updateOutputMeta(id: Long, format: String, fileName: String)

    @Query("UPDATE downloads SET systemDownloadId = :systemId WHERE id = :id")
    suspend fun updateSystemDownloadId(id: Long, systemId: Long)

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM downloads")
    suspend fun clearAll()
}

@Dao
interface BrowserTabDao {
    @Query("SELECT * FROM browser_tabs ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<BrowserTabEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(tab: BrowserTabEntity): Long

    @Query("UPDATE browser_tabs SET isActive = 0")
    suspend fun deactivateAll()

    @Query("UPDATE browser_tabs SET isActive = 1, updatedAt = :ts WHERE id = :id")
    suspend fun setActive(id: Long, ts: Long = System.currentTimeMillis())

    @Query("UPDATE browser_tabs SET url = :url, title = :title, updatedAt = :ts WHERE id = :id")
    suspend fun updateTab(id: Long, url: String, title: String, ts: Long = System.currentTimeMillis())

    @Query("DELETE FROM browser_tabs WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM browser_tabs")
    suspend fun deleteAll()
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE url = :url LIMIT 1")
    suspend fun findByUrl(url: String): BookmarkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(bookmark: BookmarkEntity): Long

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM bookmarks WHERE url = :url")
    suspend fun deleteByUrl(url: String)

    @Query("DELETE FROM bookmarks")
    suspend fun deleteAll()
}

@Dao
interface RecentSiteDao {
    @Query("SELECT * FROM recent_sites ORDER BY visitedAt DESC LIMIT 5")
    fun observeRecent(): Flow<List<RecentSiteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(site: RecentSiteEntity)

    @Query("DELETE FROM recent_sites")
    suspend fun deleteAll()
}

@Database(
    entities = [
        DownloadEntity::class,
        BrowserTabEntity::class,
        BookmarkEntity::class,
        RecentSiteEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun downloadDao(): DownloadDao
    abstract fun browserTabDao(): BrowserTabDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun recentSiteDao(): RecentSiteDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        private val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE downloads ADD COLUMN audioUrl TEXT")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "glass_video.db"
                ).addMigrations(MIGRATION_3_4)
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}

class DownloadRepository(private val dao: DownloadDao) {
    val allDownloads: Flow<List<DownloadEntity>> = dao.observeAll()

    suspend fun insert(entity: DownloadEntity): Long = dao.insert(entity)

    suspend fun getById(id: Long): DownloadEntity? = dao.getById(id)

    suspend fun updateProgress(
        id: Long,
        status: DownloadStatus,
        downloadedBytes: Long,
        totalBytes: Long,
        speedBytesPerSec: Long = 0L,
        localUri: String? = null,
        localFilePath: String? = null,
        hlsSegmentIndex: Int = 0,
        errorMessage: String? = null
    ) = dao.updateProgress(
        id = id,
        status = status.name,
        downloadedBytes = downloadedBytes,
        totalBytes = totalBytes,
        speed = speedBytesPerSec,
        localUri = localUri,
        localFilePath = localFilePath,
        hlsSegmentIndex = hlsSegmentIndex,
        error = errorMessage
    )

    suspend fun updateStatus(id: Long, status: DownloadStatus) = dao.updateStatus(id, status.name)

    suspend fun updateOutputMeta(id: Long, format: String, fileName: String) =
        dao.updateOutputMeta(id, format, fileName)

    suspend fun updateSystemDownloadId(id: Long, systemDownloadId: Long) =
        dao.updateSystemDownloadId(id, systemDownloadId)

    suspend fun deleteById(id: Long) = dao.deleteById(id)

    suspend fun clearAll() = dao.clearAll()
}

class BrowserRepository(
    private val tabDao: BrowserTabDao,
    private val bookmarkDao: BookmarkDao,
    private val recentSiteDao: RecentSiteDao
) {
    val allTabs: Flow<List<BrowserTabEntity>> = tabDao.observeAll()
    val allBookmarks: Flow<List<BookmarkEntity>> = bookmarkDao.observeAll()
    val recentSites: Flow<List<RecentSiteEntity>> = recentSiteDao.observeRecent()

    suspend fun recordRecentSite(url: String, title: String, host: String) {
        val cleanHost = host.removePrefix("www.").trim().lowercase()
        if (cleanHost.isBlank() || cleanHost.contains("google.com/search")) return
        // Skip raw search engine result pages
        if (url.contains("google.com/search?", ignoreCase = true)) return
        val label = title
            .replace(Regex("\\s+[-|•].*$"), "")
            .trim()
            .ifBlank { cleanHost.substringBefore('.').replaceFirstChar { it.uppercase() } }
            .take(18)
        recentSiteDao.upsert(
            RecentSiteEntity(
                host = cleanHost,
                title = label,
                url = url,
                visitedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun clearRecentSites() = recentSiteDao.deleteAll()

    suspend fun createAndActivateTab(url: String, title: String): Long {
        tabDao.deactivateAll()
        return tabDao.insert(
            BrowserTabEntity(
                title = title.ifBlank { url },
                url = url,
                isActive = true,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun activateTab(id: Long) {
        tabDao.deactivateAll()
        tabDao.setActive(id)
    }

    suspend fun updateTab(id: Long, url: String, title: String) {
        tabDao.updateTab(id, url, title)
    }

    suspend fun closeTab(id: Long) {
        tabDao.deleteById(id)
    }

    suspend fun closeAllTabs() {
        tabDao.deleteAll()
    }

    suspend fun toggleBookmark(url: String, title: String, host: String): Boolean {
        val existing = bookmarkDao.findByUrl(url)
        return if (existing != null) {
            bookmarkDao.deleteById(existing.id)
            false
        } else {
            bookmarkDao.insert(
                BookmarkEntity(
                    title = title.ifBlank { host },
                    url = url,
                    host = host
                )
            )
            true
        }
    }

    suspend fun deleteBookmark(id: Long) = bookmarkDao.deleteById(id)

    suspend fun clearBookmarks() = bookmarkDao.deleteAll()
}
