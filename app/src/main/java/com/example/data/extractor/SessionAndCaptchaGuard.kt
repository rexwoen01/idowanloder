package com.example.data.extractor

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.FormatUtils
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.StatusWarning
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Shared persistent session/cookie store and CAPTCHA auto-pause guard used across:
 * - Single Unified Browser (`BrowserExtractorScreen`, `VideoAnalyzer`)
 * - Both download engines (`VideoDownloadEngine`, `AdmDownloadEngine`)
 *
 * Never attempts to bypass or auto-solve CAPTCHAs. Instead, it persists legitimate user cookies
 * and matching User-Agent/Referer fingerprints to reduce repeated challenges, and pauses all
 * automated scanning/probing/retrying whenever a CAPTCHA page is encountered so the user can
 * solve it manually.
 */
object SessionAndCaptchaGuard {

    private const val PREFS_NAME = "idowanloder_session_store"
    private const val KEY_UA_PREFIX = "ua_"
    private const val KEY_REF_PREFIX = "ref_"
    private const val KEY_COOKIE_PREFIX = "ck_"

    @Volatile
    private var prefs: SharedPreferences? = null

    private val pausedCaptchaHosts = ConcurrentHashMap.newKeySet<String>()

    fun init(context: Context) {
        if (prefs == null) {
            synchronized(this) {
                if (prefs == null) {
                    prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                }
            }
        }
        runCatching {
            CookieManager.getInstance().setAcceptCookie(true)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun configurePersistentWebView(context: Context, webView: WebView) {
        init(context)
        runCatching {
            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            cm.setAcceptThirdPartyCookies(webView, true)
        }
        runCatching {
            webView.settings.apply {
                domStorageEnabled = true
                databaseEnabled = true
                cacheMode = WebSettings.LOAD_DEFAULT
            }
        }
    }

    fun flushCookies() {
        runCatching {
            CookieManager.getInstance().flush()
        }
    }

    fun saveSessionContext(context: Context, pageUrl: String, userAgent: String?) {
        init(context)
        val host = normalizedHost(pageUrl)
        if (host.isBlank()) return
        val cookie = runCatching {
            CookieManager.getInstance().getCookie(pageUrl)?.takeIf { it.isNotBlank() }
        }.getOrNull()
        flushCookies()
        val editor = prefs?.edit() ?: return
        if (!userAgent.isNullOrBlank()) {
            editor.putString(KEY_UA_PREFIX + host, userAgent)
        }
        if (pageUrl.startsWith("http://", true) || pageUrl.startsWith("https://", true)) {
            editor.putString(KEY_REF_PREFIX + host, pageUrl)
        }
        if (!cookie.isNullOrBlank()) {
            // Keep backup capped safely so SharedPreferences stays tiny & fast
            editor.putString(KEY_COOKIE_PREFIX + host, cookie.take(4096))
        }
        editor.apply()
    }

    fun cookiesFor(url: String, referer: String? = null): String? {
        val livePrimary = runCatching {
            CookieManager.getInstance().getCookie(url)?.takeIf { it.isNotBlank() }
        }.getOrNull()
        if (!livePrimary.isNullOrBlank()) return livePrimary

        if (!referer.isNullOrBlank()) {
            val liveRef = runCatching {
                CookieManager.getInstance().getCookie(referer)?.takeIf { it.isNotBlank() }
            }.getOrNull()
            if (!liveRef.isNullOrBlank()) return liveRef
        }

        val p = prefs ?: return null
        val urlHost = normalizedHost(url)
        if (urlHost.isNotBlank()) {
            p.getString(KEY_COOKIE_PREFIX + urlHost, null)?.takeIf { it.isNotBlank() }?.let { return it }
            val parent = parentDomain(urlHost)
            if (parent != null) {
                p.all.entries.firstOrNull { (k, v) ->
                    k.startsWith(KEY_COOKIE_PREFIX) && k.removePrefix(KEY_COOKIE_PREFIX).endsWith(parent) &&
                        (v as? String)?.isNotBlank() == true
                }?.value?.let { return it as String }
            }
        }
        if (!referer.isNullOrBlank()) {
            val refHost = normalizedHost(referer)
            if (refHost.isNotBlank()) {
                p.getString(KEY_COOKIE_PREFIX + refHost, null)?.takeIf { it.isNotBlank() }?.let { return it }
            }
        }
        return null
    }

    fun userAgentFor(url: String, referer: String? = null, fallback: String): String {
        val p = prefs ?: return fallback
        val urlHost = normalizedHost(url)
        if (urlHost.isNotBlank()) {
            p.getString(KEY_UA_PREFIX + urlHost, null)?.takeIf { it.isNotBlank() }?.let { return it }
        }
        if (!referer.isNullOrBlank()) {
            val refHost = normalizedHost(referer)
            if (refHost.isNotBlank()) {
                p.getString(KEY_UA_PREFIX + refHost, null)?.takeIf { it.isNotBlank() }?.let { return it }
            }
        }
        return fallback
    }

    fun refererFor(url: String): String? {
        val p = prefs ?: return null
        val host = normalizedHost(url)
        if (host.isBlank()) return null
        return p.getString(KEY_REF_PREFIX + host, null)?.takeIf { it.isNotBlank() }
    }

    fun setHostCaptchaPaused(url: String, paused: Boolean) {
        val host = normalizedHost(url)
        if (host.isBlank()) return
        if (paused) pausedCaptchaHosts.add(host) else pausedCaptchaHosts.remove(host)
    }

    fun isHostCaptchaPaused(url: String): Boolean {
        val host = normalizedHost(url)
        return host.isNotBlank() && pausedCaptchaHosts.contains(host)
    }

    fun clearAllSavedSessions(context: Context) {
        init(context)
        prefs?.edit()?.clear()?.apply()
        pausedCaptchaHosts.clear()
        flushCookies()
    }

    fun isCaptchaUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val low = url.lowercase(Locale.US)
        return low.contains("/cdn-cgi/challenge-platform") ||
            low.contains("__cf_chl_") ||
            low.contains("cf_chl_jschl_tk") ||
            low.contains("challenges.cloudflare.com") ||
            low.contains("/captcha") ||
            low.contains("recaptcha/api2/bframe") ||
            low.contains("hcaptcha.com/captcha") ||
            low.contains("arkoselabs.com/fc/") ||
            low.contains("funcaptcha.com") ||
            low.contains("ddos-guard.net") ||
            low.contains("geo.captcha-delivery.com") ||
            low.contains("validate.perfdrive.com")
    }

    fun isCaptchaTitle(title: String?): Boolean {
        if (title.isNullOrBlank()) return false
        val low = title.trim().lowercase(Locale.US)
        return low == "just a moment..." ||
            low.startsWith("just a moment") ||
            low.contains("attention required!") ||
            low.contains("checking your browser") ||
            low.contains("security check") ||
            low.contains("verify you are human") ||
            low.contains("human verification") ||
            low.contains("are you a robot") ||
            low.contains("ddos-guard") ||
            low.contains("please wait...") && low.contains("cloudflare") ||
            low == "captcha" ||
            low.contains("bot verification") ||
            low.contains("one more step") ||
            low.contains("یک لحظه صبر کنید") ||
            low.contains("بررسی امنیتی") ||
            low.contains("تأیید هویت")
    }

    fun isHttpCaptchaChallenge(
        code: Int,
        contentType: String? = null,
        bodySnippet: String? = null,
        headers: Map<String, String> = emptyMap()
    ): Boolean {
        val cfMitigated = headers.entries.firstOrNull {
            it.key.equals("cf-mitigated", ignoreCase = true)
        }?.value?.lowercase(Locale.US)
        if (cfMitigated == "challenge") return true

        val server = headers.entries.firstOrNull {
            it.key.equals("server", ignoreCase = true)
        }?.value?.lowercase(Locale.US).orEmpty()

        val isHtml = contentType.isNullOrBlank() || contentType.contains("html", ignoreCase = true)
        if (!isHtml) return false

        val lowBody = bodySnippet?.lowercase(Locale.US).orEmpty()
        if (code == 403 || code == 429 || code == 503) {
            if (lowBody.contains("cf-chl-") ||
                lowBody.contains("challenge-platform") ||
                lowBody.contains("cf-turnstile") ||
                lowBody.contains("just a moment") ||
                lowBody.contains("checking your browser") ||
                lowBody.contains("attention required") ||
                lowBody.contains("g-recaptcha") ||
                lowBody.contains("h-captcha") ||
                lowBody.contains("arkoselabs") ||
                lowBody.contains("px-captcha") ||
                lowBody.contains("captcha-delivery") ||
                lowBody.contains("ddos-guard") ||
                lowBody.contains("verify you are human") ||
                (server.contains("cloudflare") && lowBody.contains("captcha"))
            ) {
                return true
            }
        }
        return false
    }

    /**
     * Read-only JavaScript snippet that checks whether the current page is showing an active
     * blocking CAPTCHA / anti-bot challenge. Returns "true" or "false".
     */
    val captchaDetectorScript: String = """
        (function() {
            try {
                var t = (document.title || '').toLowerCase().trim();
                var u = (location.href || '').toLowerCase();
                if (u.indexOf('/cdn-cgi/challenge-platform') !== -1 ||
                    u.indexOf('__cf_chl_') !== -1 ||
                    u.indexOf('geo.captcha-delivery.com') !== -1 ||
                    u.indexOf('validate.perfdrive.com') !== -1 ||
                    u.indexOf('/captcha') !== -1) {
                    return 'true';
                }
                if (t === 'just a moment...' ||
                    t.indexOf('just a moment') === 0 ||
                    t.indexOf('attention required!') !== -1 ||
                    t.indexOf('checking your browser') !== -1 ||
                    t.indexOf('verify you are human') !== -1 ||
                    t.indexOf('human verification') !== -1 ||
                    t.indexOf('are you a robot') !== -1 ||
                    t.indexOf('ddos-guard') !== -1 ||
                    t.indexOf('security check') !== -1 ||
                    t === 'captcha' ||
                    t.indexOf('bot verification') !== -1) {
                    return 'true';
                }
                var strongSelectors = [
                    '#cf-challenge-running',
                    '#challenge-form',
                    '#challenge-stage',
                    '#challenge-body-text',
                    '#px-captcha',
                    '.datadome-captcha',
                    'iframe[src*="challenges.cloudflare.com"]'
                ];
                for (var i = 0; i < strongSelectors.length; i++) {
                    if (document.querySelector(strongSelectors[i])) return 'true';
                }
                // Detect visible blocking reCAPTCHA/hCaptcha/Turnstile iframes (ignore tiny hidden badges)
                var bodyTextLen = (document.body && document.body.innerText ? document.body.innerText.trim().length : 0);
                var frames = document.querySelectorAll(
                    'iframe[src*="recaptcha/api2/anchor"],iframe[src*="recaptcha/api2/bframe"],iframe[src*="hcaptcha.com"],iframe[src*="arkoselabs.com"],iframe[src*="funcaptcha.com"],.cf-turnstile,.g-recaptcha,.h-captcha'
                );
                for (var j = 0; j < frames.length; j++) {
                    var el = frames[j];
                    var r = el.getBoundingClientRect();
                    var visible = r.width >= 120 && r.height >= 50;
                    if (visible && bodyTextLen < 1200) {
                        return 'true';
                    }
                }
                return 'false';
            } catch (e) {
                return 'false';
            }
        })();
    """.trimIndent()

    private fun normalizedHost(rawUrl: String?): String {
        if (rawUrl.isNullOrBlank()) return ""
        return FormatUtils.extractHost(rawUrl)
            .lowercase(Locale.US)
            .removePrefix("www.")
    }

    private fun parentDomain(host: String): String? {
        val parts = host.split('.')
        return if (parts.size >= 3) parts.takeLast(2).joinToString(".") else null
    }
}

/**
 * Compact warning bar shown above the WebView whenever a CAPTCHA page is detected,
 * clearly indicating that automated actions are paused so the user can solve it manually.
 */
@Composable
fun CaptchaManualSolveBanner(
    isFa: Boolean,
    onResumeAndSave: () -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "captcha"
) {
    val style = LocalGlassStyle.current
    val bg = if (style.isDark) Color(0xF02B2112) else Color(0xFFFFF7E6)
    val border = StatusWarning.copy(alpha = if (style.isDark) 0.55f else 0.70f)
    val titleColor = if (style.isDark) Color(0xFFFFDF99) else Color(0xFF7A4B00)
    val subColor = if (style.isDark) Color(0xFFEBD7B0) else Color(0xFF8F5E10)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(14.dp))
            .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
            .testTag("${testTagPrefix}_manual_banner"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.VerifiedUser,
            contentDescription = null,
            tint = StatusWarning,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = if (isFa) "کپچا شناسایی شد — عملیات متوقف شد" else "CAPTCHA detected — paused",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (isFa) "کپچا را دستی حل کنید؛ نشست و کوکی‌ها ذخیره می‌شوند." else "Solve manually; session cookies will be saved.",
                style = MaterialTheme.typography.labelSmall,
                color = subColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            modifier = Modifier
                .defaultMinSize(minHeight = 48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(StatusWarning.copy(alpha = if (style.isDark) 0.24f else 0.18f))
                .clickable(onClick = onResumeAndSave)
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .testTag("${testTagPrefix}_resume_btn"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = titleColor,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = if (isFa) "ادامه" else "Resume",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = titleColor
            )
        }
    }
}
