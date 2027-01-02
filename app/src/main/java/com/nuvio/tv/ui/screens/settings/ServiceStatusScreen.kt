@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.ui.light.ClickableSurfaceDefaults
import com.nuvio.tv.ui.light.Surface
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.ui.components.PageDialog
import com.nuvio.tv.core.status.DeviceCheck
import com.nuvio.tv.core.status.SERVICE_STATUS_URL
import com.nuvio.tv.core.status.StatusFeed
import com.nuvio.tv.core.status.StatusService
import com.nuvio.tv.core.status.UsenetSource
import com.nuvio.tv.core.usenet.NewznabClient
import com.nuvio.tv.core.usenet.NntpProviderTester
import com.nuvio.tv.core.usenet.ProviderTestResult
import com.nuvio.tv.core.usenet.UsenetSettings
import com.nuvio.tv.core.usenet.UsenetSourceSettings
import com.nuvio.tv.core.status.isInstalled
import com.nuvio.tv.core.status.shownServices
import com.nuvio.tv.core.status.statusAge
import com.nuvio.tv.domain.repository.AddonRepository
import com.squareup.moshi.Moshi
import dagger.hilt.android.lifecycle.HiltViewModel
import java.net.URI
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

data class ServiceStatusUiState(
    val services: List<StatusService> = emptyList(),
    val addonUrls: List<String> = emptyList(),
    val failed: Boolean = false
)

@HiltViewModel
class ServiceStatusViewModel @Inject constructor(
    private val client: OkHttpClient,
    private val moshi: Moshi,
    private val addonRepository: AddonRepository,
    private val usenetSources: UsenetSourceSettings,
    private val usenetSettings: UsenetSettings,
    private val providerTester: NntpProviderTester,
    private val newznab: NewznabClient
) : ViewModel() {
    private val _state = MutableStateFlow(ServiceStatusUiState())
    val state = _state.asStateFlow()

    private var feed: StatusFeed? = null
    private val checks = ConcurrentHashMap<String, DeviceCheck>()
    private var checkedDeviceAt = 0L

    suspend fun refresh() {
        val addonUrls = quietly { addonRepository.getInstalledAddons().first().map { it.baseUrl } }.orEmpty()
        // The signed-in profile's own sources on this device; another profile or device has its own.
        val config = quietly { usenetSources.snapshots.first().second.getOrNull() }
        val providers = config?.providers.orEmpty().filter { it.enabled }
        val indexers = config?.indexers.orEmpty().filter { it.enabled }
        val usenet = providers.map { UsenetSource(it.id, it.name, it.host, provider = true) } +
            indexers.map {
                val host = runCatching { URI(it.apiUrl.trim()).host }.getOrNull().orEmpty()
                UsenetSource(it.id, it.name, host, provider = false)
            }
        // A failed read keeps the last one, and the user's own sources are still checked without it.
        val fetched = quietly { fetchFeed() }
        if (fetched != null) feed = fetched
        fun publish() {
            val shown = (feed ?: StatusFeed(emptyList())).shownServices(addonUrls, usenet)
                .map { it.copy(device = checks[it.id]) }
            _state.value = ServiceStatusUiState(shown, addonUrls, failed = fetched == null)
        }
        publish()

        // Every check of an indexer can cost one of its daily API hits, so these run far less often.
        val now = System.currentTimeMillis()
        if (now - checkedDeviceAt < DEVICE_CHECK_EVERY_MS) return
        checkedDeviceAt = now
        val allowPrivate = usenetSettings.settings.value.allowPrivateNetwork
        coroutineScope {
            providers.forEach { provider ->
                launch {
                    check(provider.id) { providerTester.test(provider, allowPrivate) == ProviderTestResult.SUCCESS }
                    publish()
                }
            }
            indexers.forEach { indexer ->
                launch {
                    check(indexer.id) { newznab.capabilities(indexer, live = true); true }
                    publish()
                }
            }
        }
    }

    private suspend fun check(sourceId: String, test: suspend () -> Boolean) {
        val started = System.nanoTime()
        val up = withContext(Dispatchers.IO) { quietly { test() } == true }
        checks["usenet:$sourceId"] = DeviceCheck(up, if (up) (System.nanoTime() - started) / 1_000_000 else null)
    }

    private suspend fun fetchFeed(): StatusFeed = withContext(Dispatchers.IO) {
        client.newCall(Request.Builder().url(SERVICE_STATUS_URL).build()).execute().use { response ->
            check(response.isSuccessful) { "HTTP ${response.code}" }
            checkNotNull(moshi.adapter(StatusFeed::class.java).fromJson(checkNotNull(response.body).source()))
        }
    }

    private suspend fun <T> quietly(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private companion object {
        const val DEVICE_CHECK_EVERY_MS = 5 * 60_000L
    }
}

// The status page's own colours, whatever the app theme.
private val PageColor = Color(0xFF141318)
private val CardColor = Color(0xFF1F1E22)
private val LineColor = Color(0xFF2E2D31)
private val TextColor = Color(0xFFF2F0EB)
private val MutedColor = Color(0xFF8E8C8A)
private val UpColor = Color(0xFF8FF0C0)
private val BarColor = Color(0xFF3F8660)
private val DownColor = Color(0xFFF08F8F)
private val WarnColor = Color(0xFFF0CF8F)

private fun stateColor(state: String) = when (state) {
    "UP" -> UpColor
    "DOWN" -> DownColor
    "UNKNOWN" -> MutedColor
    else -> WarnColor
}

@Composable
private fun stateLabel(state: String) = when (state) {
    "UP" -> stringResource(R.string.service_status_up)
    "DOWN" -> stringResource(R.string.service_status_down)
    "DEGRADED" -> stringResource(R.string.service_status_degraded)
    "RECOVERING" -> stringResource(R.string.service_status_recovering)
    "MAINTENANCE" -> stringResource(R.string.service_status_maintenance)
    else -> stringResource(R.string.service_status_unknown)
}

/** The settings row and the full-screen status page it opens. */
@Composable
internal fun ServiceStatusRow() {
    var open by remember { mutableStateOf(false) }
    SettingsActionRow(
        title = stringResource(R.string.service_status_title),
        subtitle = stringResource(R.string.service_status_sub),
        onClick = { open = true }
    )
    if (open) ServiceStatusDialog(onDismiss = { open = false })
}

@Composable
private fun ServiceStatusDialog(onDismiss: () -> Unit, viewModel: ServiceStatusViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        while (true) {
            viewModel.refresh()
            delay(60_000)
        }
    }
    // A page of reading text keeps the box's own size.
    PageDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        followsScale = false
    ) {
        Box(modifier = Modifier.fillMaxSize().background(PageColor).padding(horizontal = 40.dp, vertical = 24.dp)) {
            if (state.services.isEmpty()) {
                Text(
                    text = stringResource(
                        if (state.failed) R.string.service_status_unavailable else R.string.service_status_loading
                    ),
                    color = MutedColor,
                    fontSize = 16.sp,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                var selectedId by remember { mutableStateOf(state.services.first().id) }
                val selected = state.services.firstOrNull { it.id == selectedId } ?: state.services.first()
                val firstFocus = remember { FocusRequester() }
                LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    LazyColumn(
                        modifier = Modifier.width(260.dp).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        itemsIndexed(state.services, key = { _, service -> service.id }) { index, service ->
                            if (state.services.getOrNull(index - 1)?.group != service.group) {
                                Text(
                                    service.group,
                                    color = MutedColor,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 4.dp)
                                )
                            }
                            ServiceItem(
                                service = service,
                                installed = service.isInstalled(state.addonUrls),
                                selected = service.id == selected.id,
                                modifier = if (service.id == state.services.first().id) {
                                    Modifier.focusRequester(firstFocus)
                                } else {
                                    Modifier
                                },
                                onFocused = { selectedId = service.id }
                            )
                        }
                    }
                    ServiceDetail(selected, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ServiceItem(
    service: StatusService,
    installed: Boolean,
    selected: Boolean,
    modifier: Modifier,
    onFocused: () -> Unit
) {
    Surface(
        onClick = onFocused,
        modifier = modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) onFocused() },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) CardColor else Color.Transparent,
            contentColor = TextColor,
            focusedContainerColor = LineColor,
            focusedContentColor = TextColor
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(8.dp).background(stateColor(service.shownState), CircleShape))
            Spacer(Modifier.width(10.dp))
            Text(
                text = if (installed) "★ ${service.name}" else service.name,
                color = TextColor,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ServiceDetail(service: StatusService, modifier: Modifier) {
    val now = Instant.now()
    Column(modifier = modifier) {
        Text(service.name, color = TextColor, fontSize = 28.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        val headState = if (service.monitored) service.displayState else service.shownState
        val since = statusAge(if (headState == "UP") service.upSince else service.downSince, now)
        val checked = statusAge(service.last?.checkedAt, now)
        Row {
            val label = stateLabel(headState)
            Text(
                text = if (since == null) label else stringResource(R.string.service_status_for, label, since),
                color = stateColor(headState),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            if (checked != null) {
                Text(
                    text = " · " + stringResource(R.string.service_status_checked, checked),
                    color = MutedColor,
                    fontSize = 14.sp
                )
            }
        }
        service.device?.let { device ->
            Spacer(Modifier.height(16.dp))
            CheckLine(
                if (device.up) "UP" else "DOWN",
                stringResource(R.string.service_status_this_device),
                false,
                device.latency
            )
        }
        if (!service.monitored) {
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.service_status_not_monitored), color = MutedColor, fontSize = 14.sp)
            return@Column
        }
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(R.string.service_status_last_check),
            color = TextColor, fontSize = 16.sp, fontWeight = FontWeight.Bold
        )
        val probes = service.probes.orEmpty()
        if (probes.isEmpty()) {
            CheckLine(service.displayState, service.name, false, service.last?.latency)
        } else {
            // Checks that decide the service's state come first, as on the page.
            probes.sortedByDescending { it.weight == "down" }.forEach { probe ->
                CheckLine(probe.state, probe.name, probe.weight == "down", probe.latency)
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(R.string.service_status_uptime),
            color = TextColor, fontSize = 16.sp, fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(8.dp))
        val windows = service.uptimeWindows
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                R.string.service_status_1h to windows?.h1,
                R.string.service_status_12h to windows?.h12,
                R.string.service_status_24h to windows?.h24,
                R.string.service_status_7d to windows?.d7,
                R.string.service_status_30d to windows?.d30
            ).forEach { (title, value) ->
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .background(CardColor, RoundedCornerShape(10.dp))
                        .border(1.dp, LineColor, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(stringResource(title), color = MutedColor, fontSize = 12.sp, maxLines = 1)
                    Text(percent(value), color = TextColor, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth().height(34.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            service.days.orEmpty().forEach { day ->
                val uptime = day.uptime
                val color = when {
                    uptime == null -> LineColor
                    uptime >= 99.0 -> BarColor
                    uptime >= 90.0 -> WarnColor
                    else -> DownColor
                }
                Box(Modifier.weight(1f).fillMaxHeight().background(color, RoundedCornerShape(2.dp)))
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                stringResource(R.string.service_status_days_ago, service.days.orEmpty().size),
                color = MutedColor, fontSize = 12.sp
            )
            Text(stringResource(R.string.service_status_today), color = MutedColor, fontSize = 12.sp)
        }
        Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.service_status_source), color = MutedColor, fontSize = 11.sp)
    }
}

private fun percent(value: Double?): String = when {
    value == null -> "–"
    value == value.toLong().toDouble() -> "${value.toLong()}%"
    else -> "$value%"
}

@Composable
private fun CheckLine(state: String, name: String, decides: Boolean, latency: Long?) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("● " + stateLabel(state), color = stateColor(state), fontSize = 13.sp, modifier = Modifier.width(110.dp))
            Text(name, color = TextColor, fontSize = 13.sp, fontWeight = if (decides) FontWeight.Bold else FontWeight.Normal)
            if (decides) {
                Text(
                    "  " + stringResource(R.string.service_status_decides),
                    color = MutedColor, fontSize = 12.sp, maxLines = 1
                )
            }
            Spacer(Modifier.weight(1f))
            Text(latency?.let { "$it ms" } ?: "–", color = MutedColor, fontSize = 13.sp)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(LineColor))
    }
}
