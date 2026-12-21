package com.example.data.updater

import com.example.data.model.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URL

sealed interface UpdateCheckResult {
    data object Idle : UpdateCheckResult
    data object Checking : UpdateCheckResult
    data object NoSourceConfigured : UpdateCheckResult
    data class UpToDate(
        val currentVersionName: String,
        val currentVersionCode: Int
    ) : UpdateCheckResult
    data class UpdateAvailable(
        val latestVersionName: String,
        val latestVersionCode: Int?,
        val downloadUrl: String,
        val changelog: String
    ) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

/**
 * Checks a real remote update source (GitHub Releases API or custom update.json manifest)
 * and compares versions against the currently installed BuildConfig version.
 * Never fakes "up to date" when no source is configured or the request fails.
 */
class AppUpdateChecker(private val httpClient: OkHttpClient) {

    suspend fun check(
        rawFeedUrl: String,
        currentVersionName: String,
        currentVersionCode: Int
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val trimmed = rawFeedUrl.trim()
        if (trimmed.isEmpty()) {
            return@withContext UpdateCheckResult.NoSourceConfigured
        }

        val normalizedInput = FormatUtils.normalizeUserUrl(trimmed)
            ?: return@withContext UpdateCheckResult.Error("HTTP/HTTPS URL invalid")
        val targetUrl = rewriteGitHubUrlToApi(normalizedInput)

        try {
            val request = Request.Builder()
                .url(targetUrl)
                .header("Accept", "application/vnd.github+json, application/json")
                .header("User-Agent", "021dowanloder/$currentVersionName")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val errMsg = if (response.code == 404 && targetUrl.contains("api.github.com/repos/")) {
                        "هنوز هیچ Release منتشر نشده است (404)"
                    } else {
                        "HTTP ${response.code}"
                    }
                    return@withContext UpdateCheckResult.Error(errMsg)
                }
                val body = readBoundedBody(response, maxBytes = 512 * 1024)
                    ?: return@withContext UpdateCheckResult.Error("Empty response")

                val json = JSONObject(body)
                if (json.has("tag_name")) {
                    parseGitHubRelease(json, targetUrl, currentVersionName, currentVersionCode)
                } else {
                    parseCustomManifest(json, currentVersionName, currentVersionCode)
                }
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.localizedMessage ?: "Network error")
        }
    }

    private fun parseGitHubRelease(
        json: JSONObject,
        fallbackUrl: String,
        currentVersionName: String,
        currentVersionCode: Int
    ): UpdateCheckResult {
        val rawTag = json.optString("tag_name").trim()
        val remoteVersion = rawTag.removePrefix("v").removePrefix("V").trim()
        if (remoteVersion.isEmpty()) {
            return UpdateCheckResult.Error("Missing tag_name")
        }

        val changelog = json.optString("body").trim()
        var apkUrl: String? = null
        val assets = json.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name")
                val contentType = asset.optString("content_type")
                val dl = asset.optString("browser_download_url")
                if (isSafeHttpUrl(dl) && (
                        name.endsWith(".apk", ignoreCase = true) ||
                            contentType.contains("android.package-archive", ignoreCase = true)
                        )
                ) {
                    apkUrl = dl
                    break
                }
            }
        }

        val htmlUrl = json.optString("html_url").trim()
        val finalUrl = when {
            apkUrl != null -> apkUrl
            isSafeHttpUrl(htmlUrl) -> htmlUrl
            else -> fallbackUrl
        }

        return if (compareVersions(remoteVersion, currentVersionName) > 0) {
            UpdateCheckResult.UpdateAvailable(
                latestVersionName = remoteVersion,
                latestVersionCode = null,
                downloadUrl = finalUrl,
                changelog = changelog
            )
        } else {
            UpdateCheckResult.UpToDate(currentVersionName, currentVersionCode)
        }
    }

    private fun parseCustomManifest(
        json: JSONObject,
        currentVersionName: String,
        currentVersionCode: Int
    ): UpdateCheckResult {
        val remoteCode = json.optInt("versionCode", -1).takeIf { it > 0 }
        val remoteName = json.optString("versionName")
            .trim()
            .removePrefix("v")
            .removePrefix("V")
            .ifBlank { remoteCode?.toString().orEmpty() }

        val downloadUrl = listOf("apkUrl", "downloadUrl", "url")
            .map { json.optString(it).trim() }
            .firstOrNull { isSafeHttpUrl(it) }
            .orEmpty()

        val changelog = json.optString("changelog").trim()
            .ifBlank { json.optString("notes").trim() }

        if (remoteCode == null && remoteName.isBlank()) {
            return UpdateCheckResult.Error("Missing versionCode / versionName")
        }

        val isNewer = when {
            remoteCode != null && remoteCode > currentVersionCode -> true
            remoteCode != null && remoteCode < currentVersionCode -> false
            remoteName.isNotBlank() -> compareVersions(remoteName, currentVersionName) > 0
            else -> false
        }

        return if (isNewer) {
            if (downloadUrl.isBlank()) {
                UpdateCheckResult.Error("Update found ($remoteName) without valid apkUrl")
            } else {
                UpdateCheckResult.UpdateAvailable(
                    latestVersionName = remoteName.ifBlank { remoteCode.toString() },
                    latestVersionCode = remoteCode,
                    downloadUrl = downloadUrl,
                    changelog = changelog
                )
            }
        } else {
            UpdateCheckResult.UpToDate(currentVersionName, currentVersionCode)
        }
    }

    private fun rewriteGitHubUrlToApi(url: String): String {
        return runCatching {
            val parsed = URL(url)
            if (!parsed.host.equals("github.com", ignoreCase = true) &&
                !parsed.host.equals("www.github.com", ignoreCase = true)
            ) {
                return@runCatching url
            }
            val segments = parsed.path.trim('/').split('/').filter { it.isNotBlank() }
            if (segments.size < 2) return@runCatching url
            val owner = segments[0]
            val repo = segments[1].removeSuffix(".git")
            val isRepoOrReleases = segments.size == 2 ||
                (segments.size >= 3 && segments[2].equals("releases", ignoreCase = true))
            if (isRepoOrReleases) {
                "https://api.github.com/repos/$owner/$repo/releases/latest"
            } else {
                url
            }
        }.getOrDefault(url)
    }

    private fun isSafeHttpUrl(url: String): Boolean {
        return url.startsWith("https://", ignoreCase = true) ||
            url.startsWith("http://", ignoreCase = true)
    }

    private fun readBoundedBody(response: okhttp3.Response, maxBytes: Int): String? {
        val stream = response.body?.byteStream() ?: return null
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        stream.use {
            while (true) {
                val read = it.read(buf)
                if (read == -1) break
                total += read
                if (total > maxBytes) break
                out.write(buf, 0, read)
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    internal fun compareVersions(remote: String, local: String): Int {
        val rParts = extractNumericParts(remote)
        val lParts = extractNumericParts(local)
        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val l = lParts.getOrElse(i) { 0 }
            if (r != l) return r.compareTo(l)
        }
        return 0
    }

    private fun extractNumericParts(version: String): List<Int> {
        val matches = Regex("\\d+").findAll(version).mapNotNull { it.value.toIntOrNull() }.toList()
        return matches.ifEmpty { listOf(0) }
    }
}
