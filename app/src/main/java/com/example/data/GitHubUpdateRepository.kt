package com.example.data

import android.app.DownloadManager
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private const val TAG = "GitHubUpdateRepo"

/**
 * Automatically checks the latest GitHub Release for the repository baked into
 * [BuildConfig.GITHUB_REPO_SLUG] at build time (no manual repository entry).
 *
 * Uses Android's system DownloadManager (zero storage permissions on Android 10+)
 * to download release assets with a live progress bar, without declaring
 * REQUEST_INSTALL_PACKAGES or performing silent in-app package installation.
 */
class GitHubUpdateRepository {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    val configuredRepoSlug: String
        get() = normalizeRepoSlug(BuildConfig.GITHUB_REPO_SLUG).orEmpty()

    val isAutoCheckConfigured: Boolean
        get() = configuredRepoSlug.isNotBlank()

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

    suspend fun checkLatestRelease(): UpdateCheckState = withContext(Dispatchers.IO) {
        val slug = configuredRepoSlug
        if (slug.isBlank()) {
            return@withContext UpdateCheckState.Idle
        }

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
                    404 -> return@withContext UpdateCheckState.UpToDate(currentVersion = currentVersion)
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
                val notes = json.optString("body").trim()
                    .ifBlank { "Доступна новая сборка приложения." }
                val publishedAt = json.optString("published_at").take(10)

                if (tagName.isBlank()) {
                    return@withContext UpdateCheckState.Error("Не удалось определить версию релиза.")
                }

                var apkUrl: String? = null
                var apkName: String? = null
                var apkSize: Long? = null
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name")
                        val dlUrl = asset.optString("browser_download_url")
                        if (name.endsWith(".apk", ignoreCase = true) && dlUrl.startsWith("https://")) {
                            apkUrl = dlUrl
                            apkName = sanitizeFileName(name, tagName)
                            apkSize = asset.optLong("size").takeIf { it > 0L }
                            break
                        }
                    }
                }

                return@withContext if (isVersionNewer(tagName, currentVersion)) {
                    UpdateCheckState.UpdateAvailable(
                        currentVersion = currentVersion,
                        latestVersion = tagName,
                        releaseNotes = notes,
                        releaseUrl = htmlUrl,
                        publishedAt = publishedAt,
                        apkDownloadUrl = apkUrl,
                        apkFileName = apkName,
                        apkSizeBytes = apkSize,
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

    /**
     * Downloads the release APK using Android's system DownloadManager into the public
     * Downloads directory (requires zero storage permissions on Android 10+) and emits
     * live progress updates for the in-app progress bar.
     */
    fun downloadApkWithProgress(
        context: Context,
        update: UpdateCheckState.UpdateAvailable,
    ): Flow<UpdateDownloadState> = flow {
        val apkUrl = update.apkDownloadUrl
        if (apkUrl.isNullOrBlank() || !apkUrl.startsWith("https://")) {
            emit(
                UpdateDownloadState.Failed(
                    message = "Прямой APK-файл не найден в релизе. Откройте страницу загрузки.",
                    releaseUrl = update.releaseUrl,
                )
            )
            return@flow
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            emit(
                UpdateDownloadState.Failed(
                    message = "На этой версии Android скачайте релиз через браузер.",
                    releaseUrl = update.releaseUrl,
                )
            )
            return@flow
        }

        val fileName = sanitizeFileName(update.apkFileName.orEmpty(), update.latestVersion)
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
        if (dm == null) {
            emit(
                UpdateDownloadState.Failed(
                    message = "Системный менеджер загрузок недоступен.",
                    releaseUrl = update.releaseUrl,
                )
            )
            return@flow
        }

        val downloadId = try {
            val request = DownloadManager.Request(Uri.parse(apkUrl))
                .setTitle("Путь AR ${update.latestVersion}")
                .setDescription("Загрузка обновления")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setMimeType("application/vnd.android.package-archive")
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(true)
            dm.enqueue(request)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to enqueue APK download", e)
            emit(
                UpdateDownloadState.Failed(
                    message = e.localizedMessage ?: "Не удалось запустить загрузку.",
                    releaseUrl = update.releaseUrl,
                )
            )
            return@flow
        }

        val expectedSize = update.apkSizeBytes ?: -1L
        emit(
            UpdateDownloadState.Downloading(
                progress = if (expectedSize > 0L) 0f else -1f,
                downloadedBytes = 0L,
                totalBytes = expectedSize,
                fileName = fileName,
                downloadId = downloadId,
            )
        )

        var keepPolling = true
        while (keepPolling) {
            delay(250L)
            var cursor: Cursor? = null
            try {
                cursor = dm.query(DownloadManager.Query().setFilterById(downloadId))
                if (cursor == null || !cursor.moveToFirst()) {
                    emit(
                        UpdateDownloadState.Failed(
                            message = "Загрузка была отменена.",
                            releaseUrl = update.releaseUrl,
                        )
                    )
                    keepPolling = false
                    continue
                }
                val statusIdx = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                val downloadedIdx = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                val totalIdx = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)

                val status = if (statusIdx >= 0) cursor.getInt(statusIdx) else DownloadManager.STATUS_RUNNING
                val downloaded = if (downloadedIdx >= 0) cursor.getLong(downloadedIdx).coerceAtLeast(0L) else 0L
                val total = if (totalIdx >= 0) cursor.getLong(totalIdx) else -1L
                val resolvedTotal = if (total > 0L) total else expectedSize

                when (status) {
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        emit(UpdateDownloadState.Completed(fileName = fileName, releaseUrl = update.releaseUrl))
                        keepPolling = false
                    }
                    DownloadManager.STATUS_FAILED -> {
                        emit(
                            UpdateDownloadState.Failed(
                                message = "Не удалось скачать файл. Попробуйте через браузер.",
                                releaseUrl = update.releaseUrl,
                            )
                        )
                        keepPolling = false
                    }
                    else -> {
                        val progress = if (resolvedTotal > 0L) {
                            (downloaded.toFloat() / resolvedTotal.toFloat()).coerceIn(0f, 1f)
                        } else {
                            -1f
                        }
                        emit(
                            UpdateDownloadState.Downloading(
                                progress = progress,
                                downloadedBytes = downloaded,
                                totalBytes = resolvedTotal,
                                fileName = fileName,
                                downloadId = downloadId,
                            )
                        )
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error polling DownloadManager", e)
                emit(
                    UpdateDownloadState.Failed(
                        message = "Ошибка отслеживания загрузки.",
                        releaseUrl = update.releaseUrl,
                    )
                )
                keepPolling = false
            } finally {
                cursor?.close()
            }
        }
    }.flowOn(Dispatchers.IO)

    private fun sanitizeFileName(rawName: String, tag: String): String {
        val cleanTag = tag.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "latest" }
        val base = rawName.ifBlank { "put-ar-$cleanTag.apk" }
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
        return if (base.endsWith(".apk", ignoreCase = true)) base else "$base.apk"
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
