@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package dev.methode.token.compose

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import dev.methode.token.core.InlineToken
import dev.methode.token.core.InlineTokenCodec
import dev.methode.token.core.TokenRange
import dev.methode.token.core.TokenNormalizer
import dev.methode.token.core.TokenParser
import dev.methode.token.core.TokenProjector

data class InlineTokenStyle(
    val spanStyle: SpanStyle? = InlineTokenDefaults.spanStyle,
    val paragraphStyle: ParagraphStyle? = null,
)

object InlineTokenDefaults {
    val spanStyle: SpanStyle =
        SpanStyle(
            color = Color(0xFF0F5BD3),
            background = Color(0xFFDCE8FF),
            fontWeight = FontWeight.SemiBold,
        )

    val style: InlineTokenStyle = InlineTokenStyle(spanStyle = spanStyle)
}

fun interface InlineTokenStyleResolver {
    fun styleFor(token: InlineToken): InlineTokenStyle?

    companion object {
        val Default: InlineTokenStyleResolver = InlineTokenStyleResolver { InlineTokenDefaults.style }
        val None: InlineTokenStyleResolver = InlineTokenStyleResolver { null }
    }
}

class InlineTokenSupport internal constructor(
    val codec: InlineTokenCodec,
    val inputTransformation: InputTransformation,
    val outputTransformation: OutputTransformation,
    val onTextLayout: androidx.compose.ui.unit.Density.(getResult: () -> TextLayoutResult?) -> Unit,
) {
    private var lastTextLayoutResult: TextLayoutResult? = null

    fun parse(text: String) = TokenParser.parse(text, codec)

    fun normalize(text: String): String = InlineTokenPresentation.normalizeSource(text, codec)

    fun project(text: String): String = InlineTokenPresentation.projectVisualText(text, codec)

    fun tokenAt(text: String, projectedIndex: Int): InlineToken? =
        InlineTokenPresentation.tokenAtProjectedIndex(text, codec, projectedIndex)

    fun tokenAt(text: String, offset: Offset): InlineToken? {
        val index = lastTextLayoutResult?.getOffsetForPosition(offset) ?: offset.x.toInt().coerceAtLeast(0)
        return tokenAt(text, index)
    }

    internal fun updateTextLayoutResult(result: TextLayoutResult?) {
        lastTextLayoutResult = result
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun rememberInlineTokenSupport(
    codec: InlineTokenCodec,
    styleResolver: InlineTokenStyleResolver = InlineTokenStyleResolver.Default,
): InlineTokenSupport {
    val density = LocalDensity.current
    return remember(codec, styleResolver, density) {
        var supportRef: InlineTokenSupport? = null
        val support = InlineTokenSupport(
            codec = codec,
            inputTransformation = object : InputTransformation {
                override fun androidx.compose.foundation.text.input.TextFieldBuffer.transformInput() {
                    val current = toString()
                    val corrected = InlineTokenPresentation.applyAtomicDelete(
                        originalText = originalText.toString(),
                        currentText = current,
                        originalChanges = List(changes.changeCount) { index -> changes.getOriginalRange(index) },
                        codec = codec,
                    )
                    if (corrected != current) {
                        replace(0, length, corrected)
                        return
                    }

                    val normalized = InlineTokenPresentation.normalizeSource(current, codec)
                    if (normalized != current) {
                        replace(0, length, normalized)
                    }
                }
            },
            outputTransformation = object : OutputTransformation {
                override fun androidx.compose.foundation.text.input.TextFieldBuffer.transformOutput() {
                    val current = toString()
                    val projection = InlineTokenPresentation.projectedTokenRanges(current, codec)
                    if (projection.isNotEmpty()) {
                        for (index in projection.lastIndex downTo 0) {
                            val tokenRange = projection[index]
                            replace(tokenRange.sourceStart, tokenRange.sourceEndExclusive, tokenRange.token.label)
                        }
                        for (tokenRange in projection) {
                            val style = styleResolver.styleFor(tokenRange.token) ?: continue
                            style.spanStyle?.let { addStyle(it, tokenRange.projectedStart, tokenRange.projectedEndExclusive) }
                            style.paragraphStyle?.let { addStyle(it, tokenRange.projectedStart, tokenRange.projectedEndExclusive) }
                        }
                    }
                }
            },
            onTextLayout = { getResult ->
                supportRef?.updateTextLayoutResult(getResult())
            },
        )
        supportRef = support
        support
    }
}

fun Modifier.inlineTokens(
    support: InlineTokenSupport,
    textProvider: (() -> CharSequence)? = null,
    onTokenClick: ((InlineToken) -> Unit)? = null,
): Modifier {
    if (textProvider == null || onTokenClick == null) return this

    return pointerInput(support, textProvider, onTokenClick) {
        detectTapGestures { offset ->
            support.tokenAt(textProvider().toString(), offset)?.let(onTokenClick)
        }
    }
}

internal object InlineTokenPresentation {
    fun normalizeSource(text: String, codec: InlineTokenCodec): String =
        TokenNormalizer.normalize(text, codec)

    fun projectVisualText(text: String, codec: InlineTokenCodec): String =
        TokenProjector.plainText(text, codec)

    fun tokenAtProjectedIndex(text: String, codec: InlineTokenCodec, projectedIndex: Int): InlineToken? {
        if (projectedIndex < 0) return null
        return projectedTokenRanges(text, codec).firstOrNull { projectedIndex in it.projectedStart until it.projectedEndExclusive }?.token
    }

    fun applyAtomicDelete(
        originalText: String,
        currentText: String,
        originalChanges: List<TextRange>,
        codec: InlineTokenCodec,
    ): String {
        if (currentText.length >= originalText.length) return currentText
        if (originalChanges.size != 1) return currentText

        val change = originalChanges.single()
        if (change.collapsed) return currentText

        val affectedToken = TokenParser.parse(originalText, codec).firstOrNull { tokenRange ->
            change.start < tokenRange.endExclusive && change.end > tokenRange.start
        } ?: return currentText

        return originalText.removeRange(affectedToken.start, affectedToken.endExclusive)
    }

    fun projectionRanges(text: String, codec: InlineTokenCodec): List<TokenRange> =
        TokenParser.parse(text, codec)

    fun projectedTokenRanges(text: String, codec: InlineTokenCodec): List<ProjectedTokenRange> {
        val tokens = projectionRanges(text, codec)
        if (tokens.isEmpty()) return emptyList()

        val projected = mutableListOf<ProjectedTokenRange>()
        var sourceCursor = 0
        var projectedCursor = 0
        for (tokenRange in tokens) {
            projectedCursor += tokenRange.start - sourceCursor
            val labelLength = tokenRange.token.label.length
            projected += ProjectedTokenRange(
                sourceStart = tokenRange.start,
                sourceEndExclusive = tokenRange.endExclusive,
                projectedStart = projectedCursor,
                projectedEndExclusive = projectedCursor + labelLength,
                token = tokenRange.token,
            )
            projectedCursor += labelLength
            sourceCursor = tokenRange.endExclusive
        }
        return projected
    }

    data class ProjectedTokenRange(
        val sourceStart: Int,
        val sourceEndExclusive: Int,
        val projectedStart: Int,
        val projectedEndExclusive: Int,
        val token: InlineToken,
    )
}
