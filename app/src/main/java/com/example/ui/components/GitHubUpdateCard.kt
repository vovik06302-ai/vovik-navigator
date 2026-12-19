package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.UpdateCheckState
import com.example.data.UpdateDownloadState
import com.example.ui.theme.CockpitOutline
import com.example.ui.theme.CockpitSurface
import com.example.ui.theme.CockpitSurfaceHigh
import com.example.ui.theme.OnRouteCyan
import com.example.ui.theme.RouteCyan
import com.example.ui.theme.TrafficFreeGreen
import com.example.ui.theme.TrafficHeavyRed
import java.util.Locale

@Composable
fun GitHubUpdateCard(
    isAutoUpdateConfigured: Boolean,
    configuredRepoSlug: String,
    updateState: UpdateCheckState,
    downloadState: UpdateDownloadState,
    onCheckUpdate: () -> Unit,
    onStartDownload: () -> Unit,
    onInstallUpdate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("github_update_card"),
        shape = RoundedCornerShape(20.dp),
        color = CockpitSurface,
        border = BorderStroke(1.dp, CockpitOutline.copy(alpha = 0.8f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(RouteCyan.copy(alpha = 0.16f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdateAlt,
                        contentDescription = null,
                        tint = RouteCyan,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Обновления приложения",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (isAutoUpdateConfigured) {
                            "v${BuildConfig.VERSION_NAME} · автопроверка ($configuredRepoSlug)"
                        } else {
                            "v${BuildConfig.VERSION_NAME} · автопроверка подключится при сборке в GitHub"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (isAutoUpdateConfigured) {
                Button(
                    onClick = onCheckUpdate,
                    enabled = updateState !is UpdateCheckState.Checking && downloadState !is UpdateDownloadState.Downloading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("check_github_update_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RouteCyan,
                        contentColor = OnRouteCyan,
                    ),
                ) {
                    if (updateState is UpdateCheckState.Checking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = OnRouteCyan,
                            strokeWidth = 2.dp,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Проверяем новую версию...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Проверить обновления", fontWeight = FontWeight.Bold)
                    }
                }
            }

            when (updateState) {
                is UpdateCheckState.Idle -> Unit
                is UpdateCheckState.Checking -> Unit
                is UpdateCheckState.UpToDate -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = TrafficFreeGreen.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, TrafficFreeGreen.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = TrafficFreeGreen, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Установлена актуальная версия v${updateState.currentVersion}.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TrafficFreeGreen,
                            )
                        }
                    }
                }
                is UpdateCheckState.UpdateAvailable -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = CockpitSurfaceHigh,
                        border = BorderStroke(1.dp, RouteCyan.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Доступна версия ${updateState.latestVersion}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = RouteCyan,
                                )
                                updateState.apkSizeBytes?.let { size ->
                                    Text(
                                        text = formatMb(size),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            Text(
                                text = updateState.releaseNotes,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                            )

                            UpdateDownloadControls(
                                update = updateState,
                                downloadState = downloadState,
                                onStartDownload = onStartDownload,
                                onInstallUpdate = onInstallUpdate,
                                onOpenBrowser = {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(updateState.releaseUrl))
                                    runCatching { context.startActivity(intent) }
                                },
                            )
                        }
                    }
                }
                is UpdateCheckState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = TrafficHeavyRed.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, TrafficHeavyRed.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = TrafficHeavyRed, modifier = Modifier.size(18.dp))
                            Text(
                                text = updateState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TrafficHeavyRed,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Floating automatic update alert banner shown on top of the app when a newer
 * release is detected on GitHub. Includes live download progress when started.
 */
@Composable
fun UpdateNotificationBanner(
    update: UpdateCheckState.UpdateAvailable,
    downloadState: UpdateDownloadState,
    onStartDownload: () -> Unit,
    onInstallUpdate: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("update_notification_banner"),
        shape = RoundedCornerShape(20.dp),
        color = CockpitSurface.copy(alpha = 0.97f),
        border = BorderStroke(1.5.dp, RouteCyan.copy(alpha = 0.85f)),
        shadowElevation = 10.dp,
        tonalElevation = 10.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 10.dp, end = 6.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(RouteCyan.copy(alpha = 0.18f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdateAlt,
                        contentDescription = null,
                        tint = RouteCyan,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Доступно обновление ${update.latestVersion}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = RouteCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = update.apkSizeBytes?.let { "Размер: ${formatMb(it)}" }
                            ?: "Новая версия готова к загрузке",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("dismiss_update_banner_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Скрыть уведомление",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Box(modifier = Modifier.padding(end = 8.dp)) {
                UpdateDownloadControls(
                    update = update,
                    downloadState = downloadState,
                    onStartDownload = onStartDownload,
                    onInstallUpdate = onInstallUpdate,
                    onOpenBrowser = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(update.releaseUrl))
                        runCatching { context.startActivity(intent) }
                    },
                )
            }
        }
    }
}

@Composable
private fun UpdateDownloadControls(
    update: UpdateCheckState.UpdateAvailable,
    downloadState: UpdateDownloadState,
    onStartDownload: () -> Unit,
    onInstallUpdate: () -> Unit,
    onOpenBrowser: () -> Unit,
) {
    val context = LocalContext.current
    when (downloadState) {
        is UpdateDownloadState.Idle -> {
            Button(
                onClick = {
                    if (!update.apkDownloadUrl.isNullOrBlank()) {
                        onStartDownload()
                    } else {
                        onOpenBrowser()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("download_update_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = TrafficFreeGreen,
                    contentColor = OnRouteCyan,
                ),
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (!update.apkDownloadUrl.isNullOrBlank()) {
                        "Скачать обновление"
                    } else {
                        "Открыть релиз"
                    },
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        is UpdateDownloadState.Downloading -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("update_download_progress_box"),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Загрузка ${downloadState.fileName}",
                        style = MaterialTheme.typography.labelLarge,
                        color = RouteCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    val pctText = if (downloadState.progress >= 0f) {
                        "${(downloadState.progress * 100).toInt()}%"
                    } else {
                        "..."
                    }
                    Text(
                        text = pctText,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = RouteCyan,
                    )
                }

                if (downloadState.progress >= 0f) {
                    LinearProgressIndicator(
                        progress = { downloadState.progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .testTag("update_download_progress_bar"),
                        color = RouteCyan,
                        trackColor = CockpitOutline.copy(alpha = 0.45f),
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .testTag("update_download_progress_bar"),
                        color = RouteCyan,
                        trackColor = CockpitOutline.copy(alpha = 0.45f),
                    )
                }

                val sizeText = if (downloadState.totalBytes > 0L) {
                    "${formatMb(downloadState.downloadedBytes)} / ${formatMb(downloadState.totalBytes)}"
                } else {
                    formatMb(downloadState.downloadedBytes)
                }
                Text(
                    text = sizeText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        is UpdateDownloadState.Completed -> {
            val canInstall = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.packageManager.canRequestPackageInstalls()
            } else {
                true
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = TrafficFreeGreen.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, TrafficFreeGreen.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = TrafficFreeGreen, modifier = Modifier.size(18.dp))
                        Text(
                            text = if (canInstall) {
                                "Готово к установке: ${downloadState.fileName}"
                            } else {
                                "Скачано. Разрешите установку из этого источника."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = TrafficFreeGreen,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onInstallUpdate,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("install_update_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TrafficFreeGreen,
                            contentColor = OnRouteCyan,
                        ),
                    ) {
                        Icon(Icons.Rounded.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (canInstall) "Установить" else "Разрешить и установить",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenBrowser,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("open_github_release_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, CockpitOutline),
                    ) {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = "Открыть релиз", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        is UpdateDownloadState.Failed -> {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = downloadState.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TrafficHeavyRed,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onOpenBrowser,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("open_github_release_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RouteCyan,
                            contentColor = OnRouteCyan,
                        ),
                    ) {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Скачать в браузере", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    if (!update.apkDownloadUrl.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = onStartDownload,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("retry_download_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, CockpitOutline),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Повторить", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

private fun formatMb(bytes: Long): String {
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return String.format(Locale("ru", "RU"), "%.1f МБ", mb)
}
