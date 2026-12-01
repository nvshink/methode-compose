package dev.methode.editor.core

/** A local UTF-16 range used by arbitrary text UI implementations. */
public data class EditorTextRange(
    /** Inclusive UTF-16 start of the local range. */
    public val start: Int,
    /** Exclusive UTF-16 end of the local range. */
    public val endExclusive: Int,
    /** True when the native selection anchor is at [endExclusive]. */
    public val backward: Boolean = false,
) {
    /** Whether the range has no selected text. */
    public val collapsed: Boolean get() = start == endExclusive
    /** Anchor offset, accounting for selection direction. */
    public val anchor: Int get() = if (backward) endExclusive else start
    /** Head offset, accounting for selection direction. */
    public val head: Int get() = if (backward) start else endExclusive
}

/** The text and local selection currently projected for one logical text host. */
public data class EditorTextHostState(
    /** Stable ID of the text host. */
    public val id: NodeId,
    /** Text projected for the host. */
    public val text: String,
    /** Local UTF-16 selection projected for the host. */
    public val selection: EditorTextRange,
)

/** The structural command produced by a block-start input rule. */
public data class EditorBlockInputMatch(
    /** Committed prefix removed when the input rule matches. */
    public val prefix: String,
    /** Structural command applied after the prefix is removed. */
    public val command: EditorCommand,
)

/** Extensible matcher for committed text at the start of an editable block. */
public fun interface EditorBlockInputRule {
    /** Returns a matching prefix and command, or null when the text does not match. */
    public fun match(text: String, blockId: NodeId): EditorBlockInputMatch?
}

/** Controls recognition of Markdown input shortcuts. */
public enum class EditorSyntaxMode { MARKDOWN, DISABLED }

/** Built-in markdown-style block-start rules used by [EditorTextController]. */
public fun defaultEditorBlockInputRules(): List<EditorBlockInputRule> =
    (6 downTo 1).map { level ->
    markerRule("#".repeat(level)) { blockId ->
        EditorCommand.SetBlockType(blockId, BuiltInTypes.heading, headingLevel = level)
    }
} + listOf(
    *listOf("- [ ] ", "- [x] ", "- [X] ").map { prefix ->
        EditorBlockInputRule { text, blockId ->
            if (!text.startsWith(prefix)) null else EditorBlockInputMatch(prefix, EditorCommand.Atomic(buildList {
                add(EditorCommand.SetBlockType(blockId, BuiltInTypes.todo))
                if (prefix[3] != ' ') add(EditorCommand.ToggleTodo(blockId))
            }))
        }
    }.toTypedArray(),
    markerRule("1.") { blockId -> EditorCommand.WrapList(listOf(blockId), ordered = true) },
    markerRule("*") { blockId -> EditorCommand.WrapList(listOf(blockId), ordered = false) },
    markerRule("-") { blockId -> EditorCommand.WrapList(listOf(blockId), ordered = false) },
    markerRule("[]") { blockId -> EditorCommand.SetBlockType(blockId, BuiltInTypes.todo) },
    markerRule(">") { blockId -> EditorCommand.SetBlockType(blockId, BuiltInTypes.quote) },
    markerRule("\"") { blockId -> EditorCommand.SetBlockType(blockId, BuiltInTypes.quote) },
    EditorBlockInputRule { text, blockId ->
        if (text == "---") EditorBlockInputMatch("---", EditorCommand.SetBlockType(blockId, BuiltInTypes.divider)) else null
    },
)

private fun markerRule(marker: String, command: (NodeId) -> EditorCommand): EditorBlockInputRule =
    EditorBlockInputRule { text, blockId ->
        val prefix = "$marker "
        if (text.startsWith(prefix)) EditorBlockInputMatch(prefix, command(blockId)) else null
    }

/**
 * UI-neutral text input bridge over [EditorSession].
 *
 * It owns only text-input reconciliation. Focus, layout, viewport and widgets
 * remain the responsibility of the UI that consumes this controller.
 */
public class EditorTextController(
    /** Backing editor session. */
    public val session: EditorSession,
    /** Whether operations are restricted to a single text host. */
    public val singleHost: Boolean = false,
    /** Rules evaluated for committed block-start text. */
    public val blockInputRules: List<EditorBlockInputRule> = defaultEditorBlockInputRules(),
    /** Rejects commands that would create a block inside another block. */
    public val sequentialBlocksOnly: Boolean = false,
    /** Enables Markdown-style block-start autoformatting for this editor field. */
    public val markdownAutoformatEnabled: Boolean = true,
) {
    /** Changes input recognition without replacing the session or its history. */
    public var syntaxMode: EditorSyntaxMode = if (markdownAutoformatEnabled) EditorSyntaxMode.MARKDOWN else EditorSyntaxMode.DISABLED
    private data class Buffer(
        var committedText: String,
        var displayText: String,
        var selection: EditorTextRange,
        var compositionBaseText: String? = null,
        var pendingText: String? = null,
    )

    private var subscription: EditorSubscription? = null
    private var disposed: Boolean = false
    private var snapshotState: EditorSnapshot = session.snapshot
    /** Metadata for the session change that most recently produced [snapshotState]. */
    public var lastChange: EditorChange? = null
        private set
    private val buffers = LinkedHashMap<NodeId, Buffer>()
    private val listeners = mutableListOf<(EditorTextController) -> Unit>()

    /** Current snapshot of the backing session. */
    public val snapshot: EditorSnapshot get() = snapshotState

    /** Text hosts projected in document order. */
    public val hosts: List<EditorTextHostState>
        get() {
            val canonicalHosts = snapshotState.document.textHosts()
            val selectionProjection = HostSelectionProjection(canonicalHosts, snapshotState.selection as? EditorSelection.Text)
            return canonicalHosts.mapIndexed { index, host ->
                val buffer = buffers[host.id]
                EditorTextHostState(
                    id = host.id,
                    text = buffer?.displayText ?: host.text,
                    selection = buffer?.selection ?: selectionProjection.selection(index),
                )
            }
        }

    init {
        applySnapshot(session.snapshot)
        subscription = session.subscribe { change ->
            lastChange = change
            applySnapshot(change.snapshot)
        }
    }

    /** Returns the projected state of a text host by ID, or null. */
    public fun host(id: NodeId): EditorTextHostState? = directHostState(id)

    /** Subscribes to controller state changes without exposing Compose state. */
    public fun subscribe(listener: (EditorTextController) -> Unit): EditorSubscription {
        if (disposed) return EditorSubscription { }
        listeners += listener
        return EditorSubscription { listeners.remove(listener) }
    }

    /**
     * Applies a complete value from an arbitrary text widget.
     * Returns null while the value is only an active IME composition.
     * When [deferBlockInput] is true, the text is committed first and a later
     * call to [applyBlockInputRule] performs block-start recognition.
     */
    public fun applyTextChange(
        id: NodeId,
        text: String,
        selection: EditorTextRange,
        composing: Boolean,
        deferBlockInput: Boolean = false,
    ): DispatchResult? {
        val canonical = session.snapshot.document.textHosts().firstOrNull { it.id == id }
            ?: return rejected(Diagnostic(DiagnosticCode.INVALID_FIELD, "Text host was not found.", nodeId = id))
        if (!selection.isValidFor(text)) {
            return rejected(Diagnostic(DiagnosticCode.INVALID_FIELD, "Text selection is malformed.", nodeId = id))
        }

        val buffer = buffers.getOrPut(id) {
            Buffer(canonical.text, canonical.text, directHostState(id)?.selection ?: EditorTextRange(0, 0))
        }
        buffer.displayText = text
        buffer.selection = selection
        // A composing IME may report the delimiter with a non-standard cursor
        // range. The input rule itself validates the required trailing space.
        if (composing) {
            if (buffer.compositionBaseText == null) buffer.compositionBaseText = buffer.committedText
            notifyListeners()
            return null
        }

        val old = buffer.compositionBaseText ?: buffer.committedText
        buffer.compositionBaseText = null
        if (old == text) {
            buffer.pendingText = null
            val current = session.snapshot.selection
            val desired = EditorSelection.Text(
                TextPosition(id, selection.anchor),
                TextPosition(id, selection.head),
            )
            val result = if (current != desired) dispatch(EditorCommand.SetSelection(desired)) else null
            reconcileBuffer(id, text)
            return result
        }

        val delta = textDelta(old, text)
        buffer.pendingText = text
        val result = dispatch(
            EditorCommand.ReplaceText(
                text = delta.replacement,
                from = TextPosition(id, delta.from),
                to = TextPosition(id, delta.to),
            ),
        )
        if (result is DispatchResult.Applied) {
            buffer.committedText = session.snapshot.document.textHosts().firstOrNull { it.id == id }?.text ?: text
            val beforeRules = snapshot.revision
            if (selection.collapsed && delta.replacement.isNotEmpty() && selection.head == delta.from + delta.replacement.length) {
                applyRealtimeInputRule(id, selection.head, applyBlockInput = !deferBlockInput)
            }
            buffer.pendingText = null
            if (snapshot.revision == beforeRules) {
                val desired = EditorSelection.Text(
                    TextPosition(id, selection.anchor.coerceAtMost(buffer.committedText.length)),
                    TextPosition(id, selection.head.coerceAtMost(buffer.committedText.length)),
                )
                if (session.snapshot.selection != desired) dispatch(EditorCommand.SetSelection(desired))
            }
            reconcileBuffer(id, session.snapshot.document.textHosts().firstOrNull { it.id == id }?.text ?: text)
        } else {
            buffer.pendingText = null
            reconcileBuffer(id, old)
        }
        return result
    }

    /** Applies a local selection to the specified text host. */
    public fun setSelection(id: NodeId, selection: EditorTextRange): DispatchResult {
        val host = host(id) ?: return rejected(Diagnostic(DiagnosticCode.INVALID_FIELD, "Text host was not found.", nodeId = id))
        if (!selection.isValidFor(host.text)) {
            return rejected(Diagnostic(DiagnosticCode.INVALID_FIELD, "Text selection is outside its text host.", nodeId = id))
        }
        return dispatch(
            EditorCommand.SetSelection(
                EditorSelection.Text(
                    TextPosition(id, selection.anchor),
                    TextPosition(id, selection.head),
                ),
            ),
        )
    }

    /** Returns whether the current text starts with a registered block marker. */
    public fun hasBlockInputMatch(id: NodeId): Boolean {
        val text = snapshot.document.textHosts().firstOrNull { it.id == id }?.text ?: return false
        return hasBlockInputMatch(id, text)
    }

    /** Returns whether [text] starts with a registered block marker for [id]. */
    public fun hasBlockInputMatch(id: NodeId, text: String): Boolean =
        syntaxMode == EditorSyntaxMode.MARKDOWN && blockInputMatch(id, text) != null

    /** Applies the registered block marker at [id], if one is currently present. */
    public fun applyBlockInputRule(id: NodeId): Boolean {
        val matched = applyBlockInputRuleInternal(id)
        if (matched) {
            snapshot.document.textHosts()
                .firstOrNull { it.id == id }
                ?.text
                ?.let { reconcileBuffer(id, it) }
        }
        return matched
    }

    /** Applies inline formatting and block-start rules after a document-range input commit. */
    public fun applyCommittedInputRules(id: NodeId): Boolean {
        val beforeRevision = snapshot.revision
        val offset = when (val selection = snapshot.selection) {
            is EditorSelection.Text -> if (selection.anchor == selection.head && selection.head.parentId == id) selection.head.offset else null
            is EditorSelection.Range -> (selection.head as? DocumentPoint.Text)?.takeIf {
                selection.anchor == selection.head && it.blockId == id
            }?.offset
            else -> null
        } ?: return false
        applyRealtimeInputRule(id, offset)
        return snapshot.revision != beforeRevision
    }

    /** Dispatches a command through the backing session. */
    public fun dispatch(command: EditorCommand): DispatchResult {
        if (sequentialBlocksOnly && command is EditorCommand.SplitBlock &&
            snapshot.document.blocks.none { it.id == command.blockId } &&
            !isWrapperDescendant(snapshot.document.root, command.blockId)
        ) {
            return rejected(Diagnostic(
                DiagnosticCode.POLICY_REJECTED,
                "Blocks in this surface must be created as consecutive top-level blocks.",
                nodeId = command.blockId,
            ))
        }
        if (singleHost) {
            basicSurfaceDiagnostic(command)?.let { return rejected(it) }
            if (command is EditorCommand.SplitBlock && listItemIdForTextHost(snapshot.document, command.blockId) == null) {
                return rejected(Diagnostic(DiagnosticCode.POLICY_REJECTED, "A single text surface cannot create sibling blocks."))
            }
            if (command is EditorCommand.DeleteText || command is EditorCommand.ReplaceText || command is EditorCommand.ReplaceInlineContent) {
                val selection = commandSelection(command) ?: (snapshot.selection as? EditorSelection.Text)
                val resolved = selection?.let(snapshot.document::resolveTextSelection)
                if (resolved != null && resolved.start.parentId != resolved.end.parentId) {
                    return rejected(Diagnostic(DiagnosticCode.POLICY_REJECTED, "A single text surface does not support cross-host selection."))
                }
            }
        }
        return session.dispatch(command)
    }

    /** Returns the ID of the preceding text host, or null. */
    public fun previousHostId(id: NodeId): NodeId? = snapshot.document.textHosts().let { hosts ->
        hosts.getOrNull(hosts.indexOfFirst { it.id == id } - 1)?.id
    }

    /** Returns the ID of the following text host, or null. */
    public fun nextHostId(id: NodeId): NodeId? = snapshot.document.textHosts().let { hosts ->
        hosts.getOrNull(hosts.indexOfFirst { it.id == id } + 1)?.id
    }

    /** Returns the enclosing list-item ID for a text host, or null. */
    public fun listItemIdForHost(id: NodeId): NodeId? = listItemIdForTextHost(snapshot.document, id)

    /** Removes controller listeners and its session subscription without closing the session. */
    public fun dispose() {
        if (disposed) return
        disposed = true
        subscription?.close()
        subscription = null
        buffers.clear()
        listeners.clear()
    }

    private fun applySnapshot(next: EditorSnapshot) {
        if (disposed) return
        snapshotState = next
        val canonicalHosts = next.document.textHosts()
        val selectionProjection = HostSelectionProjection(canonicalHosts, next.selection as? EditorSelection.Text)
        val activeIds = canonicalHosts.mapTo(hashSetOf(), TextHost::id)
        buffers.keys.toList().filterNot(activeIds::contains).forEach(buffers::remove)
        canonicalHosts.forEachIndexed { index, host ->
            buffers[host.id]?.let { buffer ->
                if (buffer.compositionBaseText == null) {
                    if (buffer.pendingText == host.text) buffer.pendingText = null
                    if (buffer.pendingText == null) {
                        buffer.committedText = host.text
                        buffer.displayText = host.text
                        buffer.selection = selectionProjection.selection(index)
                    }
                }
            }
        }
        notifyListeners()
    }

    private fun directHostState(requestedId: NodeId): EditorTextHostState? {
        val current = snapshotState
        val selection = current.selection as? EditorSelection.Text
        var order = 0
        var targetIndex = -1
        var target: TextHost? = null
        var anchorIndex = -1
        var anchorHost: TextHost? = null
        var headIndex = -1
        var headHost: TextHost? = null
        visitTextHostNodes(current.document.root) { id, content ->
            val index = order++
            if (id == requestedId || id == selection?.anchor?.parentId || id == selection?.head?.parentId) {
                val host = TextHost(id, content)
                if (id == requestedId && targetIndex < 0) {
                    targetIndex = index
                    target = host
                }
                if (id == selection?.anchor?.parentId && anchorIndex < 0) {
                    anchorIndex = index
                    anchorHost = host
                }
                if (id == selection?.head?.parentId && headIndex < 0) {
                    headIndex = index
                    headHost = host
                }
            }
        }
        val canonical = target ?: return null
        val buffer = buffers[requestedId]
        val localSelection = if (selection != null && anchorIndex >= 0 && headIndex >= 0 &&
            isValidTextOffset(anchorHost!!.text, selection.anchor.offset) &&
            isValidTextOffset(headHost!!.text, selection.head.offset)
        ) {
            val startIndex = minOf(anchorIndex, headIndex)
            val endIndex = maxOf(anchorIndex, headIndex)
            val startOffset = if (anchorIndex <= headIndex) selection.anchor.offset else selection.head.offset
            val endOffset = if (anchorIndex <= headIndex) selection.head.offset else selection.anchor.offset
            val backward = anchorIndex > headIndex ||
                anchorIndex == headIndex && selection.anchor.offset > selection.head.offset
            when {
                startIndex == endIndex && targetIndex == startIndex -> EditorTextRange(
                    minOf(startOffset, endOffset), maxOf(startOffset, endOffset), backward,
                )
                startIndex != endIndex && targetIndex in startIndex..endIndex -> EditorTextRange(
                    if (targetIndex == startIndex) startOffset else 0,
                    if (targetIndex == endIndex) endOffset else canonical.length,
                )
                else -> EditorTextRange(0, 0)
            }
        } else {
            EditorTextRange(0, 0)
        }
        return EditorTextHostState(
            requestedId,
            buffer?.displayText ?: canonical.text,
            buffer?.selection ?: localSelection,
        )
    }

    private fun reconcileBuffer(id: NodeId, text: String) {
        buffers[id]?.let {
            it.committedText = text
            it.displayText = text
            it.pendingText = null
        }
        notifyListeners()
    }

    private fun applyRealtimeInputRule(id: NodeId, caret: Int, applyBlockInput: Boolean = true) {
        if (syntaxMode != EditorSyntaxMode.MARKDOWN) return
        val text = snapshot.document.textHosts().firstOrNull { it.id == id }?.text ?: return
        val end = caret.coerceIn(0, text.length)
        val before = text.substring(0, end)
        fun replaceFormatted(delimiter: String, mark: Mark): Boolean {
            if (!before.endsWith(delimiter)) return false
            val start = before.lastIndexOf(delimiter, end - delimiter.length - 1)
            if (start < 0) return false
            val inner = before.substring(start + delimiter.length, end - delimiter.length)
            if (inner.isEmpty()) return false
            val applied = dispatch(
                EditorCommand.ReplaceText(
                    text = inner,
                    from = TextPosition(id, start),
                    to = TextPosition(id, end),
                    marks = listOf(mark),
                ),
            ) is DispatchResult.Applied
            if (applied) session.coalesceLastHistoryEntry()
            return applied
        }
        val linkEnd = before.lastIndexOf("](")
        val linkStart = if (linkEnd >= 0) before.lastIndexOf('[', linkEnd) else -1
        if (linkStart >= 0 && linkEnd > linkStart + 1 && before.endsWith(")")) {
            val label = before.substring(linkStart + 1, linkEnd)
            val href = before.substring(linkEnd + 2, end - 1)
            if (label.isNotEmpty() && href.isNotBlank() && dispatch(
                    EditorCommand.ReplaceText(label, TextPosition(id, linkStart), TextPosition(id, end), listOf(Link(href))),
                ) is DispatchResult.Applied
            ) {
                session.coalesceLastHistoryEntry()
                return
            }
        }
        if (replaceFormatted("**", Bold)) return
        if (replaceFormatted("`", InlineCode)) return
        if (replaceFormatted("*", Italic)) return

        if (applyBlockInput && applyBlockInputRuleInternal(id)) {
            session.coalesceLastHistoryEntry()
        }
    }

    private fun applyBlockInputRuleInternal(id: NodeId): Boolean {
        if (syntaxMode != EditorSyntaxMode.MARKDOWN) return false
        val text = snapshot.document.textHosts().firstOrNull { it.id == id }?.text ?: return false
        val match = blockInputMatch(id, text) ?: return false
        return dispatch(EditorCommand.ApplyBlockInputRule(id, match.prefix, match.command)) is DispatchResult.Applied
    }

    private fun blockInputMatch(id: NodeId, text: String): EditorBlockInputMatch? {
        val node = findRichTextNode(snapshot.document.root, id)
        if (singleHost || node !is BlockNode || node is DividerNode || inlineContentForInputRule(node) == null) return null
        val item = listItemIdForTextHost(snapshot.document, id)
        if (item != null) {
            val prefix = listOf("[ ] ", "[x] ", "[X] ").firstOrNull(text::startsWith)
            if (prefix != null) return EditorBlockInputMatch(prefix, EditorCommand.Atomic(buildList {
                add(EditorCommand.LiftListItem(item))
                add(EditorCommand.SetBlockType(id, BuiltInTypes.todo))
                if (prefix[1] != ' ') add(EditorCommand.ToggleTodo(id))
            }))
        }
        return blockInputRules.firstNotNullOfOrNull { it.match(text, id) }
    }

    private fun commandSelection(command: EditorCommand): EditorSelection.Text? = when (command) {
        is EditorCommand.DeleteText -> command.from?.let { from -> command.to?.let { to -> EditorSelection.Text(from, to) } }
        is EditorCommand.ReplaceText -> command.from?.let { from -> command.to?.let { to -> EditorSelection.Text(from, to) } }
        is EditorCommand.ReplaceInlineContent -> command.from?.let { from -> command.to?.let { to -> EditorSelection.Text(from, to) } }
        else -> null
    }

    private fun basicSurfaceDiagnostic(command: EditorCommand): Diagnostic? = when (command) {
        is EditorCommand.InsertBlock,
        is EditorCommand.MoveBlock,
        is EditorCommand.DeleteBlock,
        is EditorCommand.DuplicateBlock,
        is EditorCommand.MergeBlock,
        is EditorCommand.SetBlockType,
        -> Diagnostic(DiagnosticCode.POLICY_REJECTED, "A single text surface does not support independent document blocks.")
        else -> null
    }

    private fun rejected(diagnostic: Diagnostic): DispatchResult =
        DispatchResult.Rejected(Rejection(listOf(diagnostic)))

    private fun notifyListeners() {
        if (!disposed) listeners.toList().forEach { it(this) }
    }
}

private fun isWrapperDescendant(node: RichTextNode, id: NodeId): Boolean = when (node) {
    is QuoteNode -> node.children.any { it.id == id || containsIdentifiedNode(it, id) }
    is TableNode -> node.rows.any { containsIdentifiedNode(it, id) }
    is DocumentNode -> node.content.any { isWrapperDescendant(it, id) }
    is BulletListNode -> node.items.any { isWrapperDescendant(it, id) }
    is OrderedListNode -> node.items.any { isWrapperDescendant(it, id) }
    is ListItemNode -> node.content.any { isWrapperDescendant(it, id) }
    is ToggleNode -> node.children.any { isWrapperDescendant(it, id) }
    else -> false
}

private fun containsIdentifiedNode(node: RichTextNode, id: NodeId): Boolean =
    (node as? IdentifiedNode)?.id == id || when (node) {
        is BulletListNode -> node.items.any { containsIdentifiedNode(it, id) }
        is OrderedListNode -> node.items.any { containsIdentifiedNode(it, id) }
        is ListItemNode -> node.content.any { containsIdentifiedNode(it, id) }
        is ToggleNode -> node.children.any { containsIdentifiedNode(it, id) }
        is QuoteNode -> node.children.any { containsIdentifiedNode(it, id) }
        is TableNode -> node.rows.any { containsIdentifiedNode(it, id) }
        is TableRow -> node.cells.any { containsIdentifiedNode(it, id) }
        is TableCell -> node.blocks.any { containsIdentifiedNode(it, id) }
        else -> false
    }

private fun inlineContentForInputRule(node: BlockNode): List<RichTextNode>? = when (node) {
    is ParagraphNode -> node.content
    is ExtensionTextNode -> node.content
    is HeadingNode -> node.content
    is CodeBlockNode -> node.content
    is TodoNode -> node.content
    is ToggleNode -> node.content
    else -> null
}

private fun EditorTextRange.isValidFor(text: String): Boolean =
    start in 0..text.length && endExclusive in 0..text.length && start <= endExclusive &&
        isSafeTextBoundary(text, start) && isSafeTextBoundary(text, endExclusive)

private fun isSafeTextBoundary(text: String, offset: Int): Boolean =
    offset == 0 || offset == text.length ||
        offset !in 1 until text.length ||
        !(text[offset - 1].isHighSurrogate() && text[offset].isLowSurrogate())

private class HostSelectionProjection(
    private val hosts: List<TextHost>,
    private val selection: EditorSelection.Text?,
) {
    private val indexById: Map<NodeId, Int> = buildMap {
        hosts.forEachIndexed { index, host -> if (host.id !in this) put(host.id, index) }
    }
    private val anchorIndex: Int = selection?.anchor?.parentId?.let(indexById::get) ?: -1
    private val headIndex: Int = selection?.head?.parentId?.let(indexById::get) ?: -1
    private val valid: Boolean = selection != null && anchorIndex >= 0 && headIndex >= 0 &&
        isValidTextOffset(hosts[anchorIndex].text, selection.anchor.offset) &&
        isValidTextOffset(hosts[headIndex].text, selection.head.offset)
    private val startIndex: Int = minOf(anchorIndex, headIndex)
    private val endIndex: Int = maxOf(anchorIndex, headIndex)
    private val startOffset: Int = if (anchorIndex <= headIndex) selection?.anchor?.offset ?: 0 else selection?.head?.offset ?: 0
    private val endOffset: Int = if (anchorIndex <= headIndex) selection?.head?.offset ?: 0 else selection?.anchor?.offset ?: 0
    private val backward: Boolean = anchorIndex > headIndex ||
        anchorIndex == headIndex && (selection?.anchor?.offset ?: 0) > (selection?.head?.offset ?: 0)

    fun selection(index: Int): EditorTextRange {
        if (!valid) return EditorTextRange(0, 0)
        return when {
            startIndex == endIndex && index == startIndex -> EditorTextRange(
                minOf(startOffset, endOffset), maxOf(startOffset, endOffset), backward,
            )
            startIndex != endIndex && index in startIndex..endIndex -> EditorTextRange(
                if (index == startIndex) startOffset else 0,
                if (index == endIndex) endOffset else hosts[index].length,
            )
            else -> EditorTextRange(0, 0)
        }
    }
}

private fun isValidTextOffset(text: String, offset: Int): Boolean =
    offset in 0..text.length && isSafeTextBoundary(text, offset)

private fun visitTextHostNodes(node: RichTextNode, visit: (NodeId, List<RichTextNode>) -> Unit) {
    when (node) {
        is DocumentNode -> node.content.forEach { visitTextHostNodes(it, visit) }
        is ParagraphNode -> visit(node.id, node.content)
        is ExtensionTextNode -> visit(node.id, node.content)
        is HeadingNode -> visit(node.id, node.content)
        is CodeBlockNode -> visit(node.id, node.content)
        is TodoNode -> visit(node.id, node.content)
        is ToggleNode -> {
            visit(node.id, node.content)
            node.children.forEach { visitTextHostNodes(it, visit) }
        }
        is QuoteNode -> node.children.forEach { visitTextHostNodes(it, visit) }
        is BulletListNode -> node.items.forEach { visitTextHostNodes(it, visit) }
        is OrderedListNode -> node.items.forEach { visitTextHostNodes(it, visit) }
        is ListItemNode -> node.content.forEach { visitTextHostNodes(it, visit) }
        is TableNode -> node.rows.forEach { visitTextHostNodes(it, visit) }
        is TableRow -> node.cells.forEach { visitTextHostNodes(it, visit) }
        is TableCell -> node.blocks.forEach { visitTextHostNodes(it, visit) }
        else -> Unit
    }
}

private data class TextDelta(val from: Int, val to: Int, val replacement: String)

private fun textDelta(old: String, next: String): TextDelta {
    var prefix = 0
    while (prefix < old.length && prefix < next.length && old[prefix] == next[prefix]) prefix++
    var oldEnd = old.length
    var nextEnd = next.length
    while (oldEnd > prefix && nextEnd > prefix && old[oldEnd - 1] == next[nextEnd - 1]) {
        oldEnd--
        nextEnd--
    }
    return TextDelta(prefix, oldEnd, next.substring(prefix, nextEnd))
}
