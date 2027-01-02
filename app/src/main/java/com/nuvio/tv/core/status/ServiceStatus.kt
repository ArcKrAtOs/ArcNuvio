package com.nuvio.tv.core.status

import com.squareup.moshi.JsonClass
import java.net.URI
import java.time.Duration
import java.time.Instant

/** The public feed behind the settings screen. It is a third party (IbbyLabs), not Nuvio. */
const val SERVICE_STATUS_URL = "https://uptime.ibbylabs.dev/v1/status"

@JsonClass(generateAdapter = true)
data class StatusFeed(val services: List<StatusService>)

@JsonClass(generateAdapter = true)
data class StatusService(
    val id: String,
    val name: String,
    val group: String = "",
    val url: String? = null,
    val displayState: String = "UNKNOWN",
    val upSince: String? = null,
    val downSince: String? = null,
    val last: StatusCheck? = null,
    val uptimeWindows: UptimeWindows? = null,
    val days: List<StatusDay>? = null,
    val probes: List<StatusProbe>? = null,
    val hideFromStatusPage: Boolean = false,
    /** False for one of the user's Usenet sources that the status page does not follow. */
    val monitored: Boolean = true,
    /** The live check this device made of one of the user's own Usenet sources. */
    @Transient val device: DeviceCheck? = null
) {
    /** What this device saw comes before what the status page saw. */
    val shownState: String get() = device?.let { if (it.up) "UP" else "DOWN" } ?: displayState
}

data class DeviceCheck(val up: Boolean, val latency: Long? = null)

/** A Usenet provider or indexer set up in the app. Only its host is used, and only on the device. */
data class UsenetSource(val id: String, val name: String, val host: String, val provider: Boolean)

const val USENET_PROVIDERS = "Usenet Providers"
const val USENET_INDEXERS = "Usenet Indexers"

@JsonClass(generateAdapter = true)
data class StatusCheck(val latency: Long? = null, val checkedAt: String? = null)

@JsonClass(generateAdapter = true)
data class UptimeWindows(
    val h1: Double? = null,
    val h12: Double? = null,
    val h24: Double? = null,
    val d7: Double? = null,
    val d30: Double? = null
)

@JsonClass(generateAdapter = true)
data class StatusDay(val date: String, val uptime: Double? = null)

@JsonClass(generateAdapter = true)
data class StatusProbe(
    val name: String,
    val state: String = "UNKNOWN",
    val latency: Long? = null,
    /** "down" marks a check that decides the whole service's state. */
    val weight: String? = null
)

private val SHOWN_GROUPS = listOf("AIOMetadata", "AIOStreams")
private val SHOWN_IDS = listOf("nuvio-tv", "torbox-app")

private fun hostOf(url: String?): String? =
    url?.let { runCatching { URI(it.trim()).host }.getOrNull() }?.lowercase()

/** Whether one of the installed add-ons is served by this instance. */
fun StatusService.isInstalled(addonUrls: List<String>): Boolean {
    val host = hostOf(url) ?: return false
    return group in SHOWN_GROUPS && addonUrls.any { hostOf(it) == host }
}

/** Nuvio, TorBox, then every AIOMetadata and AIOStreams instance, the user's own first in each. */
fun StatusFeed.shownServices(
    addonUrls: List<String>,
    usenet: List<UsenetSource> = emptyList()
): List<StatusService> {
    val visible = services.filterNot { it.hideFromStatusPage }
    val fixed = SHOWN_IDS.mapNotNull { id -> visible.firstOrNull { it.id == id } }
    val grouped = SHOWN_GROUPS.flatMap { group ->
        visible.filter { it.group == group }.sortedByDescending { it.isInstalled(addonUrls) }
    }
    // One entry for every source the user set up, under their own name, followed by the page or not.
    val mine = usenet.sortedByDescending { it.provider }.map { source ->
        val group = if (source.provider) USENET_PROVIDERS else USENET_INDEXERS
        val id = "usenet:${source.id}"
        val name = source.name.ifBlank { source.host }
        visible.firstOrNull { it.group == group && it.servesHost(source.host) }?.copy(id = id, name = name)
            ?: StatusService(id = id, name = name, group = group, monitored = false)
    }
    return fixed + grouped + mine
}

/** news.eweka.nl and api.nzbgeek.info belong to the services listed at eweka.nl and nzbgeek.info. */
private fun StatusService.servesHost(host: String): Boolean {
    val site = hostOf(url)?.removePrefix("www.") ?: return false
    val own = host.trim().lowercase()
    return own == site || own.endsWith(".$site")
}

/** "3mo", "5d", "2h" or "7m", as the status page writes ages. Null when the time is unreadable. */
fun statusAge(since: String?, now: Instant): String? {
    val from = since?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return null
    val age = Duration.between(from, now).coerceAtLeast(Duration.ZERO)
    return when {
        age.toDays() >= 30 -> "${age.toDays() / 30}mo"
        age.toDays() >= 1 -> "${age.toDays()}d"
        age.toHours() >= 1 -> "${age.toHours()}h"
        else -> "${age.toMinutes()}m"
    }
}
