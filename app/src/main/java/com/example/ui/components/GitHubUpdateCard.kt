package com.example.ui.components

import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.UpdateCheckState
import com.example.ui.theme.CockpitOutline
import com.example.ui.theme.CockpitSurface
import com.example.ui.theme.CockpitSurfaceHigh
import com.example.ui.theme.OnRouteCyan
import com.example.ui.theme.RouteCyan
import com.example.ui.theme.TrafficFreeGreen
import com.example.ui.theme.TrafficHeavyRed

@Composable
fun GitHubUpdateCard(
    savedRepoSlug: String,
    updateState: UpdateCheckState,
    onCheckUpdate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var repoInput by remember { mutableStateOf(savedRepoSlug) }

    LaunchedEffect(savedRepoSlug) {
        if (repoInput.isBlank() && savedRepoSlug.isNotBlank()) {
            repoInput = savedRepoSlug
        }
    }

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
                        text = "Обновление с GitHub",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Текущая версия: v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            OutlinedTextField(
                value = repoInput,
                onValueChange = { repoInput = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("github_repo_input"),
                label = { Text("Репозиторий GitHub (владелец/имя)") },
                placeholder = { Text("username/put-ar") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
            )

            Button(
                onClick = { onCheckUpdate(repoInput) },
                enabled = updateState !is UpdateCheckState.Checking,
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
                    Text("Проверяем релизы...", fontWeight = FontWeight.Bold)
                } else {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdateAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Обновить с GitHub", fontWeight = FontWeight.Bold)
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
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Доступна версия ${updateState.latestVersion}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = RouteCyan,
                            )
                            Text(
                                text = updateState.releaseNotes,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Button(
                                onClick = {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(updateState.releaseUrl))
                                    runCatching { context.startActivity(intent) }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("open_github_release_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = TrafficFreeGreen,
                                    contentColor = OnRouteCyan,
                                ),
                            ) {
                                Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Скачать релиз в браузере", fontWeight = FontWeight.Bold)
                            }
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
