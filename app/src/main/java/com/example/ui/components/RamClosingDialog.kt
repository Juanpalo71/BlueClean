package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.data.CacheRepository
import com.example.model.ClosedBackgroundApp
import com.example.model.RamAppCloseStatus
import com.example.model.RamCleanResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun RamClosingDialog(
    result: RamCleanResult,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val totalApps = result.closedApps.size
    var revealedCount by remember(result.timestampMillis) {
        mutableIntStateOf(if (totalApps == 0) 0 else 0)
    }
    val listState = rememberLazyListState()

    LaunchedEffect(result.timestampMillis) {
        if (totalApps > 0) {
            val stepDelayMs = (1800L / totalApps).coerceIn(55L, 140L)
            for (i in 1..totalApps) {
                delay(stepDelayMs)
                revealedCount = i
                if (i >= 3) {
                    runCatching { listState.animateScrollToItem(i - 1) }
                }
            }
        }
    }

    val isDone = revealedCount >= totalApps
    val progress = if (totalApps > 0) {
        revealedCount.toFloat() / totalApps.toFloat()
    } else {
        1f
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
                .testTag("ram_closing_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            imageVector = if (isDone) Icons.Rounded.Bolt else Icons.Rounded.Memory,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = stringResource(
                                when {
                                    !isDone -> R.string.ram_dialog_closing_title
                                    result.stoppedCount > 0 || result.freedRamBytes > 0L -> R.string.ram_dialog_done_title
                                    else -> R.string.ram_dialog_done_none_title
                                },
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (!isDone) {
                                stringResource(
                                    R.string.ram_dialog_progress_format,
                                    (revealedCount + 1).coerceAtMost(totalApps),
                                    totalApps,
                                )
                            } else if (result.freedRamBytes > 0L) {
                                stringResource(
                                    R.string.ram_dialog_freed_format,
                                    CacheRepository.formatBytes(result.freedRamBytes),
                                )
                            } else if (result.stoppedCount > 0) {
                                stringResource(R.string.ram_dialog_stopped_only)
                            } else {
                                stringResource(R.string.ram_dialog_none_active)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isDone) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            fontWeight = if (isDone) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }

                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50)),
                )

                if (totalApps > 0) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 240.dp)
                            .testTag("ram_closing_apps_list"),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        itemsIndexed(
                            items = result.closedApps,
                            key = { _, item -> item.packageName },
                        ) { index, item ->
                            val stepState = when {
                                index < revealedCount -> AppStepVisualState.DONE
                                index == revealedCount -> AppStepVisualState.CLOSING
                                else -> AppStepVisualState.PENDING
                            }
                            ClosedAppRow(item = item, stepState = stepState)
                        }
                    }
                }

                AnimatedVisibility(visible = isDone, enter = fadeIn()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RamMetricBox(
                            label = stringResource(R.string.ram_dialog_before_label),
                            value = CacheRepository.formatBytes(result.ramBeforeBytes),
                            modifier = Modifier.weight(1f),
                        )
                        RamMetricBox(
                            label = stringResource(R.string.ram_dialog_after_label),
                            value = CacheRepository.formatBytes(result.ramAfterBytes),
                            modifier = Modifier.weight(1f),
                        )
                        RamMetricBox(
                            label = stringResource(R.string.ram_dialog_stopped_label),
                            value = pluralStringResource(
                                R.plurals.result_apps_cleaned_plural,
                                result.stoppedCount,
                                result.stoppedCount,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("close_ram_dialog_button"),
                ) {
                    Text(
                        text = stringResource(R.string.action_dismiss),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

private enum class AppStepVisualState {
    PENDING,
    CLOSING,
    DONE,
}

@Composable
private fun ClosedAppRow(
    item: ClosedBackgroundApp,
    stepState: AppStepVisualState,
) {
    val context = LocalContext.current
    val appIcon by produceState<ImageBitmap?>(initialValue = null, key1 = item.packageName) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.packageManager.getApplicationIcon(item.packageName).toScaledBitmap(72)
            }.getOrNull()
        }
    }

    val isPositiveClosed = item.status == RamAppCloseStatus.STOPPED ||
        item.status == RamAppCloseStatus.WINDOW_CLOSED

    val containerColor = when {
        stepState == AppStepVisualState.CLOSING -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        stepState == AppStepVisualState.DONE && isPositiveClosed ->
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = appIcon
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = item.appName,
                        modifier = Modifier.size(26.dp),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Android,
                        contentDescription = item.appName,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Text(
                text = item.appName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            when (stepState) {
                AppStepVisualState.PENDING -> {
                    Text(
                        text = stringResource(R.string.ram_status_pending),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                AppStepVisualState.CLOSING -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                        )
                        Text(
                            text = stringResource(R.string.ram_status_closing),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
                AppStepVisualState.DONE -> {
                    if (isPositiveClosed) {
                        val badgeRes = if (item.status == RamAppCloseStatus.WINDOW_CLOSED) {
                            R.string.ram_status_window_closed
                        } else {
                            R.string.ram_status_stopped
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = stringResource(badgeRes),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.ram_status_inactive),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RamMetricBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun Drawable.toScaledBitmap(sizePx: Int): ImageBitmap {
    if (this is BitmapDrawable && bitmap != null) {
        return Bitmap.createScaledBitmap(bitmap, sizePx, sizePx, true).asImageBitmap()
    }
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    setBounds(0, 0, canvas.width, canvas.height)
    draw(canvas)
    return bmp.asImageBitmap()
}
