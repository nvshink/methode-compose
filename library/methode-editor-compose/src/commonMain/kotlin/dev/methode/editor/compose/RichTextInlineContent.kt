@file:OptIn(ExperimentalMethodeRichTextApi::class)

package dev.methode.editor.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.TextUnit
import dev.methode.editor.core.*

/** The display state of a passive inline element. Renderers must not take input focus. */
@ExperimentalMethodeRichTextApi
@Immutable
public data class InlineElementContext(
    public val selected: Boolean,
    public val enabled: Boolean,
    public val focused: Boolean,
)

/** Exact reserved size; custom content is measured within these bounds, never by label length. */
@ExperimentalMethodeRichTextApi
@Immutable
public data class MethodeInlineElementSize(
    public val width: TextUnit,
    public val height: TextUnit,
    public val verticalAlign: PlaceholderVerticalAlign = PlaceholderVerticalAlign.Center,
) {
    init {
        require((width.isSp || width.isEm) && width.value.isFinite() && width.value > 0)
        require((height.isSp || height.isEm) && height.value.isFinite() && height.value > 0)
    }
    internal fun placeholder(): Placeholder = Placeholder(width, height, verticalAlign)
}

/** Styles for supported marks, merged in bold, italic, code, link order. */
@ExperimentalMethodeRichTextApi
@Immutable
public data class MethodeMarkStyles(
    public val bold: SpanStyle = SpanStyle(fontWeight = FontWeight.Bold),
    public val italic: SpanStyle = SpanStyle(fontStyle = FontStyle.Italic),
    public val link: SpanStyle = SpanStyle(color = MethodeEditorDefaults.linkColor, textDecoration = TextDecoration.Underline),
    public val inlineCode: SpanStyle = SpanStyle(fontFamily = FontFamily.Monospace, background = MethodeEditorDefaults.codeBackgroundColor),
)

internal class RichChipRenderer(
    val size: (ChipNode) -> MethodeInlineElementSize,
    val content: @Composable (ChipNode, InlineElementContext) -> Unit,
)

/** Immutable chip renderer registry. Serialization and insertion remain limited to ChipNode. */
@ExperimentalMethodeRichTextApi
public class MethodeRichTextInlineContent internal constructor(
    private val defaultChip: RichChipRenderer?,
    private val byType: Map<TypeId, RichChipRenderer>,
) {
    internal fun renderer(chip: ChipNode): RichChipRenderer? = byType[chip.chipType] ?: defaultChip
}

/** Builder with a fallback chip renderer and optional overrides by chipType. */
@ExperimentalMethodeRichTextApi
public class MethodeRichTextInlineContentBuilder internal constructor() {
    private var defaultChip: RichChipRenderer? = null
    private val byType = mutableMapOf<TypeId, RichChipRenderer>()

    /** Registers passive content with an explicit size contract. */
    public fun chip(
        size: (ChipNode) -> MethodeInlineElementSize,
        chipType: TypeId? = null,
        content: @Composable (ChipNode, InlineElementContext) -> Unit,
    ) {
        val renderer = RichChipRenderer(size, content)
        if (chipType == null) defaultChip = renderer else byType[chipType] = renderer
    }

    /** Registers chips sharing the same reserved size. */
    public fun chip(
        size: MethodeInlineElementSize,
        chipType: TypeId? = null,
        content: @Composable (ChipNode, InlineElementContext) -> Unit,
    ): Unit = chip({ size }, chipType, content)

    internal fun build(): MethodeRichTextInlineContent = MethodeRichTextInlineContent(defaultChip, byType.toMap())
}

/** Builds a registry; unregistered chips use a built-in renderer measured with the actual font. */
@ExperimentalMethodeRichTextApi
public fun richTextInlineContent(block: MethodeRichTextInlineContentBuilder.() -> Unit): MethodeRichTextInlineContent =
    MethodeRichTextInlineContentBuilder().apply(block).build()

internal data class RichChipPosition(val offset: Int, val chip: ChipNode)
internal data class RichTextProjection(val text: AnnotatedString, val chips: List<RichChipPosition>)

/** Splices transient IME text into the canonical marked stream without inventing chip nodes. */
internal fun richTextProjection(
    content: List<RichTextNode>,
    value: TextFieldValue,
    styles: MethodeMarkStyles,
    singleLine: Boolean,
): RichTextProjection {
    val positions = mutableListOf<RichChipPosition>()
    val canonical = buildAnnotatedString {
        content.forEach { node -> when (node) {
            is ChipNode -> { positions += RichChipPosition(length, node); append('\uFFFC') }
            is TextNode -> {
                val start = length
                append(node.text)
                var style = SpanStyle()
                if (Bold in node.marks) style = style.merge(styles.bold)
                if (Italic in node.marks) style = style.merge(styles.italic)
                if (InlineCode in node.marks) style = style.merge(styles.inlineCode)
                node.marks.filterIsInstance<Link>().firstOrNull()?.let {
                    style = style.merge(styles.link)
                    addStringAnnotation("URL", it.href, start, length)
                }
                addStyle(style, start, length)
            }
            else -> Unit
        } }
    }
    val (start, oldEnd, newEnd) = richTextDelta(canonical.text, value.text)
    val projected = buildAnnotatedString {
        append(canonical.subSequence(0, start))
        append(value.text.substring(start, newEnd))
        append(canonical.subSequence(oldEnd, canonical.length))
    }
    val chips = positions.mapNotNull { position -> when {
        position.offset < start -> position
        position.offset >= oldEnd -> position.copy(offset = position.offset + newEnd - oldEnd)
        else -> null
    } }
    // Same UTF-16 length, so selection and IME offsets stay identical in singleLine mode.
    val display = if (singleLine) buildAnnotatedString {
        var from = 0
        projected.text.forEachIndexed { index, char -> if (char == '\n' || char == '\r') {
            append(projected.subSequence(from, index))
            append(' ')
            from = index + 1
        } }
        append(projected.subSequence(from, projected.length))
    } else projected
    return RichTextProjection(display, chips)
}

internal fun richTextDelta(old: String, next: String): Triple<Int, Int, Int> {
    var start = 0
    while (start < old.length && start < next.length && old[start] == next[start]) start++
    if (start > 0 && start < old.length && old[start].isLowSurrogate() && old[start - 1].isHighSurrogate()) start--
    var oldEnd = old.length
    var newEnd = next.length
    while (oldEnd > start && newEnd > start && old[oldEnd - 1] == next[newEnd - 1]) { oldEnd--; newEnd-- }
    if (oldEnd < old.length && oldEnd > 0 && old[oldEnd].isLowSurrogate() && old[oldEnd - 1].isHighSurrogate()) { oldEnd++; newEnd++ }
    return Triple(start, oldEnd, newEnd)
}

/** One source of geometry for drawing, pointer hit testing, navigation and IME anchoring. */
internal class RichTextFieldGeometry(val layout: TextLayoutResult, val chips: List<RichChipPosition>) {
    fun offsetAt(point: Offset): Int {
        chips.forEachIndexed { index, chip ->
            val rect = layout.placeholderRects.getOrNull(index)
            if (rect != null && rect.contains(point)) {
                val rtl = layout.getBidiRunDirection(chip.offset) == ResolvedTextDirection.Rtl
                return chip.offset + if ((point.x >= rect.center.x) xor rtl) 1 else 0
            }
        }
        return layout.getOffsetForPosition(point)
    }

    fun caret(offset: Int): Rect {
        val safe = offset.coerceIn(0, layout.layoutInput.text.length)
        // Prefer the following chip at a wrap, matching the leading edge of the new line.
        val index = chips.indexOfFirst { it.offset == safe }.takeIf { it >= 0 }
            ?: chips.indexOfFirst { it.offset + 1 == safe }.takeIf { it >= 0 }
        if (index != null) layout.placeholderRects.getOrNull(index)?.let { rect ->
            val chip = chips[index]
            val rtl = layout.getBidiRunDirection(chip.offset) == ResolvedTextDirection.Rtl
            val x = if ((safe == chip.offset) xor rtl) rect.left else rect.right
            val line = layout.getLineForOffset(chip.offset)
            return Rect(x, layout.getLineTop(line), x + 1f, layout.getLineBottom(line))
        }
        return layout.getCursorRect(safe)
    }
}
