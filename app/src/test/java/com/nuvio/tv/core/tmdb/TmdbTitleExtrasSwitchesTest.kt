package com.nuvio.tv.core.tmdb

import com.nuvio.tv.domain.model.TmdbSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TmdbTitleExtrasSwitchesTest {
    private val extras = TmdbTitleExtras(imdbId = "tt1", tagline = "x", budget = 5L, watchProviders = listOf("A"))

    @Test
    fun `title facts are on and watch providers off until chosen`() {
        assertTrue(TmdbSettings().showTitleFacts)
        assertFalse(TmdbSettings().showWatchProviders)
    }

    @Test
    fun `each switch hides only its own line`() {
        val noProviders = extras.shownWith(titleFacts = true, providers = false)
        assertEquals("x" to emptyList<String>(), noProviders.tagline to noProviders.watchProviders)

        val noFacts = extras.shownWith(titleFacts = false, providers = true)
        assertNull(noFacts.tagline)
        assertNull(noFacts.budget)
        assertEquals("tt1" to listOf("A"), noFacts.imdbId to noFacts.watchProviders)
    }
}
