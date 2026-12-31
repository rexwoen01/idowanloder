package com.example.data.download

import android.content.Context
import com.example.data.extractor.VideoAnalyzer
import com.example.data.local.AdmRepository
import com.example.data.local.AppDatabase
import com.example.data.local.DownloadRepository

/**
 * Process-scoped holder for both download engines so active downloads keep running seamlessly
 * across Activity recreation, closing via Back, or reopening from the foreground notification.
 */
object DownloadEngineHolder {

    @Volatile
    private var videoAnalyzerInstance: VideoAnalyzer? = null

    @Volatile
    private var videoDownloadEngineInstance: VideoDownloadEngine? = null

    @Volatile
    private var admDownloadEngineInstance: AdmDownloadEngine? = null

    fun videoAnalyzer(): VideoAnalyzer {
        return videoAnalyzerInstance ?: synchronized(this) {
            videoAnalyzerInstance ?: VideoAnalyzer().also { videoAnalyzerInstance = it }
        }
    }

    fun videoDownloadEngine(context: Context): VideoDownloadEngine {
        return videoDownloadEngineInstance ?: synchronized(this) {
            videoDownloadEngineInstance ?: run {
                val appContext = context.applicationContext
                val db = AppDatabase.getInstance(appContext)
                VideoDownloadEngine(
                    context = appContext,
                    repository = DownloadRepository(db.downloadDao()),
                    analyzer = videoAnalyzer()
                ).also { videoDownloadEngineInstance = it }
            }
        }
    }

    fun admDownloadEngine(context: Context): AdmDownloadEngine {
        return admDownloadEngineInstance ?: synchronized(this) {
            admDownloadEngineInstance ?: run {
                val appContext = context.applicationContext
                val db = AppDatabase.getInstance(appContext)
                AdmDownloadEngine(
                    context = appContext,
                    repository = AdmRepository(db.admDownloadDao(), db.admSiteProfileDao())
                ).also { admDownloadEngineInstance = it }
            }
        }
    }
}
