package com.nuvio.tv.ui.components

import android.text.format.DateFormat
import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.nuvio.tv.core.island.StatusIsland
import com.nuvio.tv.ui.screens.home.ContinueWatchingItem
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.delay
import java.util.Date

private val IslandBackground = Color(0xFF1F232C).copy(alpha = 0.88f)
private val IslandBorder = Color.White.copy(alpha = 0.10f)
private val IslandDivider = Color.White.copy(alpha = 0.16f)

@Composable
fun StatusIslandBar(
    continueWatchingItems: List<ContinueWatchingItem>,
    onResume: (ContinueWatchingItem) -> Unit,
    showClock: Boolean = true,
    showResume: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val resumeCard by StatusIsland.resume.collectAsState()
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var isFocused by remember { mutableStateOf(false) }

    LaunchedEffect(showClock) {
        if (!showClock) return@LaunchedEffect
        while (true) {
            val current = System.currentTimeMillis()
            nowMs = current
            val nextMinuteDelay = (60_000L - (current % 60_000L)).coerceAtLeast(1_000L)
            delay(nextMinuteDelay)
        }
    }

    LaunchedEffect(resumeCard?.setAtMs, resumeCard?.contentId) {
        val card = resumeCard ?: return@LaunchedEffect
        val elapsed = System.currentTimeMillis() - card.setAtMs
        val remainingTtl = StatusIsland.RESUME_CARD_TTL_MS - elapsed
        if (remainingTtl <= 0L) {
            StatusIsland.clearResumeIf(card.contentId)
            return@LaunchedEffect
        }
        delay(remainingTtl)
        StatusIsland.clearResumeIf(card.contentId)
    }

    val matchingItem = remember(resumeCard, continueWatchingItems) {
        val targetId = resumeCard?.contentId ?: return@remember null
        continueWatchingItems.firstOrNull { item ->
            when (item) {
                is ContinueWatchingItem.InProgress -> item.progress.contentId == targetId
                is ContinueWatchingItem.NextUp -> item.info.contentId == targetId
            }
        }
    }

    val activeCard = resumeCard?.takeIf {
        matchingItem != null && (nowMs - it.setAtMs) < StatusIsland.RESUME_CARD_TTL_MS
    }
    val hasResume = showResume && activeCard != null && matchingItem != null

    if (!showClock && !hasResume) {
        return
    }

    val timeText = if (showClock) {
        remember(context, nowMs / 60_000L) {
            DateFormat.getTimeFormat(context).format(Date(nowMs))
        }
    } else {
        null
    }

    val pillShape = RoundedCornerShape(50)
    val accentColor = NuvioTheme.colors.Secondary
    val borderColor = if (isFocused) accentColor.copy(alpha = 0.85f) else IslandBorder

    Row(
        modifier = modifier
            .padding(top = 18.dp, end = 24.dp)
            .height(38.dp)
            .clip(pillShape)
            .background(IslandBackground)
            .border(1.dp, borderColor, pillShape)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (showClock && timeText != null) {
            Text(
                text = timeText,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.2.sp
                ),
                color = Color.White.copy(alpha = 0.90f),
                maxLines = 1
            )
        }

        if (hasResume && activeCard != null && matchingItem != null) {
            if (showClock) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(18.dp)
                        .background(IslandDivider)
                )
            }

            val posterUrl = activeCard.poster ?: when (matchingItem) {
                is ContinueWatchingItem.InProgress -> matchingItem.progress.poster ?: matchingItem.progress.backdrop
                is ContinueWatchingItem.NextUp -> matchingItem.info.poster ?: matchingItem.info.backdrop
            }
            val displayTitle = activeCard.title.ifBlank {
                when (matchingItem) {
                    is ContinueWatchingItem.InProgress -> matchingItem.progress.name
                    is ContinueWatchingItem.NextUp -> matchingItem.info.name
                }
            }
            val remainingLabel = formatIslandRemaining(activeCard.remainingMs)
            val metaLine = listOfNotNull(
                activeCard.episodeLabel?.takeIf { it.isNotBlank() },
                remainingLabel
            ).joinToString(" • ")

            val triggerResume = {
                StatusIsland.clearResume()
                onResume(matchingItem)
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .onFocusChanged { isFocused = it.isFocused }
                    .onPreviewKeyEvent { keyEvent ->
                        val native = keyEvent.nativeKeyEvent
                        if (native.action == AndroidKeyEvent.ACTION_DOWN) {
                            when (native.keyCode) {
                                AndroidKeyEvent.KEYCODE_DPAD_DOWN -> {
                                    focusManager.moveFocus(FocusDirection.Down)
                                    true
                                }
                                AndroidKeyEvent.KEYCODE_DPAD_LEFT -> {
                                    focusManager.moveFocus(FocusDirection.Left)
                                    true
                                }
                                else -> false
                            }
                        } else {
                            false
                        }
                    }
                    .clickable(onClick = triggerResume)
                    .focusable()
                    .semantics { role = Role.Button }
                    .padding(vertical = 4.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!posterUrl.isNullOrBlank()) {
                    val posterRequest = remember(context, posterUrl) {
                        ImageRequest.Builder(context)
                            .data(posterUrl)
                            .memoryCacheKey(posterUrl)
                            .size(width = 48, height = 66)
                            .crossfade(false)
                            .build()
                    }
                    AsyncImage(
                        model = posterRequest,
                        contentDescription = displayTitle,
                        modifier = Modifier
                            .size(width = 16.dp, height = 22.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.White.copy(alpha = 0.08f)),
                        contentScale = ContentScale.Crop
                    )
                }

                Column(
                    modifier = Modifier.widthIn(min = 84.dp, max = 180.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = displayTitle,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                                lineHeight = 12.sp
                            ),
                            color = Color.White.copy(alpha = 0.95f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (metaLine.isNotEmpty()) {
                            Text(
                                text = metaLine,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    lineHeight = 11.sp,
                                    fontWeight = FontWeight.Normal
                                ),
                                color = Color.White.copy(alpha = 0.68f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(3.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(Color.White.copy(alpha = 0.16f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(activeCard.progressFraction)
                                .height(2.dp)
                                .clip(RoundedCornerShape(1.dp))
                                .background(accentColor)
                        )
                    }
                }
            }
        }
    }
}

private fun formatIslandRemaining(remainingMs: Long): String? {
    if (remainingMs <= 0L) return null
    val totalMinutes = ((remainingMs + 30_000L) / 60_000L).toInt().coerceAtLeast(1)
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours > 0) {
        if (minutes > 0) "${hours}h ${minutes}m left" else "${hours}h left"
    } else {
        "$minutes min left"
    }
}
