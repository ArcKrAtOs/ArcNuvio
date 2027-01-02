package com.nuvio.tv.ui.screens.player

import android.text.style.StyleSpan
import android.text.style.MetricAffectingSpan
import android.text.TextPaint
import android.os.Build
import android.graphics.Typeface
import android.graphics.Bitmap
import android.text.SpannableString
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.RelativeSizeSpan
import android.text.style.TypefaceSpan
import android.text.style.ForegroundColorSpan
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.text.Cue
import com.nuvio.tv.data.local.SubtitleStyleSettings
import kotlin.math.roundToInt

internal fun isHdrVideoFormat(mime: String?, transfer: Int?): Boolean =
    transfer == C.COLOR_TRANSFER_ST2084 || transfer == C.COLOR_TRANSFER_HLG ||
        mime == "video/dolby-vision"

/** Match the stats/decoder detection when a remux omits Matroska Colour metadata. */
internal fun isHdrVideoFormat(format: Format?): Boolean = format != null &&
    isHdrVideoFormat(format.sampleMimeType, PlaybackVideoColorTransfer.of(format))

/** Cap only bright, visible colours; preserve hue, alpha and already-dim subtitles. */
internal fun capSubtitleHighlight(argb: Int): Int {
    val a = (argb ushr 24) and 255
    if (a <= 180) return argb
    val r = (argb ushr 16) and 255
    val g = (argb ushr 8) and 255
    val b = argb and 255
    val brightness = (.2126 * r + .7152 * g + .0722 * b) * a / 255.0
    if (brightness <= 180.0) return argb
    val scale = 180.0 / brightness
    return (a shl 24) or ((r * scale).roundToInt() shl 16) or
        ((g * scale).roundToInt() shl 8) or (b * scale).roundToInt()
}

/** Keep the horizontal centre and bottom baseline stable when resizing image subtitles. */
internal fun resizedSubtitleAnchor(position: Float, before: Float, after: Float, anchor: Int, vertical: Boolean): Float {
    val fraction = when (anchor) { Cue.ANCHOR_TYPE_MIDDLE -> .5f; Cue.ANCHOR_TYPE_END -> 1f; else -> 0f }
    val reference = if (vertical) 1f else .5f
    return position + (before - after) * (reference - fraction)
}

/** The user's font and size replace authored ones; italic, bold and underline stay. */
internal fun isAuthoredFontSpan(span: Any): Boolean =
    span is AbsoluteSizeSpan || span is RelativeSizeSpan || span is TypefaceSpan

/**
 * With the Bold setting on, the typeface is already bold. A StyleSpan asks Android for that face's bold again (700 + 300),
 * and Android thickens it by faking bold, so italic lines came out heavier than the rest.
 */
internal fun subtitleItalicNeedsOwnWeight(spanStyle: Int, boldSetting: Boolean, preserveAss: Boolean): Boolean =
    boldSetting && !preserveAss && (spanStyle and Typeface.ITALIC) != 0

/** Italic at the weight the line already has. */
internal class SubtitleBoldItalicSpan : MetricAffectingSpan() {
    override fun updateDrawState(paint: TextPaint) = apply(paint)

    override fun updateMeasureState(paint: TextPaint) = apply(paint)

    private fun apply(paint: TextPaint) {
        if (Build.VERSION.SDK_INT >= 28) {
            paint.typeface = Typeface.create(paint.typeface ?: Typeface.DEFAULT, BOLD_WEIGHT, true)
        } else {
            paint.textSkewX = FAKE_ITALIC_SKEW
        }
    }

    override fun equals(other: Any?): Boolean = other is SubtitleBoldItalicSpan

    override fun hashCode(): Int = SubtitleBoldItalicSpan::class.hashCode()

    private companion object {
        const val BOLD_WEIGHT = 700
        const val FAKE_ITALIC_SKEW = -0.25f
    }
}

internal class SubtitlePresentation {
    // Work happens at cue changes, never on a video frame. Bound retained bitmap memory.
    // Keyed by identity: hashing a cue walks its whole text and every span, which is slow for long cues.
    private val originals = ArrayDeque<Pair<java.lang.ref.WeakReference<Cue>, Cue>>()

    private fun originalOf(cue: Cue): Cue? = originals.firstOrNull { it.first.get() === cue }?.second

    private fun remember(result: Cue, original: Cue) {
        originals.removeAll { it.first.get().let { key -> key == null || key === result } }
        originals.addFirst(java.lang.ref.WeakReference(result) to original)
        while (originals.size > MAX_REMEMBERED) originals.removeLast()
    }
    private var originalBitmap: Bitmap? = null
    private var dimmedBitmap: Bitmap? = null
    private var dimmedKey = 0L

    @Synchronized
    fun apply(
        input: Cue, style: SubtitleStyleSettings, dim: Boolean, preserveAss: Boolean, edgeSpan: SubtitleEdgeSpan? = null,
        lineHeightSpan: SubtitleLineHeightSpan? = null
    ): Cue {
        val cue = originalOf(input) ?: input
        var builder: Cue.Builder? = null
        val text = cue.text
        if (text != null && (text is Spanned || ((edgeSpan != null || lineHeightSpan != null) && text.isNotEmpty()))) {
            val result = SpannableString(text)
            var changed = false
            for (span in result.getSpans(0, result.length, Any::class.java)) {
                if (span is SubtitleEdgeSpan || span is SubtitleLineHeightSpan) {
                    result.removeSpan(span)
                    changed = true
                } else if (!preserveAss && isAuthoredFontSpan(span)) {
                    result.removeSpan(span)
                    changed = true
                } else if (span is StyleSpan && subtitleItalicNeedsOwnWeight(span.style, style.bold, preserveAss)) {
                    val start = result.getSpanStart(span)
                    val end = result.getSpanEnd(span)
                    val flags = result.getSpanFlags(span)
                    result.removeSpan(span)
                    result.setSpan(SubtitleBoldItalicSpan(), start, end, flags)
                    changed = true
                } else if (dim && span is ForegroundColorSpan) {
                    val color = capSubtitleHighlight(span.foregroundColor)
                    if (color != span.foregroundColor) {
                        val start = result.getSpanStart(span)
                        val end = result.getSpanEnd(span)
                        val flags = result.getSpanFlags(span)
                        result.removeSpan(span)
                        result.setSpan(ForegroundColorSpan(color), start, end, flags)
                        changed = true
                    }
                }
            }
            if (edgeSpan != null) {
                result.setSpan(edgeSpan, 0, result.length, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
                changed = true
            }
            if (lineHeightSpan != null) {
                result.setSpan(lineHeightSpan, 0, result.length, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
                changed = true
            }
            if (changed) builder = cue.buildUpon().setText(result)
        }
        if (preserveAss && cue.bitmap == null && cue.textSize != Cue.DIMEN_UNSET) {
            // An ASS line with its own size follows the ASS size setting, like the lines without one.
            val scale = assScale(style.assSize)
            if (scale != 1f) builder = (builder ?: cue.buildUpon()).setTextSize(cue.textSize * scale, cue.textSizeType)
        }
        val bitmap = cue.bitmap
        if (bitmap != null) {
            val scale = style.bitmapSize.coerceIn(50, 200) / 100f
            val offset = (style.verticalOffset - 5) / 250f
            if (scale != 1f || offset != 0f) {
                builder = builder ?: cue.buildUpon()
                if (cue.size != Cue.DIMEN_UNSET) {
                    val width = (cue.size * scale).coerceAtMost(1f)
                    builder.setSize(width)
                    if (cue.position != Cue.DIMEN_UNSET) builder.setPosition(
                        resizedSubtitleAnchor(cue.position, cue.size, width, cue.positionAnchor, false).coerceIn(0f, 1f))
                }
                val height = if (cue.bitmapHeight != Cue.DIMEN_UNSET) (cue.bitmapHeight * scale).coerceAtMost(1f) else null
                if (height != null) builder.setBitmapHeight(height)
                if (cue.lineType == Cue.LINE_TYPE_FRACTION && cue.line != Cue.DIMEN_UNSET) {
                    val line = if (height != null) resizedSubtitleAnchor(cue.line, cue.bitmapHeight, height, cue.lineAnchor, true) else cue.line
                    builder.setLine((line - offset).coerceIn(0f, 1f), Cue.LINE_TYPE_FRACTION)
                }
            }
            // The chosen colour and opacity apply to image subtitles too; opaque white keeps the authored colours.
            val tint = if (dim) style.hdrTextColor else style.textColor
            if ((dim || tint != OPAQUE_WHITE) && bitmap.width.toLong() * bitmap.height <= 4_194_304) {
                val key = (tint.toLong() shl 1) or (if (dim) 1L else 0L)
                if (originalBitmap !== bitmap || dimmedKey != key) {
                    val pixels = IntArray(bitmap.width * bitmap.height)
                    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                    var changed = false
                    for (i in pixels.indices) {
                        val tinted = tintSubtitlePixel(pixels[i], tint)
                        val capped = if (dim) capSubtitleHighlight(tinted) else tinted
                        if (capped != pixels[i]) { pixels[i] = capped; changed = true }
                    }
                    dimmedBitmap = if (changed) Bitmap.createBitmap(pixels, bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888) else bitmap
                    originalBitmap = bitmap
                    dimmedKey = key
                }
                if (dimmedBitmap !== bitmap) builder = (builder ?: cue.buildUpon()).setBitmap(requireNotNull(dimmedBitmap))
            }
        }
        val result = builder?.build() ?: cue
        if (result !== cue) {
            remember(result, cue)
        }
        return result
    }

    /** Pushes apart image lines that scaling made overlap; lines that overlap as authored stay. */
    @Synchronized
    fun separateBitmapCues(cues: List<Cue>): List<Cue> {
        if (cues.count { it.bitmap != null } < 2) return cues
        val originals = cues.map { originalOf(it) ?: it }
        val lines = separatedBitmapLines(originals.map(::bitmapSpan), cues.map(::bitmapSpan))
        return cues.mapIndexed { i, cue ->
            val top = lines[i] ?: return@mapIndexed cue
            cue.buildUpon().setLine(top, Cue.LINE_TYPE_FRACTION).setLineAnchor(Cue.ANCHOR_TYPE_START).build()
                .also { remember(it, originals[i]) }
        }
    }

    private companion object {
        const val OPAQUE_WHITE = -1
        const val MAX_REMEMBERED = 16
    }
}

internal fun PlayerRuntimeController.presentSubtitleCue(cue: Cue): Cue {
    val state = _uiState.value
    val codec = state.subtitleTracks.getOrNull(state.selectedSubtitleTrackIndex)?.codec.orEmpty()
    val url = state.selectedAddonSubtitle?.url.orEmpty()
    val ass = codec.contains("ass", true) || codec.contains("ssa", true) ||
        url.contains(".ass", true) || url.contains(".ssa", true)
    return subtitlePresentation.apply(
        cue, state.subtitleStyle, state.isEditingHdrSubtitleStyle, ass || (codec.isBlank() && url.isBlank()),
        if (ass) null else subtitleEdgeSpan(state.subtitleStyle),
        if (ass) null else subtitleLineHeightSpan(context, state.subtitleStyle)
    )
}

/**
 * Recolours one pixel of an image subtitle. For a coloured choice every pixel from half brightness up takes the
 * full colour and black outlines stay black; white and greys only scale the authored pixel.
 */
internal fun tintSubtitlePixel(pixel: Int, tint: Int): Int {
    if (tint == -1) return pixel
    val red = pixel shr 16 and 0xFF
    val green = pixel shr 8 and 0xFF
    val blue = pixel and 0xFF
    val tintRed = tint shr 16 and 0xFF
    val tintGreen = tint shr 8 and 0xFF
    val tintBlue = tint and 0xFF
    val alpha = (pixel ushr 24) * (tint ushr 24) / 255
    val rgb = if (tintRed == tintGreen && tintGreen == tintBlue) {
        (red * tintRed / 255 shl 16) or (green * tintGreen / 255 shl 8) or (blue * tintBlue / 255)
    } else {
        val mask = minOf(255, ((red * 2126 + green * 7152 + blue * 722) / 10_000) * 2)
        (mask * tintRed / 255 shl 16) or (mask * tintGreen / 255 shl 8) or (mask * tintBlue / 255)
    }
    return (alpha shl 24) or rgb
}

/** Top and bottom of an image cue as fractions of the view, or null when its geometry is not fully given. */
private fun bitmapSpan(cue: Cue): Pair<Float, Float>? {
    if (cue.bitmap == null || cue.lineType != Cue.LINE_TYPE_FRACTION ||
        cue.line == Cue.DIMEN_UNSET || cue.bitmapHeight == Cue.DIMEN_UNSET
    ) return null
    val top = when (cue.lineAnchor) {
        Cue.ANCHOR_TYPE_END -> cue.line - cue.bitmapHeight
        Cue.ANCHOR_TYPE_MIDDLE -> cue.line - cue.bitmapHeight / 2f
        else -> cue.line
    }
    return top to top + cue.bitmapHeight
}

/**
 * New tops for the lines that must move so that no two lines that were apart as [authored] overlap as [shown].
 * The lowest line keeps its place unless the ones above would leave the screen. Null means "leave as it is".
 */
internal fun separatedBitmapLines(authored: List<Pair<Float, Float>?>, shown: List<Pair<Float, Float>?>): List<Float?> {
    val order = shown.indices.filter { authored[it] != null && shown[it] != null }.sortedBy { authored[it]!!.first }
    fun apart(upper: Int, lower: Int) = authored[upper]!!.second <= authored[lower]!!.first
    val tops = shown.map { it?.first }.toMutableList()
    fun height(i: Int) = shown[i]!!.second - shown[i]!!.first
    for (n in order.lastIndex - 1 downTo 0) {
        val i = order[n]
        for (j in order.drop(n + 1)) if (apart(i, j)) tops[i] = minOf(tops[i]!!, tops[j]!! - height(i))
    }
    for ((n, i) in order.withIndex()) {
        tops[i] = maxOf(tops[i]!!, 0f)
        for (j in order.take(n)) if (apart(j, i)) tops[i] = maxOf(tops[i]!!, tops[j]!! + height(j))
    }
    return shown.indices.map { i -> tops[i]?.takeIf { i in order && it != shown[i]!!.first } }
}

/** Track labels (including SDH) do not identify the rendering format. */
internal fun isBitmapSubtitleCodec(codec: String?): Boolean {
    val name = codec.orEmpty().lowercase(java.util.Locale.ROOT)
    return listOf("pgs", "hdmv", "dvd", "vobsub", "dvb", "xsub").any { it in name }
}
