package dev.methode.editor.core

/** A UTF-16 document position. Atomic nodes have two addressable edges. */
public sealed interface DocumentPoint {
    public data class Text(public val blockId: NodeId, public val offset: Int) : DocumentPoint
    public data class NodeBoundary(public val nodeId: NodeId, public val edge: Edge) : DocumentPoint

    public enum class Edge { BEFORE, AFTER }
}

/**
 * A virtual linear view of a document. It stores segments and materializes its
 * text projection on demand. A table is one atomic unit in the outer index;
 * [insideTable] creates its row-major editing address space.
 */
public class DocumentTextIndex(
    document: RichTextDocument,
    public val insideTable: NodeId? = null,
) {
    private sealed interface Segment {
        val id: NodeId
        val length: Int

        data class Text(override val id: NodeId, val value: String) : Segment {
            override val length: Int get() = value.length
        }
        data class Atom(override val id: NodeId) : Segment { override val length: Int = 1 }
    }

    private data class Entry(val segment: Segment, val start: Long) {
        val end: Long get() = start + segment.length
    }

    private val entries: List<Entry>
    private val byId: Map<NodeId, Entry>

    public val length: Long

    /** The text field projection. Newlines separate units; atoms use U+FFFC. */
    public val text: String by lazy {
        buildString {
            entries.forEachIndexed { index, entry ->
                if (index > 0) append('\n')
                when (val segment = entry.segment) {
                    is Segment.Text -> append(segment.value)
                    is Segment.Atom -> append('\uFFFC')
                }
            }
        }
    }

    /** Atomic units selected wholly by a range, in document order. */
    public fun atomsBetween(first: DocumentPoint, second: DocumentPoint): List<NodeId> {
        val a = globalOffset(first) ?: return emptyList()
        val b = globalOffset(second) ?: return emptyList()
        val start = minOf(a, b)
        val end = maxOf(a, b)
        return entries.filter { it.segment is Segment.Atom && it.start >= start && it.end <= end }
            .map { it.segment.id }
    }

    public fun firstTextPoint(): DocumentPoint.Text? = entries.firstNotNullOfOrNull { entry ->
        (entry.segment as? Segment.Text)?.let { DocumentPoint.Text(it.id, 0) }
    }

    public fun textPoints(): List<DocumentPoint.Text> = entries.mapNotNull { entry ->
        (entry.segment as? Segment.Text)?.let { DocumentPoint.Text(it.id, 0) }
    }

    public fun textPointAtOrAfter(offset: Long): DocumentPoint.Text? = entries.firstNotNullOfOrNull { entry ->
        if (entry.start < offset) null else (entry.segment as? Segment.Text)?.let { DocumentPoint.Text(it.id, 0) }
    }

    public fun textPointAtOrBefore(offset: Long): DocumentPoint.Text? = entries.lastOrNull {
        it.segment is Segment.Text && it.end <= offset
    }?.let { DocumentPoint.Text(it.segment.id, it.segment.length) }

    public fun nearestTextPoint(offset: Long): DocumentPoint.Text? {
        val before = entries.lastOrNull { it.segment is Segment.Text && it.end <= offset }
        if (before != null) return DocumentPoint.Text(before.segment.id, before.segment.length)
        return entries.firstNotNullOfOrNull { entry ->
            (entry.segment as? Segment.Text)?.let { DocumentPoint.Text(it.id, 0) }
        }
    }

    init {
        val segments = buildList {
            val root = if (insideTable == null) document.root else findRichTextNode(document.root, insideTable)
            require(insideTable == null || root is TableNode) { "Table was not found: $insideTable" }
            root?.let { collect(it, insideTable != null) }
        }
        var cursor = 0L
        entries = segments.mapIndexed { index, segment ->
            if (index > 0) cursor++ // A virtual boundary between adjacent units.
            Entry(segment, cursor).also { cursor += segment.length }
        }
        byId = entries.associateBy { it.segment.id }
        length = cursor
    }

    public fun contains(point: DocumentPoint): Boolean {
        val entry = byId[point.id()] ?: return false
        return when (point) {
            is DocumentPoint.Text -> entry.segment is Segment.Text && point.offset in 0..entry.segment.length &&
                safeBoundary(entry.segment.value, point.offset)
            is DocumentPoint.NodeBoundary -> entry.segment is Segment.Atom
        }
    }

    public fun globalOffset(point: DocumentPoint): Long? {
        val entry = byId[point.id()] ?: return null
        return when (point) {
            is DocumentPoint.Text -> if (contains(point)) {
                entry.start + point.offset
            } else null
            is DocumentPoint.NodeBoundary -> if (entry.segment is Segment.Atom) {
                entry.start + if (point.edge == DocumentPoint.Edge.AFTER) 1 else 0
            } else null
        }
    }

    public fun compare(first: DocumentPoint, second: DocumentPoint): Int? {
        val a = globalOffset(first) ?: return null
        val b = globalOffset(second) ?: return null
        return a.compareTo(b)
    }

    /** A separator offset maps to the preceding unit's end. */
    public fun pointAt(globalOffset: Long): DocumentPoint? {
        if (globalOffset !in 0..length) return null
        val entry = entries.lastOrNull { it.start <= globalOffset } ?: return null
        val offset = (globalOffset - entry.start).coerceAtMost(entry.segment.length.toLong()).toInt()
        if (entry.segment is Segment.Text && !safeBoundary(entry.segment.value, offset)) return null
        return entry.point(offset)
    }

    public fun next(point: DocumentPoint): DocumentPoint? {
        val entry = byId[point.id()] ?: return null
        val index = entries.indexOf(entry)
        val local = globalOffset(point)?.minus(entry.start)?.toInt() ?: return null
        return if (local < entry.segment.length) {
            val next = local + if (entry.segment is Segment.Text &&
                local + 1 < entry.segment.length && !safeBoundary(entry.segment.value, local + 1)) 2 else 1
            entry.point(next)
        } else entries.getOrNull(index + 1)?.point(0)
    }

    public fun previous(point: DocumentPoint): DocumentPoint? {
        val entry = byId[point.id()] ?: return null
        val index = entries.indexOf(entry)
        val local = globalOffset(point)?.minus(entry.start)?.toInt() ?: return null
        return if (local > 0) {
            val previous = local - if (entry.segment is Segment.Text &&
                local - 1 > 0 && !safeBoundary(entry.segment.value, local - 1)) 2 else 1
            entry.point(previous)
        } else entries.getOrNull(index - 1)?.let { it.point(it.segment.length) }
    }

    public fun blocksBetween(first: DocumentPoint, second: DocumentPoint): List<NodeId> {
        val from = globalOffset(first) ?: return emptyList()
        val to = globalOffset(second) ?: return emptyList()
        val start = minOf(from, to)
        val end = maxOf(from, to)
        return entries.filter { it.start <= end && it.end >= start }.map { it.segment.id }
    }

    private fun MutableList<Segment>.collect(node: RichTextNode, tableContents: Boolean) {
        when (node) {
            is DocumentNode -> node.content.forEach { collect(it, tableContents) }
            is ParagraphNode -> add(Segment.Text(node.id, inlineText(node.content)))
            is ExtensionTextNode -> add(Segment.Text(node.id, inlineText(node.content)))
            is HeadingNode -> add(Segment.Text(node.id, inlineText(node.content)))
            is CodeBlockNode -> add(Segment.Text(node.id, inlineText(node.content)))
            is TodoNode -> add(Segment.Text(node.id, inlineText(node.content)))
            is ToggleNode -> {
                add(Segment.Text(node.id, inlineText(node.content)))
                if (node.expanded) node.children.forEach { collect(it, tableContents) }
            }
            is QuoteNode -> node.children.forEach { collect(it, tableContents) }
            is BulletListNode -> node.items.forEach { collect(it, tableContents) }
            is OrderedListNode -> node.items.forEach { collect(it, tableContents) }
            is ListItemNode -> node.content.forEach { collect(it, tableContents) }
            is TableNode -> if (tableContents) node.rows.forEach { collect(it, true) } else add(Segment.Atom(node.id))
            is TableRow -> node.cells.forEach { collect(it, true) }
            is TableCell -> node.blocks.forEach { collect(it, true) }
            is DividerNode -> add(Segment.Atom(node.id))
            is UnknownBlockNode -> add(Segment.Atom(node.id))
            is UnknownNode -> if (node.kind == NodeKind.BLOCK) add(Segment.Atom(node.id))
            else -> Unit
        }
    }

    private fun Entry.point(offset: Int): DocumentPoint = when (segment) {
        is Segment.Text -> DocumentPoint.Text(segment.id, offset)
        is Segment.Atom -> DocumentPoint.NodeBoundary(
            segment.id,
            if (offset == 0) DocumentPoint.Edge.BEFORE else DocumentPoint.Edge.AFTER,
        )
    }

    private fun DocumentPoint.id(): NodeId = when (this) {
        is DocumentPoint.Text -> blockId
        is DocumentPoint.NodeBoundary -> nodeId
    }

    private fun safeBoundary(value: String, offset: Int): Boolean =
        offset == 0 || offset == value.length ||
            !(value[offset - 1].isHighSurrogate() && value[offset].isLowSurrogate())
}

/** Text block IDs visible in document order, including table cells and expanded toggles. */
public fun RichTextDocument.visibleTextHostIds(): Set<NodeId> = buildSet {
    fun visit(node: RichTextNode) {
        when (node) {
            is ParagraphNode, is ExtensionTextNode, is HeadingNode, is CodeBlockNode, is TodoNode ->
                add((node as IdentifiedNode).id)
            is ToggleNode -> {
                add(node.id)
                if (node.expanded) node.children.forEach(::visit)
            }
            is QuoteNode -> node.children.forEach(::visit)
            is BulletListNode -> node.items.forEach(::visit)
            is OrderedListNode -> node.items.forEach(::visit)
            is ListItemNode -> node.content.forEach(::visit)
            is TableNode -> node.rows.forEach(::visit)
            is TableRow -> node.cells.forEach(::visit)
            is TableCell -> node.blocks.forEach(::visit)
            else -> Unit
        }
    }
    root.content.forEach(::visit)
}
