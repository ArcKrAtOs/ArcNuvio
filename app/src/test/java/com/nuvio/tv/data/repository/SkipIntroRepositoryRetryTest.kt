package com.nuvio.tv.data.repository

import com.nuvio.tv.BuildConfig
import com.nuvio.tv.data.local.AnimeSkipSettingsDataStore
import com.nuvio.tv.data.local.AnimeSkipSettingsSnapshot
import com.nuvio.tv.data.remote.api.*
import io.mockk.*
import java.net.SocketTimeoutException
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import retrofit2.Response

/** A lookup that fails once must not leave an empty result cached for the same movie or episode. */
class SkipIntroRepositoryRetryTest {
    private val introDb = mockk<IntroDbApi>()
    private val aniSkip = mockk<AniSkipApi>()
    private val animeSkip = mockk<AnimeSkipApi>()
    private val resolver = mockk<SimklIdResolver>()
    private val settings = mockk<AnimeSkipSettingsDataStore>()
    private val repository = SkipIntroRepository(introDb, aniSkip, animeSkip, resolver, settings, mockk(relaxed = true))

    private val found = Response.success(IntroDbSegmentsResponse(
        intro = IntroDbSegment(startSec = 10.0, endSec = 80.0),
        outro = IntroDbSegment(startSec = 1200.0, endSec = 1290.0)
    ))
    private val unavailable: Response<IntroDbSegmentsResponse> = Response.error(503, "".toResponseBody())

    init {
        coEvery { settings.snapshot() } returns AnimeSkipSettingsSnapshot(1, false, "")
        coEvery { resolver.resolveIds(any(), any()) } returns SimklIdResolver.ResolvedIds(100, "anime", mal = "20")
        coEvery { resolver.resolveIdsForImdbEpisode(any(), any(), any()) } returns
            SimklIdResolver.ResolvedIds(9, "tv", imdb = "tt123")
        coEvery { resolver.getEpisodeMapping(any(), any()) } returns emptyList()
        coEvery { resolver.resolveEpisodeTvdb(any(), any(), any()) } returns null
    }

    private fun introDbFailsOnce(failure: () -> Response<IntroDbSegmentsResponse>) {
        assumeTrue("IntroDB is off without INTRODB_API_URL", BuildConfig.INTRODB_API_URL.isNotEmpty())
        var calls = 0
        coEvery { introDb.getSegments(any(), any(), any(), any()) } answers {
            if (++calls == 1) failure() else found
        }
    }

    @Test fun `movie is asked again after a timeout`() = runTest {
        introDbFailsOnce { throw SocketTimeoutException("timeout") }
        repository.getMovieSkipIntervals("tt123")
        assertEquals("second movie lookup after timeout", 1, repository.getMovieSkipIntervals("tt123").size)
    }

    @Test fun `movie is asked again after a 503`() = runTest {
        introDbFailsOnce { unavailable }
        repository.getMovieSkipIntervals("tt123")
        assertEquals("second movie lookup after 503", 1, repository.getMovieSkipIntervals("tt123").size)
    }

    @Test fun `episode is asked again after a timeout`() = runTest {
        introDbFailsOnce { throw SocketTimeoutException("timeout") }
        repository.getSkipIntervals("tt123", 1, 1)
        assertEquals("second episode lookup after timeout", 2, repository.getSkipIntervals("tt123", 1, 1).size)
    }

    @Test fun `episode is asked again after a 503`() = runTest {
        introDbFailsOnce { unavailable }
        repository.getSkipIntervals("tt123", 1, 1)
        assertEquals("second episode lookup after 503", 2, repository.getSkipIntervals("tt123", 1, 1).size)
    }

    @Test fun `MAL episode is asked again after an AniSkip timeout`() = runTest {
        var calls = 0
        coEvery { aniSkip.getSkipTimes(any(), any(), any(), any()) } answers {
            if (++calls == 1) throw SocketTimeoutException("timeout")
            Response.success(AniSkipResponse(true, listOf(AniSkipResult(AniSkipInterval(10.0, 80.0), "op"))))
        }
        repository.getSkipIntervalsForMal("20", 1)
        assertEquals("second MAL lookup after timeout", 1, repository.getSkipIntervalsForMal("20", 1).size)
    }
}
