package com.nuvio.tv.ui.screens.detail

import com.nuvio.tv.core.tmdb.TmdbTitleExtras
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class TitleFactPillsTest {
    private fun kinds(extras: TmdbTitleExtras?, title: String = "Spirited Away") =
        titleFacts(extras, title, Locale.US).map { it.first }

    @Test
    fun `nothing is shown without a value`() {
        assertEquals(emptyList<TitleFactKind>(), kinds(null))
        assertEquals(emptyList<TitleFactKind>(), kinds(TmdbTitleExtras()))
        assertEquals(emptyList<TitleFactKind>(), kinds(TmdbTitleExtras(tagline = " ", budget = 0, revenue = 0)))
    }

    @Test
    fun `each value gets its own pill and votes stay in the hero`() {
        val extras = TmdbTitleExtras(
            originalTitle = "x", originalLanguage = "ja", tagline = "t", voteCount = 10,
            budget = 1, revenue = 2, watchProviders = listOf("A", "B")
        )

        assertEquals(TitleFactKind.entries.toList(), kinds(extras))
    }

    @Test
    fun `the original title needs a language other than English`() {
        fun extras(language: String?) = TmdbTitleExtras(originalTitle = "Original", originalLanguage = language)

        assertEquals(listOf(TitleFactKind.ORIGINAL_TITLE), kinds(extras("ja")))
        assertEquals(emptyList<TitleFactKind>(), kinds(extras("en")))
        assertEquals(emptyList<TitleFactKind>(), kinds(extras(null)))
        assertEquals(emptyList<TitleFactKind>(), kinds(extras("ja"), title = "Original"))
    }

    @Test
    fun `the TMDB score carries its vote count`() {
        assertEquals("82 (12.3K)", tmdbScoreWithVotes("82", 12_345))
        assertEquals("82 (950)", tmdbScoreWithVotes("82", 950))
        assertEquals("82 (1K)", tmdbScoreWithVotes("82", 1_000))
        assertEquals("82 (2.5M)", tmdbScoreWithVotes("82", 2_500_000))
        assertEquals("82", tmdbScoreWithVotes("82", null))
        assertEquals("82", tmdbScoreWithVotes("82", 0))
    }
}
