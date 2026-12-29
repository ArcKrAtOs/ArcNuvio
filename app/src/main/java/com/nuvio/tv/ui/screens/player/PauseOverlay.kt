package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.ui.v2.components.GlassRole
import com.nuvio.tv.ui.v2.components.arcControl
import com.nuvio.tv.ui.v2.components.nuvioGlass
import com.nuvio.tv.ui.v2.components.readablePlayerControls
import com.nuvio.tv.ui.theme.NuvioTheme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.tv.material3.Border
import com.nuvio.tv.ui.light.Card
import com.nuvio.tv.ui.light.CardDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import androidx.compose.ui.platform.LocalContext
import com.nuvio.tv.domain.model.MetaCastMember
import com.nuvio.tv.domain.model.PersonDetail
import android.text.format.DateFormat
import android.view.KeyEvent
import androidx.compose.foundation.focusable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.key.onKeyEvent
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.res.stringResource
import com.nuvio.tv.R
import com.nuvio.tv.ui.util.contentTextDirection
import com.nuvio.tv.ui.util.localizeEpisodeTitle
import com.nuvio.tv.ui.util.toAbsoluteAlignment

@Composable
fun PauseOverlay(
    visible: Boolean,
    onClose: () -> Unit,
    title: String,
    logo: String?,
    episodeTitle: String?,
    season: Int?,
    episode: Int?,
    year: String?,
    type: String?,
    description: String?,
    cast: List<MetaCastMember>,
    modifier: Modifier = Modifier,
    showClock: Boolean = true,
    hdrBadge: String? = null,
    positionMs: Long = 0L,
    durationMs: Long = 0L,
    castBrowsing: Boolean = false,
    selectedCastMember: MetaCastMember? = null,
    onSelectCastMember: ((MetaCastMember?) -> Unit)? = null,
    fetchPersonDetail: (suspend (Int?, String) -> PersonDetail?)? = null
) {
    var internalSelectedCast by remember { mutableStateOf<MetaCastMember?>(null) }
    val activeSelectedCast = if (onSelectCastMember != null) selectedCastMember else internalSelectedCast
    val updateSelectedCast: (MetaCastMember?) -> Unit = { member ->
        if (onSelectCastMember != null) onSelectCastMember(member) else internalSelectedCast = member
    }

    PlayerOverlayScaffold(
        visible = visible,
        onDismiss = onClose,
        modifier = modifier,
        captureKeys = false,
        dismissOnBackgroundClick = true,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = NuvioTheme.spacing.huge,
            end = NuvioTheme.spacing.huge,
            top = 40.dp,
            bottom = 48.dp
        ),
        textOnShade = true,
        topEndContent = {
            if (showClock) {
                PauseOverlayClock(
                    positionMs = positionMs,
                    durationMs = durationMs
                )
            }
        }
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Bottom
        ) {
            if (activeSelectedCast != null) {
                CastDetailView(
                    member = activeSelectedCast,
                    onBack = { updateSelectedCast(null) },
                    fetchPersonDetail = fetchPersonDetail
                )
            } else {
                PauseMetadataView(
                    title = title,
                    logo = logo,
                    episodeTitle = episodeTitle,
                    season = season,
                    episode = episode,
                    year = year,
                    type = type,
                    description = description,
                    cast = cast,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    hdrBadge = hdrBadge,
                    castBrowsing = castBrowsing,
                    onCastSelected = { updateSelectedCast(it) }
                )
            }
        }
    }
}

@Composable
private fun PauseOverlayClock(
    positionMs: Long,
    durationMs: Long,
    modifier: Modifier = Modifier
) {
    var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    val context = LocalContext.current
    val formatter = remember(context) { DateFormat.getTimeFormat(context) }

    LaunchedEffect(Unit) {
        while (true) {
            val current = System.currentTimeMillis()
            nowMillis = current
            val delayMs = (60_000L - (current % 60_000L)).coerceAtLeast(1_000L)
            delay(delayMs)
        }
    }

    val remainingMs = if (durationMs > 0L) (durationMs - positionMs.coerceIn(0L, durationMs)) else 0L

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = formatter.format(Date(nowMillis)),
            style = MaterialTheme.typography.headlineSmall.copy(
                fontWeight = FontWeight.Light,
                fontSize = 38.sp,
                letterSpacing = (-0.5).sp
            ),
            color = Color.White.copy(alpha = 0.96f)
        )
        if (durationMs > 0L && remainingMs > 0L) {
            val endsAt = formatter.format(Date(nowMillis + remainingMs))
            val leftText = formatPauseRemainingShort(remainingMs)
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = 0.14f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "Ends at $endsAt • $leftText left",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.2.sp
                    ),
                    color = Color.White.copy(alpha = 0.9f),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun PauseMetadataView(
    title: String,
    logo: String?,
    episodeTitle: String?,
    season: Int?,
    episode: Int?,
    year: String?,
    type: String?,
    description: String?,
    cast: List<MetaCastMember>,
    positionMs: Long,
    durationMs: Long,
    hdrBadge: String? = null,
    castBrowsing: Boolean = false,
    onCastSelected: (MetaCastMember) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Bottom
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 2.5.dp, height = 9.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(Color.White.copy(alpha = 0.85f))
                    )
                    Box(
                        modifier = Modifier
                            .size(width = 2.5.dp, height = 9.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(Color.White.copy(alpha = 0.85f))
                    )
                }
                Text(
                    text = stringResource(R.string.pause_you_are_watching).uppercase(Locale.getDefault()),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.6.sp,
                        fontSize = 11.sp
                    ),
                    color = Color.White.copy(alpha = 0.62f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (!logo.isNullOrBlank()) {
                var logoFailed by remember(logo) { mutableStateOf(false) }
                if (!logoFailed) {
                    val context = LocalContext.current
                    val logoRequest = remember(context, logo) {
                        ImageRequest.Builder(context)
                            .data(logo)
                            .memoryCacheKey(logo)
                            .crossfade(true)
                            .build()
                    }
                    AsyncImage(
                        model = logoRequest,
                        contentDescription = title,
                        contentScale = ContentScale.Fit,
                        alignment = Alignment.BottomStart,
                        modifier = Modifier.height(92.dp),
                        onError = { logoFailed = true }
                    )
                } else {
                    Text(
                        text = title,
                        modifier = Modifier.align(title.contentTextDirection().toAbsoluteAlignment()),
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontSize = 42.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.5).sp
                        ),
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Text(
                    text = title,
                    modifier = Modifier.align(title.contentTextDirection().toAbsoluteAlignment()),
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontSize = 42.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.5).sp
                    ),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            val hasEpisodeBadge = type in listOf("series", "tv", "show", "anime") && season != null && episode != null
            val hasYearBadge = !year.isNullOrBlank()
            val activeHdrBadge = hdrBadge?.trim()?.takeIf { it.isNotEmpty() && !it.equals("SDR", ignoreCase = true) }
            if (hasEpisodeBadge || hasYearBadge || activeHdrBadge != null) {
                Row(
                    modifier = Modifier.padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (hasEpisodeBadge) {
                        PauseMetaPill(
                            text = stringResource(R.string.season_episode_format, season!!, episode!!)
                        )
                    }
                    if (hasYearBadge) {
                        PauseMetaPill(text = year!!)
                    }
                    if (activeHdrBadge != null) {
                        PauseMetaPill(text = activeHdrBadge)
                    }
                }
            }

            if (!episodeTitle.isNullOrBlank()) {
                val context = LocalContext.current
                val episodeName = episodeTitle.localizeEpisodeTitle(context)
                Text(
                    text = episodeName,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Medium,
                        textDirection = episodeName.contentTextDirection()
                    ),
                    color = Color.White.copy(alpha = 0.96f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(episodeName.contentTextDirection().toAbsoluteAlignment())
                        .padding(top = 12.dp)
                )
            }

            if (!description.isNullOrBlank()) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        lineHeight = 22.sp,
                        textDirection = description.contentTextDirection()
                    ),
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .widthIn(max = 620.dp)
                        .padding(top = 10.dp)
                )
            }

            if (durationMs > 0L) {
                val clampedPos = positionMs.coerceIn(0L, durationMs)
                val fraction = (clampedPos.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                val remainingMs = (durationMs - clampedPos).coerceAtLeast(0L)
                Spacer(modifier = Modifier.height(14.dp))
                Column(modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        val dotSize = 8.dp
                        val dotOffset = ((maxWidth - dotSize) * fraction).coerceAtLeast(0.dp)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.White.copy(alpha = 0.2f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(fraction)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color.White.copy(alpha = 0.92f))
                            )
                        }
                        Box(
                            modifier = Modifier
                                .offset(x = dotOffset)
                                .size(dotSize)
                                .clip(CircleShape)
                                .background(Color.White)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatPauseTimestamp(clampedPos),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 0.3.sp
                            ),
                            color = Color.White.copy(alpha = 0.82f)
                        )
                        Text(
                            text = formatPauseTimestamp(durationMs),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 0.3.sp
                            ),
                            color = Color.White.copy(alpha = 0.45f)
                        )
                        Text(
                            text = "-${formatPauseTimestamp(remainingMs)}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 0.3.sp
                            ),
                            color = Color.White.copy(alpha = 0.62f)
                        )
                    }
                }
            }

            if (cast.isNotEmpty()) {
                val mergedCast = remember(cast) { mergePauseCast(cast).take(8) }
                val firstCastFocusRequester = remember { FocusRequester() }
                LaunchedEffect(castBrowsing, mergedCast.size) {
                    if (castBrowsing && mergedCast.isNotEmpty()) {
                        runCatching { firstCastFocusRequester.requestFocus() }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.pause_cast_label).uppercase(Locale.getDefault()),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.2.sp
                        ),
                        color = Color.White.copy(alpha = 0.56f)
                    )
                    Text(
                        text = if (castBrowsing) "•  OK BIO  •  ↑ BACK" else "•  ↓ BROWSE",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.8.sp
                        ),
                        color = Color.White.copy(alpha = 0.4f)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colorStops = arrayOf(
                                        0.0f to Color.Black,
                                        0.90f to Color.Black,
                                        1.0f to Color.Transparent
                                    )
                                ),
                                blendMode = BlendMode.DstIn
                            )
                        },
                    contentPadding = PaddingValues(end = 36.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    content = {
                        itemsIndexed(mergedCast) { index, member ->
                            CastChip(
                                member = member,
                                onClick = { onCastSelected(member) },
                                modifier = if (index == 0) {
                                    Modifier.focusRequester(firstCastFocusRequester)
                                } else {
                                    Modifier
                                }
                            )
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun PauseMetaPill(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color.White.copy(alpha = 0.14f))
            .border(0.75.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(999.dp))
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.3.sp
            ),
            color = Color.White.copy(alpha = 0.92f),
            maxLines = 1
        )
    }
}

private fun formatPauseRemainingShort(remainingMs: Long): String {
    val totalMinutes = ((remainingMs + 59_999L) / 60_000L).coerceAtLeast(1L)
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours > 0L && minutes > 0L -> "${hours}h ${minutes}m"
        hours > 0L -> "${hours}h"
        else -> "${minutes}m"
    }
}

private fun formatPauseTimestamp(ms: Long): String {
    val totalSeconds = (ms / 1_000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

@Composable
private fun CastChip(
    member: MetaCastMember,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(50)
    val context = LocalContext.current
    val dense = readablePlayerControls()
    // Nuvio Original's Standard Look keeps its own light chip, which grows with the card; the other looks draw their control.
    val own = com.nuvio.tv.ui.v2.appearance.LocalV2Appearance.current == null && com.nuvio.tv.ui.v2.components.arcLook() == com.nuvio.tv.ui.v2.components.ArcLook.STANDARD
    Card(
        onClick = onClick,
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .then(if (own) Modifier else if (dense) Modifier.nuvioGlass(GlassRole.CONTROL, focused, shape, overFilm = true)
                else Modifier.arcControl(focused, shape, Color.Transparent)),
        colors = if (own) {
            CardDefaults.colors(
                containerColor = Color.White.copy(alpha = 0.08f),
                focusedContainerColor = Color.White.copy(alpha = 0.22f)
            )
        } else {
            CardDefaults.colors(containerColor = Color.Transparent, focusedContainerColor = Color.Transparent)
        },
        border = CardDefaults.border(
            border = Border(
                border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.16f)),
                shape = shape
            ),
            focusedBorder = Border(
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.55f)),
                shape = shape
            )
        ),
        scale = if (own) CardDefaults.scale() else CardDefaults.scale(focusedScale = 1f),
        shape = CardDefaults.shape(shape = shape)
    ) {
        Row(
            modifier = Modifier.padding(start = 6.dp, end = 14.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            var photoFailed by remember(member.photo) { mutableStateOf(false) }
            if (!member.photo.isNullOrBlank() && !photoFailed) {
                val photoRequest = remember(context, member.photo) {
                    ImageRequest.Builder(context)
                        .data(member.photo)
                        .memoryCacheKey(member.photo)
                        .size(72)
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = photoRequest,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape),
                    onError = { photoFailed = true }
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = member.name.trim().firstOrNull()?.uppercaseChar()?.toString().orEmpty(),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White.copy(alpha = 0.9f),
                        maxLines = 1
                    )
                }
            }
            Text(
                text = member.name,
                style = MaterialTheme.typography.bodyMedium,
                color = if (focused) com.nuvio.tv.ui.v2.components.arcControlFocusContent(Color.White) else Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CastDetailView(
    member: MetaCastMember,
    onBack: () -> Unit,
    fetchPersonDetail: (suspend (Int?, String) -> PersonDetail?)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val focusRequester = remember { FocusRequester() }
    val canScroll = scrollState.maxValue > 0
    var personDetail by remember(member.tmdbId, member.name) { mutableStateOf<PersonDetail?>(null) }
    var isLoading by remember(member.tmdbId, member.name, fetchPersonDetail) {
        mutableStateOf((member.tmdbId != null || member.name.isNotBlank()) && fetchPersonDetail != null)
    }

    LaunchedEffect(member.tmdbId, member.name) {
        runCatching { focusRequester.requestFocus() }
    }

    LaunchedEffect(member.tmdbId, member.name, fetchPersonDetail) {
        val id = member.tmdbId
        val name = member.name
        if (fetchPersonDetail == null || (id == null && name.isBlank())) {
            isLoading = false
            return@LaunchedEffect
        }
        isLoading = true
        personDetail = fetchPersonDetail(id, name)
        isLoading = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .onKeyEvent { keyEvent ->
                val native = keyEvent.nativeKeyEvent
                if (native.action != KeyEvent.ACTION_DOWN) return@onKeyEvent false
                when (native.keyCode) {
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (scrollState.maxValue > 0 && scrollState.value < scrollState.maxValue) {
                            scope.launch {
                                val target = (scrollState.value + 160).coerceAtMost(scrollState.maxValue)
                                scrollState.animateScrollTo(target)
                            }
                        }
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        if (scrollState.value > 0) {
                            scope.launch {
                                val target = (scrollState.value - 160).coerceAtLeast(0)
                                scrollState.animateScrollTo(target)
                            }
                        } else {
                            onBack()
                        }
                        true
                    }
                    KeyEvent.KEYCODE_BACK,
                    KeyEvent.KEYCODE_ESCAPE -> {
                        onBack()
                        true
                    }
                    else -> false
                }
            }
            .focusable(),
        verticalArrangement = Arrangement.Center
    ) {
        Row(
            modifier = Modifier.padding(bottom = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = 0.12f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(999.dp))
                    .clickable(onClick = onBack)
                    .semantics { role = Role.Button }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.pause_back_to_details),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                    color = Color.White.copy(alpha = 0.92f)
                )
            }

            if (canScroll) {
                Text(
                    text = "•  ↓/↑ SCROLL",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 1.sp
                    ),
                    color = Color.White.copy(alpha = 0.55f)
                )
            }
        }

        Row(
            verticalAlignment = Alignment.Top,
            modifier = Modifier.fillMaxWidth()
        ) {
            val portraitShape = RoundedCornerShape(NuvioTheme.radii.xl)
            var photoFailed by remember(member.photo) { mutableStateOf(false) }
            if (!member.photo.isNullOrBlank() && !photoFailed) {
                val photoRequest = remember(context, member.photo) {
                    ImageRequest.Builder(context)
                        .data(member.photo)
                        .memoryCacheKey(member.photo)
                        .crossfade(true)
                        .build()
                }
                AsyncImage(
                    model = photoRequest,
                    contentDescription = member.name,
                    modifier = Modifier
                        .size(width = 170.dp, height = 255.dp)
                        .clip(portraitShape)
                        .border(0.75.dp, Color.White.copy(alpha = 0.18f), portraitShape),
                    contentScale = ContentScale.Crop,
                    onError = { photoFailed = true }
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(width = 170.dp, height = 255.dp)
                        .clip(portraitShape)
                        .background(Color.White.copy(alpha = 0.1f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.18f), portraitShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = member.name.trim().firstOrNull()?.uppercaseChar()?.toString().orEmpty(),
                        style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Light),
                        color = Color.White.copy(alpha = 0.7f)
                    )
                }
            }

            Spacer(modifier = Modifier.width(28.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 680.dp)
                    .height(300.dp)
            ) {
                Text(
                    text = member.name,
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.3).sp
                    ),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (!member.character.isNullOrBlank()) {
                    Text(
                        text = stringResource(R.string.pause_as_character, member.character ?: ""),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White.copy(alpha = 0.78f),
                        modifier = Modifier.padding(top = 6.dp),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val metaItems = listOfNotNull(
                    personDetail?.knownFor?.trim()?.takeIf { it.isNotEmpty() },
                    personDetail?.birthday?.trim()?.takeIf { it.isNotEmpty() },
                    personDetail?.placeOfBirth?.trim()?.takeIf { it.isNotEmpty() }
                ).take(3)
                if (metaItems.isNotEmpty()) {
                    Row(
                        modifier = Modifier.padding(top = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        metaItems.forEach { item ->
                            PauseMetaPill(text = item)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                when {
                    isLoading -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                            Text(
                                text = "Loading biography…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.65f)
                            )
                        }
                    }
                    !personDetail?.biography.isNullOrBlank() -> {
                        val bio = personDetail!!.biography!!.trim()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                text = bio,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    lineHeight = 23.sp,
                                    textDirection = bio.contentTextDirection()
                                ),
                                color = Color.White.copy(alpha = 0.82f),
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                                    .drawWithContent {
                                        drawContent()
                                        val topColor = if (scrollState.value > 0) Color.Transparent else Color.Black
                                        val bottomColor = if (scrollState.value < scrollState.maxValue) Color.Transparent else Color.Black
                                        if (topColor == Color.Transparent || bottomColor == Color.Transparent) {
                                            drawRect(
                                                brush = Brush.verticalGradient(
                                                    0.0f to topColor,
                                                    0.12f to Color.Black,
                                                    0.88f to Color.Black,
                                                    1.0f to bottomColor
                                                ),
                                                blendMode = BlendMode.DstIn
                                            )
                                        }
                                    }
                                    .verticalScroll(scrollState)
                            )

                            if (canScroll) {
                                BoxWithConstraints(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(Color.White.copy(alpha = 0.14f))
                                ) {
                                    val maxScroll = scrollState.maxValue.coerceAtLeast(1)
                                    val trackHeight = maxHeight
                                    val thumbFraction = (scrollState.viewportSize.toFloat() /
                                        (scrollState.viewportSize + scrollState.maxValue).coerceAtLeast(1).toFloat())
                                        .coerceIn(0.18f, 0.85f)
                                    val thumbHeight = trackHeight * thumbFraction
                                    val scrollFraction = (scrollState.value.toFloat() / maxScroll.toFloat()).coerceIn(0f, 1f)
                                    val thumbOffset = (trackHeight - thumbHeight) * scrollFraction
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(thumbHeight)
                                            .offset(y = thumbOffset)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(Color.White.copy(alpha = 0.72f))
                                    )
                                }
                            }
                        }
                    }
                    else -> {
                        Text(
                            text = "No biography available.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White.copy(alpha = 0.55f)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Directors, writers and actors arrive as one list, so a person credited more than once (for example
 * a director who also acts) would get one chip per credit. Keep one entry per person, in first-seen
 * order, with their roles joined.
 */
internal fun mergePauseCast(cast: List<MetaCastMember>): List<MetaCastMember> {
    val merged = LinkedHashMap<String, MetaCastMember>()
    for (member in cast) {
        val key = member.tmdbId?.let { "tmdb:$it" } ?: "name:${member.name.trim().lowercase()}"
        val existing = merged[key]
        if (existing == null) {
            merged[key] = member
            continue
        }
        val roles = listOfNotNull(existing.character, member.character)
            .flatMap { it.split(" / ") }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
        merged[key] = existing.copy(
            character = roles.joinToString(" / ").ifEmpty { null },
            photo = existing.photo ?: member.photo
        )
    }
    return merged.values.toList()
}
