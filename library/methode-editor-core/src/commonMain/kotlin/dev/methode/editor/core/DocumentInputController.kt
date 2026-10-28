package dev.methode.editor.core

/**
 * Exposes a block-local IME window over a document-wide [session].
 *
 * Composition is transient until committed. A session change that invalidates
 * the composition target discards the preview before refreshing the input
 * window. Call [dispose] when the UI no longer needs this controller; the
 * caller remains responsible for closing the session.
 *
 * @param insideTable limits the editing address space to the specified table,
 *   or null for the outer document.
 */
public class DocumentInputController(
    /** Editor session whose state is projected into the input window. */
    public val session: EditorSession,
    /** Optional table ID limiting the input address space. */
    public val insideTable: NodeId? = null,
) {
    private val listeners = mutableListOf<(DocumentInputController) -> Unit>()
    private var subscription: EditorSubscription? = null
    private var disposed = false
    private var composingBase: String? = null
    private var composingSelection: EditorSelection.Range? = null
    private var composingDocument: RichTextDocument? = null
    private var composingActiveMarks: Set<MarkType> = emptySet()

    /** ID of the active text block, or null if none is available. */
    public var activeBlockId: NodeId? = initialBlockId()
        private set
    /** Current active-block text, including transient composition when present. */
    public var text: String = activeBlockId?.let(::canonicalText).orEmpty()
        private set
    /** Current local UTF-16 selection in the input window. */
    public var selection: EditorTextRange = selectionForActiveBlock()
        private set
    /** Exact composition span in the transient active-block text, when supplied by the input method. */
    public var compositionRange: EditorTextRange? = null
        private set
    /** Canonical document selection hidden by transient composition text. */
    public var compositionTarget: EditorSelection.Range? = null
        private set
    /** Pure document preview for a transient replacement outside the active local host. */
    public val compositionPreview: DocumentReplacementPreview?
        get() {
            val base = composingBase ?: return null
            val target = compositionTarget ?: return null
            val activeId = activeBlockId
            val targetAnchor = target.anchor as? DocumentPoint.Text
            val targetHead = target.head as? DocumentPoint.Text
            val targetsAtomicPoint = target.anchor is DocumentPoint.NodeBoundary ||
                target.head is DocumentPoint.NodeBoundary
            if ((activeId != null && !targetsAtomicPoint && target.isCollapsed()) ||
                (activeId != null && !targetsAtomicPoint &&
                    targetAnchor?.blockId == activeId && targetHead?.blockId == activeId)
            ) return null
            val baseline = composingDocument ?: return null
            val delta = documentDelta(base, text)
            return previewReplaceDocumentRangeState(
                baseline,
                delta.replacement,
                target.anchor,
                target.head,
                composingActiveMarks,
            )
        }
    /** Document resulting from the current cross-block composition preview, if any. */
    public val compositionPreviewDocument: RichTextDocument? get() = compositionPreview?.document
    /** Maps the native local caret/selection into the preview document's resulting text host. */
    public val compositionPreviewSelection: EditorSelection.Range?
        get() {
            val preview = compositionPreview ?: return null
            val range = preview.selection as? EditorSelection.Range ?: return null
            val caret = range.head as? DocumentPoint.Text ?: return null
            val delta = documentDelta(composingBase ?: return null, text)
            val insertedStart = caret.offset - delta.replacement.length
            fun mapLocal(offset: Int): Int = insertedStart + (offset - delta.from)
                .coerceIn(0, delta.replacement.length)
            return EditorSelection.Range(
                DocumentPoint.Text(caret.blockId, mapLocal(selection.anchor)),
                DocumentPoint.Text(caret.blockId, mapLocal(selection.head)),
            )
        }

    /** Current canonical editor snapshot. */
    public val snapshot: EditorSnapshot get() = session.snapshot
    /** Whether the input window currently holds transient composition. */
    public val isComposing: Boolean get() = composingBase != null

    init {
        subscription = session.subscribe { change ->
            if (composingBase != null && (
                    change.snapshot.document !== composingDocument ||
                        change.snapshot.selection != compositionTarget ||
                        change.snapshot.activeMarks != composingActiveMarks
                    )
            ) {
                // The preview was computed against this immutable document/selection.
                // Discard it when an external canonical transaction changes any of
                // those inputs so a later IME commit cannot target stale offsets.
                clearComposition()
            }
            if (composingBase == null) refresh()
            notifyListeners()
        }
    }

    /** Registers an input-state listener; close the returned handle to remove it. */
    public fun subscribe(listener: (DocumentInputController) -> Unit): EditorSubscription {
        if (disposed) return EditorSubscription { }
        listeners += listener
        return EditorSubscription { listeners.remove(listener) }
    }

    /** Changes the native input window without changing document selection. */
    public fun setActiveBlock(id: NodeId): Boolean {
        if (disposed || composingBase != null || !inScope(id)) return false
        activeBlockId = id
        refresh(followSelectionHead = false)
        notifyListeners()
        return true
    }

    /** Applies a complete value from the active block's native text widget. */
    public fun applyTextChange(
        text: String,
        selection: EditorTextRange,
        composing: Boolean,
        compositionRange: EditorTextRange? = null,
    ): DispatchResult? {
        val id = activeBlockId ?: return applyAtomOnlyTextChange(text, selection, composing, compositionRange)
        return applyBlockTextChange(id, text, selection, composing, compositionRange)
    }

    /** Uses a captured canonical atom range when a document has no text host yet. */
    private fun applyAtomOnlyTextChange(
        text: String,
        selection: EditorTextRange,
        composing: Boolean,
        compositionRange: EditorTextRange?,
    ): DispatchResult? {
        if (disposed) return reject("Input controller is disposed.")
        if (!selection.validFor(text)) return reject("Input selection is malformed.")
        val old = composingBase ?: this.text
        val delta = documentDelta(old, text)
        if (!isWellFormedInput(text) || !safeDocumentBoundary(old, delta.from) || !safeDocumentBoundary(old, delta.to)) {
            return reject("Input text contains an invalid UTF-16 boundary.")
        }
        if (composing) {
            if (delta.replacement.contains('\n') || delta.replacement.contains('\uFFFC')) {
                return reject("IME composition must stay inside one text host.")
            }
            if (compositionRange != null && !compositionRange.validFor(text)) {
                return reject("Composition range is malformed.")
            }
            if (composingBase == null) {
                val target = snapshot.selection as? EditorSelection.Range ?: return reject(
                    "Atom-only input requires a canonical document range.",
                )
                if (target.anchor !is DocumentPoint.NodeBoundary && target.head !is DocumentPoint.NodeBoundary) {
                    return reject("Atom-only input requires an atomic document endpoint.")
                }
                composingBase = old
                composingSelection = target
                compositionTarget = target
                composingDocument = snapshot.document
                composingActiveMarks = snapshot.activeMarks
            }
            this.text = text
            this.selection = selection
            this.compositionRange = compositionRange
            notifyListeners()
            return null
        }

        val target = composingSelection ?: (snapshot.selection as? EditorSelection.Range)
            ?: return reject("Atom-only input requires a canonical document range.")
        if (target.anchor !is DocumentPoint.NodeBoundary && target.head !is DocumentPoint.NodeBoundary) {
            return reject("Atom-only input requires an atomic document endpoint.")
        }
        composingBase = null
        composingSelection = null
        composingDocument = null
        composingActiveMarks = emptySet()
        compositionTarget = null
        this.compositionRange = null
        val result = if (delta.from == delta.to && delta.replacement.isEmpty()) null else session.dispatch(
            EditorCommand.ReplaceDocumentRange(delta.replacement, target.anchor, target.head),
        )
        if (result is DispatchResult.Rejected) {
            refresh()
            notifyListeners()
            return result
        }
        refresh()
        return result
    }

    /** Applies a native active-block value; composition is confined to this block. */
    public fun applyBlockTextChange(
        id: NodeId,
        text: String,
        selection: EditorTextRange,
        composing: Boolean,
        compositionRange: EditorTextRange? = null,
    ): DispatchResult? {
        if (disposed || !inScope(id)) return reject("Text block is outside this input scope.")
        if (activeBlockId != id && !setActiveBlock(id)) return reject("IME composition cannot change blocks.")
        if (!selection.validFor(text)) return reject("Block selection is malformed.")
        val old = composingBase ?: if (activeBlockId == id) this.text else canonicalText(id)
        val delta = documentDelta(old, text)
        if (!safeDocumentBoundary(old, delta.from) || !safeDocumentBoundary(old, delta.to)) {
            return reject("Block edit splits a surrogate pair.")
        }
        if (composing) {
            if (delta.replacement.contains('\n') || delta.replacement.contains('\uFFFC')) {
                return reject("IME composition must stay inside one text block.")
            }
            if (compositionRange != null && !compositionRange.validFor(text)) {
                return reject("Composition range is malformed.")
            }
            if (composingBase == null) {
                composingBase = old
                composingSelection = snapshot.selection as? EditorSelection.Range
                compositionTarget = composingSelection
                composingDocument = snapshot.document
                composingActiveMarks = snapshot.activeMarks
            }
            this.text = text
            this.selection = selection
            this.compositionRange = compositionRange
            notifyListeners()
            return null
        }
        val originalCompositionSelection = composingSelection
        composingBase = null
        composingSelection = null
        composingDocument = null
        composingActiveMarks = emptySet()
        compositionTarget = null
        this.compositionRange = null
        val documentSelection = snapshot.selection as? EditorSelection.Range
        val selectionForReplacement = originalCompositionSelection ?: documentSelection
        val replaceSelection = selectionForReplacement?.let { selected ->
            val anchor = selected.anchor as? DocumentPoint.Text
            val head = selected.head as? DocumentPoint.Text
            val targetsAtomicPoint = selected.anchor is DocumentPoint.NodeBoundary ||
                selected.head is DocumentPoint.NodeBoundary
            if (targetsAtomicPoint || selected.anchor != selected.head &&
                (anchor?.blockId != id || head?.blockId != id)
            ) selected else null
        }
        val result = if (delta.from == delta.to && delta.replacement.isEmpty()) null else session.dispatch(
            replaceSelection?.let { EditorCommand.ReplaceDocumentRange(delta.replacement, it.anchor, it.head) }
                ?: EditorCommand.ReplaceDocumentRange(
                    delta.replacement,
                    DocumentPoint.Text(id, delta.from),
                    DocumentPoint.Text(id, delta.to),
                ),
        )
        if (result is DispatchResult.Rejected) {
            refresh()
            notifyListeners()
            return result
        }
        val selectedId = (snapshot.selection as? EditorSelection.Range)?.head
            ?.let { (it as? DocumentPoint.Text)?.blockId }
        if (selectedId != null && selectedId != id && inScope(selectedId)) activeBlockId = selectedId
        refresh()
        val selected = if (replaceSelection == null && activeBlockId == id && selection.validFor(this.text)) {
            val expected = EditorSelection.Range(
                DocumentPoint.Text(id, selection.anchor),
                DocumentPoint.Text(id, selection.head),
            )
            // ReplaceDocumentRange already places the canonical caret at the native
            // selection for the common insert/delete path. Avoid a second full-document
            // SetSelection transaction unless the IME supplied a distinct cursor.
            if (session.snapshot.selection == expected) null else setSelection(selection)
        } else null
        return result ?: selected
    }

    /** Applies a local selection in the active text block. */
    public fun setSelection(selection: EditorTextRange): DispatchResult {
        val id = activeBlockId ?: return reject("No active text block.")
        return setBlockSelection(id, selection)
    }

    /** Changes selection to a local range in the specified block. */
    public fun setBlockSelection(id: NodeId, selection: EditorTextRange): DispatchResult {
        if (activeBlockId != id && !setActiveBlock(id)) return reject("Text block is outside this input scope.")
        if (!selection.validFor(text)) return reject("Block selection is malformed.")
        if (composingBase != null) {
            this.selection = selection
            notifyListeners()
            return session.dispatch(EditorCommand.SetSelection(session.snapshot.selection))
        }
        val result = session.dispatch(EditorCommand.SetSelection(EditorSelection.Range(
            DocumentPoint.Text(id, selection.anchor),
            DocumentPoint.Text(id, selection.head),
        )))
        if (result is DispatchResult.Applied) {
            this.selection = selection
            notifyListeners()
        }
        return result
    }

    /** Cancels transient IME text and restores the current canonical document value. */
    public fun cancelComposition() {
        if (composingBase == null) return
        clearComposition()
        refresh()
        notifyListeners()
    }

    private fun clearComposition() {
        composingBase = null
        composingSelection = null
        composingDocument = null
        composingActiveMarks = emptySet()
        compositionTarget = null
        compositionRange = null
    }

    /** Dispatches a command through the backing editor session. */
    public fun dispatch(command: EditorCommand): DispatchResult = session.dispatch(command)

    /** Removes the session subscription and listeners without closing the session. */
    public fun dispose() {
        if (disposed) return
        disposed = true
        subscription?.close()
        subscription = null
        listeners.clear()
    }

    private fun initialBlockId(): NodeId? {
        val selected = (session.snapshot.selection as? EditorSelection.Range)?.head as? DocumentPoint.Text
        val document = session.snapshot.document
        return selected?.blockId?.takeIf { visibleTextHost(document, it, insideTable) != null }
            ?: firstVisibleTextHost(document, insideTable)?.id
    }

    private fun inScope(id: NodeId): Boolean =
        visibleTextHost(session.snapshot.document, id, insideTable) != null

    private fun canonicalText(id: NodeId): String =
        visibleTextHost(session.snapshot.document, id, insideTable)?.text.orEmpty()

    private fun selectionForActiveBlock(): EditorTextRange {
        val id = activeBlockId ?: return EditorTextRange(0, 0)
        val range = session.snapshot.selection as? EditorSelection.Range ?: return EditorTextRange(0, 0)
        val anchor = range.anchor as? DocumentPoint.Text ?: return EditorTextRange(0, 0)
        val head = range.head as? DocumentPoint.Text ?: return EditorTextRange(0, 0)
        if (anchor.blockId != id || head.blockId != id) return EditorTextRange(0, 0)
        return EditorTextRange(
            minOf(anchor.offset, head.offset),
            maxOf(anchor.offset, head.offset),
            backward = anchor.offset > head.offset,
        )
    }

    private fun refresh(followSelectionHead: Boolean = true) {
        val document = session.snapshot.document
        var host: TextHost? = null
        if (followSelectionHead) {
            val headBlockId = ((session.snapshot.selection as? EditorSelection.Range)?.head as? DocumentPoint.Text)?.blockId
            if (headBlockId != null) host = visibleTextHost(document, headBlockId, insideTable)
        }
        if (host == null) host = activeBlockId?.let { visibleTextHost(document, it, insideTable) }
        if (host == null) host = firstVisibleTextHost(document, insideTable)
        activeBlockId = host?.id
        text = host?.text.orEmpty()
        selection = selectionForActiveBlock()
    }

    private fun notifyListeners() {
        if (!disposed) listeners.toList().forEach { it(this) }
    }

    private fun reject(message: String): DispatchResult = DispatchResult.Rejected(
        Rejection(listOf(Diagnostic(DiagnosticCode.INVALID_FIELD, message))),
    )
}

private data class DocumentDelta(val from: Int, val to: Int, val replacement: String)

private fun documentDelta(old: String, next: String): DocumentDelta {
    var prefix = 0
    while (prefix < old.length && prefix < next.length && old[prefix] == next[prefix]) prefix++
    while (prefix > 0 && (!safeDocumentBoundary(old, prefix) || !safeDocumentBoundary(next, prefix))) prefix--
    var oldEnd = old.length
    var nextEnd = next.length
    while (oldEnd > prefix && nextEnd > prefix && old[oldEnd - 1] == next[nextEnd - 1]) {
        oldEnd--
        nextEnd--
    }
    while (!safeDocumentBoundary(old, oldEnd) || !safeDocumentBoundary(next, nextEnd)) {
        if (!safeDocumentBoundary(old, oldEnd)) oldEnd++
        if (!safeDocumentBoundary(next, nextEnd)) nextEnd++
    }
    return DocumentDelta(prefix, oldEnd, next.substring(prefix, nextEnd))
}

private fun EditorTextRange.validFor(text: String): Boolean =
    start in 0..text.length && endExclusive in start..text.length &&
        safeDocumentBoundary(text, start) && safeDocumentBoundary(text, endExclusive)

private fun safeDocumentBoundary(text: String, offset: Int): Boolean =
    offset == 0 || offset == text.length ||
        !(text[offset - 1].isHighSurrogate() && text[offset].isLowSurrogate())

private fun EditorSelection.Range.isCollapsed(): Boolean = anchor == head

private fun isWellFormedInput(text: String): Boolean {
    var offset = 0
    while (offset < text.length) {
        val char = text[offset]
        if (char.isHighSurrogate()) {
            if (offset + 1 >= text.length || !text[offset + 1].isLowSurrogate()) return false
            offset += 2
        } else {
            if (char.isLowSurrogate()) return false
            offset++
        }
    }
    return true
}

private fun visibleTextHost(document: RichTextDocument, id: NodeId, insideTable: NodeId?): TextHost? {
    val root = if (insideTable == null) document.root else findRichTextNode(document.root, insideTable) as? TableNode
        ?: return null
    fun visit(node: RichTextNode): TextHost? {
        if ((node as? IdentifiedNode)?.id == id) return node.asTextHost()
        return when (node) {
            is DocumentNode -> node.content.firstNotNullOfOrNull(::visit)
            is ToggleNode -> if (node.expanded) node.children.firstNotNullOfOrNull(::visit) else null
            is QuoteNode -> node.children.firstNotNullOfOrNull(::visit)
            is BulletListNode -> node.items.firstNotNullOfOrNull(::visit)
            is OrderedListNode -> node.items.firstNotNullOfOrNull(::visit)
            is ListItemNode -> node.content.firstNotNullOfOrNull(::visit)
            is TableNode -> node.rows.firstNotNullOfOrNull(::visit)
            is TableRow -> node.cells.firstNotNullOfOrNull(::visit)
            is TableCell -> node.blocks.firstNotNullOfOrNull(::visit)
            else -> null
        }
    }
    return visit(root)
}

private fun firstVisibleTextHost(document: RichTextDocument, insideTable: NodeId?): TextHost? {
    val root = if (insideTable == null) document.root else findRichTextNode(document.root, insideTable) as? TableNode
        ?: return null
    fun visit(node: RichTextNode): TextHost? = node.asTextHost() ?: when (node) {
        is DocumentNode -> node.content.firstNotNullOfOrNull(::visit)
        is ToggleNode -> if (node.expanded) node.children.firstNotNullOfOrNull(::visit) else null
        is QuoteNode -> node.children.firstNotNullOfOrNull(::visit)
        is BulletListNode -> node.items.firstNotNullOfOrNull(::visit)
        is OrderedListNode -> node.items.firstNotNullOfOrNull(::visit)
        is ListItemNode -> node.content.firstNotNullOfOrNull(::visit)
        is TableNode -> node.rows.firstNotNullOfOrNull(::visit)
        is TableRow -> node.cells.firstNotNullOfOrNull(::visit)
        is TableCell -> node.blocks.firstNotNullOfOrNull(::visit)
        else -> null
    }
    return visit(root)
}

private fun RichTextNode.asTextHost(): TextHost? = when (this) {
    is ParagraphNode -> TextHost(id, content)
    is ExtensionTextNode -> TextHost(id, content)
    is HeadingNode -> TextHost(id, content)
    is CodeBlockNode -> TextHost(id, content)
    is TodoNode -> TextHost(id, content)
    is ToggleNode -> TextHost(id, content)
    else -> null
}
