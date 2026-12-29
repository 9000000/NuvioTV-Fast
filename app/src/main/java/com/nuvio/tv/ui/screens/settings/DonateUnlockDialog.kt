@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.settings

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.R
import com.nuvio.tv.core.donate.DonateEntitlementState
import com.nuvio.tv.core.qr.QrCodeGenerator
import com.nuvio.tv.domain.model.AppIconOption
import com.nuvio.tv.ui.components.NuvioDialog
import com.nuvio.tv.ui.screens.detail.requestFocusAfterFrames
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.util.Locale

private enum class DonateQrMode {
    VIETQR,
    TELEGRAM_BOT
}

private const val POLL_INTERVAL_MS = 4_000L
private const val MAX_AUTO_POLLS = 75
private const val VIETQR_CRIMSON_COLOR = 0xFF9E0B0F.toInt()

@Composable
internal fun DonateUnlockDialog(
    targetOption: AppIconOption,
    donateState: DonateEntitlementState,
    onCheckNow: () -> Unit,
    onApplyUnlocked: () -> Unit,
    onDebugToggleUnlock: ((Boolean) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val primaryFocusRequester = remember { FocusRequester() }
    var qrMode by remember { mutableStateOf(DonateQrMode.VIETQR) }

    LaunchedEffect(Unit) {
        primaryFocusRequester.requestFocusAfterFrames()
    }

    // Auto-poll bot-active every 4 seconds while locked and dialog is visible.
    LaunchedEffect(donateState.isUnlocked, donateState.isConfigured) {
        if (donateState.isUnlocked || !donateState.isConfigured) return@LaunchedEffect
        repeat(MAX_AUTO_POLLS) {
            delay(POLL_INTERVAL_MS)
            onCheckNow()
        }
    }

    val vietQrBitmap: Bitmap? = remember(donateState.vietQrPayload) {
        val payload = donateState.vietQrPayload.takeIf { it.isNotBlank() } ?: return@remember null
        runCatching {
            QrCodeGenerator.generate(
                content = payload,
                size = 440,
                margin = 2,
                foregroundColor = VIETQR_CRIMSON_COLOR
            )
        }.getOrNull()
    }

    val telegramQrBitmap: Bitmap? = remember(donateState.telegramBotUrl) {
        val url = donateState.telegramBotUrl?.takeIf { it.isNotBlank() } ?: return@remember null
        runCatching { QrCodeGenerator.generate(url, size = 440, margin = 2) }.getOrNull()
    }

    val formattedMinAmount = remember(donateState.minAmountVnd) {
        "${NumberFormat.getNumberInstance(Locale.US).format(donateState.minAmountVnd)}đ"
    }

    NuvioDialog(
        onDismiss = onDismiss,
        title = if (donateState.isUnlocked) {
            stringResource(R.string.donate_unlock_success_title)
        } else {
            stringResource(R.string.donate_unlock_title)
        },
        subtitle = if (donateState.isUnlocked) {
            stringResource(R.string.donate_unlock_success_subtitle, targetOption.localizedName())
        } else {
            stringResource(R.string.donate_unlock_subtitle, formattedMinAmount)
        },
        width = 780.dp,
        suppressFirstKeyUp = false,
        usePlatformDefaultWidth = false,
        contentPadding = 22.dp,
        contentSpacing = 14.dp
    ) {
        if (donateState.isUnlocked) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF172617))
                    .border(1.dp, Color(0xFF4ADE80), RoundedCornerShape(14.dp))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = Color(0xFF4ADE80),
                    modifier = Modifier.size(48.dp)
                )
                Text(
                    text = stringResource(R.string.donate_unlock_active_device, donateState.formattedDeviceCode),
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.donate_unlock_offline_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFD1FAE5),
                    textAlign = TextAlign.Center
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.colors(
                        containerColor = NuvioTheme.colors.BackgroundCard,
                        contentColor = NuvioTheme.colors.TextPrimary
                    )
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = onApplyUnlocked,
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(primaryFocusRequester),
                    colors = ButtonDefaults.colors(
                        containerColor = Color(0xFFD99B26),
                        contentColor = Color.Black
                    )
                ) {
                    Text(stringResource(R.string.donate_unlock_apply_now), fontWeight = FontWeight.Bold)
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.Top
            ) {
                // Left column: QR Code + mode switcher
                Column(
                    modifier = Modifier.width(248.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(236.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White)
                            .padding(8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            qrMode == DonateQrMode.VIETQR && vietQrBitmap != null -> {
                                Image(
                                    bitmap = vietQrBitmap.asImageBitmap(),
                                    contentDescription = stringResource(R.string.donate_qr_tab_vietqr),
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Fit
                                )
                            }
                            telegramQrBitmap != null -> {
                                Image(
                                    bitmap = telegramQrBitmap.asImageBitmap(),
                                    contentDescription = stringResource(R.string.donate_qr_tab_telegram),
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Fit
                                )
                            }
                            else -> {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = null,
                                        tint = Color(0xFFB45309),
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.donate_qr_loading),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF1F2937),
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }

                    if (vietQrBitmap != null && telegramQrBitmap != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Button(
                                onClick = { qrMode = DonateQrMode.VIETQR },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.colors(
                                    containerColor = if (qrMode == DonateQrMode.VIETQR) {
                                        Color(0xFFD99B26)
                                    } else {
                                        NuvioTheme.colors.BackgroundCard
                                    },
                                    contentColor = if (qrMode == DonateQrMode.VIETQR) {
                                        Color.Black
                                    } else {
                                        NuvioTheme.colors.TextPrimary
                                    }
                                )
                            ) {
                                Text(stringResource(R.string.donate_qr_tab_vietqr), maxLines = 1, fontSize = 11.sp)
                            }
                            Button(
                                onClick = { qrMode = DonateQrMode.TELEGRAM_BOT },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.colors(
                                    containerColor = if (qrMode == DonateQrMode.TELEGRAM_BOT) {
                                        Color(0xFF2AABEE)
                                    } else {
                                        NuvioTheme.colors.BackgroundCard
                                    },
                                    contentColor = if (qrMode == DonateQrMode.TELEGRAM_BOT) {
                                        Color.Black
                                    } else {
                                        NuvioTheme.colors.TextPrimary
                                    }
                                )
                            ) {
                                Text(stringResource(R.string.donate_qr_tab_telegram), maxLines = 1, fontSize = 11.sp)
                            }
                        }
                    }
                }

                // Right column: Device ID, Transfer Memo & Live Auto-Activation Status
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF1F180B))
                            .border(1.dp, Color(0xFFD99B26), RoundedCornerShape(12.dp))
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.donate_device_code_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFFCD34D)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = donateState.formattedDeviceCode,
                            fontSize = 26.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            letterSpacing = 1.5.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.donate_transfer_memo_hint, donateState.transferMemo),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFDE68A)
                        )
                    }

                    Text(
                        text = stringResource(R.string.donate_unlock_steps_body, formattedMinAmount),
                        style = MaterialTheme.typography.bodySmall,
                        color = NuvioTheme.colors.TextSecondary
                    )

                    val statusColor = if (donateState.lastError != null) Color(0xFFFCA5A5) else Color(0xFF93C5FD)
                    val statusText = when {
                        donateState.isChecking -> stringResource(R.string.donate_status_checking)
                        donateState.lastError != null -> stringResource(
                            R.string.donate_status_error,
                            donateState.lastError
                        )
                        !donateState.isConfigured -> stringResource(R.string.donate_server_not_configured)
                        else -> stringResource(R.string.donate_status_waiting_auto)
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelMedium,
                        color = statusColor
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onCheckNow,
                            enabled = !donateState.isChecking,
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(primaryFocusRequester),
                            colors = ButtonDefaults.colors(
                                containerColor = Color(0xFFD99B26),
                                contentColor = Color.Black
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.donate_btn_check_now), fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier.weight(0.75f),
                            colors = ButtonDefaults.colors(
                                containerColor = NuvioTheme.colors.BackgroundCard,
                                contentColor = NuvioTheme.colors.TextPrimary
                            )
                        ) {
                            Text(stringResource(R.string.action_cancel))
                        }
                    }

                    if (BuildConfig.IS_DEBUG_BUILD && onDebugToggleUnlock != null) {
                        Button(
                            onClick = { onDebugToggleUnlock(true) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.colors(
                                containerColor = Color(0xFF27272A),
                                contentColor = Color(0xFFFCD34D)
                            )
                        ) {
                            Text("Debug: Giả lập đã mở khóa Donate", fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}
