package com.example.data.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.AdmFormatters
import com.example.data.model.FormatUtils
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Foreground Service keeping active video & ADM downloads alive when the user leaves the app
 * or turns off the screen. Holds a timed PARTIAL_WAKE_LOCK and WifiLock only while downloads
 * are running and shuts down immediately when all downloads complete/pause/cancel.
 */
class DownloadForegroundService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private val lastNotifyAtMs = AtomicLong(0L)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
        isRunning.set(true)
        instance = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel(this)
        val action = intent?.action

        // Always enter foreground immediately to satisfy Android 8+ startForegroundService contract.
        val notification = buildSummaryNotification(this)
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
        }

        if (action == ACTION_STOP_IF_IDLE || activeDownloads.isEmpty()) {
            releaseLocks()
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf(startId)
            return START_NOT_STICKY
        }

        acquireLocks()
        lastNotifyAtMs.set(SystemClock.elapsedRealtime())
        return START_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // Android 15+ dataSync FGS time limit: stop cleanly instead of crashing.
        releaseLocks()
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        stopSelf(startId)
    }

    override fun onDestroy() {
        isRunning.set(false)
        if (instance === this) instance = null
        releaseLocks()
        super.onDestroy()
    }

    private fun acquireLocks() {
        runCatching {
            if (wakeLock == null) {
                val pm = applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
                wakeLock = pm?.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "idowanloder:download_wakelock"
                )?.apply {
                    setReferenceCounted(false)
                }
            }
            wakeLock?.let { wl ->
                if (!wl.isHeld) wl.acquire(WAKELOCK_TIMEOUT_MS)
            }
        }
        runCatching {
            if (wifiLock == null) {
                val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    @Suppress("DEPRECATION")
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm?.createWifiLock(mode, "idowanloder:download_wifilock")?.apply {
                    setReferenceCounted(false)
                }
            }
            wifiLock?.let { wl ->
                if (!wl.isHeld) wl.acquire()
            }
        }
    }

    private fun releaseLocks() {
        runCatching {
            wakeLock?.let { if (it.isHeld) it.release() }
        }
        wakeLock = null
        runCatching {
            wifiLock?.let { if (it.isHeld) it.release() }
        }
        wifiLock = null
    }

    private fun refreshNotificationIfNeeded(force: Boolean = false) {
        if (activeDownloads.isEmpty()) {
            releaseLocks()
            runCatching {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            }
            stopSelf()
            return
        }
        acquireLocks()
        val now = SystemClock.elapsedRealtime()
        val prev = lastNotifyAtMs.get()
        if (!force && now - prev < NOTIFY_THROTTLE_MS) return
        if (!force && !lastNotifyAtMs.compareAndSet(prev, now)) return
        if (force) lastNotifyAtMs.set(now)

        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching {
            mgr.notify(NOTIFICATION_ID, buildSummaryNotification(this))
        }
    }

    data class ActiveDownloadInfo(
        val key: String,
        val title: String,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val speedBytesPerSec: Long,
        val isVideo: Boolean
    )

    companion object {
        const val CHANNEL_ID = "idowanloder_active_downloads"
        const val NOTIFICATION_ID = 10001
        private const val ACTION_START = "com.example.action.DOWNLOAD_FGS_START"
        private const val ACTION_STOP_IF_IDLE = "com.example.action.DOWNLOAD_FGS_STOP_IF_IDLE"
        private const val NOTIFY_THROTTLE_MS = 700L
        private const val WAKELOCK_TIMEOUT_MS = 60L * 60L * 1000L

        private val activeDownloads = ConcurrentHashMap<String, ActiveDownloadInfo>()
        private val isRunning = AtomicBoolean(false)

        @Volatile
        private var instance: DownloadForegroundService? = null

        fun reportActive(
            context: Context,
            key: String,
            title: String,
            downloadedBytes: Long,
            totalBytes: Long,
            speedBytesPerSec: Long,
            isVideo: Boolean
        ) {
            val wasEmpty = activeDownloads.isEmpty()
            activeDownloads[key] = ActiveDownloadInfo(
                key = key,
                title = title.ifBlank { "idowanloder" },
                downloadedBytes = downloadedBytes.coerceAtLeast(0L),
                totalBytes = totalBytes.coerceAtLeast(0L),
                speedBytesPerSec = speedBytesPerSec.coerceAtLeast(0L),
                isVideo = isVideo
            )
            val svc = instance
            if (svc != null && isRunning.get()) {
                svc.refreshNotificationIfNeeded(force = wasEmpty)
            } else {
                startServiceSafe(context.applicationContext, ACTION_START)
            }
        }

        fun reportFinished(context: Context, key: String) {
            activeDownloads.remove(key)
            val svc = instance
            if (activeDownloads.isEmpty()) {
                if (svc != null) {
                    svc.refreshNotificationIfNeeded(force = true)
                } else if (isRunning.get()) {
                    runCatching {
                        context.applicationContext.stopService(
                            Intent(context.applicationContext, DownloadForegroundService::class.java)
                        )
                    }
                }
            } else {
                svc?.refreshNotificationIfNeeded(force = true)
            }
        }

        private fun startServiceSafe(appContext: Context, action: String) {
            ensureChannel(appContext)
            val intent = Intent(appContext, DownloadForegroundService::class.java).apply {
                this.action = action
            }
            runCatching {
                ContextCompat.startForegroundService(appContext, intent)
            }
        }

        internal fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                if (mgr.getNotificationChannel(CHANNEL_ID) != null) return
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "دانلودهای در حال انجام",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "ادامه و نمایش سرعت دانلود در پس‌زمینه"
                    setShowBadge(false)
                }
                mgr.createNotificationChannel(channel)
            }
        }

        private fun buildSummaryNotification(context: Context): Notification {
            val snapshot = activeDownloads.values.toList()
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val contentIntent = PendingIntent.getActivity(context, 0, launchIntent, pendingFlags)

            val title: String
            val text: String
            val pct: Int
            val indeterminate: Boolean

            if (snapshot.isEmpty()) {
                title = "idowanloder"
                text = "در حال آماده‌سازی دانلود…"
                pct = 0
                indeterminate = true
            } else if (snapshot.size == 1) {
                val item = snapshot.first()
                title = item.title
                val hasTotal = item.totalBytes > 0L
                pct = if (hasTotal) {
                    ((item.downloadedBytes * 100L) / item.totalBytes).toInt().coerceIn(0, 100)
                } else 0
                indeterminate = !hasTotal
                val sizeText = if (hasTotal) {
                    "${FormatUtils.formatBytes(item.downloadedBytes)} / ${FormatUtils.formatBytes(item.totalBytes)}"
                } else {
                    FormatUtils.formatBytes(item.downloadedBytes)
                }
                val speedText = if (item.speedBytesPerSec > 0L) {
                    " • ${AdmFormatters.formatSpeed(item.speedBytesPerSec)}"
                } else ""
                text = if (hasTotal) "$pct% • $sizeText$speedText" else "$sizeText$speedText"
            } else {
                val totalDone = snapshot.sumOf { it.downloadedBytes }
                val knownTotals = snapshot.filter { it.totalBytes > 0L }
                val totalSize = knownTotals.sumOf { it.totalBytes }
                val totalSpeed = snapshot.sumOf { it.speedBytesPerSec }
                val allHaveTotal = knownTotals.size == snapshot.size && totalSize > 0L
                pct = if (allHaveTotal) {
                    ((totalDone * 100L) / totalSize).toInt().coerceIn(0, 100)
                } else 0
                indeterminate = !allHaveTotal
                title = "در حال دانلود ${snapshot.size} فایل"
                val speedText = if (totalSpeed > 0L) " • ${AdmFormatters.formatSpeed(totalSpeed)}" else ""
                text = if (allHaveTotal) {
                    "$pct% • ${FormatUtils.formatBytes(totalDone)} / ${FormatUtils.formatBytes(totalSize)}$speedText"
                } else {
                    "${FormatUtils.formatBytes(totalDone)}$speedText"
                }
            }

            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .setContentIntent(contentIntent)
                .setProgress(100, pct, indeterminate)
                .build()
        }
    }
}
