package com.nuvio.tv.ui.screens.detail

import com.nuvio.tv.core.calendar.CalendarEpisodeLabel
import com.nuvio.tv.core.tmdb.TmdbEpisodeEnrichment
import com.nuvio.tv.domain.model.Video
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EpisodeExtrasTest {
    private fun enrichment(type: String? = null, guests: List<String> = emptyList()) = TmdbEpisodeEnrichment(
        title = null, overview = null, thumbnail = null, airDate = null, runtimeMinutes = null,
        episodeType = type, guestStars = guests
    )

    @Test
    fun `only episodes with a finale mark or guests are kept`() {
        val extras = episodeExtrasOf(
            mapOf(
                (1 to 1) to enrichment("standard"),
                (1 to 5) to enrichment("mid_season"),
                (1 to 10) to enrichment("finale", listOf("Guest"))
            )
        )

        assertEquals(setOf(1 to 5, 1 to 10), extras.keys)
        assertEquals(CalendarEpisodeLabel.MID_SEASON_FINALE, extras[1 to 5]?.label)
        assertEquals(EpisodeExtra(CalendarEpisodeLabel.SEASON_FINALE, listOf("Guest")), extras[1 to 10])
    }

    @Test
    fun `only a release date still ahead counts as unaired`() {
        fun video(episode: Int, released: String?) = Video(
            id = "tt1:1:$episode", title = "E$episode", released = released,
            thumbnail = null, streams = emptyList(), season = 1, episode = episode, overview = null
        )
        val clock = Clock.fixed(Instant.parse("2026-06-15T12:00:00Z"), ZoneOffset.UTC)

        val unaired = unairedEpisodeKeys(
            listOf(video(1, "2026-06-01"), video(2, "2026-07-01"), video(3, null)), clock
        )

        assertEquals(setOf(1 to 2), unaired)
    }

    @Test
    fun `a season synopsis that repeats the show's is dropped`() {
        assertNull(seasonOverviewToShow("A boy, a wand.", "A boy a wand"))
        assertNull(seasonOverviewToShow(" ", null))
        assertEquals("Year two.", seasonOverviewToShow("Year two.", "A boy, a wand."))
    }

    @Test
    fun `original title shows only when it differs, and money is in dollars`() {
        assertNull(originalTitleToShow("Film", "film "))
        assertEquals("Le Film", originalTitleToShow("Le Film", "The Film"))
        assertEquals("$1,500,000", formatUsd(1_500_000, Locale.US))
    }
}
