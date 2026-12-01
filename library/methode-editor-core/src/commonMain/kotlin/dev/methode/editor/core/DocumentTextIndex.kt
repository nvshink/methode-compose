package dev.methode.editor.core

/** A UTF-16 document position. Atomic nodes have two addressable edges. */
public sealed interface DocumentPoint {
    /**
     * A UTF-16 offset within the specified text block.
     * @property blockId Stable ID of the affected block.
     * @property offset UTF-16 offset within the text block.
     */
    public data class Text(public val blockId: NodeId, public val offset: Int) : DocumentPoint
    /**
     * An edge before or after an atomic document node.
     * @property nodeId Stable ID of the selected node.
     * @property edge Edge before or after the atomic node.
     */
    public data class NodeBoundary(public val nodeId: NodeId, public val edge: Edge) : DocumentPoint

    /** The edge of an atomic node used by a document point. */
    public enum class Edge {
        /** Position before the atomic node. */
        BEFORE,
        /** Position after the atomic node. */
        AFTER,
    }
}

/**
 * A virtual linear view of a document. It stores segments and materializes its
 * text projection on demand. A table is one atomic unit in the outer index;
 * [insideTable] creates its row-major editing address space.
 */
public class DocumentTextIndex(
    document: RichTextDocument,
    /** Optional table ID defining a row-major address space. */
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

    private data class Entry(val segment: Segment, val start: Long, val index: Int) {
        val end: Long get() = start + segment.length
    }

    private val entries: List<Entry>
    private val byId: Map<NodeId, Entry>

    /** Length of the virtual projection, including separators and atoms. */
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
        return buildList {
            for (index in firstEntryStartingAtOrAfter(start) until entries.size) {
                val entry = entries[index]
                if (entry.start >= end) break
                if (entry.segment is Segment.Atom && entry.end <= end) add(entry.segment.id)
            }
        }
    }

    /** Returns the start of the first text host, or null if none exists. */
    public fun firstTextPoint(): DocumentPoint.Text? = entries.firstNotNullOfOrNull { entry ->
        (entry.segment as? Segment.Text)?.let { DocumentPoint.Text(it.id, 0) }
    }

    /** Returns the start of each text host in document order. */
    public fun textPoints(): List<DocumentPoint.Text> = entries.mapNotNull { entry ->
        (entry.segment as? Segment.Text)?.let { DocumentPoint.Text(it.id, 0) }
    }

    /** Returns the first text-host start at or after a virtual offset. */
    public fun textPointAtOrAfter(offset: Long): DocumentPoint.Text? {
        for (index in firstEntryStartingAtOrAfter(offset) until entries.size) {
            val segment = entries[index].segment
            if (segment is Segment.Text) return DocumentPoint.Text(segment.id, 0)
        }
        return null
    }

    /** Returns the end of the last text host ending at or before a virtual offset. */
    public fun textPointAtOrBefore(offset: Long): DocumentPoint.Text? {
        val match = entries.binarySearchBy(offset) { it.end }
        val last = if (match >= 0) match else -match - 2
        for (index in last downTo 0) {
            val segment = entries[index].segment
            if (segment is Segment.Text) return DocumentPoint.Text(segment.id, segment.length)
        }
        return null
    }

    /** Returns a preceding text-host end, or the first text-host start if none precedes the offset. */
    public fun nearestTextPoint(offset: Long): DocumentPoint.Text? = textPointAtOrBefore(offset) ?: firstTextPoint()

    init {
        val segments = buildList {
            val root = if (insideTable == null) document.root else findRichTextNode(document.root, insideTable)
            require(insideTable == null || root is TableNode) { "Table was not found: $insideTable" }
            root?.let { collect(it, insideTable != null) }
        }
        var cursor = 0L
        entries = segments.mapIndexed { index, segment ->
            if (index > 0) cursor++ // A virtual boundary between adjacent units.
            Entry(segment, cursor, index).also { cursor += segment.length }
        }
        byId = entries.associateBy { it.segment.id }
        length = cursor
    }

    /** Checks whether a point belongs to the index and lies on a valid UTF-16 boundary. */
    public fun contains(point: DocumentPoint): Boolean = globalOffset(point) != null

    /** Maps a point to its virtual document offset, or null if it is invalid. */
    public fun globalOffset(point: DocumentPoint): Long? {
        val entry = byId[point.id()] ?: return null
        val offset = entry.localOffset(point) ?: return null
        return entry.start + offset
    }

    /** Compares two valid points in document order, or returns null for an invalid point. */
    public fun compare(first: DocumentPoint, second: DocumentPoint): Int? {
        val a = globalOffset(first) ?: return null
        val b = globalOffset(second) ?: return null
        return a.compareTo(b)
    }

    /** A separator offset maps to the preceding unit's end. */
    public fun pointAt(globalOffset: Long): DocumentPoint? {
        if (globalOffset !in 0..length) return null
        val match = entries.binarySearchBy(globalOffset) { it.start }
        val entry = entries.getOrNull(if (match >= 0) match else -match - 2) ?: return null
        val offset = (globalOffset - entry.start).coerceAtMost(entry.segment.length.toLong()).toInt()
        if (entry.segment is Segment.Text && !safeBoundary(entry.segment.value, offset)) return null
        return entry.point(offset)
    }

    /** Returns the next valid point, skipping the interior of surrogate pairs, or null. */
    public fun next(point: DocumentPoint): DocumentPoint? {
        val entry = byId[point.id()] ?: return null
        val local = entry.localOffset(point) ?: return null
        return if (local < entry.segment.length) {
            val next = local + if (entry.segment is Segment.Text &&
                local + 1 < entry.segment.length && !safeBoundary(entry.segment.value, local + 1)) 2 else 1
            entry.point(next)
        } else entries.getOrNull(entry.index + 1)?.point(0)
    }

    /** Returns the preceding valid point, skipping the interior of surrogate pairs, or null. */
    public fun previous(point: DocumentPoint): DocumentPoint? {
        val entry = byId[point.id()] ?: return null
        val local = entry.localOffset(point) ?: return null
        return if (local > 0) {
            val previous = local - if (entry.segment is Segment.Text &&
                local - 1 > 0 && !safeBoundary(entry.segment.value, local - 1)) 2 else 1
            entry.point(previous)
        } else entries.getOrNull(entry.index - 1)?.let { it.point(it.segment.length) }
    }

    /** Returns indexed node IDs intersecting the range, in document order. */
    public fun blocksBetween(first: DocumentPoint, second: DocumentPoint): List<NodeId> {
        val from = globalOffset(first) ?: return emptyList()
        val to = globalOffset(second) ?: return emptyList()
        val start = minOf(from, to)
        val end = maxOf(from, to)
        val match = entries.binarySearchBy(start) { it.end }
        val firstIndex = if (match >= 0) match else -match - 1
        return buildList {
            for (index in firstIndex until entries.size) {
                val entry = entries[index]
                if (entry.start > end) break
                add(entry.segment.id)
            }
        }
    }

    private fun firstEntryStartingAtOrAfter(offset: Long): Int {
        val match = entries.binarySearchBy(offset) { it.start }
        return if (match >= 0) match else -match - 1
    }

    private fun Entry.localOffset(point: DocumentPoint): Int? = when (point) {
        is DocumentPoint.Text -> point.offset.takeIf { offset ->
            segment is Segment.Text && offset in 0..segment.length && safeBoundary(segment.value, offset)
        }
        is DocumentPoint.NodeBoundary -> when {
            segment !is Segment.Atom -> null
            point.edge == DocumentPoint.Edge.AFTER -> 1
            else -> 0
        }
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
