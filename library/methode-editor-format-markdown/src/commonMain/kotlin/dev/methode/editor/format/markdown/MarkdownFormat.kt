package dev.methode.editor.format.markdown

import dev.methode.editor.core.AllowAllPolicy
import dev.methode.editor.core.Bold
import dev.methode.editor.core.BulletListNode
import dev.methode.editor.core.ChipNode
import dev.methode.editor.core.CodeBlockNode
import dev.methode.editor.core.CompiledSchema
import dev.methode.editor.core.DiagnosticCode
import dev.methode.editor.core.DocumentConstraints
import dev.methode.editor.core.DocumentId
import dev.methode.editor.core.DocumentNode
import dev.methode.editor.core.DocumentPolicy
import dev.methode.editor.core.DividerNode
import dev.methode.editor.core.ExtensionTextNode
import dev.methode.editor.core.HeadingNode
import dev.methode.editor.core.InlineCode
import dev.methode.editor.core.Italic
import dev.methode.editor.core.Link
import dev.methode.editor.core.ListItemNode
import dev.methode.editor.core.Mark
import dev.methode.editor.core.NodeId
import dev.methode.editor.core.OrderedListNode
import dev.methode.editor.core.ParagraphNode
import dev.methode.editor.core.QuoteNode
import dev.methode.editor.core.RichTextDocument
import dev.methode.editor.core.RichTextNode
import dev.methode.editor.core.RichTextSchemas
import dev.methode.editor.core.TableCell
import dev.methode.editor.core.TableColumnAlignment
import dev.methode.editor.core.TableNode
import dev.methode.editor.core.TableRow
import dev.methode.editor.core.TextNode
import dev.methode.editor.core.TodoNode
import dev.methode.editor.core.ToggleNode
import dev.methode.editor.core.TypeId
import dev.methode.editor.core.validate
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.parser.MarkdownParser

/** Behavior used when a Markdown construct cannot be represented in the schema. */
public enum class MarkdownLossMode {
    /** Fail the conversion on the first lossy construct. */
    REJECT,
    /** Preserve unsupported constructs as literal text when possible. */
    SIMPLIFY,
}

/** Limits and loss behavior for Markdown conversion. */
public data class MarkdownPolicy(
    public val lossMode: MarkdownLossMode = MarkdownLossMode.REJECT,
    public val constraints: DocumentConstraints = DocumentConstraints(maxCharacters = 100_000, maxDepth = 64),
    public val allowedLinkSchemes: Set<String> = setOf("http", "https", "mailto"),
    public val documentPolicy: DocumentPolicy = AllowAllPolicy,
)

/** Outcome state for a Markdown conversion. */
public enum class MarkdownFormatStatus { SUCCESS, SIMPLIFIED, FAILURE }

/** Optional UTF-16 input range for an import diagnostic. */
public data class MarkdownSourceRange(public val start: Int, public val endExclusive: Int)

/** A conversion diagnostic. Import locations use UTF-16 source offsets; export locations use node IDs or field paths. */
public data class MarkdownDiagnostic(
    public val code: DiagnosticCode,
    public val message: String,
    public val sourceRange: MarkdownSourceRange? = null,
    public val nodeId: NodeId? = null,
    public val path: String? = null,
)

/** Result returned by [MarkdownFormat.decode]. */
public data class MarkdownDecodeResult(
    public val document: RichTextDocument?,
    public val status: MarkdownFormatStatus,
    public val diagnostics: List<MarkdownDiagnostic> = emptyList(),
)

/** Result returned by [MarkdownFormat.encode]. */
public data class MarkdownEncodeResult(
    public val markdown: String?,
    public val status: MarkdownFormatStatus,
    public val diagnostics: List<MarkdownDiagnostic> = emptyList(),
)

/** CommonMark and GFM adapter backed by JetBrains Markdown's AST parser. */
public object MarkdownFormat {
    /** Stable format identifier. */
    public const val id: String = "text/markdown; flavor=GFM"

    /** Parses supported Markdown and validates the resulting document against [schema]. */
    public fun decode(
        source: String,
        documentId: DocumentId,
        schema: CompiledSchema = RichTextSchemas.compiled,
        policy: MarkdownPolicy = MarkdownPolicy(),
    ): MarkdownDecodeResult {
        if (source.length > policy.constraints.maxCharacters) return failure(
            DiagnosticCode.MAX_CHARACTERS, "Markdown input exceeds the configured character limit.",
            MarkdownSourceRange(0, source.length),
        )
        val estimatedDepth = source.lineSequence().maxOfOrNull { line ->
            val quoteDepth = Regex("^ {0,3}(?:> ?)+").find(line)?.value?.count { it == '>' } ?: 0
            val indentation = line.takeWhile { it == ' ' }.length
            val hasListMarker = Regex("^\\s*(?:[-+*]|\\d+[.)])\\s+").containsMatchIn(line)
            quoteDepth + if (hasListMarker) indentation / 2 + 1 else 0
        } ?: 0
        if (estimatedDepth > policy.constraints.maxDepth) return failure(
            DiagnosticCode.MAX_DEPTH, "Markdown nesting exceeds the configured depth limit.",
            MarkdownSourceRange(0, source.length),
        )
        val normalizedBuilder = StringBuilder(source.length)
        val normalizedOffsets = mutableListOf<Int>()
        var sourceIndex = 0
        while (sourceIndex < source.length) {
            normalizedOffsets += sourceIndex
            if (source[sourceIndex] == '\r') {
                normalizedBuilder.append('\n')
                sourceIndex += if (source.getOrNull(sourceIndex + 1) == '\n') 2 else 1
            } else {
                normalizedBuilder.append(source[sourceIndex++])
            }
        }
        normalizedOffsets += source.length
        val normalized = normalizedBuilder.toString()
        val tree = try {
            MarkdownParser(GFMFlavourDescriptor()).buildMarkdownTreeFromString(normalized)
        } catch (error: Exception) {
            return failure(DiagnosticCode.INVALID_FIELD, error.message ?: "Markdown parsing failed.")
        }
        val decoder = Decoder(normalized, policy)
        val blocks = decoder.blocks(tree.children, 1)
        if (decoder.hasErrors && policy.lossMode == MarkdownLossMode.REJECT) {
            return MarkdownDecodeResult(null, MarkdownFormatStatus.FAILURE, decoder.diagnosticsInSource(normalizedOffsets))
        }
        val document = RichTextDocument(documentId, schema.ref, DocumentNode(blocks))
        val validation = document.validate(schema, policy.constraints, policy.documentPolicy)
        if (!validation.isValid) {
            val diagnostics = validation.diagnostics.map { MarkdownDiagnostic(it.code, it.message, path = it.path) }
            return MarkdownDecodeResult(null, MarkdownFormatStatus.FAILURE, decoder.diagnosticsInSource(normalizedOffsets) + diagnostics)
        }
        return MarkdownDecodeResult(document, decoder.status, decoder.diagnosticsInSource(normalizedOffsets))
    }

    /** Validates and serializes a document as CommonMark plus GFM tables and task lists. */
    public fun encode(
        document: RichTextDocument,
        schema: CompiledSchema = RichTextSchemas.compiled,
        policy: MarkdownPolicy = MarkdownPolicy(),
    ): MarkdownEncodeResult {
        val validation = document.validate(schema, policy.constraints, policy.documentPolicy)
        if (!validation.isValid) return MarkdownEncodeResult(
            null, MarkdownFormatStatus.FAILURE,
            validation.diagnostics.map { MarkdownDiagnostic(it.code, it.message, nodeId = it.nodeId, path = it.path) },
        )
        val encoder = Encoder(policy)
        val markdown = encoder.blocks(document.root.content, "root", 1).joinToString("\n\n").let {
            if (it.isEmpty()) "" else "$it\n"
        }
        if (encoder.hasErrors && policy.lossMode == MarkdownLossMode.REJECT) {
            return MarkdownEncodeResult(null, MarkdownFormatStatus.FAILURE, encoder.diagnostics)
        }
        // Reparse the emitted value and compare content, shape and marks, ignoring generated IDs.
        if (!encoder.hasErrors) {
            val roundTrip = decode(markdown, document.id, schema, policy.copy(lossMode = MarkdownLossMode.REJECT))
            if (roundTrip.document == null || signature(roundTrip.document.root) != signature(document.root)) {
                val diagnostic = MarkdownDiagnostic(
                    DiagnosticCode.INVALID_FIELD,
                    "Markdown export does not preserve the document's semantic content.",
                    path = "root",
                )
                return MarkdownEncodeResult(null, MarkdownFormatStatus.FAILURE, encoder.diagnostics + diagnostic)
            }
        }
        return MarkdownEncodeResult(markdown, encoder.status, encoder.diagnostics)
    }

    private class Decoder(private val source: String, private val policy: MarkdownPolicy) {
        val diagnostics = mutableListOf<MarkdownDiagnostic>()
        var hasErrors = false
        var status = MarkdownFormatStatus.SUCCESS
            private set
        private var nextId = 0
        private fun id(): NodeId = NodeId("md-${nextId++}")

        fun diagnosticsInSource(offsets: List<Int>): List<MarkdownDiagnostic> = diagnostics.map { diagnostic ->
            val range = diagnostic.sourceRange ?: return@map diagnostic
            diagnostic.copy(sourceRange = MarkdownSourceRange(
                offsets.getOrElse(range.start.coerceIn(0, offsets.lastIndex)) { source.length },
                offsets.getOrElse(range.endExclusive.coerceIn(0, offsets.lastIndex)) { source.length },
            ))
        }

        fun blocks(nodes: List<ASTNode>, depth: Int, baseOffset: Int = 0, textSource: String = source): List<RichTextNode> {
            if (depth > policy.constraints.maxDepth) {
                lose(DiagnosticCode.MAX_DEPTH, "Markdown nesting exceeds the configured depth.", baseOffset, baseOffset + textSource.length)
                return emptyList()
            }
            return nodes.filter { node ->
                if (node.endOffset <= node.startOffset) return@filter false
                val kind = node.type.toString().substringAfterLast(':').substringAfterLast('.')
                if (kind == "EOL") return@filter false
                if (kind == "WHITE_SPACE") {
                    val start = node.startOffset.coerceIn(0, textSource.length)
                    val end = node.endOffset.coerceIn(start, textSource.length)
                    return@filter !textSource.substring(start, end).isBlank()
                }
                true
            }.mapNotNull { node ->
                val localStart = node.startOffset.coerceIn(0, textSource.length)
                val localEnd = node.endOffset.coerceIn(localStart, textSource.length)
                val start = (localStart + baseOffset).coerceIn(0, source.length)
                val end = (localEnd + baseOffset).coerceIn(start, source.length)
                val raw = textSource.substring(localStart, localEnd).trimEnd('\n')
                val kind = node.type.toString().substringAfterLast(':').substringAfterLast('.')
                when {
                    kind == "PARAGRAPH" -> ParagraphNode(id(), inline(raw, start))
                    kind.startsWith("ATX_") || kind.startsWith("SETEXT_") -> {
                        val level = kind.substringAfter('_').takeWhile(Char::isDigit).toIntOrNull()?.coerceIn(1, 6) ?: 1
                        val headingLine = raw.lineSequence().firstOrNull().orEmpty()
                        val prefix = if (kind.startsWith("ATX_")) Regex("^ {0,3}#{1,6}[ \\t]+").find(headingLine)?.value.orEmpty() else ""
                        val headingSource = if (kind.startsWith("SETEXT_")) {
                            raw.lineSequence().toList().dropLast(1).joinToString("\n")
                        } else {
                            headingLine
                        }
                        val content = headingSource.removePrefix(prefix).replace(Regex("[ \\t]+#+[ \\t]*$"), "")
                        HeadingNode(id(), level, inline(content, start + prefix.length))
                    }
                    kind == "HORIZONTAL_RULE" || kind == "HR" -> DividerNode(id())
                    kind == "CODE_FENCE" || kind == "CODE_BLOCK" -> code(raw)
                    kind == "BLOCK_QUOTE" -> quote(raw, depth, start)
                    kind == "UNORDERED_LIST" || kind == "ORDERED_LIST" -> list(raw, kind == "ORDERED_LIST", depth + 1, start)
                    kind == "TABLE" -> table(raw, start)
                    else -> {
                        lose(DiagnosticCode.INVALID_FIELD, "Unsupported Markdown construct '$kind'.", start, end)
                        if (policy.lossMode == MarkdownLossMode.SIMPLIFY) ParagraphNode(id(), listOf(TextNode(raw))) else null
                    }
                }
            }
        }

        private fun quote(raw: String, depth: Int, baseOffset: Int): QuoteNode {
            val inner = raw.lineSequence().map { it.replaceFirst(Regex("^\\s{0,3}> ?"), "") }
                .joinToString("\n")
            val innerTree = MarkdownParser(GFMFlavourDescriptor()).buildMarkdownTreeFromString(inner)
            val offset = baseOffset + raw.indexOf('>').let { if (it < 0) 0 else it + 1 }
            val children = blocks(innerTree.children, depth + 1, offset, inner).filterIsInstance<dev.methode.editor.core.BlockNode>()
            return QuoteNode(id(), children)
        }

        private fun code(raw: String): CodeBlockNode {
            val lines = raw.split('\n')
            val opening = lines.firstOrNull().orEmpty()
            val fence = Regex("^\\s{0,3}(`{3,}|~{3,})(.*)$").matchEntire(opening)
            val language = fence?.groupValues?.get(2)?.trim()?.takeIf(String::isNotEmpty)
            val fenceText = fence?.groupValues?.get(1).orEmpty()
            val closingLine = lines.lastOrNull().orEmpty()
            val closingIndent = closingLine.takeWhile { it == ' ' }.length
            val closingRun = closingLine.drop(closingIndent).takeWhile { it == fenceText.firstOrNull() }.length
            val hasClosingFence = fence != null && lines.size >= 2 && closingIndent <= 3 &&
                closingRun >= fenceText.length && closingLine.drop(closingIndent + closingRun).isBlank()
            val content = if (fence != null && lines.size >= 2) {
                lines.drop(1).let { body -> (if (hasClosingFence) body.dropLast(1) else body).joinToString("\n") }
            } else raw
            return CodeBlockNode(id(), listOf(TextNode(content)), language)
        }

        private data class ListMarker(
            val indent: Int,
            val marker: String,
            val padding: String,
            val content: String,
            val ordered: Boolean,
        )

        private fun listMarker(line: String): ListMarker? {
            val match = Regex("^( {0,3})([-+*]|\\d+[.)])([ \\t]+)(.*)$").matchEntire(line) ?: return null
            val marker = match.groupValues[2]
            return ListMarker(
                indent = match.groupValues[1].length,
                marker = marker,
                padding = match.groupValues[3],
                content = match.groupValues[4],
                ordered = marker.first().isDigit(),
            )
        }

        private fun list(raw: String, ordered: Boolean, depth: Int, baseOffset: Int = 0): RichTextNode {
            val lines = raw.trimEnd('\n').lines()
            val firstMarker = lines.firstNotNullOfOrNull(::listMarker)
            val baseIndent = firstMarker?.indent ?: 0
            val items = mutableListOf<ListItemNode>()
            var startNumber = firstMarker?.marker?.dropLast(1)?.toIntOrNull() ?: 1
            var index = 0

            while (index < lines.size) {
                while (index < lines.size && lines[index].isBlank()) index++
                if (index >= lines.size) break
                val marker = listMarker(lines[index]) ?: break
                if (marker.indent != baseIndent || marker.ordered != ordered) break
                val markerLine = index
                val contentIndent = marker.indent + marker.marker.length + marker.padding.length
                val itemLines = mutableListOf(marker.content)
                index++

                while (index < lines.size) {
                    val line = lines[index]
                    val nextMarker = listMarker(line)
                    if (nextMarker != null && nextMarker.indent <= baseIndent) break
                    if (line.isBlank()) {
                        var nextNonBlank = index + 1
                        while (nextNonBlank < lines.size && lines[nextNonBlank].isBlank()) nextNonBlank++
                        if (nextNonBlank == lines.size) break
                        val followingMarker = listMarker(lines[nextNonBlank])
                        val followingIndent = lines[nextNonBlank].takeWhile { it == ' ' }.length
                        if ((followingMarker != null && followingMarker.indent <= baseIndent) ||
                            (followingMarker == null && followingIndent < contentIndent)) break
                        itemLines += ""
                        index++
                        continue
                    }

                    val indent = line.takeWhile { it == ' ' }.length
                    if (indent >= contentIndent) {
                        itemLines += line.drop(contentIndent)
                        index++
                    } else if (nextMarker == null && itemLines.lastOrNull()?.isNotBlank() == true) {
                        // CommonMark permits a lazy continuation of an open paragraph.
                        itemLines += line.trimStart()
                        index++
                    } else {
                        break
                    }
                }

                val itemOffset = baseOffset + lines.take(markerLine).sumOf { it.length + 1 } + contentIndent
                val children = mutableListOf<RichTextNode>()
                val setextUnderline = Regex("^ {0,3}(?:=+|-+)\\s*$")
                val startsParagraph = itemLines.firstOrNull()?.let { first ->
                    first.takeWhile(Char::isWhitespace).length < 4 &&
                        !startsBlock(first) && !setextUnderline.matches(first)
                } == true
                val setextUnderlineIndex = if (startsParagraph) {
                    itemLines.drop(1)
                        .takeWhile { it.isNotBlank() && !startsBlock(it) }
                        .indexOfFirst(setextUnderline::matches)
                        .takeIf { it >= 0 }
                        ?.plus(1)
                } else {
                    null
                }
                val task = Regex("^\\[([ xX])\\]\\s*(.*)$")
                    .matchEntire(itemLines.firstOrNull().orEmpty())
                    .takeUnless { setextUnderlineIndex != null }
                if (setextUnderlineIndex != null) {
                    val headingText = itemLines.take(setextUnderlineIndex).joinToString("\n")
                    val level = if (itemLines[setextUnderlineIndex].trimStart().startsWith('=')) 1 else 2
                    children += HeadingNode(id(), level, inline(headingText, itemOffset))
                    val following = itemLines.drop(setextUnderlineIndex + 1)
                    if (following.any(String::isNotBlank)) {
                        val followingOffset = itemOffset + itemLines.take(setextUnderlineIndex + 1).sumOf { it.length + 1 }
                        children += parseItemBlocks(following, depth + 1, followingOffset)
                    }
                } else if (task != null) {
                    val taskText = task.groupValues[2]
                    val rest = itemLines.drop(1)
                    val continuation = rest.takeWhile { it.isNotBlank() && !startsBlock(it) }
                    val todoText = (listOf(taskText) + continuation).joinToString("\n")
                    children += TodoNode(id(), inline(todoText, itemOffset + 4), task.groupValues[1].lowercase() == "x")
                    val following = rest.drop(continuation.size)
                    if (following.any(String::isNotBlank)) {
                        val followingOffset = itemOffset + itemLines.first().length + 1 +
                            continuation.sumOf { it.length + 1 }
                        children += parseItemBlocks(following, depth + 1, followingOffset)
                    }
                } else if (itemLines.any(String::isNotBlank)) {
                    children += parseItemBlocks(itemLines, depth + 1, itemOffset)
                }

                items += ListItemNode(id(), children)
                if (items.size == 1 && ordered) startNumber = marker.marker.dropLast(1).toIntOrNull() ?: 1
            }
            return if (ordered) OrderedListNode(id(), items, startNumber) else BulletListNode(id(), items)
        }

        private fun parseItemBlocks(lines: List<String>, depth: Int, baseOffset: Int): List<RichTextNode> {
            val inner = lines.joinToString("\n")
            val tree = MarkdownParser(GFMFlavourDescriptor()).buildMarkdownTreeFromString(inner)
            return blocks(tree.children, depth, baseOffset, inner)
        }

        private fun startsBlock(line: String): Boolean = Regex(
            "^ {0,3}(?:#{1,6}[ \\t]+|>|[-+*][ \\t]+|\\d+[.)][ \\t]+|(?:`{3,}|~{3,}))",
        ).containsMatchIn(line)

        private fun table(raw: String, baseOffset: Int): TableNode {
            val lines = raw.lines().dropLastWhile(String::isBlank)
            val delimiter = Regex("^\\s*\\|?\\s*:?-{3,}:?\\s*(?:\\|\\s*:?-{3,}:?\\s*)*\\|?\\s*$")
            if (lines.size < 2 || !delimiter.matches(lines[1])) {
                lose(DiagnosticCode.INVALID_FIELD, "Malformed GFM table.", baseOffset, baseOffset + raw.length)
                return TableNode(id())
            }
            val headerWidth = splitCells(lines.first()).size.coerceAtLeast(1)
            val delimiterOffset = baseOffset + raw.lines().take(1).sumOf { it.length + 1 }
            val alignments = splitCells(lines[1]).take(headerWidth).map { cell ->
                val value = cell.trim()
                when {
                    value.startsWith(':') && value.endsWith(':') -> TableColumnAlignment.CENTER
                    value.endsWith(':') -> TableColumnAlignment.RIGHT
                    else -> TableColumnAlignment.LEFT
                }
            }.let { it + List(headerWidth - it.size) { TableColumnAlignment.LEFT } }
            val dataLineIndices = listOf(0) + (2 until lines.size).toList()
            val rows = dataLineIndices.map { lineIndex ->
                val line = lines[lineIndex]
                val foundOffset = raw.lines().take(lineIndex).sumOf { it.length + 1 }
                val rowOffset = baseOffset + foundOffset
                val parsed = splitCells(line).take(headerWidth).toMutableList()
                while (parsed.size < headerWidth) parsed += ""
                var searchOffset = 0
                val cells = parsed.map { cell ->
                    val value = cell.trim()
                    val localOffset = line.indexOf(value, searchOffset).takeIf { it >= 0 } ?: searchOffset
                    searchOffset = (localOffset + value.length + 1).coerceAtMost(line.length)
                    val cellOffset = rowOffset + localOffset
                    TableCell(listOf(ParagraphNode(id(), inline(value, cellOffset))))
                }
                TableRow(cells)
            }
            return TableNode(id(), rows, hasHeader = true, alignments = alignments)
        }

        private fun splitCells(line: String): List<String> = line.trim().removePrefix("|").removeSuffix("|")
            .split(Regex("(?<!\\\\)\\|")).map { it.replace("\\|", "|") }

        private fun inline(text: String, baseOffset: Int = 0, depth: Int = 1): List<RichTextNode> {
            if (depth > minOf(policy.constraints.maxDepth, 256)) {
                lose(DiagnosticCode.MAX_DEPTH, "Inline Markdown nesting exceeds the configured depth.", baseOffset, baseOffset + text.length)
                return if (policy.lossMode == MarkdownLossMode.SIMPLIFY) listOf(TextNode(text)) else emptyList()
            }
            val result = mutableListOf<RichTextNode>()
            Regex("~~[^~]+~~|<[^>]+>").findAll(text).forEach { match ->
                lose(DiagnosticCode.INVALID_FIELD, "Unsupported inline Markdown construct.", baseOffset + match.range.first, baseOffset + match.range.last + 1)
            }
            val token = Regex("""(?<!\\)(!\[[^\]]*\]\([^)]*\)|\[[^\]]*\]\([^)]*\)|(`+)[\s\S]*?\2|\*\*\*[^*]+\*\*\*|___[^_]+___|\*\*[^*]+\*\*|__[^_]+__|\*[^*]+\*|_[^_]+_)""")
            var cursor = 0
            token.findAll(text).forEach { match ->
                if (match.range.first > cursor) result += TextNode(plainText(text.substring(cursor, match.range.first)))
                val value = match.value
                when {
                    value.startsWith("![") -> {
                        lose(DiagnosticCode.INVALID_FIELD, "Images are not representable as rich text.", baseOffset + match.range.first, baseOffset + match.range.last + 1)
                        if (policy.lossMode == MarkdownLossMode.SIMPLIFY) result += TextNode(value)
                    }
                    value.startsWith("[") -> {
                        val parsed = Regex("^\\[([^]]*)]\\((<[^>]*>|[^ )]*)(?:\\s+['\"](.*?)['\"])?\\)$").matchEntire(value)
                        if (parsed == null) result += TextNode(value) else {
                            val href = parsed.groupValues[2].removePrefix("<").removeSuffix(">")
                            if (!safeLink(href)) {
                                lose(DiagnosticCode.INVALID_LINK, "Unsafe link destination.", baseOffset + match.range.first, baseOffset + match.range.last + 1)
                                if (policy.lossMode == MarkdownLossMode.SIMPLIFY) result += TextNode(value)
                            }
                            else {
                                val labelStart = baseOffset + match.range.first + 1
                                result += inline(parsed.groupValues[1], labelStart, depth + 1).map { child ->
                                    if (child is TextNode) child.copy(marks = child.marks + Link(href, parsed.groupValues[3].ifEmpty { null })) else child
                                }
                            }
                        }
                    }
                    value.startsWith('`') -> {
                        val ticks = value.takeWhile { it == '`' }
                        var codeText = value.removePrefix(ticks).removeSuffix(ticks)
                        if (codeText.startsWith(' ') && codeText.endsWith(' ') && codeText.isNotBlank()) codeText = codeText.substring(1, codeText.length - 1)
                        result += TextNode(codeText, listOf(InlineCode))
                    }
                    value.startsWith("***") || value.startsWith("___") -> result += inline(value.substring(3, value.length - 3), baseOffset + match.range.first + 3, depth + 1).map { child ->
                        if (child is TextNode) child.copy(marks = child.marks + Bold + Italic) else child
                    }
                    value.startsWith("**") || value.startsWith("__") -> result += inline(value.substring(2, value.length - 2), baseOffset + match.range.first + 2, depth + 1).map { child ->
                        if (child is TextNode) child.copy(marks = child.marks + Bold) else child
                    }
                    else -> result += inline(value.substring(1, value.length - 1), baseOffset + match.range.first + 1, depth + 1).map { child ->
                        if (child is TextNode) child.copy(marks = child.marks + Italic) else child
                    }
                }
                cursor = match.range.last + 1
            }
            if (cursor < text.length) result += TextNode(plainText(text.substring(cursor)))
            if (result.isEmpty()) result += TextNode("")
            return result
        }

        private fun safeLink(href: String): Boolean {
            val scheme = href.substringBefore(':', "").lowercase()
            return !href.startsWith("//") && (scheme.isEmpty() || scheme in policy.allowedLinkSchemes)
        }

        private fun unescape(value: String): String = buildString(value.length) {
            var index = 0
            while (index < value.length) {
                val current = value[index]
                val next = value.getOrNull(index + 1)
                if (current == '\\' && next != null && next.isAsciiPunctuation()) {
                    append(next)
                    index += 2
                } else {
                    append(current)
                    index++
                }
            }
        }

        private fun Char.isAsciiPunctuation(): Boolean = code in 33..47 || code in 58..64 ||
            code in 91..96 || code in 123..126

        private fun plainText(value: String): String = buildString(value.length) {
            var cursor = 0
            while (cursor < value.length) {
                val lineEnd = value.indexOf('\n', cursor)
                if (lineEnd < 0) {
                    append(unescape(value.substring(cursor)))
                    break
                }

                val line = value.substring(cursor, lineEnd)
                val backslashes = line.takeLastWhile { it == '\\' }.length
                val trailingWhitespace = if (backslashes == 0) {
                    line.takeLastWhile { it == ' ' || it == '\t' }.length
                } else {
                    0
                }
                val markerStart = lineEnd - maxOf(backslashes, trailingWhitespace)
                append(unescape(value.substring(cursor, markerStart)))
                when {
                    backslashes > 0 -> {
                        repeat(backslashes / 2) { append('\\') }
                        append(if (backslashes % 2 == 1) '\n' else ' ')
                    }
                    trailingWhitespace >= 2 -> append('\n')
                    else -> append(' ')
                }

                cursor = lineEnd + 1
                while (cursor < value.length && (value[cursor] == ' ' || value[cursor] == '\t')) cursor++
            }
        }

        private fun lose(code: DiagnosticCode, message: String, start: Int, end: Int) {
            hasErrors = true
            if (policy.lossMode == MarkdownLossMode.SIMPLIFY) status = MarkdownFormatStatus.SIMPLIFIED
            diagnostics += MarkdownDiagnostic(code, message, MarkdownSourceRange(start.coerceAtLeast(0), end.coerceAtLeast(start)))
        }
    }

    private class Encoder(private val policy: MarkdownPolicy) {
        val diagnostics = mutableListOf<MarkdownDiagnostic>()
        var hasErrors = false
        var status = MarkdownFormatStatus.SUCCESS
            private set

        fun blocks(nodes: List<RichTextNode>, path: String, depth: Int): List<String> = nodes.mapIndexedNotNull { index, node ->
            val field = "$path[$index]"
            if (depth > policy.constraints.maxDepth) {
                lose(DiagnosticCode.MAX_DEPTH, "Document nesting exceeds the configured depth.", node, field)
                return@mapIndexedNotNull textProjection(node)
            }
            when (node) {
                is ParagraphNode -> inlines(node.content, field)
                is HeadingNode -> "${"#".repeat(node.level.coerceIn(1, 6))} ${inlines(node.content, "$field.content")}" 
                is QuoteNode -> blocks(node.children, "$field.children", depth + 1).joinToString("\n\n").lines().joinToString("\n") { "> $it" }
                is BulletListNode -> node.items.map { renderListItem(it, "- ", "$field.item", depth) }.joinToString("\n")
                is OrderedListNode -> node.items.mapIndexed { i, item -> renderListItem(item, "${node.start + i}. ", "$field.item[$i]", depth) }.joinToString("\n")
                is TodoNode -> "- [${if (node.checked) "x" else " "}] ${inlines(node.content, "$field.content")}" 
                is CodeBlockNode -> {
                    val text = node.content.filterIsInstance<TextNode>().joinToString("") { it.text }
                    val fence = "`".repeat(maxOf(3, longestRun(text, '`') + 1))
                    "$fence${node.language.orEmpty()}\n$text\n$fence"
                }
                is DividerNode -> "---"
                is TableNode -> table(node, field)
                is ListItemNode -> blocks(node.content, field, depth + 1).joinToString("\n")
                else -> {
                    lose(DiagnosticCode.INVALID_FIELD, "Node cannot be represented in Markdown.", node, field)
                    textProjection(node)
                }
            }
        }

        private fun table(table: TableNode, path: String): String {
            if (table.rows.isEmpty()) return ""
            if (!table.hasHeader) {
                lose(
                    DiagnosticCode.INVALID_FIELD,
                    if (policy.lossMode == MarkdownLossMode.SIMPLIFY) "A table without a header was exported using its first row as the header." else "GFM tables require a header row.",
                    table,
                    path,
                )
            }
            val rows = table.rows.map { row -> row.cells.map { cell -> cell.blocks.joinToString(" ") { block ->
                when (block) {
                    is ParagraphNode -> inlines(block.content, "$path.cell")
                    else -> { lose(DiagnosticCode.INVALID_FIELD, "Table cells can contain only inline text.", block, path); textProjection(block).orEmpty() }
                }
            } } }
            val width = rows.maxOfOrNull(List<String>::size) ?: 0
            if (width == 0) return ""
            val fixed = rows.map { it + List(width - it.size) { "" } }
            return buildString {
                append("| ").append(fixed.first().joinToString(" | ") { escapeCell(it) }).append(" |\n")
                append("| ").append(List(width) { index ->
                    when (table.alignments.getOrElse(index) { TableColumnAlignment.LEFT }) {
                        TableColumnAlignment.LEFT -> ":---"
                        TableColumnAlignment.CENTER -> ":---:"
                        TableColumnAlignment.RIGHT -> "---:"
                    }
                }.joinToString(" | ")).append(" |")
                fixed.drop(1).forEach { append("\n| ").append(it.joinToString(" | ") { cell -> escapeCell(cell) }).append(" |") }
            }
        }

        private fun renderListItem(item: ListItemNode, marker: String, path: String, depth: Int): String {
            if (item.content.isEmpty()) return marker.trimEnd()
            val continuationIndent = " ".repeat(marker.length)
            val first = item.content.first()
            val firstText = when (first) {
                is TodoNode -> "[${if (first.checked) "x" else " "}] ${inlines(first.content, "$path.todo.content")}" 
                is ParagraphNode -> inlines(first.content, "$path.content")
                is CodeBlockNode -> indentContinuation(
                    blocks(listOf(first), path, depth + 1).joinToString("\n"),
                    continuationIndent,
                    indentFirstLine = false,
                )
                else -> blocks(listOf(first), path, depth + 1).joinToString(" ")
            }
            val following = item.content.drop(1).joinToString("\n\n") { child ->
                when (child) {
                    is BulletListNode -> child.items.joinToString("\n") { renderListItem(it, "${continuationIndent}- ", path, depth + 1) }
                    is OrderedListNode -> child.items.mapIndexed { i, nested -> renderListItem(nested, "$continuationIndent${child.start + i}. ", path, depth + 1) }.joinToString("\n")
                    else -> indentContinuation(
                        blocks(listOf(child), path, depth + 1).joinToString("\n"),
                        continuationIndent,
                    )
                }
            }
            return marker + firstText + if (following.isEmpty()) "" else "\n\n$following"
        }

        private fun indentContinuation(markdown: String, indent: String, indentFirstLine: Boolean = true): String =
            markdown.lines().mapIndexed { index, line ->
                if (indentFirstLine || index > 0) indent + line else line
            }.joinToString("\n")

        private fun inlines(nodes: List<RichTextNode>, path: String): String = buildString {
            nodes.forEachIndexed { index, node ->
                if (node !is TextNode) {
                    lose(DiagnosticCode.INVALID_FIELD, "Inline node cannot be represented in Markdown.", node, "$path[$index]")
                    append(textProjection(node).orEmpty())
                } else {
                    val marks = node.marks
                    if (marks.any { it !is Bold && it !is Italic && it !is InlineCode && it !is Link }) {
                        lose(DiagnosticCode.UNSUPPORTED_MARK, "Formatting mark cannot be represented in Markdown.", node, "$path[$index].marks")
                    }
                    val link = marks.filterIsInstance<Link>().firstOrNull()
                    if (link != null && !safeLink(link.href)) lose(DiagnosticCode.INVALID_LINK, "Unsafe link destination.", node, "$path[$index].marks.link")
                    var value = if (marks.any { it is InlineCode }) {
                        val ticks = "`".repeat(longestRun(node.text, '`') + 1)
                        val padding = if (node.text.startsWith(' ') || node.text.endsWith(' ') || node.text.startsWith('`')) " " else ""
                        "$ticks$padding${node.text}$padding$ticks"
                    } else escapeText(node.text)
                    if (marks.any { it is Bold }) value = "**$value**"
                    if (marks.any { it is Italic }) value = "*$value*"
                    if (link != null && safeLink(link.href)) {
                        val title = link.title?.let { " \"${it.replace("\"", "\\\"")}\"" }.orEmpty()
                        value = "[$value](${escapeDestination(link.href)}$title)"
                    }
                    append(value)
                }
            }
        }

        private fun safeLink(href: String): Boolean {
            val scheme = href.substringBefore(':', "").lowercase()
            return !href.startsWith("//") && (scheme.isEmpty() || scheme in policy.allowedLinkSchemes)
        }

        private fun escapeText(value: String): String = value
            .replace(Regex("([\\\\`*_{}\\[\\]<>#+.!~-])"), "\\\\$1")
            .replace("\n", "\\\n")
        private fun escapeCell(value: String): String = value
            .replace("\\\n", " ")
            .replace('\n', ' ')
            .replace("|", "\\|")
        private fun escapeDestination(value: String): String = value.replace(" ", "%20").replace("(", "%28").replace(")", "%29")
        private fun longestRun(text: String, character: Char): Int =
            Regex("${Regex.escape(character.toString())}+").findAll(text).maxOfOrNull { it.value.length } ?: 0

        private fun textProjection(node: RichTextNode): String? = when (node) {
            is ParagraphNode -> node.content.filterIsInstance<TextNode>().joinToString("") { it.text }
            is ExtensionTextNode -> node.content.filterIsInstance<TextNode>().joinToString("") { it.text }
            is HeadingNode -> node.content.filterIsInstance<TextNode>().joinToString("") { it.text }
            is TodoNode -> node.content.filterIsInstance<TextNode>().joinToString("") { it.text }
            is CodeBlockNode -> node.content.filterIsInstance<TextNode>().joinToString("") { it.text }
            is ToggleNode -> node.content.filterIsInstance<TextNode>().joinToString("") { it.text } +
                blocks(node.children, "fallback", 1).joinToString(" ")
            is ListItemNode -> blocks(node.content, "fallback", 1).joinToString(" ")
            is ChipNode -> node.label
            else -> null
        }

        private fun lose(code: DiagnosticCode, message: String, node: RichTextNode, path: String) {
            hasErrors = true
            if (policy.lossMode == MarkdownLossMode.SIMPLIFY) status = MarkdownFormatStatus.SIMPLIFIED
            diagnostics += MarkdownDiagnostic(code, message, nodeId = (node as? dev.methode.editor.core.IdentifiedNode)?.id, path = path)
        }
    }

    private fun signature(node: RichTextNode): String = when (node) {
        is DocumentNode -> "doc[${node.content.joinToString("|") { signature(it) }}]"
        is ParagraphNode -> "p:${inlineSignature(node.content)}"
        is HeadingNode -> "h${node.level}:${inlineSignature(node.content)}"
        is TodoNode -> "todo${node.checked}:${inlineSignature(node.content)}"
        is CodeBlockNode -> "code:${node.language}:${inlineSignature(node.content)}"
        is BulletListNode -> "ul[${node.items.joinToString("|") { signature(it) }}]"
        is OrderedListNode -> "ol${node.start}[${node.items.joinToString("|") { signature(it) }}]"
        is ListItemNode -> "li[${node.content.joinToString("|") { signature(it) }}]"
        is QuoteNode -> "q[${node.children.joinToString("|") { signature(it) }}]"
        is DividerNode -> "hr"
        is TableNode -> "table[${node.rows.joinToString("|") { row -> row.cells.joinToString("|") { cell -> cell.blocks.joinToString(" ") { signature(it) } } }}]"
        is TableCell -> "cell[${node.blocks.joinToString("|") { signature(it) }}]"
        is TableRow -> "row[${node.cells.joinToString("|") { signature(it) }}]"
        is TextNode -> "text:${node.text}:${node.marks.map(Mark::toString).sorted().joinToString(",")}"
        else -> node.toString()
    }

    private fun inlineSignature(nodes: List<RichTextNode>): String = nodes.joinToString("") { signature(it) }

    private fun failure(code: DiagnosticCode, message: String, range: MarkdownSourceRange? = null) =
        MarkdownDecodeResult(null, MarkdownFormatStatus.FAILURE, listOf(MarkdownDiagnostic(code, message, range)))
}
