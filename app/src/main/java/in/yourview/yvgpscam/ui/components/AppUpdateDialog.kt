package `in`.yourview.yvgpscam.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import `in`.yourview.yvgpscam.R
import `in`.yourview.yvgpscam.ui.theme.JetBrainsMonoFontFamily
import `in`.yourview.yvgpscam.ui.theme.ObsidianBg
import `in`.yourview.yvgpscam.ui.theme.ShutterGold
import `in`.yourview.yvgpscam.ui.theme.TelemetryEmerald
import `in`.yourview.yvgpscam.util.AppUpdateInfoState

@Composable
fun AppUpdateDialog(
    updateState: AppUpdateInfoState,
    onUpdateNow: () -> Unit,
    onRestartToInstall: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = {
            if (!updateState.isImmediateRequired && !updateState.isDownloaded) {
                onDismiss()
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = !updateState.isImmediateRequired && !updateState.isDownloaded,
            dismissOnClickOutside = !updateState.isImmediateRequired && !updateState.isDownloaded
        ),
        modifier = Modifier.testTag("update_popup_dialog"),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_brand_yv_logo),
                    contentDescription = "YVGPSCAM Logo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(Color.White)
                        .border(1.5.dp, ShutterGold, RoundedCornerShape(11.dp))
                        .padding(2.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Surface(
                        color = when {
                            updateState.isDownloaded -> TelemetryEmerald.copy(alpha = 0.20f)
                            updateState.isImmediateRequired -> MaterialTheme.colorScheme.error.copy(alpha = 0.16f)
                            else -> ShutterGold.copy(alpha = 0.20f)
                        },
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = when {
                                updateState.isDownloaded -> "READY TO INSTALL"
                                updateState.isImmediateRequired -> "UPDATE REQUIRED"
                                else -> "NEW UPDATE AVAILABLE"
                            },
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                updateState.isDownloaded -> TelemetryEmerald
                                updateState.isImmediateRequired -> MaterialTheme.colorScheme.error
                                else -> ShutterGold
                            },
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = when {
                            updateState.isDownloaded -> "Restart YVGPSCAM"
                            updateState.isImmediateRequired -> "Update Required"
                            else -> "Update YVGPSCAM"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                            Text(
                                text = "Current",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "v${updateState.currentVersionName} (B${updateState.currentVersionCode})",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.5.sp
                            )
                        }
                    }

                    Surface(
                        color = TelemetryEmerald.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, TelemetryEmerald.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                            Text(
                                text = "New Version",
                                fontSize = 10.sp,
                                color = TelemetryEmerald
                            )
                            Text(
                                text = if (updateState.availableVersionCode > 0 && !updateState.availableVersionLabel.contains("Build")) {
                                    "${updateState.availableVersionLabel} (B${updateState.availableVersionCode})"
                                } else {
                                    updateState.availableVersionLabel
                                },
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.5.sp,
                                color = TelemetryEmerald
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                        .padding(10.dp)
                ) {
                    Text(
                        text = if (updateState.isDownloaded) {
                            "The latest version of YVGPSCAM has finished downloading. Tap Restart & Install to finish updating and reopen the app."
                        } else {
                            updateState.releaseNotes
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (updateState.isDownloading) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val pct = updateState.downloadProgressPercent
                        if (pct != null) {
                            LinearProgressIndicator(
                                progress = { (pct / 100f).coerceIn(0f, 1f) },
                                color = ShutterGold,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = updateState.statusDetail ?: "Downloading update... $pct%",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = ShutterGold
                            )
                        } else {
                            LinearProgressIndicator(
                                color = ShutterGold,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = updateState.statusDetail ?: "Downloading update...",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = ShutterGold
                            )
                        }
                    }
                } else if (!updateState.statusDetail.isNullOrBlank()) {
                    Text(
                        text = updateState.statusDetail,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = if (updateState.isImmediateRequired) MaterialTheme.colorScheme.error else TelemetryEmerald
                    )
                }

                if (updateState.isImmediateRequired && !updateState.isDownloaded) {
                    Text(
                        text = "Tip: Enable Auto-update in Google Play for automatic background updates.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            if (updateState.isDownloaded) {
                Button(
                    onClick = onRestartToInstall,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TelemetryEmerald,
                        contentColor = ObsidianBg
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("update_popup_restart_button")
                ) {
                    Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.update_restart_install), fontWeight = FontWeight.Bold)
                }
            } else {
                Button(
                    enabled = !updateState.isDownloading,
                    onClick = onUpdateNow,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ShutterGold,
                        contentColor = Color(0xFF141619)
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("update_popup_update_button")
                ) {
                    Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.update_now), fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            if (!updateState.isImmediateRequired && !updateState.isDownloaded) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("update_popup_later_button")
                ) {
                    Text(stringResource(R.string.update_later))
                }
            }
        }
    )
}
