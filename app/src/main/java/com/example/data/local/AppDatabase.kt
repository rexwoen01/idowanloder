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

    @Query("UPDATE downloads SET posterUrl = :posterUrl WHERE id = :id")
    suspend fun updatePosterUrl(id: Long, posterUrl: String)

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

    @Query("DELETE FROM recent_sites WHERE host = :host")
    suspend fun deleteByHost(host: String)

    @Query("DELETE FROM recent_sites")
    suspend fun deleteAll()
}

@Entity(tableName = "adm_downloads")
data class AdmDownloadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val url: String,
    val fileName: String,
    val category: String = "OTHERS",
    val mimeType: String? = null,
    val savePathLabel: String = "Downloads/idowanloder/ADM",
    val customFolderUri: String? = null,
    val localUri: String? = null,
    val localFilePath: String? = null,
    val totalBytes: Long = 0L,
    val downloadedBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val avgSpeedBytesPerSec: Long = 0L,
    val elapsedSeconds: Long = 0L,
    val threads: Int = 9,
    val speedLimitKbps: Int = 0,
    val preallocate: Boolean = true,
    val isPreallocating: Boolean = false,
    val preallocateBytes: Long = 0L,
    val supportsRange: Boolean = false,
    val userAgent: String = "",
    val referer: String = "",
    val scheduledTime: String = "",
    val postAction: String = "NOTIFY_ONLY",
    val queueOrder: Long = System.currentTimeMillis(),
    val status: String = DownloadStatus.PENDING.name,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long = 0L
)

@Entity(tableName = "adm_site_profiles")
data class AdmSiteProfileEntity(
    @PrimaryKey val domain: String,
    val userAgent: String = "",
    val referer: String = "",
    val threads: Int = 9,
    val speedLimitKbps: Int = 0,
    val category: String = "OTHERS",
    val updatedAt: Long = System.currentTimeMillis()
)

@Dao
interface AdmDownloadDao {
    @Query("SELECT * FROM adm_downloads ORDER BY queueOrder DESC, createdAt DESC")
    fun observeAll(): Flow<List<AdmDownloadEntity>>

    @Query("SELECT * FROM adm_downloads WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AdmDownloadEntity?

    @Query("SELECT * FROM adm_downloads ORDER BY queueOrder DESC, createdAt DESC")
    suspend fun getAllOnce(): List<AdmDownloadEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: AdmDownloadEntity): Long

    @Query(
        "UPDATE adm_downloads SET title = :title, url = :url, fileName = :fileName, " +
            "category = :category, totalBytes = :totalBytes, supportsRange = :supportsRange, " +
            "threads = :threads, speedLimitKbps = :speedLimitKbps, preallocate = :preallocate, " +
            "userAgent = :userAgent, referer = :referer, scheduledTime = :scheduledTime, " +
            "postAction = :postAction, customFolderUri = :customFolderUri WHERE id = :id"
    )
    suspend fun updateMetadata(
        id: Long,
        title: String,
        url: String,
        fileName: String,
        category: String,
        totalBytes: Long,
        supportsRange: Boolean,
        threads: Int,
        speedLimitKbps: Int,
        preallocate: Boolean,
        userAgent: String,
        referer: String,
        scheduledTime: String,
        postAction: String,
        customFolderUri: String?
    )

    @Query(
        "UPDATE adm_downloads SET status = :status, downloadedBytes = :downloadedBytes, " +
            "totalBytes = :totalBytes, speedBytesPerSec = :speed, elapsedSeconds = :elapsed, " +
            "isPreallocating = :isPreallocating, preallocateBytes = :preallocateBytes, " +
            "supportsRange = :supportsRange, errorMessage = :error WHERE id = :id"
    )
    suspend fun updateProgress(
        id: Long,
        status: String,
        downloadedBytes: Long,
        totalBytes: Long,
        speed: Long,
        elapsed: Long,
        isPreallocating: Boolean = false,
        preallocateBytes: Long = 0L,
        supportsRange: Boolean = false,
        error: String? = null
    )

    @Query(
        "UPDATE adm_downloads SET status = 'COMPLETED', downloadedBytes = :totalBytes, " +
            "totalBytes = :totalBytes, speedBytesPerSec = 0, avgSpeedBytesPerSec = :avgSpeed, " +
            "elapsedSeconds = :elapsed, isPreallocating = 0, localUri = :localUri, " +
            "localFilePath = :localFilePath, savePathLabel = :savePathLabel, " +
            "errorMessage = NULL, completedAt = :completedAt WHERE id = :id"
    )
    suspend fun markCompleted(
        id: Long,
        totalBytes: Long,
        avgSpeed: Long,
        elapsed: Long,
        localUri: String?,
        localFilePath: String?,
        savePathLabel: String,
        completedAt: Long
    )

    @Query("UPDATE adm_downloads SET status = :status, speedBytesPerSec = 0, isPreallocating = 0, errorMessage = :error WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String, error: String? = null)

    @Query("UPDATE adm_downloads SET queueOrder = :order WHERE id = :id")
    suspend fun updateQueueOrder(id: Long, order: Long)

    @Query("UPDATE adm_downloads SET fileName = :fileName, title = :title WHERE id = :id")
    suspend fun rename(id: Long, fileName: String, title: String)

    @Query("UPDATE adm_downloads SET downloadedBytes = 0, speedBytesPerSec = 0, elapsedSeconds = 0, isPreallocating = 0, preallocateBytes = 0, errorMessage = NULL, status = 'PENDING', localUri = NULL, localFilePath = NULL, completedAt = 0 WHERE id = :id")
    suspend fun resetForRestart(id: Long)

    @Query("DELETE FROM adm_downloads WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM adm_downloads WHERE status = 'FAILED'")
    suspend fun deleteFailed()

    @Query("DELETE FROM adm_downloads WHERE status = 'COMPLETED'")
    suspend fun deleteCompleted()

    @Query("DELETE FROM adm_downloads")
    suspend fun clearAll()
}

@Dao
interface AdmSiteProfileDao {
    @Query("SELECT * FROM adm_site_profiles ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<AdmSiteProfileEntity>>

    @Query("SELECT * FROM adm_site_profiles WHERE domain = :domain LIMIT 1")
    suspend fun getByDomain(domain: String): AdmSiteProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: AdmSiteProfileEntity)

    @Query("DELETE FROM adm_site_profiles WHERE domain = :domain")
    suspend fun deleteByDomain(domain: String)
}

@Database(
    entities = [
        DownloadEntity::class,
        BrowserTabEntity::class,
        BookmarkEntity::class,
        RecentSiteEntity::class,
        AdmDownloadEntity::class,
        AdmSiteProfileEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun downloadDao(): DownloadDao
    abstract fun browserTabDao(): BrowserTabDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun recentSiteDao(): RecentSiteDao
    abstract fun admDownloadDao(): AdmDownloadDao
    abstract fun admSiteProfileDao(): AdmSiteProfileDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        private val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE downloads ADD COLUMN audioUrl TEXT")
            }
        }

        private val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `adm_downloads` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`url` TEXT NOT NULL, " +
                        "`fileName` TEXT NOT NULL, " +
                        "`category` TEXT NOT NULL, " +
                        "`mimeType` TEXT, " +
                        "`savePathLabel` TEXT NOT NULL, " +
                        "`customFolderUri` TEXT, " +
                        "`localUri` TEXT, " +
                        "`localFilePath` TEXT, " +
                        "`totalBytes` INTEGER NOT NULL, " +
                        "`downloadedBytes` INTEGER NOT NULL, " +
                        "`speedBytesPerSec` INTEGER NOT NULL, " +
                        "`avgSpeedBytesPerSec` INTEGER NOT NULL, " +
                        "`elapsedSeconds` INTEGER NOT NULL, " +
                        "`threads` INTEGER NOT NULL, " +
                        "`speedLimitKbps` INTEGER NOT NULL, " +
                        "`preallocate` INTEGER NOT NULL, " +
                        "`isPreallocating` INTEGER NOT NULL, " +
                        "`preallocateBytes` INTEGER NOT NULL, " +
                        "`supportsRange` INTEGER NOT NULL, " +
                        "`userAgent` TEXT NOT NULL, " +
                        "`referer` TEXT NOT NULL, " +
                        "`scheduledTime` TEXT NOT NULL, " +
                        "`postAction` TEXT NOT NULL, " +
                        "`queueOrder` INTEGER NOT NULL, " +
                        "`status` TEXT NOT NULL, " +
                        "`errorMessage` TEXT, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "`completedAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `adm_site_profiles` (" +
                        "`domain` TEXT NOT NULL PRIMARY KEY, " +
                        "`userAgent` TEXT NOT NULL, " +
                        "`referer` TEXT NOT NULL, " +
                        "`threads` INTEGER NOT NULL, " +
                        "`speedLimitKbps` INTEGER NOT NULL, " +
                        "`category` TEXT NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL)"
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "glass_video.db"
                ).addMigrations(MIGRATION_3_4, MIGRATION_4_5)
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

    suspend fun updatePosterUrl(id: Long, posterUrl: String) =
        dao.updatePosterUrl(id, posterUrl)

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

    suspend fun deleteRecentSite(host: String) = recentSiteDao.deleteByHost(host)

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

class AdmRepository(
    private val downloadDao: AdmDownloadDao,
    private val profileDao: AdmSiteProfileDao
) {
    val allDownloads: Flow<List<AdmDownloadEntity>> = downloadDao.observeAll()
    val allProfiles: Flow<List<AdmSiteProfileEntity>> = profileDao.observeAll()

    suspend fun getById(id: Long): AdmDownloadEntity? = downloadDao.getById(id)
    suspend fun getAllOnce(): List<AdmDownloadEntity> = downloadDao.getAllOnce()
    suspend fun insert(entity: AdmDownloadEntity): Long = downloadDao.insert(entity)

    suspend fun updateMetadata(
        id: Long,
        title: String,
        url: String,
        fileName: String,
        category: String,
        totalBytes: Long,
        supportsRange: Boolean,
        threads: Int,
        speedLimitKbps: Int,
        preallocate: Boolean,
        userAgent: String,
        referer: String,
        scheduledTime: String,
        postAction: String,
        customFolderUri: String?
    ) = downloadDao.updateMetadata(
        id, title, url, fileName, category, totalBytes, supportsRange, threads,
        speedLimitKbps, preallocate, userAgent, referer, scheduledTime, postAction, customFolderUri
    )

    suspend fun updateProgress(
        id: Long,
        status: DownloadStatus,
        downloadedBytes: Long,
        totalBytes: Long,
        speedBytesPerSec: Long,
        elapsedSeconds: Long,
        isPreallocating: Boolean = false,
        preallocateBytes: Long = 0L,
        supportsRange: Boolean = false,
        errorMessage: String? = null
    ) = downloadDao.updateProgress(
        id, status.name, downloadedBytes, totalBytes, speedBytesPerSec,
        elapsedSeconds, isPreallocating, preallocateBytes, supportsRange, errorMessage
    )

    suspend fun markCompleted(
        id: Long,
        totalBytes: Long,
        avgSpeedBytesPerSec: Long,
        elapsedSeconds: Long,
        localUri: String?,
        localFilePath: String?,
        savePathLabel: String,
        completedAt: Long = System.currentTimeMillis()
    ) = downloadDao.markCompleted(
        id, totalBytes, avgSpeedBytesPerSec, elapsedSeconds,
        localUri, localFilePath, savePathLabel, completedAt
    )

    suspend fun updateStatus(id: Long, status: DownloadStatus, error: String? = null) =
        downloadDao.updateStatus(id, status.name, error)

    suspend fun updateQueueOrder(id: Long, order: Long) = downloadDao.updateQueueOrder(id, order)
    suspend fun rename(id: Long, fileName: String) = downloadDao.rename(id, fileName, fileName)
    suspend fun resetForRestart(id: Long) = downloadDao.resetForRestart(id)
    suspend fun deleteById(id: Long) = downloadDao.deleteById(id)
    suspend fun deleteFailed() = downloadDao.deleteFailed()
    suspend fun deleteCompleted() = downloadDao.deleteCompleted()
    suspend fun clearAll() = downloadDao.clearAll()

    suspend fun findProfile(domain: String): AdmSiteProfileEntity? =
        if (domain.isBlank()) null else profileDao.getByDomain(domain.lowercase())

    suspend fun upsertProfile(profile: AdmSiteProfileEntity) =
        profileDao.upsert(profile.copy(domain = profile.domain.removePrefix("www.").trim().lowercase()))

    suspend fun deleteProfile(domain: String) = profileDao.deleteByDomain(domain)
}
