package com.nuvio.tv.ui.screens.detail

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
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

/** Tagline, original title, figures and where to stream. Takes no focus. */
@Composable
internal fun TitleFactsText(extras: TmdbTitleExtras?, title: String) {
    if (extras == null) return
    val locale = Locale.getDefault()
    val facts = listOfNotNull(
        originalTitleToShow(extras.originalTitle, title)?.let { stringResource(R.string.detail_fact_original_title, it) },
        extras.budget?.let { stringResource(R.string.detail_fact_budget, formatUsd(it, locale)) },
        extras.revenue?.let { stringResource(R.string.detail_fact_revenue, formatUsd(it, locale)) },
        extras.voteCount?.let { stringResource(R.string.detail_fact_votes, NumberFormat.getIntegerInstance(locale).format(it)) }
    ).joinToString(" · ")
    val providers = extras.watchProviders.takeIf { it.isNotEmpty() }
        ?.let { stringResource(R.string.detail_fact_streaming, it.joinToString(", ")) }
    val lines = listOfNotNull(extras.tagline, facts.takeIf { it.isNotEmpty() }, providers)
    if (lines.isEmpty()) return
    Column(
        modifier = Modifier
            .fillMaxWidth(0.7f)
            .padding(start = detailStartInset, bottom = NuvioTheme.spacing.sm)
    ) {
        lines.forEach { line ->
            Text(
                text = line,
                style = MaterialTheme.typography.bodySmall,
                color = NuvioTheme.colors.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
