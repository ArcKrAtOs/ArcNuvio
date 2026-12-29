package com.nuvio.tv.core.tmdb

import com.nuvio.tv.BuildConfig

object TmdbRuntimeConfig {
    @Volatile
    var customApiKey: String = ""

    @Volatile
    var keepEnglishTitlesAndLogos: Boolean = false

    fun apiKey(): String = customApiKey.trim().ifBlank { BuildConfig.TMDB_API_KEY }
}
