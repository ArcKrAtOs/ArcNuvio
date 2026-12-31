package com.nuvio.tv.core.tmdb

import com.nuvio.tv.data.remote.api.TmdbApi
import com.nuvio.tv.data.remote.api.TmdbDetailsResponse
import com.nuvio.tv.data.trailer.TrailerRegions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.concurrent.ConcurrentHashMap

/** Kept small: a long series' aggregate credits are heavy, and TV boxes have little heap. */
private const val MAX_CACHED_BUNDLES = 6

private const val SHARED_SECTIONS =
    "images,alternative_titles,videos,recommendations,similar,translations,watch/providers,external_ids"

/**
 * Loads a title's details page data in one `append_to_response` request. Enrichment and
 * "More like this" share the answer, and the request while it is in flight.
 */
internal class TmdbBundleLoader(private val tmdbApi: TmdbApi) {
    private val cache = RecentMap<String, TmdbDetailsResponse>(MAX_CACHED_BUNDLES)
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<TmdbDetailsResponse?>>()

    suspend fun load(
        tmdbId: Int,
        tmdbType: String,
        language: String,
        apiKey: String
    ): TmdbDetailsResponse? {
        val baseLanguage = language.substringBefore("-")
        val englishLogo = TmdbRuntimeConfig.keepEnglishTitlesAndLogos && !language.startsWith("en")
        val imageLanguages = if (englishLogo) {
            "en,null"
        } else {
            listOf(baseLanguage, language, "en", "null").distinct().joinToString(",")
        }
        val key = "$tmdbType:$tmdbId:$language:$imageLanguages"
        cache[key]?.let { return it }
        val request = CompletableDeferred<TmdbDetailsResponse?>()
        while (true) {
            val existing = inFlight.putIfAbsent(key, request) ?: break
            try {
                return existing.await()
            } catch (e: CancellationException) {
                // Only the one who asked was stopped: ask again here.
                currentCoroutineContext().ensureActive()
                inFlight.remove(key, existing)
            }
        }
        try {
            val videoLanguages = (
                listOf(baseLanguage, "en", "null") +
                    TrailerRegions.asked(language)?.split(",").orEmpty()
                ).distinct().joinToString(",")
            val response = if (tmdbType == "tv") {
                tmdbApi.getTvBundle(
                    tmdbId, apiKey, language,
                    "aggregate_credits,content_ratings,$SHARED_SECTIONS",
                    imageLanguages, videoLanguages
                )
            } else {
                tmdbApi.getMovieBundle(
                    tmdbId, apiKey, language,
                    "credits,release_dates,$SHARED_SECTIONS",
                    imageLanguages, videoLanguages
                )
            }
            val body = response.body()
            if (body != null) cache[key] = body
            request.complete(body)
            return body
        } catch (e: CancellationException) {
            request.cancel(e)
            throw e
        } catch (e: Exception) {
            request.completeExceptionally(e)
            throw e
        } finally {
            inFlight.remove(key, request)
        }
    }
}
