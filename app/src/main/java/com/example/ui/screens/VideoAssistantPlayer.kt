package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.SurfaceTexture
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.provider.Settings
import android.view.TextureView
import android.view.WindowManager
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.BrightnessLow
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.local.DownloadEntity
import com.example.data.model.AppLanguage
import com.example.data.model.FormatUtils
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalGlassStyle
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

private val VaBlueAccent = Color(0xFF2D88FF)

enum class VideoAssistantMode {
    FULLSCREEN,
    POPUP,
    CAST,
    ROTATE
}

/**
 * Unified playable media descriptor used by Video Assistant across BOTH
 * downloaded videos AND live / embedded web videos from the browser.
 */
data class VideoAssistantMedia(
    val id: String,
    val title: String,
    val uriString: String,
    val headers: Map<String, String> = emptyMap(),
    val isLive: Boolean = false,
    val startPositionMs: Long = 0L,
    val sourcePageUrl: String? = null,
    val qualities: List<VideoQualityVariant> = emptyList()
)

fun DownloadEntity.toAssistantMedia(): VideoAssistantMedia? {
    val uri = localUri?.takeIf { it.isNotBlank() } ?: return null
    return VideoAssistantMedia(
        id = "dl_$id",
        title = title,
        uriString = uri,
        isLive = false,
        sourcePageUrl = sourceUrl
    )
}

data class VideoAssistantStrings(
    val title: String,
    val subtitle: String,
    val controlsHeader: String,
    val fullScreen: String,
    val cast: String,
    val popupPlayer: String,
    val rotateScreen: String,
    val onLabel: String,
    val offLabel: String,
    val noVideoHint: String,
    val liveBadge: String,
    val streamUnavailableHint: String,
    val qualityLabel: String,
    val autoQuality: String,
    val autoSpeedHint: String,
    val detectingQualities: String,
    val singleQualityHint: String,
    val loadingLabel: String,
    val playbackErrorHint: String,
    val retryLabel: String
)

fun videoAssistantStringsFor(lang: AppLanguage): VideoAssistantStrings = when (lang) {
    AppLanguage.FA -> VideoAssistantStrings(
        title = "دستیار ویدیو",
        subtitle = "کنترل‌های اضافی برای ویدیوها و استریم‌های زنده در مرورگر و دانلودها. دکمه‌های تمام‌صفحه و پخش‌کننده شناور کنار ویدیوی در حال پخش ظاهر می‌شوند و می‌توانید آن‌ها را جابه‌جا کنید.",
        controlsHeader = "کنترل‌ها",
        fullScreen = "نمایش تمام‌صفحه",
        cast = "ارسال به نمایشگر (Cast)",
        popupPlayer = "پخش‌کننده شناور",
        rotateScreen = "چرخش صفحه",
        onLabel = "فعال",
        offLabel = "غیرفعال",
        noVideoHint = "ابتدا یک ویدیو دانلود کنید",
        liveBadge = "زنده",
        streamUnavailableHint = "لینک مستقیم این استریم هنوز آماده نیست؛ تمام‌صفحه مرورگر باز شد",
        qualityLabel = "کیفیت پخش",
        autoQuality = "خودکار",
        autoSpeedHint = "تنظیم خودکار بر اساس سرعت اینترنت",
        detectingQualities = "در حال شناسایی تمام کیفیت‌ها…",
        singleQualityHint = "فقط یک کیفیت در دسترس است",
        loadingLabel = "در حال بارگذاری…",
        playbackErrorHint = "پخش ویدیو ناموفق بود؛ اتصال اینترنت یا لینک را بررسی کنید",
        retryLabel = "تلاش مجدد"
    )
    AppLanguage.EN -> VideoAssistantStrings(
        title = "Video assistant",
        subtitle = "Get extra controls for videos and live streams in the browser and Downloads. Floating buttons appear near playing videos, and you can drag them around.",
        controlsHeader = "Controls",
        fullScreen = "View full screen",
        cast = "Smart View (cast)",
        popupPlayer = "View in pop-up player",
        rotateScreen = "Rotate screen",
        onLabel = "On",
        offLabel = "Off",
        noVideoHint = "Download a video first",
        liveBadge = "LIVE",
        streamUnavailableHint = "Direct stream URL isn't ready yet; use full screen inside the player",
        qualityLabel = "Playback quality",
        autoQuality = "Auto",
        autoSpeedHint = "Adjusts automatically to internet speed",
        detectingQualities = "Detecting available qualities…",
        singleQualityHint = "Only one quality available",
        loadingLabel = "Loading…",
        playbackErrorHint = "Couldn't play video. Check connection or stream link.",
        retryLabel = "Retry"
    )
    AppLanguage.RU -> VideoAssistantStrings(
        title = "Видеоассистент",
        subtitle = "Дополнительные элементы управления видео и стримами в браузере и загрузках. Плавающие кнопки появляются рядом с воспроизводимым видео.",
        controlsHeader = "Управление",
        fullScreen = "На весь экран",
        cast = "Трансляция (Cast)",
        popupPlayer = "Всплывающий плеер",
        rotateScreen = "Поворот экрана",
        onLabel = "Вкл",
        offLabel = "Выкл",
        noVideoHint = "Сначала скачайте видео",
        liveBadge = "ЭФИР",
        streamUnavailableHint = "Прямая ссылка пока недоступна",
        qualityLabel = "Качество видео",
        autoQuality = "Авто",
        autoSpeedHint = "Автоподбор по скорости интернета",
        detectingQualities = "Поиск доступных качеств…",
        singleQualityHint = "Доступно одно качество",
        loadingLabel = "Загрузка…",
        playbackErrorHint = "Не удалось воспроизвести видео",
        retryLabel = "Повторить"
    )
    AppLanguage.TR -> VideoAssistantStrings(
        title = "Video asistanı",
        subtitle = "Tarayıcıda ve İndirilenlerde videolar ve canlı yayınlar için ek kontroller sunar. Oynatılan videonun yanında yüzen düğmeler belirir.",
        controlsHeader = "Kontroller",
        fullScreen = "Tam ekran görüntüle",
        cast = "Smart View (yayınla)",
        popupPlayer = "Açılır oynatıcıda aç",
        rotateScreen = "Ekranı döndür",
        onLabel = "Açık",
        offLabel = "Kapalı",
        noVideoHint = "Önce bir video indirin",
        liveBadge = "CANLI",
        streamUnavailableHint = "Doğrudan yayın bağlantısı henüz hazır değil",
        qualityLabel = "Oynatma kalitesi",
        autoQuality = "Otomatik",
        autoSpeedHint = "İnternet hızına göre otomatik ayarlanır",
        detectingQualities = "Kaliteler algılanıyor…",
        singleQualityHint = "Tek kalite mevcut",
        loadingLabel = "Yükleniyor…",
        playbackErrorHint = "Video oynatılamadı",
        retryLabel = "Tekrar dene"
    )
}

internal fun Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

internal fun toggleScreenOrientation(context: Context) {
    val activity = context.findActivity() ?: return
    activity.requestedOrientation = if (
        activity.requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE ||
        activity.requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
    ) {
        ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    } else {
        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }
}

internal fun setLandscapeOrientation(context: Context, landscape: Boolean) {
    val activity = context.findActivity() ?: return
    activity.requestedOrientation = if (landscape) {
        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    } else {
        ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
}

internal fun openCastOrShare(context: Context, mediaUri: String?, title: String?) {
    val castStarted = runCatching {
        val castIntent = Intent(Settings.ACTION_CAST_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(castIntent)
        true
    }.getOrDefault(false)
    if (!castStarted && !mediaUri.isNullOrBlank()) {
        runCatching {
            val isHttp = mediaUri.startsWith("http://", true) || mediaUri.startsWith("https://", true)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                if (isHttp) {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, mediaUri)
                } else {
                    type = "video/*"
                    putExtra(Intent.EXTRA_STREAM, Uri.parse(mediaUri))
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(shareIntent, title.orEmpty()).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        }
    }
}

internal fun openCastOrShare(context: Context, entity: DownloadEntity?) {
    openCastOrShare(context, entity?.localUri ?: entity?.sourceUrl, entity?.title)
}

private fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}

/**
 * Floating draggable circular blue Video Assistant buttons shown directly near
 * an actively playing video or live stream inside the browser (matching Samsung
 * Internet's Video Assistant overlay: Full screen + Pop-up player).
 */
@Composable
fun VideoAssistantFloatingButtons(
    visible: Boolean,
    isLive: Boolean,
    strings: VideoAssistantStrings,
    onFullScreen: () -> Unit,
    onPopupPlayer: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + scaleIn(initialScale = 0.78f),
        exit = fadeOut() + scaleOut(targetScale = 0.78f),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.34f))
                .border(0.8.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(50))
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isLive) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xFFE53935))
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                    )
                    Text(
                        text = strings.liveBadge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clickable(onClick = onFullScreen)
                    .testTag("va_browser_fullscreen_btn"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .shadow(8.dp, CircleShape)
                        .clip(CircleShape)
                        .background(VaBlueAccent)
                        .border(1.dp, Color.White.copy(alpha = 0.55f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInFull,
                        contentDescription = strings.fullScreen,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clickable(onClick = onPopupPlayer)
                    .testTag("va_browser_popup_btn"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .shadow(8.dp, CircleShape)
                        .clip(CircleShape)
                        .background(VaBlueAccent)
                        .border(1.dp, Color.White.copy(alpha = 0.55f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PictureInPictureAlt,
                        contentDescription = strings.popupPlayer,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

/**
 * Floating Video Assistant control buttons overlaid on WebChromeClient fullscreen
 * video views (for MSE/blob streams played natively inside WebView).
 */
@Composable
fun WebVideoFullscreenControlsOverlay(
    title: String,
    strings: VideoAssistantStrings,
    onCast: () -> Unit,
    onRotate: () -> Unit,
    onExitFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize()) {
        // Left-side swipe = Brightness, Right-side swipe = Volume
        VideoBrightnessVolumeGestureLayer(
            modifier = Modifier.fillMaxSize()
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent)
                    )
                )
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .align(Alignment.TopCenter),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onExitFullscreen,
                modifier = Modifier.testTag("va_web_fs_close")
            ) {
                Icon(Icons.Rounded.Close, contentDescription = null, tint = Color.White)
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 18.dp, bottom = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            VaCircleOverlayIconButton(
                icon = Icons.Rounded.Cast,
                contentDescription = strings.cast,
                testTag = "va_web_fs_cast",
                onClick = onCast
            )
            VaCircleOverlayIconButton(
                icon = Icons.Rounded.ScreenRotation,
                contentDescription = strings.rotateScreen,
                testTag = "va_web_fs_rotate",
                onClick = onRotate
            )
            VaCircleOverlayIconButton(
                icon = Icons.Rounded.FullscreenExit,
                contentDescription = strings.fullScreen,
                testTag = "va_web_fs_exit",
                onClick = onExitFullscreen
            )
        }
    }
}

@Composable
private fun VaCircleOverlayIconButton(
    icon: ImageVector,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.52f))
                .border(1.dp, VaBlueAccent.copy(alpha = 0.85f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = Color.White,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

/**
 * Compact Video Assistant control strip displayed inside the Downloads tab
 * whenever the user enables Video Assistant in Settings.
 */
@Composable
fun VideoAssistantDownloadsBar(
    strings: VideoAssistantStrings,
    hasCompletedVideo: Boolean,
    onAction: (VideoAssistantMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val style = LocalGlassStyle.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(
                if (style.isDark) Color(0xCC141A24) else Color(0xEBFFFFFF)
            )
            .border(0.9.dp, VaBlueAccent.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = strings.title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = style.textPrimary
            )
            if (!hasCompletedVideo) {
                Text(
                    text = strings.noVideoHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = style.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AssistantCircleButton(
                icon = Icons.Rounded.Fullscreen,
                label = strings.fullScreen,
                accent = VaBlueAccent,
                testTag = "va_bar_fullscreen",
                onClick = { onAction(VideoAssistantMode.FULLSCREEN) }
            )
            AssistantCircleButton(
                icon = Icons.Rounded.Cast,
                label = strings.cast,
                accent = VaBlueAccent,
                testTag = "va_bar_cast",
                onClick = { onAction(VideoAssistantMode.CAST) }
            )
            AssistantCircleButton(
                icon = Icons.Rounded.PictureInPictureAlt,
                label = strings.popupPlayer,
                accent = VaBlueAccent,
                testTag = "va_bar_popup",
                onClick = { onAction(VideoAssistantMode.POPUP) }
            )
            AssistantCircleButton(
                icon = Icons.Rounded.ScreenRotation,
                label = strings.rotateScreen,
                accent = VaBlueAccent,
                testTag = "va_bar_rotate",
                onClick = { onAction(VideoAssistantMode.ROTATE) }
            )
        }
    }
}

@Composable
private fun AssistantCircleButton(
    icon: ImageVector,
    label: String,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .size(width = 64.dp, height = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(accent),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}

/**
 * In-app Video Assistant Player supporting BOTH downloaded files AND live/online
 * browser streams (HLS `.m3u8` / `.mp4` with Cookie/Referer headers):
 * - Full-screen landscape-ready playback with auto-hiding sleek controls (-10s, Play/Pause, +10s, scrubber)
 * - Draggable in-app pop-up mini-player floating cleanly across app tabs
 * - Smart View (Cast) / Share fallback
 * - Screen rotation toggle (portrait ↔ landscape)
 */
private val playerOkHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
}

@OptIn(UnstableApi::class)
private fun buildAdaptiveMediaSource(
    context: Context,
    url: String,
    audioUrl: String?,
    headers: Map<String, String>
): MediaSource {
    val isHttp = url.startsWith("http://", true) || url.startsWith("https://", true)
    val okFactory = OkHttpDataSource.Factory(playerOkHttpClient).apply {
        val ua = headers.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value
            ?: DEFAULT_STREAM_UA
        setUserAgent(ua)
        if (headers.isNotEmpty()) setDefaultRequestProperties(headers)
    }
    val dataSourceFactory = if (isHttp) okFactory else DefaultDataSource.Factory(context, okFactory)

    fun singleSourceFor(srcUrl: String): MediaSource {
        val lower = srcUrl.lowercase(Locale.US)
        val path = lower.substringBefore('?').substringBefore('#')
        val item = MediaItem.fromUri(Uri.parse(srcUrl))
        return when {
            path.endsWith(".m3u8") || lower.contains("format=m3u8") || lower.contains("type=m3u8") ->
                HlsMediaSource.Factory(dataSourceFactory)
                    .setAllowChunklessPreparation(true)
                    .createMediaSource(item)
            path.endsWith(".mpd") ->
                DashMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(item)
            else ->
                DefaultMediaSourceFactory(dataSourceFactory)
                    .createMediaSource(item)
        }
    }

    val videoSource = singleSourceFor(url)
    return if (!audioUrl.isNullOrBlank() && audioUrl != url && (audioUrl.startsWith("http://", true) || audioUrl.startsWith("https://", true))) {
        MergingMediaSource(videoSource, singleSourceFor(audioUrl))
    } else {
        videoSource
    }
}

@OptIn(UnstableApi::class)
@Composable
fun VideoAssistantPlayerOverlay(
    media: VideoAssistantMedia?,
    initialPopupMode: Boolean,
    strings: VideoAssistantStrings,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var isPopup by remember(media?.id, initialPopupMode) { mutableStateOf(initialPopupMode) }
    var savedPositionMs by remember(media?.id) { mutableLongStateOf(media?.startPositionMs ?: 0L) }
    var isPlaying by remember(media?.id) { mutableStateOf(true) }
    var isBuffering by remember(media?.id) { mutableStateOf(true) }
    var hasRenderedFirstFrame by remember(media?.id) { mutableStateOf(false) }
    var playbackError by remember(media?.id) { mutableStateOf<String?>(null) }
    var autoRetryCount by remember(media?.id) { mutableIntStateOf(0) }
    var retrySignal by remember(media?.id) { mutableIntStateOf(0) }
    var currentPosMs by remember(media?.id) { mutableLongStateOf(media?.startPositionMs ?: 0L) }
    var durationMs by remember(media?.id) { mutableLongStateOf(0L) }
    var controlsVisible by remember(media?.id) { mutableStateOf(true) }
    var isSeeking by remember { mutableStateOf(false) }
    var isLiveDetected by remember(media?.id) { mutableStateOf(media?.isLive == true) }

    // Quality discovery & adaptive Auto mode state
    var discoveredQualities by remember(media?.id) { mutableStateOf(media?.qualities.orEmpty()) }
    var isDiscoveringQualities by remember(media?.id) { mutableStateOf(false) }
    var isAutoQuality by remember(media?.id) { mutableStateOf(true) }
    var selectedQualityId by remember(media?.id) { mutableStateOf<String?>(null) }
    var activeUriString by remember(media?.id) { mutableStateOf(media?.uriString.orEmpty()) }
    var activeAudioUrl by remember(media?.id) { mutableStateOf<String?>(null) }
    var measuredThroughputKbps by remember(media?.id) { mutableIntStateOf(0) }
    var networkProfile by remember(media?.id) { mutableStateOf(measureNetworkSpeed(context, 0)) }
    var showQualitySheet by remember(media?.id) { mutableStateOf(false) }
    var lastAutoSwitchMs by remember(media?.id) { mutableLongStateOf(0L) }
    var networkTick by remember(media?.id) { mutableIntStateOf(0) }

    val visible = media != null && media.uriString.isNotBlank()
    val isHttpStream = media?.uriString?.let {
        it.startsWith("http://", true) || it.startsWith("https://", true)
    } == true

    // Single shared ExoPlayer kept alive across Fullscreen <-> Pop-up transitions (zero black reload flash!)
    val exoPlayer = remember(media?.id) {
        if (media == null) null
        else {
            val loadControl = DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    /* minBufferMs = */ 8_000,
                    /* maxBufferMs = */ 45_000,
                    /* bufferForPlaybackMs = */ 1_200,
                    /* bufferForPlaybackAfterRebufferMs = */ 2_500
                )
                .build()
            ExoPlayer.Builder(context)
                .setLoadControl(loadControl)
                .setHandleAudioBecomingNoisy(true)
                .build()
                .apply {
                    repeatMode = Player.REPEAT_MODE_OFF
                    playWhenReady = true
                }
        }
    }

    // Listen to real playback state, buffering, first frame rendered, live flag, and errors
    DisposableEffect(exoPlayer) {
        val player = exoPlayer ?: return@DisposableEffect onDispose {}
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> {
                        isBuffering = true
                    }
                    Player.STATE_READY -> {
                        isBuffering = false
                        playbackError = null
                        autoRetryCount = 0
                        val dur = player.duration
                        if (dur > 0L && dur != C.TIME_UNSET) durationMs = dur
                        isLiveDetected = media?.isLive == true || player.isCurrentMediaItemLive
                    }
                    Player.STATE_ENDED -> {
                        isBuffering = false
                        isPlaying = false
                        controlsVisible = true
                    }
                    Player.STATE_IDLE -> Unit
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onRenderedFirstFrame() {
                hasRenderedFirstFrame = true
                isBuffering = false
                playbackError = null
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                if (autoRetryCount < 1 && isHttpStream) {
                    autoRetryCount++
                    isBuffering = true
                    retrySignal++
                } else {
                    playbackError = error.localizedMessage ?: strings.playbackErrorHint
                    controlsVisible = true
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    // Prepare / reload MediaSource whenever activeUriString, activeAudioUrl, or retrySignal changes
    LaunchedEffect(exoPlayer, activeUriString, activeAudioUrl, retrySignal) {
        val player = exoPlayer ?: return@LaunchedEffect
        val current = media ?: return@LaunchedEffect
        val targetUrl = activeUriString.ifBlank { current.uriString }
        if (targetUrl.isBlank()) return@LaunchedEffect

        if (retrySignal > 0 && autoRetryCount == 1 && playbackError == null) {
            delay(900L)
        }

        val headers = qualityHeadersForUrl(targetUrl, current.headers)
        val source = buildAdaptiveMediaSource(
            context = context,
            url = targetUrl,
            audioUrl = activeAudioUrl,
            headers = headers
        )
        isBuffering = true
        playbackError = null
        hasRenderedFirstFrame = false
        val seekPos = if (!current.isLive && savedPositionMs > 0L) savedPositionMs else C.TIME_UNSET
        player.setMediaSource(source, seekPos)
        player.prepare()
        player.playWhenReady = true
    }

    // Discover all HLS master & page quality variants when a new stream opens
    LaunchedEffect(media?.id) {
        val current = media ?: return@LaunchedEffect
        activeUriString = current.uriString
        activeAudioUrl = current.qualities.firstOrNull { it.url == current.uriString }?.audioUrl
        if (!isHttpStream) {
            discoveredQualities = emptyList()
            isDiscoveringQualities = false
            return@LaunchedEffect
        }
        isDiscoveringQualities = true
        val result = discoverAllQualityVariants(current)
        discoveredQualities = result.variants
        measuredThroughputKbps = result.measuredThroughputKbps
        val profile = measureNetworkSpeed(context, result.measuredThroughputKbps)
        networkProfile = profile

        // Attach audioUrl for currently active variant if discovered from master playlist
        val matchedCurrent = result.variants.firstOrNull { it.url == activeUriString }
        if (matchedCurrent != null && !matchedCurrent.audioUrl.isNullOrBlank() && activeAudioUrl.isNullOrBlank()) {
            activeAudioUrl = matchedCurrent.audioUrl
        }

        if (isAutoQuality && result.variants.size > 1) {
            val recommended = selectAutoQualityVariant(result.variants, profile.estimatedKbps)
            if (recommended != null && recommended.url != activeUriString) {
                val isLiveNow = current.isLive || isLiveDetected
                if (!isLiveNow) {
                    savedPositionMs = (exoPlayer?.currentPosition ?: savedPositionMs).coerceAtLeast(0L)
                }
                activeAudioUrl = recommended.audioUrl
                activeUriString = recommended.url
                lastAutoSwitchMs = System.currentTimeMillis()
            }
        }
        isDiscoveringQualities = false
    }

    // React immediately to network transport / speed changes (Wi-Fi <-> Mobile)
    DisposableEffect(visible, isHttpStream, context) {
        if (!visible || !isHttpStream) {
            return@DisposableEffect onDispose {}
        }
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                networkTick++
            }
            override fun onAvailable(network: Network) {
                networkTick++
            }
        }
        runCatching {
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm?.registerNetworkCallback(req, callback)
        }
        onDispose {
            runCatching { cm?.unregisterNetworkCallback(callback) }
        }
    }

    // Periodic speed evaluation & adaptive Auto quality switching
    LaunchedEffect(visible, isHttpStream, isAutoQuality, discoveredQualities, networkTick, measuredThroughputKbps) {
        if (!visible || !isHttpStream) return@LaunchedEffect
        while (true) {
            val profile = measureNetworkSpeed(context, measuredThroughputKbps)
            networkProfile = profile
            if (isAutoQuality && discoveredQualities.size > 1) {
                val recommended = selectAutoQualityVariant(discoveredQualities, profile.estimatedKbps)
                val now = System.currentTimeMillis()
                if (recommended != null &&
                    recommended.url != activeUriString &&
                    (now - lastAutoSwitchMs) >= 12_000L
                ) {
                    val isLiveNow = media?.isLive == true || isLiveDetected
                    if (!isLiveNow) {
                        savedPositionMs = (exoPlayer?.currentPosition ?: currentPosMs).coerceAtLeast(savedPositionMs)
                    }
                    isBuffering = true
                    activeAudioUrl = recommended.audioUrl
                    activeUriString = recommended.url
                    lastAutoSwitchMs = now
                }
            }
            delay(10_000L)
        }
    }

    val activeQualityVariant = remember(discoveredQualities, activeUriString, selectedQualityId, isAutoQuality) {
        if (!isAutoQuality && selectedQualityId != null) {
            discoveredQualities.firstOrNull { it.id == selectedQualityId }
        } else {
            discoveredQualities.firstOrNull { it.url == activeUriString }
        } ?: discoveredQualities.firstOrNull()
    }

    val qualityChipText = remember(isAutoQuality, activeQualityVariant, isDiscoveringQualities, strings.autoQuality) {
        when {
            isDiscoveringQualities && activeQualityVariant == null -> "…"
            isAutoQuality && activeQualityVariant != null -> "${strings.autoQuality} • ${activeQualityVariant.shortLabel}"
            isAutoQuality -> strings.autoQuality
            activeQualityVariant != null -> activeQualityVariant.shortLabel
            else -> strings.autoQuality
        }
    }

    val applyQualitySelection: (Boolean, VideoQualityVariant?) -> Unit = { autoMode, variant ->
        val current = media
        if (current != null) {
            val isLiveNow = current.isLive || isLiveDetected
            if (!isLiveNow) {
                savedPositionMs = (exoPlayer?.currentPosition ?: currentPosMs).coerceAtLeast(0L)
            }
            if (autoMode) {
                isAutoQuality = true
                selectedQualityId = null
                val latestProfile = measureNetworkSpeed(context, measuredThroughputKbps)
                networkProfile = latestProfile
                val best = selectAutoQualityVariant(discoveredQualities, latestProfile.estimatedKbps)
                if (best != null && best.url != activeUriString) {
                    isBuffering = true
                    activeAudioUrl = best.audioUrl
                    activeUriString = best.url
                    lastAutoSwitchMs = System.currentTimeMillis()
                }
            } else if (variant != null) {
                isAutoQuality = false
                selectedQualityId = variant.id
                if (variant.url != activeUriString || variant.audioUrl != activeAudioUrl) {
                    isBuffering = true
                    activeAudioUrl = variant.audioUrl
                    activeUriString = variant.url
                }
            }
        }
        showQualitySheet = false
    }

    val triggerManualRetry: () -> Unit = {
        playbackError = null
        autoRetryCount = 0
        isBuffering = true
        retrySignal++
    }

    // Automatically rotate to landscape in full-screen mode (matching Samsung Video Assistant)
    // and restore portrait/sensor on popup or close.
    LaunchedEffect(visible, isPopup) {
        if (visible && !isPopup) {
            setLandscapeOrientation(context, true)
        } else if (visible && isPopup) {
            setLandscapeOrientation(context, false)
        }
    }

    DisposableEffect(media?.id) {
        onDispose {
            setLandscapeOrientation(context, false)
        }
    }

    // Track playback progress smoothly directly from ExoPlayer
    LaunchedEffect(visible, exoPlayer, isSeeking) {
        val player = exoPlayer ?: return@LaunchedEffect
        while (visible) {
            if (!isSeeking) {
                val pos = player.currentPosition.coerceAtLeast(0L)
                val dur = player.duration
                if (dur > 0L && dur != C.TIME_UNSET) durationMs = dur
                currentPosMs = pos
                if (pos > 0L) savedPositionMs = pos
                isPlaying = player.isPlaying
                isLiveDetected = media?.isLive == true || player.isCurrentMediaItemLive
            }
            delay(400L)
        }
    }

    // Auto-hide fullscreen controls after 4 seconds of active playback (keep visible while buffering/error/sheet open)
    LaunchedEffect(controlsVisible, isPlaying, isPopup, visible, showQualitySheet, playbackError) {
        if (visible && !isPopup && controlsVisible && isPlaying && !showQualitySheet && playbackError == null) {
            delay(4000L)
            controlsVisible = false
        }
    }

    BackHandler(enabled = showQualitySheet) {
        showQualitySheet = false
    }

    BackHandler(enabled = visible && !isPopup && !showQualitySheet) {
        onDismiss()
    }

    // Show circular loading spinner whenever waiting for internet, buffering, or awaiting first frame
    val showLoadingSpinner = playbackError == null && (isBuffering || (exoPlayer?.playWhenReady == true && !hasRenderedFirstFrame))

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        val current = media ?: return@AnimatedVisibility
        val isLiveStream = current.isLive || isLiveDetected

        if (isPopup) {
            val density = LocalDensity.current
            var popupControlsVisible by remember(current.id) { mutableStateOf(true) }
            var popupWidthDp by remember(current.id) { mutableFloatStateOf(236f) }
            var popupOffsetX by remember(current.id) { mutableFloatStateOf(Float.NaN) }
            var popupOffsetY by remember(current.id) { mutableFloatStateOf(Float.NaN) }

            LaunchedEffect(popupControlsVisible, isPlaying, isPopup, visible, showQualitySheet, playbackError) {
                if (visible && isPopup && popupControlsVisible && isPlaying && !showQualitySheet && playbackError == null) {
                    delay(3000L)
                    popupControlsVisible = false
                }
            }

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val containerWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                    val containerHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
                    val minWidthDp = 156f
                    val maxWidthDp = (maxWidth.value - 16f).coerceAtLeast(220f)
                    val clampedWidthDp = popupWidthDp.coerceIn(minWidthDp, maxWidthDp)
                    val playerWidthPx = with(density) { clampedWidthDp.dp.toPx() }
                    val playerHeightPx = playerWidthPx * (9f / 16f)
                    val marginPx = with(density) { 10.dp.toPx() }
                    val minY = with(density) { 36.dp.toPx() }
                    val maxX = (containerWidthPx - playerWidthPx).coerceAtLeast(0f)
                    val maxY = (containerHeightPx - playerHeightPx - marginPx).coerceAtLeast(minY)

                    val resolvedX = if (popupOffsetX.isNaN()) {
                        (maxX - marginPx).coerceIn(0f, maxX)
                    } else {
                        popupOffsetX.coerceIn(0f, maxX)
                    }
                    val resolvedY = if (popupOffsetY.isNaN()) {
                        with(density) { 96.dp.toPx() }.coerceIn(minY, maxY)
                    } else {
                        popupOffsetY.coerceIn(minY, maxY)
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.Black,
                        shadowElevation = 20.dp,
                        modifier = Modifier
                            .offset { IntOffset(resolvedX.roundToInt(), resolvedY.roundToInt()) }
                            .width(clampedWidthDp.dp)
                            .aspectRatio(16f / 9f)
                            .border(0.8.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                            .pointerInput(current.id, containerWidthPx, containerHeightPx) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val oldW = with(density) { popupWidthDp.coerceIn(minWidthDp, maxWidthDp).dp.toPx() }
                                    val oldH = oldW * (9f / 16f)
                                    val nextWidthDp = (popupWidthDp * zoom).coerceIn(minWidthDp, maxWidthDp)
                                    val newW = with(density) { nextWidthDp.dp.toPx() }
                                    val newH = newW * (9f / 16f)
                                    val curX = if (popupOffsetX.isNaN()) (containerWidthPx - oldW - marginPx).coerceAtLeast(0f) else popupOffsetX
                                    val curY = if (popupOffsetY.isNaN()) with(density) { 96.dp.toPx() } else popupOffsetY
                                    val limitX = (containerWidthPx - newW).coerceAtLeast(0f)
                                    val limitY = (containerHeightPx - newH - marginPx).coerceAtLeast(minY)
                                    popupWidthDp = nextWidthDp
                                    popupOffsetX = (curX + pan.x - (newW - oldW) / 2f).coerceIn(0f, limitX)
                                    popupOffsetY = (curY + pan.y - (newH - oldH) / 2f).coerceIn(minY, limitY)
                                }
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                popupControlsVisible = !popupControlsVisible
                            }
                            .testTag("va_popup_container")
                    ) {
                        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                            if (exoPlayer != null) {
                                AndroidView(
                                    factory = { ctx ->
                                        TextureView(ctx).apply {
                                            keepScreenOn = true
                                            exoPlayer.setVideoTextureView(this)
                                        }
                                    },
                                    update = { tv ->
                                        exoPlayer.setVideoTextureView(tv)
                                    },
                                    onRelease = { tv ->
                                        runCatching { exoPlayer.clearVideoTextureView(tv) }
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            if (showLoadingSpinner) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.55f))
                                        .padding(10.dp)
                                        .testTag("va_popup_loading")
                                ) {
                                    CircularProgressIndicator(
                                        color = VaBlueAccent,
                                        trackColor = Color.White.copy(alpha = 0.25f),
                                        strokeWidth = 2.8.dp,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            } else if (playbackError != null) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .clip(RoundedCornerShape(50))
                                        .background(Color.Black.copy(alpha = 0.72f))
                                        .border(1.dp, VaBlueAccent, RoundedCornerShape(50))
                                        .clickable(onClick = triggerManualRetry)
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                        .testTag("va_popup_retry")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = strings.retryLabel,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            AnimatedVisibility(
                                visible = popupControlsVisible,
                                enter = fadeIn(),
                                exit = fadeOut(),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.28f))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .size(48.dp)
                                            .clickable {
                                                isPopup = false
                                                controlsVisible = true
                                            }
                                            .testTag("va_popup_expand"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.55f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.OpenInFull,
                                                contentDescription = strings.fullScreen,
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }

                                    if (isHttpStream && (discoveredQualities.size > 1 || isDiscoveringQualities)) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopCenter)
                                                .height(48.dp)
                                                .clickable { showQualitySheet = true }
                                                .padding(horizontal = 4.dp)
                                                .testTag("va_popup_quality_btn"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(50))
                                                    .background(Color.Black.copy(alpha = 0.58f))
                                                    .border(0.8.dp, VaBlueAccent.copy(alpha = 0.8f), RoundedCornerShape(50))
                                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Text(
                                                    text = if (isAutoQuality) strings.autoQuality else (activeQualityVariant?.shortLabel ?: "HD"),
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }

                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(48.dp)
                                            .clickable(onClick = onDismiss)
                                            .testTag("va_popup_close"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.55f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }

                                    if (!showLoadingSpinner && playbackError == null) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.Center)
                                                .size(48.dp)
                                                .clickable {
                                                    val p = exoPlayer ?: return@clickable
                                                    if (p.isPlaying) {
                                                        p.pause()
                                                    } else {
                                                        if (p.playbackState == Player.STATE_ENDED) p.seekTo(0L)
                                                        p.play()
                                                        if (!hasRenderedFirstFrame) isBuffering = true
                                                    }
                                                }
                                                .testTag("va_popup_play_pause"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.Black.copy(alpha = 0.55f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(24.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (!isLiveStream && durationMs > 0L) {
                                val progressFraction = (currentPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .fillMaxWidth()
                                        .height(2.5.dp)
                                        .background(Color.White.copy(alpha = 0.25f))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(progressFraction)
                                            .height(2.5.dp)
                                            .background(VaBlueAccent)
                                    )
                                }
                            }
                        }
                    }

                    if (showQualitySheet) {
                        VideoAssistantQualitySheet(
                            strings = strings,
                            variants = discoveredQualities,
                            isAutoSelected = isAutoQuality,
                            selectedVariantId = selectedQualityId,
                            activeVariant = activeQualityVariant,
                            isDiscovering = isDiscoveringQualities,
                            networkProfile = networkProfile,
                            onSelectAuto = { applyQualitySelection(true, null) },
                            onSelectVariant = { applyQualitySelection(false, it) },
                            onDismiss = { showQualitySheet = false }
                        )
                    }
                }
            }
        } else {
            // Sleek full-screen Video Assistant player backed by Media3 ExoPlayer
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { controlsVisible = !controlsVisible }
            ) {
                if (exoPlayer != null) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                useController = false
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                                keepScreenOn = true
                                player = exoPlayer
                            }
                        },
                        update = { pv ->
                            if (pv.player !== exoPlayer) pv.player = exoPlayer
                        },
                        onRelease = { pv ->
                            pv.player = null
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .align(Alignment.Center)
                    )
                }

                // Prominent circular buffering / waiting-for-internet spinner
                AnimatedVisibility(
                    visible = showLoadingSpinner,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color.Black.copy(alpha = 0.62f))
                            .border(0.8.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(20.dp))
                            .padding(horizontal = 20.dp, vertical = 16.dp)
                            .testTag("va_fullscreen_loading")
                    ) {
                        CircularProgressIndicator(
                            color = VaBlueAccent,
                            trackColor = Color.White.copy(alpha = 0.22f),
                            strokeWidth = 3.5.dp,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = strings.loadingLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.92f),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                // Clear error + retry overlay instead of leaving a dead black screen
                if (playbackError != null) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 28.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color(0xE6101622))
                            .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(22.dp))
                            .padding(horizontal = 22.dp, vertical = 18.dp)
                            .testTag("va_fullscreen_error")
                    ) {
                        Text(
                            text = strings.playbackErrorHint,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White
                        )
                        Button(
                            onClick = triggerManualRetry,
                            colors = ButtonDefaults.buttonColors(containerColor = VaBlueAccent),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.testTag("va_fullscreen_retry_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(strings.retryLabel, color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Physical LEFT vertical drag = Brightness, Physical RIGHT vertical drag = Volume
                VideoBrightnessVolumeGestureLayer(
                    modifier = Modifier.fillMaxSize()
                )

                AnimatedVisibility(
                    visible = controlsVisible,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        // Top bar: Close + Title + LIVE pill
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                                    )
                                )
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                .align(Alignment.TopCenter),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("va_fullscreen_close")
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = null, tint = Color.White)
                            }
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = current.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (isLiveStream) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(Color(0xFFE53935))
                                        .padding(horizontal = 9.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(Color.White)
                                    )
                                    Text(
                                        text = strings.liveBadge,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        // Center transport controls (-10s | Play/Pause | +10s) — hidden while loading/error
                        if (!showLoadingSpinner && playbackError == null) {
                            Row(
                                modifier = Modifier.align(Alignment.Center),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(28.dp)
                            ) {
                                if (!isLiveStream && durationMs > 0L) {
                                    IconButton(
                                        onClick = {
                                            val p = exoPlayer ?: return@IconButton
                                            val target = (currentPosMs - 10_000L).coerceAtLeast(0L)
                                            p.seekTo(target)
                                            currentPosMs = target
                                            savedPositionMs = target
                                        },
                                        modifier = Modifier.testTag("va_fullscreen_rew")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Replay10,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(34.dp)
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.50f))
                                        .border(1.4.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                                        .clickable {
                                            val p = exoPlayer ?: return@clickable
                                            if (p.isPlaying) {
                                                p.pause()
                                            } else {
                                                if (p.playbackState == Player.STATE_ENDED) p.seekTo(0L)
                                                if (p.playbackState == Player.STATE_IDLE) p.prepare()
                                                p.play()
                                                if (!hasRenderedFirstFrame || p.playbackState == Player.STATE_BUFFERING) {
                                                    isBuffering = true
                                                }
                                            }
                                            controlsVisible = true
                                        }
                                        .testTag("va_fullscreen_play_pause"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(38.dp)
                                    )
                                }
                                if (!isLiveStream && durationMs > 0L) {
                                    IconButton(
                                        onClick = {
                                            val p = exoPlayer ?: return@IconButton
                                            val target = (currentPosMs + 10_000L).coerceAtMost(durationMs)
                                            p.seekTo(target)
                                            currentPosMs = target
                                            savedPositionMs = target
                                        },
                                        modifier = Modifier.testTag("va_fullscreen_fwd")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Forward10,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(34.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Bottom scrubber + Quality selector + Video Assistant blue action icons
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                                    )
                                )
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                                .align(Alignment.BottomCenter),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (!isLiveStream && durationMs > 0L) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = formatDurationMs(currentPosMs),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = Color.White
                                    )
                                    Slider(
                                        value = (currentPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f),
                                        onValueChange = { frac ->
                                            isSeeking = true
                                            currentPosMs = (frac * durationMs).toLong()
                                        },
                                        onValueChangeFinished = {
                                            isSeeking = false
                                            exoPlayer?.seekTo(currentPosMs)
                                            savedPositionMs = currentPosMs
                                        },
                                        colors = SliderDefaults.colors(
                                            thumbColor = VaBlueAccent,
                                            activeTrackColor = VaBlueAccent,
                                            inactiveTrackColor = Color.White.copy(alpha = 0.35f)
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = formatDurationMs(durationMs),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = Color.White.copy(alpha = 0.85f)
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isHttpStream) {
                                    Box(
                                        modifier = Modifier
                                            .height(48.dp)
                                            .clickable {
                                                controlsVisible = true
                                                showQualitySheet = true
                                            }
                                            .testTag("va_fullscreen_quality_btn"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(Color.Black.copy(alpha = 0.56f))
                                                .border(1.dp, VaBlueAccent.copy(alpha = 0.85f), RoundedCornerShape(50))
                                                .padding(horizontal = 12.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isAutoQuality) Icons.Rounded.Speed else Icons.Rounded.HighQuality,
                                                contentDescription = strings.qualityLabel,
                                                tint = VaBlueAccent,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = qualityChipText,
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                } else {
                                    Spacer(Modifier.width(1.dp))
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    VaCircleOverlayIconButton(
                                        icon = Icons.Rounded.Cast,
                                        contentDescription = strings.cast,
                                        testTag = "va_fullscreen_cast",
                                        onClick = { openCastOrShare(context, current.sourcePageUrl ?: current.uriString, current.title) }
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    VaCircleOverlayIconButton(
                                        icon = Icons.Rounded.PictureInPictureAlt,
                                        contentDescription = strings.popupPlayer,
                                        testTag = "va_fullscreen_popup",
                                        onClick = { isPopup = true }
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    VaCircleOverlayIconButton(
                                        icon = Icons.Rounded.ScreenRotation,
                                        contentDescription = strings.rotateScreen,
                                        testTag = "va_fullscreen_rotate",
                                        onClick = { toggleScreenOrientation(context) }
                                    )
                                }
                            }
                        }
                    }
                }

                if (showQualitySheet) {
                    VideoAssistantQualitySheet(
                        strings = strings,
                        variants = discoveredQualities,
                        isAutoSelected = isAutoQuality,
                        selectedVariantId = selectedQualityId,
                        activeVariant = activeQualityVariant,
                        isDiscovering = isDiscoveringQualities,
                        networkProfile = networkProfile,
                        onSelectAuto = { applyQualitySelection(true, null) },
                        onSelectVariant = { applyQualitySelection(false, it) },
                        onDismiss = { showQualitySheet = false }
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoAssistantQualitySheet(
    strings: VideoAssistantStrings,
    variants: List<VideoQualityVariant>,
    isAutoSelected: Boolean,
    selectedVariantId: String?,
    activeVariant: VideoQualityVariant?,
    isDiscovering: Boolean,
    networkProfile: NetworkSpeedProfile,
    onSelectAuto: () -> Unit,
    onSelectVariant: (VideoQualityVariant) -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .testTag("va_quality_sheet_backdrop"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .widthIn(max = 380.dp)
                .heightIn(max = 420.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xEE101622))
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(24.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(16.dp)
                .testTag("va_quality_sheet")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.qualityLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "${networkProfile.transportLabel} • ${networkProfile.speedText}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = VaBlueAccent
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("va_quality_sheet_close")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.85f)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
            Spacer(Modifier.height(6.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Auto quality option based on internet speed
                QualityOptionRow(
                    title = if (isAutoSelected && activeVariant != null) {
                        "${strings.autoQuality} (${activeVariant.shortLabel})"
                    } else {
                        strings.autoQuality
                    },
                    subtitle = strings.autoSpeedHint,
                    badge = networkProfile.speedText,
                    icon = Icons.Rounded.Speed,
                    selected = isAutoSelected,
                    testTag = "va_quality_auto",
                    onClick = onSelectAuto
                )

                if (isDiscovering) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp, horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            color = VaBlueAccent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = strings.detectingQualities,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                    }
                }

                variants.forEachIndexed { idx, variant ->
                    val isSelected = !isAutoSelected && selectedVariantId == variant.id
                    val bitrateText = if (variant.bitrateBps > 0L) {
                        FormatUtils.formatBitrate(variant.bitrateBps)
                    } else null
                    QualityOptionRow(
                        title = variant.label,
                        subtitle = if (variant.isHls) "HLS Stream" else "Direct Video",
                        badge = bitrateText,
                        icon = Icons.Rounded.HighQuality,
                        selected = isSelected,
                        testTag = "va_quality_item_$idx",
                        onClick = { onSelectVariant(variant) }
                    )
                }

                if (!isDiscovering && variants.size <= 1) {
                    Text(
                        text = strings.singleQualityHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.55f),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun QualityOptionRow(
    title: String,
    subtitle: String,
    badge: String?,
    icon: ImageVector,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (selected) VaBlueAccent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.05f)
            )
            .border(
                width = if (selected) 1.1.dp else 0.7.dp,
                color = if (selected) VaBlueAccent.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.08f),
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) VaBlueAccent else Color.White.copy(alpha = 0.72f),
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.62f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (!badge.isNullOrBlank()) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = if (selected) Color.White else Color.White.copy(alpha = 0.72f),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.35f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = VaBlueAccent,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

private enum class PlayerGestureType {
    BRIGHTNESS,
    VOLUME
}

/**
 * Invisible vertical-swipe gesture layer placed inside Video Assistant fullscreen
 * players:
 * - Physical LEFT half swipe up/down  → Screen brightness (window-scoped, restored on exit)
 * - Physical RIGHT half swipe up/down → Media volume (AudioManager.STREAM_MUSIC)
 *
 * Uses raw pointer coordinates (always physical left→right regardless of RTL/LTR)
 * and shows a sleek floating vertical HUD indicator while dragging.
 */
@Composable
private fun VideoBrightnessVolumeGestureLayer(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    var activeGesture by remember { mutableStateOf<PlayerGestureType?>(null) }
    var hudFraction by remember { mutableFloatStateOf(0.5f) }
    var showHud by remember { mutableStateOf(false) }
    var hideTrigger by remember { mutableLongStateOf(0L) }

    var brightnessFloat by remember {
        val initial = activity?.window?.attributes?.screenBrightness?.takeIf { it in 0.01f..1f }
            ?: runCatching {
                Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f
            }.getOrDefault(0.5f)
        mutableFloatStateOf(initial.coerceIn(0.02f, 1f))
    }

    var volumeFloat by remember {
        val maxVol = (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1)
        val curVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: (maxVol / 2)
        mutableFloatStateOf((curVol.toFloat() / maxVol.toFloat()).coerceIn(0f, 1f))
    }

    // Restore system brightness when exiting the fullscreen Video Assistant player
    DisposableEffect(activity) {
        onDispose {
            activity?.window?.let { win ->
                val lp = win.attributes
                lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                win.attributes = lp
            }
        }
    }

    LaunchedEffect(hideTrigger) {
        if (hideTrigger > 0L) {
            delay(650L)
            showHud = false
            activeGesture = null
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Box(
        modifier = modifier
            .pointerInput(activity, audioManager) {
                detectVerticalDragGestures(
                    onDragStart = { startOffset ->
                        val isLeftSide = startOffset.x < (size.width / 2f)
                        if (isLeftSide) {
                            activeGesture = PlayerGestureType.BRIGHTNESS
                            val currentWinBrightness = activity?.window?.attributes?.screenBrightness
                            if (currentWinBrightness != null && currentWinBrightness in 0.01f..1f) {
                                brightnessFloat = currentWinBrightness
                            } else {
                                brightnessFloat = runCatching {
                                    Settings.System.getInt(
                                        context.contentResolver,
                                        Settings.System.SCREEN_BRIGHTNESS
                                    ) / 255f
                                }.getOrDefault(brightnessFloat).coerceIn(0.02f, 1f)
                            }
                            hudFraction = brightnessFloat
                        } else {
                            activeGesture = PlayerGestureType.VOLUME
                            val maxVol = (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1)
                            val curVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
                            volumeFloat = (curVol.toFloat() / maxVol.toFloat()).coerceIn(0f, 1f)
                            hudFraction = volumeFloat
                        }
                        showHud = true
                    },
                    onVerticalDrag = { change, dragAmount ->
                        val mode = activeGesture ?: return@detectVerticalDragGestures
                        change.consume()
                        val fullRangePx = (size.height * 0.65f).coerceAtLeast(160f)
                        val delta = -dragAmount / fullRangePx
                        when (mode) {
                            PlayerGestureType.BRIGHTNESS -> {
                                val next = (brightnessFloat + delta).coerceIn(0.02f, 1f)
                                brightnessFloat = next
                                hudFraction = next
                                activity?.window?.let { win ->
                                    val lp = win.attributes
                                    lp.screenBrightness = next
                                    win.attributes = lp
                                }
                            }
                            PlayerGestureType.VOLUME -> {
                                val maxVol = (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1)
                                val next = (volumeFloat + delta).coerceIn(0f, 1f)
                                volumeFloat = next
                                hudFraction = next
                                val targetIndex = (next * maxVol).roundToInt().coerceIn(0, maxVol)
                                runCatching {
                                    audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, targetIndex, 0)
                                }
                            }
                        }
                        showHud = true
                    },
                    onDragEnd = {
                        hideTrigger = System.nanoTime()
                    },
                    onDragCancel = {
                        hideTrigger = System.nanoTime()
                    }
                )
            }
    ) {
        AnimatedVisibility(
            visible = showHud && activeGesture != null,
            enter = fadeIn() + scaleIn(initialScale = 0.88f),
            exit = fadeOut() + scaleOut(targetScale = 0.88f),
            modifier = Modifier
                .align(
                    if (activeGesture == PlayerGestureType.BRIGHTNESS) Alignment.CenterEnd
                    else Alignment.CenterStart
                )
                .padding(horizontal = 34.dp)
        ) {
            val type = activeGesture ?: return@AnimatedVisibility
            val pct = (hudFraction * 100f).roundToInt().coerceIn(0, 100)
            val icon = when (type) {
                PlayerGestureType.BRIGHTNESS -> when {
                    pct < 30 -> Icons.Rounded.BrightnessLow
                    pct < 70 -> Icons.Rounded.BrightnessMedium
                    else -> Icons.Rounded.BrightnessHigh
                }
                PlayerGestureType.VOLUME -> when {
                    pct == 0 -> Icons.AutoMirrored.Rounded.VolumeOff
                    pct < 50 -> Icons.AutoMirrored.Rounded.VolumeDown
                    else -> Icons.AutoMirrored.Rounded.VolumeUp
                }
            }
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.Black.copy(alpha = 0.68f))
                    .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(22.dp))
                    .padding(horizontal = 14.dp, vertical = 14.dp)
                    .testTag(if (type == PlayerGestureType.BRIGHTNESS) "va_hud_brightness" else "va_hud_volume"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
                Box(
                    modifier = Modifier
                        .width(6.dp)
                        .height(104.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.24f)),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Box(
                        modifier = Modifier
                            .width(6.dp)
                            .height((104f * hudFraction.coerceIn(0f, 1f)).dp)
                            .clip(RoundedCornerShape(50))
                            .background(VaBlueAccent)
                    )
                }
                Text(
                    text = "$pct%",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = Color.White
                )
            }
        }
    }
    }
}

