package com.nuvio.tv.core.tmdb

import com.nuvio.tv.data.remote.api.TmdbCrewMember
import com.nuvio.tv.data.remote.api.TmdbRegionProviders
import com.nuvio.tv.data.remote.api.TmdbWatchProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TmdbPhase1ExtrasTest {
    private fun providers(vararg names: String) = names.map { TmdbWatchProvider(it) }

    @Test
    fun `watch providers come from the first preferred region that has any`() {
        val results = mapOf(
            "FR" to TmdbRegionProviders(),
            "US" to TmdbRegionProviders(
                flatrate = providers("A", "B"),
                free = providers("A", "C"),
                ads = providers("D")
            )
        )

        assertEquals(listOf("A", "B", "C"), selectWatchProviders(results, listOf("FR", "US")))
        assertTrue(selectWatchProviders(results, listOf("MA")).isEmpty())
        assertTrue(selectWatchProviders(null, listOf("US")).isEmpty())
    }

    @Test
    fun `key crew keeps one writer, composer and cinematographer`() {
        val crew = listOf(
            TmdbCrewMember(id = 1, name = "Director", job = "Director"),
            TmdbCrewMember(id = 2, name = "DoP", job = "Director of Photography"),
            TmdbCrewMember(id = 3, name = "Composer", job = "Original Music Composer"),
            TmdbCrewMember(id = 4, name = "Writer", job = "Screenplay"),
            TmdbCrewMember(id = 5, name = "Second writer", job = "Writer")
        )

        val members = keyCrewMembers(crew) { it.name }

        assertEquals(listOf("Writer", "Composer", "Cinematographer"), members.map { it.character })
        assertEquals(listOf(4, 3, 2), members.map { it.tmdbId })
    }
}
