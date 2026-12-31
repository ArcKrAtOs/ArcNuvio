package com.nuvio.tv.ui.screens.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.core.tmdb.TmdbTitleExtras
import com.nuvio.tv.ui.theme.NuvioTheme
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/** TMDB's money figures are US dollars. */
internal fun formatUsd(amount: Long, locale: Locale): String =
    NumberFormat.getCurrencyInstance(locale).apply {
        currency = Currency.getInstance("USD")
        maximumFractionDigits = 0
    }.format(amount)

/** The original title when the page shows the title under another name. */
internal fun originalTitleToShow(original: String?, shown: String): String? =
    original?.takeIf { it.isNotBlank() && !it.equals(shown.trim(), ignoreCase = true) }

/** 950 stays as it is; 12345 reads "12.3K" and 2000000 "2M". */
internal fun formatCompactVotes(count: Int): String {
    fun scaled(unit: Int, suffix: String): String {
        val tenths = count / (unit / 10)
        return if (tenths % 10 == 0) "${tenths / 10}$suffix" else "${tenths / 10}.${tenths % 10}$suffix"
    }
    return when {
        count >= 1_000_000 -> scaled(1_000_000, "M")
        count >= 1_000 -> scaled(1_000, "K")
        else -> count.toString()
    }
}

/** The TMDB score with how many votes it rests on, when that is known. */
internal fun tmdbScoreWithVotes(score: String, voteCount: Int?): String =
    voteCount?.takeIf { it > 0 }?.let { "$score (${formatCompactVotes(it)})" } ?: score

internal enum class TitleFactKind { TAGLINE, ORIGINAL_TITLE, BUDGET, REVENUE, STREAMING }

/** The facts that have something to say, in the order they are shown. */
internal fun titleFacts(extras: TmdbTitleExtras?, title: String, locale: Locale): List<Pair<TitleFactKind, String>> {
    if (extras == null) return emptyList()
    val foreign = extras.originalLanguage?.takeIf { it.isNotBlank() && !it.equals("en", ignoreCase = true) } != null
    return listOfNotNull(
        extras.tagline?.takeIf { it.isNotBlank() }?.let { TitleFactKind.TAGLINE to it },
        originalTitleToShow(extras.originalTitle, title)?.takeIf { foreign }?.let { TitleFactKind.ORIGINAL_TITLE to it },
        extras.budget?.takeIf { it > 0 }?.let { TitleFactKind.BUDGET to formatUsd(it, locale) },
        extras.revenue?.takeIf { it > 0 }?.let { TitleFactKind.REVENUE to formatUsd(it, locale) },
        extras.watchProviders.takeIf { it.isNotEmpty() }?.let { TitleFactKind.STREAMING to it.joinToString(", ") }
    )
}

/** The facts as dark pills under the hero. Takes no focus. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TitleFactPills(extras: TmdbTitleExtras?, title: String) {
    val facts = titleFacts(extras, title, Locale.getDefault())
    if (facts.isEmpty()) return
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = detailStartInset, end = detailStartInset, bottom = NuvioTheme.spacing.md),
        horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm)
    ) {
        facts.forEach { (kind, value) ->
            Text(
                text = when (kind) {
                    TitleFactKind.TAGLINE -> value
                    TitleFactKind.ORIGINAL_TITLE -> stringResource(R.string.detail_fact_original_title, value)
                    TitleFactKind.BUDGET -> stringResource(R.string.detail_fact_budget, value)
                    TitleFactKind.REVENUE -> stringResource(R.string.detail_fact_revenue, value)
                    TitleFactKind.STREAMING -> stringResource(R.string.detail_fact_streaming, value)
                },
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.86f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(50))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}
