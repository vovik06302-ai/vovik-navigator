package com.example.data

import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private const val TAG = "GitHubUpdateRepo"

/**
 * Checks the latest GitHub Release using the public GitHub REST API.
 * Compliant with Google Play Creator Program rules: does NOT request
 * REQUEST_INSTALL_PACKAGES or perform silent/in-app APK installation —
 * the UI opens the official release page in the user's browser via ACTION_VIEW.
 */
class GitHubUpdateRepository {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    fun normalizeRepoSlug(raw: String): String? {
        val trimmed = raw.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removePrefix("github.com/")
            .removeSuffix("/")
            .removeSuffix(".git")
        val parts = trimmed.split("/").filter { it.isNotBlank() }
        if (parts.size != 2) return null
        val owner = parts[0]
        val repo = parts[1]
        val validPart = Regex("^[A-Za-z0-9._-]+$")
        if (!validPart.matches(owner) || !validPart.matches(repo)) return null
        return "$owner/$repo"
    }

    suspend fun checkLatestRelease(rawRepo: String): UpdateCheckState = withContext(Dispatchers.IO) {
        val slug = normalizeRepoSlug(rawRepo)
            ?: return@withContext UpdateCheckState.Error(
                "Укажите репозиторий в формате владелец/репозиторий (например: user/put-ar)."
            )

        val currentVersion = BuildConfig.VERSION_NAME
        val url = "https://api.github.com/repos/$slug/releases/latest"
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "PutARNavigator/$currentVersion")
            .build()

        try {
            httpClient.newCall(request).execute().use { response ->
                when (response.code) {
                    404 -> return@withContext UpdateCheckState.Error(
                        "Релиз в «$slug» не найден. Опубликуйте Release с тегом (например v1.1) на GitHub."
                    )
                    403 -> return@withContext UpdateCheckState.Error(
                        "Превышен лимит запросов GitHub API или репозиторий закрыт."
                    )
                }
                if (!response.isSuccessful) {
                    return@withContext UpdateCheckState.Error(
                        "Ошибка GitHub API (код ${response.code})."
                    )
                }

                val body = response.body?.string().orEmpty()
                val json = JSONObject(body)
                val tagName = json.optString("tag_name").ifBlank { json.optString("name") }
                val htmlUrl = json.optString("html_url")
                    .ifBlank { "https://github.com/$slug/releases/latest" }
                val notes = json.optString("body").trim().ifBlank { "Новая сборка приложения доступна на GitHub." }
                val publishedAt = json.optString("published_at").take(10)

                if (tagName.isBlank()) {
                    return@withContext UpdateCheckState.Error("Не удалось определить версию релиза.")
                }

                return@withContext if (isVersionNewer(tagName, currentVersion)) {
                    UpdateCheckState.UpdateAvailable(
                        currentVersion = currentVersion,
                        latestVersion = tagName,
                        releaseNotes = notes,
                        releaseUrl = htmlUrl,
                        publishedAt = publishedAt,
                    )
                } else {
                    UpdateCheckState.UpToDate(currentVersion = currentVersion)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "GitHub update check failed", e)
            UpdateCheckState.Error(e.localizedMessage ?: "Не удалось подключиться к GitHub.")
        }
    }

    private fun isVersionNewer(remoteTag: String, localVersion: String): Boolean {
        val remoteParts = parseNumericParts(remoteTag)
        val localParts = parseNumericParts(localVersion)
        val maxLen = maxOf(remoteParts.size, localParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = localParts.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }

    private fun parseNumericParts(version: String): List<Int> {
        val cleaned = version.trim().removePrefix("v").removePrefix("V")
        return cleaned.split(".", "-", "_")
            .mapNotNull { it.takeWhile(Char::isDigit).toIntOrNull() }
    }
}
