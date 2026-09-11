package dev.methode.editor.core

/** A local UTF-16 range used by arbitrary text UI implementations. */
public data class EditorTextRange(
    public val start: Int,
    public val endExclusive: Int,
) {
    public val collapsed: Boolean get() = start == endExclusive
}

/** The text and local selection currently projected for one logical text host. */
public data class EditorTextHostState(
    public val id: NodeId,
    public val text: String,
    public val selection: EditorTextRange,
)

/**
 * UI-neutral text input bridge over [EditorSession].
 *
 * It owns only text-input reconciliation. Focus, layout, viewport and widgets
 * remain the responsibility of the UI that consumes this controller.
 */
public class EditorTextController(
    public val session: EditorSession,
    public val singleHost: Boolean = false,
) {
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
    private val buffers = LinkedHashMap<NodeId, Buffer>()
    private val listeners = mutableListOf<(EditorTextController) -> Unit>()

    public val snapshot: EditorSnapshot get() = snapshotState

    public val hosts: List<EditorTextHostState>
        get() = snapshotState.document.textHosts().map { host ->
            val buffer = buffers[host.id]
            EditorTextHostState(
                id = host.id,
                text = buffer?.displayText ?: host.text,
                selection = buffer?.selection ?: localSelection(snapshotState, host.id),
            )
        }

    init {
        applySnapshot(session.snapshot)
        subscription = session.subscribe { change -> applySnapshot(change.snapshot) }
    }

    public fun host(id: NodeId): EditorTextHostState? = hosts.firstOrNull { it.id == id }

    /** Subscribes to controller state changes without exposing Compose state. */
    public fun subscribe(listener: (EditorTextController) -> Unit): EditorSubscription {
        if (disposed) return EditorSubscription { }
        listeners += listener
        return EditorSubscription { listeners.remove(listener) }
    }

    /**
     * Applies a complete value from an arbitrary text widget.
     * Returns null while the value is only an active IME composition.
     */
    public fun applyTextChange(
        id: NodeId,
        text: String,
        selection: EditorTextRange,
        composing: Boolean,
    ): DispatchResult? {
        val canonical = session.snapshot.document.textHosts().firstOrNull { it.id == id }
            ?: return rejected(Diagnostic(DiagnosticCode.INVALID_FIELD, "Text host was not found.", nodeId = id))
        if (!selection.isValidFor(text)) {
            return rejected(Diagnostic(DiagnosticCode.INVALID_FIELD, "Text selection is malformed.", nodeId = id))
        }

        val buffer = buffers.getOrPut(id) {
            Buffer(canonical.text, canonical.text, localSelection(snapshotState, id))
        }
        buffer.displayText = text
        buffer.selection = selection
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
                TextPosition(id, selection.start),
                TextPosition(id, selection.endExclusive),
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
            applyRealtimeInputRule(id)
            buffer.pendingText = null
            if (snapshot.revision == beforeRules) {
                val desired = EditorSelection.Text(
                    TextPosition(id, selection.start.coerceAtMost(buffer.committedText.length)),
                    TextPosition(id, selection.endExclusive.coerceAtMost(buffer.committedText.length)),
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

    public fun setSelection(id: NodeId, selection: EditorTextRange): DispatchResult {
        val host = host(id) ?: return rejected(Diagnostic(DiagnosticCode.INVALID_FIELD, "Text host was not found.", nodeId = id))
        if (!selection.isValidFor(host.text)) {
            return rejected(Diagnostic(DiagnosticCode.INVALID_FIELD, "Text selection is outside its text host.", nodeId = id))
        }
        return dispatch(
            EditorCommand.SetSelection(
                EditorSelection.Text(
                    TextPosition(id, selection.start),
                    TextPosition(id, selection.endExclusive),
                ),
            ),
        )
    }

    public fun dispatch(command: EditorCommand): DispatchResult {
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

    public fun previousHostId(id: NodeId): NodeId? = snapshot.document.textHosts().let { hosts ->
        hosts.getOrNull(hosts.indexOfFirst { it.id == id } - 1)?.id
    }

    public fun nextHostId(id: NodeId): NodeId? = snapshot.document.textHosts().let { hosts ->
        hosts.getOrNull(hosts.indexOfFirst { it.id == id } + 1)?.id
    }

    public fun listItemIdForHost(id: NodeId): NodeId? = listItemIdForTextHost(snapshot.document, id)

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
        val activeIds = next.document.textHosts().mapTo(hashSetOf(), TextHost::id)
        buffers.keys.toList().filterNot(activeIds::contains).forEach(buffers::remove)
        next.document.textHosts().forEach { host ->
            buffers[host.id]?.let { buffer ->
                if (buffer.compositionBaseText == null) {
                    if (buffer.pendingText == host.text) buffer.pendingText = null
                    if (buffer.pendingText == null) {
                        buffer.committedText = host.text
                        buffer.displayText = host.text
                        buffer.selection = localSelection(next, host.id)
                    }
                }
            }
        }
        notifyListeners()
    }

    private fun reconcileBuffer(id: NodeId, text: String) {
        buffers[id]?.let {
            it.committedText = text
            it.displayText = text
            it.pendingText = null
        }
        notifyListeners()
    }

    private fun applyRealtimeInputRule(id: NodeId) {
        val text = snapshot.document.textHosts().firstOrNull { it.id == id }?.text ?: return
        val end = text.length
        fun replaceFormatted(delimiter: String, mark: Mark): Boolean {
            if (text.length <= delimiter.length * 2 || !text.startsWith(delimiter) || !text.endsWith(delimiter)) return false
            val inner = text.substring(delimiter.length, text.length - delimiter.length)
            if (inner.isEmpty()) return false
            val applied = dispatch(
                EditorCommand.ReplaceText(
                    text = inner,
                    from = TextPosition(id, 0),
                    to = TextPosition(id, end),
                    marks = listOf(mark),
                ),
            ) is DispatchResult.Applied
            if (applied) session.coalesceLastHistoryEntry()
            return applied
        }
        val linkEnd = text.indexOf("](")
        if (text.startsWith("[") && linkEnd > 1 && text.endsWith(")")) {
            val label = text.substring(1, linkEnd)
            val href = text.substring(linkEnd + 2, text.length - 1)
            if (label.isNotEmpty() && href.isNotBlank() && dispatch(
                    EditorCommand.ReplaceText(label, TextPosition(id, 0), TextPosition(id, end), listOf(Link(href))),
                ) is DispatchResult.Applied
            ) {
                session.coalesceLastHistoryEntry()
                return
            }
        }
        if (replaceFormatted("**", Bold)) return
        if (replaceFormatted("`", InlineCode)) return
        if (replaceFormatted("*", Italic)) return

        val node = findRichTextNode(snapshot.document.root, id)
        val topLevel = snapshot.document.blocks.any { it.id == id }
        if (!singleHost && topLevel && (node is ParagraphNode || node is HeadingNode)) {
            val rule = when {
                text.startsWith("```") -> Triple("```", BuiltInTypes.codeBlock, null)
                text.startsWith("# ") && text.length > 2 -> Triple("# ", BuiltInTypes.heading, 1)
                else -> null
            }
            if (rule != null) {
                dispatch(EditorCommand.ReplaceText("", TextPosition(id, 0), TextPosition(id, rule.first.length)))
                val result = dispatch(EditorCommand.SetBlockType(id, rule.second, headingLevel = rule.third ?: 1))
                if (result is DispatchResult.Applied) {
                    session.coalesceLastHistoryEntry()
                    session.coalesceLastHistoryEntry()
                    val length = text.length - rule.first.length
                    dispatch(EditorCommand.SetSelection(EditorSelection.Text(TextPosition(id, length), TextPosition(id, length))))
                }
                return
            }
        }
        val listRule = when {
            text.startsWith("- ") -> false
            text.startsWith("1. ") -> true
            else -> null
        }
        if (listRule != null && text.length > 2) {
            dispatch(EditorCommand.ReplaceText("", TextPosition(id, 0), TextPosition(id, if (listRule) 3 else 2)))
            val result = dispatch(EditorCommand.WrapList(listOf(id), ordered = listRule))
            if (result is DispatchResult.Applied) {
                session.coalesceLastHistoryEntry()
                session.coalesceLastHistoryEntry()
            }
        }
    }

    private fun commandSelection(command: EditorCommand): EditorSelection.Text? = when (command) {
        is EditorCommand.DeleteText -> command.from?.let { from -> command.to?.let { to -> EditorSelection.Text(from, to) } }
        is EditorCommand.ReplaceText -> command.from?.let { from -> command.to?.let { to -> EditorSelection.Text(from, to) } }
        is EditorCommand.ReplaceInlineContent -> command.from?.let { from -> command.to?.let { to -> EditorSelection.Text(from, to) } }
        else -> null
    }

    private fun basicSurfaceDiagnostic(command: EditorCommand): Diagnostic? = when (command) {
        is EditorCommand.InsertBlock,
        is EditorCommand.DeleteBlock,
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

private fun EditorTextRange.isValidFor(text: String): Boolean =
    start in 0..text.length && endExclusive in 0..text.length && start <= endExclusive &&
        isSafeTextBoundary(text, start) && isSafeTextBoundary(text, endExclusive)

private fun isSafeTextBoundary(text: String, offset: Int): Boolean =
    offset == 0 || offset == text.length ||
        offset !in 1 until text.length ||
        !(text[offset - 1].isHighSurrogate() && text[offset].isLowSurrogate())

private fun localSelection(snapshot: EditorSnapshot, id: NodeId): EditorTextRange {
    val selection = snapshot.selection as? EditorSelection.Text ?: return EditorTextRange(0, 0)
    val resolved = snapshot.document.resolveTextSelection(selection) ?: return EditorTextRange(0, 0)
    val hosts = snapshot.document.textHosts()
    val index = hosts.indexOfFirst { it.id == id }
    val startIndex = hosts.indexOfFirst { it.id == resolved.start.parentId }
    val endIndex = hosts.indexOfFirst { it.id == resolved.end.parentId }
    if (index < 0 || startIndex < 0 || endIndex < 0) return EditorTextRange(0, 0)
    return when {
        startIndex == endIndex && index == startIndex -> EditorTextRange(resolved.start.offset, resolved.end.offset)
        startIndex != endIndex && index in startIndex..endIndex -> EditorTextRange(
            if (index == startIndex) resolved.start.offset else 0,
            if (index == endIndex) resolved.end.offset else hosts[index].length,
        )
        else -> EditorTextRange(0, 0)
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
