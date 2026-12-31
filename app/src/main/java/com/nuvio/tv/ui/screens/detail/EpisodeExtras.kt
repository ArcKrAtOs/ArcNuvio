package com.nuvio.tv.ui.screens.detail

import com.nuvio.tv.core.calendar.CalendarEpisodeLabel
import com.nuvio.tv.core.calendar.tmdbEpisodeLabel
import com.nuvio.tv.core.tmdb.TmdbEpisodeEnrichment
import com.nuvio.tv.core.util.isEpisodeReleaseAired
import com.nuvio.tv.domain.model.Video
import java.time.Clock

/** What TMDB says about one episode beyond its text: a finale mark and guest names. */
data class EpisodeExtra(
    val label: CalendarEpisodeLabel = CalendarEpisodeLabel.NONE,
    val guestStars: List<String> = emptyList()
)

/** Only episodes with something to show are kept. */
internal fun episodeExtrasOf(
    episodes: Map<Pair<Int, Int>, TmdbEpisodeEnrichment>
): Map<Pair<Int, Int>, EpisodeExtra> = buildMap {
    episodes.forEach { (key, episode) ->
        val label = tmdbEpisodeLabel(episode.episodeType)
        if (label != CalendarEpisodeLabel.NONE || episode.guestStars.isNotEmpty()) {
            put(key, EpisodeExtra(label, episode.guestStars))
        }
    }
}

/** Episodes whose release date is still ahead. One without a readable date counts as aired. */
internal fun unairedEpisodeKeys(
    videos: List<Video>,
    clock: Clock = Clock.systemDefaultZone()
): Set<Pair<Int, Int>> = videos.mapNotNullTo(HashSet()) { video ->
    val season = video.season ?: return@mapNotNullTo null
    val episode = video.episode ?: return@mapNotNullTo null
    (season to episode).takeIf { isEpisodeReleaseAired(video.released, clock) == false }
}

private fun String.comparable(): String = filter(Char::isLetterOrDigit).lowercase()

/** The season's synopsis, or null when it only repeats the show's. */
internal fun seasonOverviewToShow(season: String?, show: String?): String? =
    season?.takeIf { it.isNotBlank() && it.comparable() != show?.comparable() }
