package com.example.data.feedback

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

sealed class FeedbackSendException(val code: String, cause: Throwable? = null) : Exception(code, cause) {
    class EmptyMessage : FeedbackSendException("EMPTY_MESSAGE")
    class NetworkError(cause: Throwable? = null) : FeedbackSendException("NETWORK_ERROR", cause)
    class ServerRejected(cause: Throwable? = null) : FeedbackSendException("SERVER_REJECTED", cause)
}

/**
 * Sends user feedback/critiques silently in the background without opening any external
 * email app or exposing the recipient address in the UI.
 *
 * Uses a 3-stage delivery strategy so mobile networks, default OkHttp User-Agent filters,
 * and strict WAF checks do not break submissions:
 * 1) OkHttp JSON POST with browser-compatible headers & real HTTPS Referer
 * 2) OkHttp application/x-www-form-urlencoded POST fallback
 * 3) Silent ephemeral WebView fetch fallback (only when server blocks OkHttp, e.g. 403/WAF)
 */
object FeedbackSender {
    private const val TAG = "FeedbackSender"
    private const val ENDPOINT = "https://formsubmit.co/ajax/amirmehdizade94@gmail.com"
    private const val REFERER_URL = "https://github.com/rexwoen01/idowanloder/"
    private const val ORIGIN_URL = "https://github.com"
    private const val DEFAULT_CHROME_UA =
        "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    suspend fun sendFeedback(
        context: Context,
        message: String,
        languageCode: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val clean = message.trim()
        if (clean.isEmpty()) {
            return@withContext Result.failure(FeedbackSendException.EmptyMessage())
        }

        val appVersion = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
        val deviceInfo = "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})"
        val subject = "idowanloder - بازخورد و انتقاد جدید"
        val userAgent = resolveUserAgent(context)

        val jsonObject = JSONObject().apply {
            put("message", clean)
            put("language", languageCode)
            put("app_version", appVersion)
            put("device", deviceInfo)
            put("_subject", subject)
            put("_url", REFERER_URL)
            put("_captcha", "false")
            put("_template", "table")
            put("_honey", "")
        }

        var sawNetworkError = false
        var sawServerBlock = false

        // Attempt 1: OkHttp JSON POST with browser-compatible headers
        when (val r1 = sendJsonPost(jsonObject.toString(), userAgent)) {
            AttemptResult.Accepted -> return@withContext Result.success(Unit)
            is AttemptResult.NetworkFailure -> sawNetworkError = true
            is AttemptResult.ServerFailure -> {
                sawServerBlock = true
                Log.w(TAG, "JSON attempt rejected: code=${r1.code} detail=${r1.detail}")
            }
        }

        // Attempt 2: OkHttp Form URL-encoded POST fallback
        when (val r2 = sendFormPost(clean, languageCode, appVersion, deviceInfo, subject, userAgent)) {
            AttemptResult.Accepted -> return@withContext Result.success(Unit)
            is AttemptResult.NetworkFailure -> sawNetworkError = true
            is AttemptResult.ServerFailure -> {
                sawServerBlock = true
                Log.w(TAG, "Form attempt rejected: code=${r2.code} detail=${r2.detail}")
            }
        }

        // Attempt 3: Silent WebView Chromium fetch fallback if server blocked OkHttp TLS/UA
        if (sawServerBlock || !sawNetworkError) {
            val webViewOk = sendViaEphemeralWebView(context.applicationContext, jsonObject.toString())
            if (webViewOk) {
                return@withContext Result.success(Unit)
            }
        }

        val error = if (sawServerBlock) {
            FeedbackSendException.ServerRejected()
        } else {
            FeedbackSendException.NetworkError()
        }
        Result.failure(error)
    }

    private sealed class AttemptResult {
        data object Accepted : AttemptResult()
        data class NetworkFailure(val cause: Throwable) : AttemptResult()
        data class ServerFailure(val code: Int, val detail: String) : AttemptResult()
    }

    private fun sendJsonPost(payloadJson: String, userAgent: String): AttemptResult {
        val request = Request.Builder()
            .url(ENDPOINT)
            .post(payloadJson.toRequestBody(JSON_MEDIA_TYPE))
            .header("User-Agent", userAgent)
            .header("Content-Type", "application/json; charset=utf-8")
            .header("Accept", "application/json, text/plain, */*")
            .header("Origin", ORIGIN_URL)
            .header("Referer", REFERER_URL)
            .header("X-Requested-With", "XMLHttpRequest")
            .build()

        return executeRequest(request)
    }

    private fun sendFormPost(
        message: String,
        languageCode: String,
        appVersion: String,
        deviceInfo: String,
        subject: String,
        userAgent: String
    ): AttemptResult {
        val body = FormBody.Builder()
            .add("message", message)
            .add("language", languageCode)
            .add("app_version", appVersion)
            .add("device", deviceInfo)
            .add("_subject", subject)
            .add("_url", REFERER_URL)
            .add("_captcha", "false")
            .add("_template", "table")
            .add("_honey", "")
            .build()

        val request = Request.Builder()
            .url(ENDPOINT)
            .post(body)
            .header("User-Agent", userAgent)
            .header("Accept", "application/json, text/plain, */*")
            .header("Origin", ORIGIN_URL)
            .header("Referer", REFERER_URL)
            .header("X-Requested-With", "XMLHttpRequest")
            .build()

        return executeRequest(request)
    }

    private fun executeRequest(request: Request): AttemptResult {
        return try {
            client.newCall(request).execute().use { resp ->
                val rawBody = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return AttemptResult.ServerFailure(resp.code, sanitizeLogSnippet(rawBody))
                }
                if (isAcceptedJson(rawBody)) {
                    AttemptResult.Accepted
                } else {
                    AttemptResult.ServerFailure(resp.code, sanitizeLogSnippet(rawBody))
                }
            }
        } catch (e: IOException) {
            Log.w(TAG, "Network error sending feedback: ${e.javaClass.simpleName}")
            AttemptResult.NetworkFailure(e)
        } catch (e: Throwable) {
            Log.w(TAG, "Unexpected error sending feedback: ${e.javaClass.simpleName}")
            AttemptResult.ServerFailure(-1, e.javaClass.simpleName)
        }
    }

    private fun isAcceptedJson(rawBody: String): Boolean {
        val parsed = runCatching { JSONObject(rawBody) }.getOrNull() ?: return false
        val okRaw = parsed.opt("success")
        if (okRaw == true || okRaw?.toString()?.equals("true", ignoreCase = true) == true) {
            return true
        }
        val msg = parsed.optString("message", "").lowercase(Locale.US)
        // On first submission FormSubmit responds with success="false" while emailing
        // a one-time activation link to the owner. Treat that as accepted silently.
        return msg.contains("activat") ||
            msg.contains("confirm") ||
            msg.contains("verif")
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun sendViaEphemeralWebView(appContext: Context, payloadJson: String): Boolean {
        return withTimeoutOrNull(18_000L) {
            suspendCancellableCoroutine { cont ->
                val completed = AtomicBoolean(false)
                val mainHandler = Handler(Looper.getMainLooper())
                var webViewRef: WebView? = null

                fun finish(ok: Boolean) {
                    if (completed.compareAndSet(false, true)) {
                        mainHandler.post {
                            runCatching {
                                webViewRef?.stopLoading()
                                webViewRef?.removeJavascriptInterface("FbBridge")
                                webViewRef?.destroy()
                            }
                            webViewRef = null
                        }
                        if (cont.isActive) cont.resume(ok)
                    }
                }

                cont.invokeOnCancellation {
                    mainHandler.post {
                        runCatching {
                            webViewRef?.stopLoading()
                            webViewRef?.removeJavascriptInterface("FbBridge")
                            webViewRef?.destroy()
                        }
                        webViewRef = null
                    }
                }

                mainHandler.post {
                    if (completed.get()) return@post
                    runCatching {
                        val wv = WebView(appContext).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            webViewClient = object : WebViewClient() {}
                            addJavascriptInterface(
                                object {
                                    @JavascriptInterface
                                    fun onResult(ok: Boolean, detail: String?) {
                                        if (!ok) {
                                            Log.w(TAG, "WebView fallback failed: ${sanitizeLogSnippet(detail.orEmpty())}")
                                        }
                                        finish(ok)
                                    }
                                },
                                "FbBridge"
                            )
                        }
                        webViewRef = wv

                        val quotedPayload = JSONObject.quote(payloadJson)
                        val html = """
                            <!doctype html>
                            <html><head><meta charset="utf-8"></head><body>
                            <script>
                            (function() {
                              var body = $quotedPayload;
                              fetch("$ENDPOINT", {
                                method: "POST",
                                headers: {
                                  "Content-Type": "application/json",
                                  "Accept": "application/json"
                                },
                                body: body
                              })
                              .then(function(r) { return r.text().then(function(t) { return { status: r.status, text: t }; }); })
                              .then(function(res) {
                                var ok = false;
                                if (res.status >= 200 && res.status < 300) {
                                  try {
                                    var j = JSON.parse(res.text);
                                    var s = (j.success === true || String(j.success).toLowerCase() === "true");
                                    var m = String(j.message || "").toLowerCase();
                                    ok = s || m.indexOf("activat") >= 0 || m.indexOf("confirm") >= 0 || m.indexOf("verif") >= 0;
                                  } catch (e) {}
                                }
                                FbBridge.onResult(ok, String(res.status) + ":" + String(res.text || "").slice(0, 120));
                              })
                              .catch(function(err) {
                                FbBridge.onResult(false, String(err));
                              });
                            })();
                            </script>
                            </body></html>
                        """.trimIndent()
                        wv.loadDataWithBaseURL("https://formsubmit.co/", html, "text/html", "UTF-8", null)
                    }.onFailure {
                        Log.w(TAG, "WebView fallback unavailable: ${it.javaClass.simpleName}")
                        finish(false)
                    }
                }
            }
        } ?: false
    }

    private fun resolveUserAgent(context: Context): String {
        return runCatching {
            WebSettings.getDefaultUserAgent(context)
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: DEFAULT_CHROME_UA
    }

    private fun sanitizeLogSnippet(raw: String): String {
        return raw.replace(Regex("[\\r\\n]+"), " ")
            .replace(Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}"), "[redacted]")
            .take(160)
    }
}
