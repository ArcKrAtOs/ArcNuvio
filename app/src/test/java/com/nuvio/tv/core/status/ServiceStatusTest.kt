package com.nuvio.tv.core.status

import com.squareup.moshi.Moshi
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ServiceStatusTest {

    private val feed = Moshi.Builder().build().adapter(StatusFeed::class.java).fromJson(
        """
        {"generatedAt":"2027-01-02T16:56:04.000Z","services":[
          {"id":"aiometadata-a","name":"A","group":"AIOMetadata","url":"https://a.example/configure"},
          {"id":"aiometadata-b","name":"B","group":"AIOMetadata","url":"https://b.example/configure"},
          {"id":"other","name":"Other","group":"Tools"},
          {"id":"torbox-app","name":"TorBox","group":"Debrid Services"},
          {"id":"nuvio-tv","name":"Nuvio","group":"Nuvio","displayState":"UP",
           "last":{"latency":45,"status":null},"uptimeWindows":{"h1":100,"d30":99.5},
           "days":[{"date":"2027-01-02","uptime":100}],
           "probes":[{"name":"Nuvio Auth","state":"UP","latency":43,"weight":"down"}]}
        ]}
        """
    )!!

    @Test
    fun `shows nuvio, torbox and the instances with the user's add-on first`() {
        val shown = feed.shownServices(listOf("https://b.example/stremio/abc"))
        assertEquals(listOf("nuvio-tv", "torbox-app", "aiometadata-b", "aiometadata-a"), shown.map { it.id })
        assertEquals(43L, shown.first().probes?.single()?.latency)
        assertEquals(99.5, shown.first().uptimeWindows?.d30)
    }

    @Test
    fun `adds the configured usenet sources, monitored or not`() {
        val withUsenet = StatusFeed(
            feed.services + StatusService("eweka", "Eweka", USENET_PROVIDERS, url = "https://www.eweka.nl/")
        )
        val shown = withUsenet.shownServices(
            emptyList(),
            listOf(
                UsenetSource("i1", "", "api.unknown-indexer.example", provider = false),
                UsenetSource("p1", "My Eweka", "news.eweka.nl", provider = true)
            )
        ).takeLast(2)
        assertEquals(listOf("usenet:p1", "usenet:i1"), shown.map { it.id })
        assertEquals("My Eweka", shown.first().name)
        assertEquals("DOWN", shown.first().copy(device = DeviceCheck(up = false)).shownState)
        assertEquals("api.unknown-indexer.example", shown.last().name)
        assertEquals(false, shown.last().monitored)
    }

    @Test
    fun `writes ages like the status page`() {
        val now = Instant.parse("2027-01-02T12:00:00Z")
        assertEquals("3mo", statusAge("2026-10-02T12:00:00Z", now))
        assertEquals("2h", statusAge("2027-01-02T10:00:00Z", now))
        assertEquals("2m", statusAge("2027-01-02T11:58:00Z", now))
        assertNull(statusAge("not a time", now))
    }
}
