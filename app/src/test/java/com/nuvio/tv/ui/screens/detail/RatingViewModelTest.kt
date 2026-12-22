package com.nuvio.tv.ui.screens.detail

import com.nuvio.tv.core.tracking.TrackingRatingWrite
import com.nuvio.tv.core.tracking.TrackingRatings
import com.nuvio.tv.core.tracking.buildTrackingMediaReference
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RatingViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `a rating still being saved is not sent a second time`() = runTest(dispatcher) {
        val answer = CompletableDeferred<TrackingRatingWrite>()
        val ratings = mockk<TrackingRatings>()
        coEvery { ratings.rate(any(), any()) } coAnswers { answer.await() }
        val viewModel = RatingViewModel(ratings)
        val media = buildTrackingMediaReference(contentType = "movie", parentMetaId = "tt1", title = "Film")
        val results = mutableListOf<RatingResult>()
        backgroundScope.launch { viewModel.results.collect { results += it } }
        runCurrent()

        assertTrue(viewModel.rate(media, 8))
        runCurrent()

        assertTrue(viewModel.isSaving(media))
        assertFalse(viewModel.rate(media, 9))

        answer.complete(TrackingRatingWrite(saved = true))
        runCurrent()

        assertFalse(viewModel.isSaving(media))
        assertEquals(listOf(RatingResult(saved = true, removed = false, failed = emptyList())), results)
        coVerify(exactly = 1) { ratings.rate(any(), any()) }
    }
}
