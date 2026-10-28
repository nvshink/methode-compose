package dev.methode.editor.compose

import androidx.compose.runtime.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import dev.methode.editor.core.*
import dev.methode.editor.format.json.CanonicalJsonFormat

/** Compose state for the compact single-host editing surface. */
@Stable
internal class SingleHostTextFieldState internal constructor(
    internal val controller: EditorTextController,
    /** Available chip definitions; an empty list does not restrict chip insertion. */
    public val chips: List<ChipDefinition> = emptyList(),
    private val clipboardCodec: ClipboardCodec? = CanonicalJsonFormat,
) {
    private var subscription: EditorSubscription? = null
    private var disposed: Boolean = false
    private var snapshotState by mutableStateOf(controller.snapshot)
    private var clipboardAdapter: MethodeEditorClipboardAdapter? = null
    private var platformClipboardAdapter: MethodeEditorClipboardAdapter? = null
    internal val hasCustomClipboardAdapter: Boolean get() = clipboardAdapter != null

    /** Installs the clipboard adapter used for keyboard copy, cut and paste. */
    public fun setClipboardAdapter(adapter: MethodeEditorClipboardAdapter?) { clipboardAdapter = adapter }
    internal fun setPlatformClipboardAdapter(adapter: MethodeEditorClipboardAdapter?) { platformClipboardAdapter = adapter }

    /** Copies the selected inline content in internal, HTML and plain-text representations. */
    public fun copySelection(): MethodeEditorClipboardContent? {
        val selected = selection as? EditorSelection.Text ?: return null
        if (selected.anchor.parentId != basicTextHostId || selected.head.parentId != basicTextHostId) return null
        val start = minOf(selected.anchor.offset, selected.head.offset)
        val end = maxOf(selected.anchor.offset, selected.head.offset)
        if (start == end) return null
        val paragraph = findNode(content.root, basicTextHostId) as? ParagraphNode ?: return null
        val fragment = MethodeEditorFragment(listOf(ParagraphNode(basicTextHostId, sliceInline(paragraph.content, start, end))))
        val json = clipboardCodec?.encode(RichTextDocument(content.id, schema = content.schema,
            root = DocumentNode(fragment.blocks)), session.compiledSchema)
        return MethodeEditorClipboardContent(json, fragmentText(fragment), fragment, ClipboardHtml.encode(fragment))
    }

    internal fun deleteClipboardSelection(): DispatchResult = controller.dispatch(EditorCommand.DeleteText())

    internal fun performClipboardAction(action: NativeDocumentInputAction): Boolean {
        val adapter = clipboardAdapter ?: platformClipboardAdapter ?: return false
        return when (action) {
            NativeDocumentInputAction.Copy -> copySelection()?.let { runCatching { adapter.write(it) }.isSuccess } ?: false
            NativeDocumentInputAction.Cut -> copySelection()?.let { copied ->
                if (!editable || runCatching { adapter.write(copied) }.isFailure) false
                else deleteClipboardSelection() is DispatchResult.Applied
            } ?: false
            NativeDocumentInputAction.Paste -> if (!editable) false else runCatching { adapter.read() }.getOrNull()?.let {
                paste(it) is DispatchResult.Applied
            } ?: false
            else -> false
        }
    }

    /** Inserts a compatible clipboard fragment into this single-host field. */
    public fun paste(content: MethodeEditorClipboardContent): DispatchResult {
        val selected = selection as? EditorSelection.Text ?: return invalidBasicChipSelection()
        val fragment = content.fragment ?: content.internalJson?.let { json ->
            runCatching { clipboardCodec?.decode(json, session.compiledSchema)?.blocks?.let(::MethodeEditorFragment) }.getOrNull()
        } ?: content.html?.let(ClipboardHtml::decode) ?: plainTextFragment(content.plainText)
        val inline = buildList<RichTextNode> {
            fragment.blocks.forEachIndexed { index, block ->
                if (index > 0) add(TextNode("\n"))
                val nodes = block.clipboardInlineContent()
                if (nodes != null) addAll(nodes) else add(TextNode(nodeText(block)))
            }
        }.map { cloneNodeWithFreshIds(it, "basic-paste-${snapshot.revision + 1}", clipboardCodec) }
        return controller.dispatch(EditorCommand.ReplaceInlineContent(inline, selected.anchor, selected.head))
    }

    /** The backing session, limited to a single inline text host. */
    public val session: EditorSession get() = controller.session
    /** Current immutable snapshot of the backing session. */
    public val snapshot: EditorSnapshot get() = snapshotState
    /** Current canonical document. */
    public val content: RichTextDocument get() = snapshotState.document
    /** Current selection projected for this surface. */
    public val selection: EditorSelection get() = snapshotState.selection
    /** Whether document-changing commands are enabled. */
    public val editable: Boolean get() = session.isEditable
    /** Whether undo is currently available. */
    public val canUndo: Boolean get() {
        snapshotState
        return session.canUndo
    }
    /** Whether redo is currently available. */
    public val canRedo: Boolean get() {
        snapshotState
        return session.canRedo
    }

    init {
        subscription = controller.subscribe { snapshotState = it.snapshot }
    }

    /** Inserts an atomic chip at the current selection and returns the dispatch result. */
    public fun insertChip(chip: ChipDefinition): DispatchResult {
        if (chips.isNotEmpty() && chips.none { it.type == chip.type && it.id == chip.id }) {
            return DispatchResult.Rejected(dev.methode.editor.core.Rejection(listOf(
                Diagnostic(DiagnosticCode.POLICY_REJECTED, "This chip is not enabled by the basic surface."),
            )))
        }
        val selection = selection as? EditorSelection.Text ?: return invalidBasicChipSelection()
        val node = ChipNode(
            id = NodeId("chip-${snapshotState.revision + 1}-${chip.id}"),
            label = chip.label,
            payload = chip.payload,
            chipType = chip.type,
        )
        return controller.dispatch(EditorCommand.ReplaceInlineContent(listOf(node), selection.anchor, selection.head))
    }

    /** Reconciles a native single-line/multi-line text field with the inline document. */
    internal fun onValueChange(value: TextFieldValue): Boolean {
        val beforeRevision = snapshotState.revision
        val result = controller.applyTextChange(
            id = basicTextHostId,
            text = value.text,
            selection = value.selection.toEditorTextRange(),
            composing = value.composition != null,
        )
        return result is DispatchResult.Rejected || snapshotState.revision != beforeRevision
    }

    internal fun handleKey(event: androidx.compose.ui.input.key.KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown || !(event.isCtrlPressed || event.isMetaPressed)) return false
        val adapter = clipboardAdapter ?: platformClipboardAdapter
        return when (event.key) {
            Key.C -> adapter?.let { clipboard -> copySelection()?.let { runCatching { clipboard.write(it) } }; true } ?: false
            Key.X -> adapter?.let { clipboard ->
                copySelection()?.let { copied -> if (runCatching { clipboard.write(copied) }.isSuccess) controller.dispatch(EditorCommand.DeleteText()) }
                true
            } ?: false
            Key.V -> adapter?.let { clipboard ->
                runCatching { clipboard.read() }.getOrNull()?.let { if (event.isShiftPressed) paste(MethodeEditorClipboardContent(plainText = it.plainText)) else paste(it) }
                true
            } ?: false
            Key.Z -> { if (event.isShiftPressed) redo() else undo(); true }
            Key.Y -> { redo(); true }
            Key.B -> { toggleMark(dev.methode.editor.core.Bold); true }
            Key.I -> { toggleMark(dev.methode.editor.core.Italic); true }
            else -> false
        }
    }

    /** Dispatches undo and returns the result. */
    public fun undo(): DispatchResult = controller.dispatch(EditorCommand.Undo)

    /** Dispatches redo and returns the result. */
    public fun redo(): DispatchResult = controller.dispatch(EditorCommand.Redo)

    /** Dispatches a change to the document selection. */
    public fun setSelection(selection: EditorSelection): DispatchResult = controller.dispatch(EditorCommand.SetSelection(selection))

    /** Toggles a mark at the current selection. */
    public fun toggleMark(mark: dev.methode.editor.core.Mark): DispatchResult =
        controller.dispatch(EditorCommand.ToggleMark(mark))

    /** Applies/removes a mark idempotently across mixed text runs as one history entry. */
    internal fun setMark(mark: Mark, enabled: Boolean): DispatchResult {
        val selected = selection as? EditorSelection.Text ?: return invalidBasicChipSelection()
        val from = minOf(selected.anchor.offset, selected.head.offset)
        val to = maxOf(selected.anchor.offset, selected.head.offset)
        if (from == to) return if ((mark.type in snapshot.activeMarks) != enabled) toggleMark(mark)
            else setSelection(selected)
        val paragraph = content.blocks.single() as ParagraphNode
        var offset = 0
        val commands = buildList {
            paragraph.content.forEach { node ->
                val length = if (node is TextNode) node.text.length else 1
                val start = maxOf(from, offset)
                val end = minOf(to, offset + length)
                if (node is TextNode && start < end) {
                    val existing = node.marks.firstOrNull { it.type == mark.type }
                    val range = EditorSelection.Text(TextPosition(basicTextHostId, start), TextPosition(basicTextHostId, end))
                    if (existing != null && (!enabled || existing != mark)) add(EditorCommand.ToggleMark(existing, range))
                    if (enabled && existing != mark) add(EditorCommand.ToggleMark(mark, range))
                }
                offset += length
            }
        }
        return if (commands.isEmpty()) setSelection(selected)
        else controller.dispatch(EditorCommand.Atomic(commands, finalSelection = selected))
    }

    internal fun dispose() {
        if (disposed) return
        disposed = true
        subscription?.close()
        subscription = null
        controller.dispose()
    }
}

internal val basicTextHostId: NodeId = NodeId("basic-text")

internal fun invalidBasicChipSelection(): DispatchResult.Rejected = DispatchResult.Rejected(
    dev.methode.editor.core.Rejection(listOf(Diagnostic(
        DiagnosticCode.INVALID_FIELD,
        "Chip insertion requires a text range.",
    ))),
)

