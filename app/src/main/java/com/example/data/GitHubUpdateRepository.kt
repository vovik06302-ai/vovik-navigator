package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

private const val TAG = "GitHubUpdateRepo"

/**
 * Automatically checks the latest GitHub Release for the repository baked into
 * [BuildConfig.GITHUB_REPO_SLUG] at build time (no manual repository entry).
 *
 * Streams APK releases directly via OkHttp into app-internal cache (zero storage
 * permissions) with smooth byte-by-byte progress updates and launches the Android
 * package installer via FileProvider upon user confirmation.
 *
 * Note: Uses REQUEST_INSTALL_PACKAGES per explicit user request.
 */
class GitHubUpdateRepository {
    private val apiClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val downloadClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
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
            apiClient.newCall(request).execute().use { response ->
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
     * Downloads the release APK straight into cacheDir/updates/ with smooth byte-by-byte
     * progress updates for the in-app progress bar (zero storage permissions).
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

        val fileName = sanitizeFileName(update.apkFileName.orEmpty(), update.latestVersion)
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        // Clean previous APKs to save space
        updatesDir.listFiles()?.forEach { runCatching { it.delete() } }

        val tempFile = File(updatesDir, "$fileName.tmp")
        val targetFile = File(updatesDir, fileName)

        val expectedSize = update.apkSizeBytes ?: -1L
        emit(
            UpdateDownloadState.Downloading(
                progress = if (expectedSize > 0L) 0f else -1f,
                downloadedBytes = 0L,
                totalBytes = expectedSize,
                fileName = fileName,
                downloadId = 0L,
            )
        )

        val request = Request.Builder()
            .url(apkUrl)
            .header("User-Agent", "PutARNavigator/${BuildConfig.VERSION_NAME}")
            .build()

        try {
            downloadClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    emit(
                        UpdateDownloadState.Failed(
                            message = "Ошибка загрузки файла (код ${response.code}).",
                            releaseUrl = update.releaseUrl,
                        )
                    )
                    return@flow
                }

                val body = response.body
                if (body == null) {
                    emit(
                        UpdateDownloadState.Failed(
                            message = "Сервер вернул пустой ответ.",
                            releaseUrl = update.releaseUrl,
                        )
                    )
                    return@flow
                }

                val contentLength = body.contentLength()
                val totalBytes = when {
                    contentLength > 0L -> contentLength
                    expectedSize > 0L -> expectedSize
                    else -> -1L
                }

                val buffer = ByteArray(16 * 1024)
                var downloadedBytes = 0L
                var lastEmitAtMs = 0L

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloadedBytes += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmitAtMs >= 120L) {
                                lastEmitAtMs = now
                                val progress = if (totalBytes > 0L) {
                                    (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    -1f
                                }
                                emit(
                                    UpdateDownloadState.Downloading(
                                        progress = progress,
                                        downloadedBytes = downloadedBytes,
                                        totalBytes = totalBytes,
                                        fileName = fileName,
                                        downloadId = 0L,
                                    )
                                )
                            }
                        }
                        output.flush()
                    }
                }

                if (targetFile.exists()) targetFile.delete()
                if (!tempFile.renameTo(targetFile)) {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                }

                emit(
                    UpdateDownloadState.Completed(
                        fileName = fileName,
                        apkFilePath = targetFile.absolutePath,
                        releaseUrl = update.releaseUrl,
                    )
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "APK direct download failed", e)
            runCatching { tempFile.delete() }
            emit(
                UpdateDownloadState.Failed(
                    message = e.localizedMessage ?: "Не удалось загрузить обновление.",
                    releaseUrl = update.releaseUrl,
                )
            )
        }
    }.flowOn(Dispatchers.IO)

    fun canRequestPackageInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallUnknownSourcesSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }
    }

    /**
     * Launches the Android system package installer for the downloaded APK via FileProvider.
     * Returns false if install-unknown-apps permission hasn't been granted yet.
     */
    fun launchApkInstaller(context: Context, apkFilePath: String): Boolean {
        val file = File(apkFilePath)
        if (!file.exists()) return false
        if (!canRequestPackageInstalls(context)) {
            openInstallUnknownSourcesSettings(context)
            return false
        }
        return try {
            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch APK installer", e)
            false
        }
    }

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
