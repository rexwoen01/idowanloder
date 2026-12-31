package com.example.data.extractor

import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.util.Locale

/**
 * Lightweight real network ad & tracker blocker used inside WebViewClient.shouldInterceptRequest.
 * Never blocks known video CDNs so media extraction keeps working seamlessly.
 */
object AdBlocker {
    private val blockedHosts = setOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "google-analytics.com",
        "googletagmanager.com",
        "adservice.google.com",
        "adnxs.com",
        "adsrvr.org",
        "advertising.com",
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "exoclick.com",
        "exosrv.com",
        "trafficjunky.com",
        "trafficjunky.net",
        "juicyads.com",
        "syndication.exosrv.com",
        "tsyndicate.com",
        "realsrv.com",
        "magsrv.com",
        "a.magsrv.com",
        "creative.xlviiirdr.com",
        "onclickads.net",
        "outbrain.com",
        "taboola.com",
        "criteo.com",
        "scorecardresearch.com",
        "quantserve.com",
        "rubiconproject.com",
        "pubmatic.com",
        "openx.net",
        "casalemedia.com",
        "mgid.com",
        "revcontent.com",
        "adsterra.com",
        "hilltopads.net",
        "clickadu.com",
        "ad-maven.com",
        "admaven.com",
        "histats.com",
        "statcounter.com",
        "yandex.ru/ads",
        "an.yandex.ru",
        "mc.yandex.ru"
    )

    private val allowedMediaIndicators = listOf(
        ".mp4", ".m3u8", ".mpd", ".webm", ".ts", ".m4s", ".m4v", ".mov", ".mkv",
        "get_media", "mediadefinitions", "/media/mp4",
        "video.twimg.com", "googlevideo.com", "vimeocdn.com", "phncdn.com"
    )

    fun isAdRequest(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val lower = url.lowercase(Locale.US)
        if (allowedMediaIndicators.any { lower.contains(it) }) return false
        val host = runCatching { Uri.parse(lower).host }.getOrNull().orEmpty()
        if (host.isBlank()) return false
        return blockedHosts.any { blocked ->
            if (blocked.contains('/')) {
                lower.contains(blocked)
            } else {
                host == blocked || host.endsWith(".$blocked")
            }
        }
    }

    fun emptyResponse(): WebResourceResponse =
        WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
}
