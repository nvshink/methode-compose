@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package dev.methode.editor.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.methode.editor.core.BlockNode
import dev.methode.editor.core.Bold
import dev.methode.editor.core.BulletListNode
import dev.methode.editor.core.ChipDefinition
import dev.methode.editor.core.ChipNode
import dev.methode.editor.core.CodeBlockNode
import dev.methode.editor.core.DividerNode
import dev.methode.editor.core.DispatchResult
import dev.methode.editor.core.Diagnostic
import dev.methode.editor.core.DiagnosticCode
import dev.methode.editor.core.DocumentNode
import dev.methode.editor.core.EditorCapabilities
import dev.methode.editor.core.EditorCommand
import dev.methode.editor.core.EditorSelection
import dev.methode.editor.core.EditorSession
import dev.methode.editor.core.EditorSnapshot
import dev.methode.editor.core.EditorSubscription
import dev.methode.editor.core.EditorTextController
import dev.methode.editor.core.EditorTextRange
import dev.methode.editor.core.HeadingNode
import dev.methode.editor.core.InlineCode
import dev.methode.editor.core.Italic
import dev.methode.editor.core.Link
import dev.methode.editor.core.ListItemNode
import dev.methode.editor.core.NodeId
import dev.methode.editor.core.OrderedListNode
import dev.methode.editor.core.ParagraphNode
import dev.methode.editor.core.QuoteNode
import dev.methode.editor.core.RichTextDocument
import dev.methode.editor.core.RichTextNode
import dev.methode.editor.core.ResolvedTextSelection
import dev.methode.editor.core.TextNode
import dev.methode.editor.core.TextPosition
import dev.methode.editor.core.TableCell
import dev.methode.editor.core.TableNode
import dev.methode.editor.core.TodoNode
import dev.methode.editor.core.ToggleNode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import dev.methode.editor.core.TypeId
import dev.methode.editor.core.resolveTextSelection
import dev.methode.editor.core.textHosts

/** Backwards-compatible Compose name for a UI-neutral text range. */
public typealias MethodeEditorTextRange = EditorTextRange

/** The two representations written by an editor clipboard adapter. */
@Immutable
public data class MethodeEditorClipboardContent(
    public val internalJson: String? = null,
    public val plainText: String,
    public val fragment: MethodeEditorFragment? = null,
)

/** Narrow platform glue: implementations map this payload to MIME/flavors. */
public interface MethodeEditorClipboardAdapter {
    public fun write(content: MethodeEditorClipboardContent)
    public fun read(): MethodeEditorClipboardContent?
}

/** A validated in-memory fragment used when a platform can carry rich payloads. */
@Immutable
public data class MethodeEditorFragment(
    public val blocks: List<BlockNode>,
)

/** State-based input buffer for exactly one paragraph, heading, or list-item text block. */
@Stable
public class MethodeEditorTextBlockState internal constructor(
    public val id: NodeId,
    initialText: String,
) {
    public val textFieldState: TextFieldState = TextFieldState(initialText)
    public val text: String get() = textFieldState.text.toString()
    public val selection: TextRange get() = textFieldState.selection
    public val isComposing: Boolean get() = textFieldState.composition != null

    internal fun reconcile(text: String, selection: TextRange?) {
        if (isComposing) return
        if (textFieldState.text.toString() != text || selection != null && textFieldState.selection != selection) {
            textFieldState.edit {
                replace(0, length, text)
                selection?.let { this.selection = it }
            }
        }
    }
}

/** Read-only selection information projected onto one rendered top-level block. */
@Immutable
public data class MethodeEditorSelection(
    public val isSelected: Boolean = false,
    public val ranges: Map<NodeId, MethodeEditorTextRange> = emptyMap(),
) {
    public fun rangeFor(nodeId: NodeId): MethodeEditorTextRange? = ranges[nodeId]
}

/** Stable state holder for one top-level block. Its identity is keyed by [block.id]. */
@Stable
public class MethodeEditorBlockState internal constructor(
    initialBlock: BlockNode,
    initialSelection: MethodeEditorSelection,
    private val textStateProvider: () -> MethodeEditorTextBlockState? = { null },
) {
    private var blockState by mutableStateOf(initialBlock)
    private var selectionState by mutableStateOf(initialSelection)

    public val block: BlockNode get() = blockState
    public val node: BlockNode get() = blockState
    public val id: NodeId get() = blockState.id
    public val selection: MethodeEditorSelection get() = selectionState
    public val textFieldState: TextFieldState? get() = textStateProvider()?.textFieldState

    internal fun updateBlock(next: BlockNode) {
        if (blockState !== next) blockState = next
    }

    internal fun updateSelection(next: MethodeEditorSelection) {
        if (selectionState != next) selectionState = next
    }
}

/** Renderer hooks for the built-in block types. Null hooks use the Foundation renderer. */
@Stable
public class MethodeEditorRendererSlots(
    public val paragraph: MethodeEditorBlockRenderer? = null,
    public val heading: MethodeEditorBlockRenderer? = null,
    public val codeBlock: MethodeEditorBlockRenderer? = null,
    public val bulletList: MethodeEditorBlockRenderer? = null,
    public val orderedList: MethodeEditorBlockRenderer? = null,
    public val byType: Map<TypeId, MethodeEditorBlockRenderer> = emptyMap(),
    public val fallback: MethodeEditorBlockRenderer? = null,
    public val todo: MethodeEditorBlockRenderer? = null,
    public val toggle: MethodeEditorBlockRenderer? = null,
    public val quote: MethodeEditorBlockRenderer? = null,
    public val table: MethodeEditorBlockRenderer? = null,
    public val divider: MethodeEditorBlockRenderer? = null,
)

public typealias MethodeEditorBlockRenderer = @Composable (MethodeEditorBlockState) -> Unit

/** Compose-side extension registry. Core extensions must use the same TypeId. */
@Stable
public class MethodeEditorExtensionSet(
    public val renderers: Map<TypeId, MethodeEditorBlockRenderer> = emptyMap(),
) {
    public companion object {
        public fun defaults(): MethodeEditorExtensionSet = MethodeEditorExtensionSet()
    }
}

public typealias MethodeEditorBlockRegistry = MethodeEditorExtensionSet

@Stable
public class MethodeBasicTextFieldState internal constructor(
    public val editor: MethodeEditorState,
    public val chips: List<ChipDefinition> = emptyList(),
) {
    public fun insertChip(chip: ChipDefinition): DispatchResult {
        if (chips.isNotEmpty() && chips.none { it.type == chip.type && it.id == chip.id }) {
            return DispatchResult.Rejected(dev.methode.editor.core.Rejection(listOf(
                Diagnostic(DiagnosticCode.POLICY_REJECTED, "This chip is not enabled by the basic surface."),
            )))
        }
        return editor.insertChip(chip)
    }
}

@Stable
public class MethodeTextFieldState internal constructor(
    public val editor: MethodeEditorState,
) {
    /** The current canonical document content. */
    public val content: RichTextDocument get() = editor.document

    public fun insertChip(chip: ChipDefinition): DispatchResult = editor.insertChip(chip)
}

/** Foundation-only colors used by the default renderer. */
public object MethodeEditorDefaults {
    public val selectionColor: Color = Color(0x663D7BFF)
    public val placeholderColor: Color = Color(0xFF757575)
    public val linkColor: Color = Color(0xFF1565C0)
    public val codeBackgroundColor: Color = Color(0x14000000)
    public val chipBackgroundColor: Color = Color(0x223D7BFF)
    public val listMarkerColor: Color = Color(0xFF616161)
}

/**
 * Compose state adapter for the headless editor session.
 *
 * The session has one subscription and every top-level block keeps its holder
 * until its NodeId leaves the document.
 */
@Stable
public class MethodeEditorState public constructor(
    public val controller: EditorTextController,
) {
    public val session: EditorSession get() = controller.session

    public constructor(session: EditorSession) : this(EditorTextController(session))

    internal constructor(
        session: EditorSession,
        singleHost: Boolean,
        sequentialBlocksOnly: Boolean = false,
    ) : this(EditorTextController(session, singleHost, sequentialBlocksOnly = sequentialBlocksOnly))

    public constructor(
        initialDocument: RichTextDocument,
        capabilities: EditorCapabilities = EditorCapabilities(editable = true),
        selection: EditorSelection = EditorSelection.All,
    ) : this(EditorSession.create(initialDocument, selection = selection, capabilities = capabilities))

    private var subscription: EditorSubscription? = null
    private var disposed = false
    private var snapshotState by mutableStateOf(session.snapshot)
    private var canUndoState by mutableStateOf(session.canUndo)
    private var canRedoState by mutableStateOf(session.canRedo)
    private var blockIdsState by mutableStateOf(emptyList<NodeId>())
    private var focusedIdState by mutableStateOf<NodeId?>(null)
    private var focusRequestState by mutableStateOf<FocusRequest?>(null)
    private var clipboardAdapterState by mutableStateOf<MethodeEditorClipboardAdapter?>(null)
    private val holders = LinkedHashMap<NodeId, MethodeEditorBlockState>()
    private val textStates = LinkedHashMap<NodeId, MethodeEditorTextBlockState>()
    private var recognitionScope: CoroutineScope? = null
    private val blockInputJobs = LinkedHashMap<NodeId, Job>()

    public val snapshot: EditorSnapshot get() = snapshotState
    public val document: RichTextDocument get() = snapshotState.document
    public val selection: EditorSelection get() = snapshotState.selection
    public val blockIds: List<NodeId> get() = blockIdsState
    public val editable: Boolean get() = controller.session.isEditable
    public val canUndo: Boolean get() = canUndoState
    public val canRedo: Boolean get() = canRedoState
    public val focusedBlockId: NodeId? get() = focusedIdState
    public val focusRequest: FocusRequest? get() = focusRequestState
    public val clipboardAdapter: MethodeEditorClipboardAdapter? get() = clipboardAdapterState

    init {
        applySnapshot(controller.snapshot)
        subscription = controller.subscribe { state -> applySnapshot(state.snapshot) }
    }

    public fun blockState(id: NodeId): MethodeEditorBlockState? = holders[id]

    /** Returns the stable state-based text buffer for any editable text host, including list items. */
    public fun textBlockState(id: NodeId): MethodeEditorTextBlockState? {
        val host = controller.host(id) ?: return null
        return textStates.getOrPut(id) {
            MethodeEditorTextBlockState(id, host.text).also { textState ->
                textState.textFieldState.edit {
                    selection = TextRange(host.selection.start, host.selection.endExclusive)
                }
            }
        }
    }

    internal val retainedTextBufferCount: Int get() = textStates.size

    internal fun attachRecognitionScope(scope: CoroutineScope) {
        recognitionScope = scope
    }

    /** Content type is intentionally the renderer type, not the block ID. */
    public fun contentType(id: NodeId): TypeId = holders[id]?.block?.type ?: TypeId("core:unknown")

    public fun dispatch(command: EditorCommand): DispatchResult {
        val result = controller.dispatch(command)
        if (command is EditorCommand.InsertBlock ||
            command is EditorCommand.InsertTableRow ||
            command is EditorCommand.InsertTableColumn ||
            command is EditorCommand.DeleteTableRow ||
            command is EditorCommand.DeleteTableColumn
        ) {
            if (result is DispatchResult.Applied) {
                val caret = result.change.snapshot.selection as? EditorSelection.Text
                caret?.head?.let { requestFocus(it.parentId, it.offset) }
            }
        }
        return result
    }

    public fun setSelection(selection: EditorSelection.Text): DispatchResult = dispatch(EditorCommand.SetSelection(selection))

    public fun toggleMark(mark: dev.methode.editor.core.Mark): DispatchResult = dispatch(EditorCommand.ToggleMark(mark))

    public fun setLink(href: String, title: String? = null): DispatchResult =
        dispatch(EditorCommand.SetLink(href, title))

    public fun removeLink(): DispatchResult = dispatch(EditorCommand.RemoveLink())

    public fun splitBlock(id: NodeId, offset: Int, newBlockId: NodeId = NodeId("${id.value}-split-${snapshot.revision + 1}")): DispatchResult {
        val newBlockType = (findNode(document.root, id) as? HeadingNode)?.let {
            dev.methode.editor.core.BuiltInTypes.paragraph
        }
        return dispatch(EditorCommand.SplitBlock(id, offset, newBlockId, newBlockType))
    }

    public fun wrapInList(blockIds: List<NodeId>, ordered: Boolean = false): DispatchResult =
        dispatch(EditorCommand.WrapList(blockIds, ordered = ordered))

    public fun liftListItem(itemId: NodeId): DispatchResult = dispatch(EditorCommand.LiftListItem(itemId))

    public fun indentBlock(blockId: NodeId): DispatchResult = dispatch(EditorCommand.IndentBlock(blockId))

    public fun outdentBlock(blockId: NodeId): DispatchResult = dispatch(EditorCommand.OutdentBlock(blockId))

    public fun deleteBlock(blockId: NodeId): DispatchResult = dispatch(EditorCommand.DeleteBlock(blockId))

    public fun insertTableRow(tableId: NodeId, index: Int = Int.MAX_VALUE): DispatchResult {
        val table = findNode(document.root, tableId) as? TableNode
            ?: return dispatch(EditorCommand.InsertTableRow(tableId, index, emptyList()))
        val width = table.rows.firstOrNull()?.cells?.size ?: 0
        val ids = List(width) { column -> NodeId("${tableId.value}-row-${snapshot.revision + 1}-c$column") }
        return dispatch(EditorCommand.InsertTableRow(tableId, index, ids))
    }

    public fun insertTableColumn(tableId: NodeId, index: Int = Int.MAX_VALUE): DispatchResult {
        val table = findNode(document.root, tableId) as? TableNode
            ?: return dispatch(EditorCommand.InsertTableColumn(tableId, index, emptyList()))
        val ids = List(table.rows.size) { row -> NodeId("${tableId.value}-column-${snapshot.revision + 1}-r$row") }
        return dispatch(EditorCommand.InsertTableColumn(tableId, index, ids))
    }

    public fun deleteTableRow(tableId: NodeId, index: Int): DispatchResult =
        dispatch(EditorCommand.DeleteTableRow(tableId, index))

    public fun deleteTableColumn(tableId: NodeId, index: Int): DispatchResult =
        dispatch(EditorCommand.DeleteTableColumn(tableId, index))

    public fun deleteSelection(): DispatchResult = dispatch(EditorCommand.DeleteText())

    public fun undo(): DispatchResult = dispatch(EditorCommand.Undo)

    public fun redo(): DispatchResult = dispatch(EditorCommand.Redo)

    public fun setClipboardAdapter(adapter: MethodeEditorClipboardAdapter?) {
        clipboardAdapterState = adapter
    }

    /** Copies both rich internal data and the required plain-text fallback. */
    public fun copySelection(): MethodeEditorClipboardContent? {
        val selection = snapshot.selection as? EditorSelection.Text ?: return null
        val resolved = document.resolveTextSelection(selection) ?: return null
        if (resolved.start == resolved.end) return null
        val text = selectedPlainText(resolved)
        val fragment = selectedFragment(resolved)
        return MethodeEditorClipboardContent(
            internalJson = fragment?.let(::encodeInternalFragment),
            plainText = text,
            fragment = fragment,
        )
    }

    /** Pastes an in-process fragment when available, otherwise the plain text fallback. */
    public fun paste(content: MethodeEditorClipboardContent): DispatchResult {
        val selection = snapshot.selection as? EditorSelection.Text
            ?: return dispatch(EditorCommand.SetSelection(EditorSelection.All))
        val fragment = content.fragment ?: plainTextFragment(content.plainText)
        val blocks = fragment.blocks
        if (blocks.isEmpty()) return dispatch(EditorCommand.ReplaceText("", selection.anchor, selection.head))
        val first = blocks.first().inlineContent()
            ?: return dispatch(EditorCommand.ReplaceText(content.plainText, selection.anchor, selection.head))
        var result = dispatch(EditorCommand.ReplaceInlineContent(first, selection.anchor, selection.head))
        if (result !is DispatchResult.Applied) return result
        blocks.drop(1).forEachIndexed { index, block ->
            val caret = (snapshot.selection as? EditorSelection.Text)?.head ?: return@forEachIndexed
            val newId = NodeId("${caret.parentId.value}-paste-${snapshot.revision + index + 1}")
            result = dispatch(EditorCommand.SplitBlock(caret.parentId, caret.offset, newId))
            if (result is DispatchResult.Applied) {
                val inline = block.inlineContent()
                result = if (inline == null) result else dispatch(
                    EditorCommand.ReplaceInlineContent(inline, TextPosition(newId, 0), TextPosition(newId, 0)),
                )
            }
        }
        return result
    }

    internal fun onFocusChanged(id: NodeId, focused: Boolean) {
        if (focused) focusedIdState = id else if (focusedIdState == id) focusedIdState = null
    }

    internal fun requestFocus(id: NodeId, offset: Int = 0) {
        focusRequestState = FocusRequest(id, offset, focusRequestState?.generation?.plus(1) ?: 1L)
    }

    internal fun consumeFocusRequest(request: FocusRequest) {
        if (focusRequestState == request) focusRequestState = null
    }

    internal fun onTextFieldChange(id: NodeId, text: String, selection: TextRange, composing: Boolean): Boolean {
        val beforeRevision = snapshot.revision
        val beforeDocument = document
        val wasFocused = focusedIdState == id
        val canonicalText = controller.host(id)?.text
        val newlineOffset = if (!composing && canonicalText != null && findNode(document.root, id) !is CodeBlockNode) {
            insertedNewlineOffset(canonicalText, text)
        } else null
        if (newlineOffset != null) {
            val withoutNewline = text.removeRange(newlineOffset, newlineOffset + 1)
            val sanitizedSelection = TextRange(
                selection.start.mapAfterRemoved(newlineOffset),
                selection.end.mapAfterRemoved(newlineOffset),
            )
            val sanitized = controller.applyTextChange(
                id = id,
                text = withoutNewline,
                selection = EditorTextRange(sanitizedSelection.start, sanitizedSelection.end),
                composing = false,
            )
            if (sanitized is DispatchResult.Rejected) {
                textStates[id]?.reconcile(canonicalText.orEmpty(), null)
                return false
            }
            val caret = (snapshot.selection as? EditorSelection.Text)
                ?.takeIf { it.anchor.parentId == id && it.head.parentId == id }
                ?.head?.offset
                ?: sanitizedSelection.start
            textStates[id]?.reconcile(controller.host(id)?.text.orEmpty(), TextRange(caret))
            handleEnter(id, TextRange(caret))
            return snapshot.revision != beforeRevision
        }
        if (recognitionScope != null && controller.hasBlockInputMatch(id, text)) {
            // A controlled BasicTextField can report the marker once more after
            // the async conversion already replaced its value. Do not replay
            // the completed conversion against the newly-created list item.
            if (blockInputJobs[id]?.isCompleted == true) {
                blockInputJobs.remove(id)
                return true
            }
            scheduleBlockInputRecognition(id, text, selection, composing)
            // The candidate is intentionally not committed to the text field. Returning
            // true also clears a possible composing value before the coroutine applies it.
            return true
        }
        val result = controller.applyTextChange(
            id = id,
            text = text,
            selection = EditorTextRange(selection.start, selection.end),
            composing = composing,
        )
        if (result is DispatchResult.Rejected) {
            textStates[id]?.reconcile(controller.host(id)?.text.orEmpty(), null)
        }
        val changed = snapshot.revision != beforeRevision
        if (recognitionScope != null) {
            blockInputJobs.remove(id)?.cancel()
            return changed
        }
        if (changed && wasFocused && blockInputChanged(beforeDocument, document, id)) {
            (snapshot.selection as? EditorSelection.Text)
                ?.head
                ?.let { requestFocus(it.parentId, it.offset) }
        }
        return changed
    }

    private fun scheduleBlockInputRecognition(id: NodeId, text: String, selection: TextRange, composing: Boolean) {
        val scope = recognitionScope ?: return
        blockInputJobs.remove(id)?.cancel()
        blockInputJobs[id] = scope.launch {
            // Give a subsequent IME callback a chance to replace this candidate.
            yield()
            if (disposed || !controller.hasBlockInputMatch(id, text)) return@launch
            val beforeDocument = document
            controller.applyTextChange(
                id = id,
                text = text,
                selection = EditorTextRange(selection.start, selection.end),
                composing = composing,
            )
            if (focusedIdState == id && blockInputChanged(beforeDocument, document, id)) {
                (snapshot.selection as? EditorSelection.Text)
                    ?.head
                    ?.let { requestFocus(it.parentId, it.offset) }
            }
        }
    }

    /** Inserts an atomic chip at the current text selection. */
    public fun insertChip(chip: ChipDefinition): DispatchResult {
        val selection = snapshot.selection as? EditorSelection.Text
            ?: return DispatchResult.Rejected(dev.methode.editor.core.Rejection(
                listOf(dev.methode.editor.core.Diagnostic(
                    dev.methode.editor.core.DiagnosticCode.INVALID_FIELD,
                    "Chip insertion requires a text selection.",
                )),
            ))
        val node = ChipNode(
            id = NodeId("chip-${snapshot.revision + 1}-${chip.id}"),
            label = chip.label,
            payload = chip.payload,
            chipType = chip.type,
        )
        return dispatch(EditorCommand.ReplaceInlineContent(listOf(node), selection.anchor, selection.head))
    }

    internal fun handleKey(id: NodeId, event: androidx.compose.ui.input.key.KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        val field = textStates[id] ?: return false
        val selection = field.selection
        val collapsed = selection.collapsed
        val previous = if (controller.singleHost) null else controller.previousHostId(id)
        val next = if (controller.singleHost) null else controller.nextHostId(id)
        val shortcut = event.isCtrlPressed || event.isMetaPressed
        if (shortcut) {
            when (event.key) {
                Key.Z -> { if (event.isShiftPressed) redo() else undo(); return true }
                Key.Y -> { redo(); return true }
                Key.B -> { toggleMark(dev.methode.editor.core.Bold); return true }
                Key.I -> { toggleMark(dev.methode.editor.core.Italic); return true }
                Key.K -> return true // Host UI supplies the URL and calls setLink().
                Key.C -> clipboardAdapter?.let { copySelection()?.also(it::write); return true }
                Key.X -> clipboardAdapter?.let { copySelection()?.also(it::write); deleteSelection(); return true }
                Key.V -> clipboardAdapter?.read()?.let { paste(it); return true }
                else -> Unit
            }
        }
        val canonicalSelection = snapshot.selection as? EditorSelection.Text
        if ((event.key == Key.Backspace || event.key == Key.Delete) &&
            canonicalSelection != null && canonicalSelection.anchor != canonicalSelection.head &&
            (canonicalSelection.anchor.parentId == id || canonicalSelection.head.parentId == id)
        ) {
            val result = deleteSelection()
            if (result is DispatchResult.Applied) {
                (result.change.snapshot.selection as? EditorSelection.Text)?.head?.let { requestFocus(it.parentId, it.offset) }
            }
            return true
        }
        if (event.key == Key.Tab && !controller.singleHost) {
            tableCellForHost(document.root, id)?.let { current ->
                val cells = tableCells(document.root, current.tableId)
                val currentIndex = cells.indexOfFirst { it.row == current.row && it.column == current.column }
                val destinationIndex = currentIndex + if (event.isShiftPressed) -1 else 1
                val destination = cells.getOrNull(destinationIndex)
                val destinationHost = destination?.hosts?.let { hosts ->
                    if (event.isShiftPressed) hosts.lastOrNull() else hosts.firstOrNull()
                }
                if (destinationHost != null) {
                    val position = TextPosition(destinationHost, if (event.isShiftPressed) {
                        controller.host(destinationHost)?.text?.length ?: 0
                    } else 0)
                    setSelection(EditorSelection.Text(position, position))
                    requestFocus(position.parentId, position.offset)
                } else if (!event.isShiftPressed && currentIndex == cells.lastIndex) {
                    val result = insertTableColumn(current.tableId)
                    if (result is DispatchResult.Applied) {
                        tableCells(document.root, current.tableId)
                            .lastOrNull()
                            ?.hosts
                            ?.firstOrNull()
                            ?.let { hostId ->
                                val position = TextPosition(hostId, 0)
                                setSelection(EditorSelection.Text(position, position))
                                requestFocus(hostId, 0)
                            }
                    }
                }
                return true
            }
        }
        when (event.key) {
            Key.Enter -> return handleEnter(id)
            Key.Tab -> {
                val result = if (event.isShiftPressed) {
                    dispatch(EditorCommand.OutdentBlock(id))
                } else {
                    dispatch(EditorCommand.IndentBlock(id))
                }
                return result is DispatchResult.Applied
            }
            Key.Backspace -> if (collapsed && selection.start == 0) {
                if (field.text.isEmpty()) {
                    val result = dispatch(EditorCommand.DeleteBlock(id))
                    if (result is DispatchResult.Applied) {
                        val focusId = previous?.takeIf { findNode(document.root, it) != null }
                            ?: next?.takeIf { findNode(document.root, it) != null }
                        focusId?.let { focus ->
                            requestFocus(focus, if (focus == previous) controller.host(focus)?.text?.length ?: 0 else 0)
                        }
                    }
                    return true
                }
                if (previous != null) {
                    val previousLength = controller.host(previous)?.text?.length ?: 0
                    val result = dispatch(EditorCommand.MergeBlock(previous, id))
                    if (result is DispatchResult.Applied) requestFocus(previous, previousLength)
                    return true
                }
            }
            Key.Delete -> if (collapsed && selection.start == field.text.length && next != null) {
                val result = dispatch(EditorCommand.MergeBlock(id, next))
                if (result is DispatchResult.Applied) requestFocus(id, field.text.length)
                return true
            }
            Key.DirectionLeft -> {
                if (collapsed && selection.start == 0 && previous != null) {
                val previousLength = controller.host(previous)?.text?.length ?: 0
                    if (event.isShiftPressed) {
                        setSelection(EditorSelection.Text(TextPosition(id, 0), TextPosition(previous, previousLength)))
                    } else {
                        setSelection(EditorSelection.Text(TextPosition(previous, previousLength), TextPosition(previous, previousLength)))
                        requestFocus(previous, previousLength)
                    }
                    return true
                }
            }
            Key.DirectionRight -> {
                if (collapsed && selection.end == field.text.length && next != null) {
                    if (event.isShiftPressed) {
                        setSelection(EditorSelection.Text(TextPosition(id, field.text.length), TextPosition(next, 0)))
                    } else {
                        setSelection(EditorSelection.Text(TextPosition(next, 0), TextPosition(next, 0)))
                        requestFocus(next, 0)
                    }
                    return true
                }
            }
            else -> Unit
        }
        return false
    }

    internal fun handleEnter(id: NodeId, selectionOverride: TextRange? = null): Boolean {
        val field = textStates[id] ?: return false
        var selection = selectionOverride ?: field.selection
        if (!selection.collapsed) {
            val deleted = dispatch(EditorCommand.DeleteText(TextPosition(id, selection.min), TextPosition(id, selection.max)))
            if (deleted !is DispatchResult.Applied) return true
            selection = field.selection
        }
        val start = selection.min
        val node = findNode(document.root, id)
        val itemId = controller.listItemIdForHost(id)
        val text = controller.host(id)?.text ?: field.text
        val result = when {
            node is CodeBlockNode -> dispatch(EditorCommand.InsertText("\n", TextPosition(id, start)))
            itemId != null -> if (text.isEmpty()) {
                dispatch(EditorCommand.LiftListItem(itemId))
            } else {
                val suffix = snapshot.revision + 1
                dispatch(EditorCommand.SplitListItem(
                    itemId = itemId,
                    blockId = id,
                    offset = start,
                    newItemId = NodeId("${itemId.value}-split-$suffix"),
                    newBlockId = NodeId("${id.value}-split-$suffix"),
                ))
            }
            controller.singleHost -> dispatch(EditorCommand.InsertText("\n", TextPosition(id, start)))
            node is HeadingNode -> dispatch(EditorCommand.SplitBlock(
                blockId = id,
                offset = start,
                newBlockId = NodeId("${id.value}-split-${snapshot.revision + 1}"),
                newBlockType = dev.methode.editor.core.BuiltInTypes.paragraph,
            ))
            node is ParagraphNode -> splitBlock(id, start)
            node is TodoNode -> dispatch(EditorCommand.SplitBlock(
                blockId = id,
                offset = start,
                newBlockId = NodeId("${id.value}-split-${snapshot.revision + 1}"),
                newBlockType = if (text.isEmpty()) {
                    dev.methode.editor.core.BuiltInTypes.paragraph
                } else {
                    dev.methode.editor.core.BuiltInTypes.todo
                },
            ))
            node is ToggleNode -> dispatch(EditorCommand.SplitBlock(
                blockId = id,
                offset = start,
                newBlockId = NodeId("${id.value}-split-${snapshot.revision + 1}"),
                newBlockType = if (text.isEmpty() && node.children.isEmpty()) {
                    dev.methode.editor.core.BuiltInTypes.paragraph
                } else {
                    dev.methode.editor.core.BuiltInTypes.toggle
                },
            ))
            else -> null
        }
        if (result is DispatchResult.Applied) {
            (result.change.snapshot.selection as? EditorSelection.Text)?.head?.let { requestFocus(it.parentId, it.offset) }
        }
        return true
    }

    /** Closes this adapter subscription. An explicitly supplied session remains usable. */
    public fun dispose() {
        if (disposed) return
        disposed = true
        blockInputJobs.values.forEach(Job::cancel)
        blockInputJobs.clear()
        subscription?.close()
        subscription = null
        controller.dispose()
        holders.clear()
        textStates.clear()
    }

    private fun applySnapshot(next: EditorSnapshot) {
        if (disposed) return
        snapshotState = next
        canUndoState = session.canUndo
        canRedoState = session.canRedo
        val blocks = next.document.blocks
        val ids = blocks.map { it.id }
        if (blockIdsState != ids) blockIdsState = ids

        val activeIds = ids.toSet()
        holders.keys.toList().filterNot(activeIds::contains).forEach(holders::remove)
        val hosts = controller.hosts
        val activeTextIds = hosts.mapTo(hashSetOf()) { it.id }
        textStates.keys.toList().filterNot(activeTextIds::contains).forEach(textStates::remove)
        hosts.forEach { host ->
            textStates[host.id]?.let { textState ->
                // Critical IME invariant: canonical snapshots never replace an active composition buffer.
                textState.reconcile(host.text, localSelection(controller, next, host.id))
            }
        }
        val visuals = selectionVisuals(next)
        blocks.forEach { block ->
            val holder = holders.getOrPut(block.id) {
                MethodeEditorBlockState(
                    block,
                    visuals[block.id] ?: MethodeEditorSelection(),
                    textStateProvider = { textBlockState(block.id) },
                )
            }
            holder.updateBlock(block)
            holder.updateSelection(visuals[block.id] ?: MethodeEditorSelection())
        }
    }
}

private fun localSelection(controller: EditorTextController, snapshot: EditorSnapshot, id: NodeId): TextRange? {
    val selection = snapshot.selection as? EditorSelection.Text ?: return null
    val range = snapshot.document.resolveTextSelection(selection) ?: return null
    val hosts = controller.hosts
    val index = hosts.indexOfFirst { it.id == id }
    val startIndex = hosts.indexOfFirst { it.id == range.start.parentId }
    val endIndex = hosts.indexOfFirst { it.id == range.end.parentId }
    if (index < 0 || startIndex < 0 || endIndex < 0) return null
    return when {
        startIndex == endIndex && index == startIndex -> TextRange(range.start.offset, range.end.offset)
        startIndex != endIndex && index in startIndex..endIndex -> TextRange(
            if (index == startIndex) range.start.offset else 0,
            if (index == endIndex) range.end.offset else hosts[index].text.length,
        )
        else -> null
    }
}

private fun blockInputChanged(before: RichTextDocument, after: RichTextDocument, id: NodeId): Boolean {
    val wasTopLevel = before.blocks.any { it.id == id }
    val isTopLevel = after.blocks.any { it.id == id }
    if (wasTopLevel != isTopLevel) return true

    val previous = findNode(before.root, id) as? BlockNode
    val current = findNode(after.root, id) as? BlockNode
    return when {
        previous is HeadingNode && current is HeadingNode -> previous.level != current.level
        else -> previous?.type != current?.type
    }
}

private fun insertedNewlineOffset(old: String, next: String): Int? {
    var prefix = 0
    while (prefix < old.length && prefix < next.length && old[prefix] == next[prefix]) prefix++
    var oldEnd = old.length
    var nextEnd = next.length
    while (oldEnd > prefix && nextEnd > prefix && old[oldEnd - 1] == next[nextEnd - 1]) {
        oldEnd--
        nextEnd--
    }
    return prefix.takeIf { next.substring(prefix, nextEnd) == "\n" }
}

private fun Int.mapAfterRemoved(removedOffset: Int): Int = when {
    this <= removedOffset -> this
    else -> this - 1
}

@Immutable
public data class FocusRequest(
    public val id: NodeId,
    public val offset: Int,
    public val generation: Long,
)

/** Creates a stable adapter around an existing session. */
@Composable
public fun rememberMethodeEditorState(session: EditorSession): MethodeEditorState {
    val recognitionScope = rememberCoroutineScope()
    val state = remember(session) { MethodeEditorState(session) }
    state.attachRecognitionScope(recognitionScope)
    DisposableEffect(state) {
        onDispose(state::dispose)
    }
    return state
}

@Composable
private fun rememberMethodeEditorState(
    session: EditorSession,
    singleHost: Boolean,
    sequentialBlocksOnly: Boolean = false,
): MethodeEditorState {
    val recognitionScope = rememberCoroutineScope()
    val state = remember(session, singleHost, sequentialBlocksOnly) {
        MethodeEditorState(session, singleHost, sequentialBlocksOnly)
    }
    state.attachRecognitionScope(recognitionScope)
    DisposableEffect(state) {
        onDispose(state::dispose)
    }
    return state
}

/** Creates and owns a read-only session for a document. */
@Composable
public fun rememberMethodeEditorState(
    initialDocument: RichTextDocument,
    capabilities: EditorCapabilities = EditorCapabilities(editable = true),
    selection: EditorSelection = EditorSelection.All,
): MethodeEditorState {
    val recognitionScope = rememberCoroutineScope()
    val state = remember(initialDocument, capabilities, selection) {
        MethodeEditorState(
            EditorSession.create(
                document = initialDocument,
                selection = selection,
                capabilities = capabilities,
            ),
        )
    }
    state.attachRecognitionScope(recognitionScope)
    DisposableEffect(state) {
        onDispose(state::dispose)
    }
    return state
}

/** Creates the one-host surface used by compact rich-text inputs. */
@Composable
public fun rememberMethodeBasicTextFieldState(
    initialContent: List<RichTextNode> = emptyList(),
    chips: List<ChipDefinition> = emptyList(),
): MethodeBasicTextFieldState {
    val document = remember(initialContent) {
        RichTextDocument(
            id = dev.methode.editor.core.DocumentId("basic-text-field"),
            root = DocumentNode(listOf(ParagraphNode(NodeId("basic-text"), initialContent))),
        )
    }
    val editor = rememberMethodeEditorState(
        EditorSession.create(
            document,
            selection = EditorSelection.Text(TextPosition(NodeId("basic-text"), 0), TextPosition(NodeId("basic-text"), 0)),
        ),
        singleHost = true,
    )
    return remember(editor, chips) { MethodeBasicTextFieldState(editor, chips) }
}

/** Creates the document surface used by the full rich-text editor.
 * New blocks are restricted to the top-level document order.
 */
@Composable
public fun rememberMethodeTextFieldState(
    initialDocument: RichTextDocument,
    selection: EditorSelection = EditorSelection.All,
): MethodeTextFieldState {
    val session = remember(initialDocument, selection) {
        EditorSession.create(initialDocument, selection = selection)
    }
    val editor = rememberMethodeEditorState(
        session = session,
        singleHost = false,
        sequentialBlocksOnly = true,
    )
    return remember(editor) { MethodeTextFieldState(editor) }
}

/** Compact one-host editor. It deliberately has no document-level block navigation. */
@Composable
public fun MethodeBasicTextField(
    state: MethodeBasicTextFieldState,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    MethodeEditor(
        state = state.editor,
        modifier = modifier,
        renderers = MethodeEditorRendererSlots(),
        editable = enabled && state.editor.editable,
    )
}

/** Full document editor with cross-block selection and block renderers. */
@Composable
public fun MethodeTextField(
    state: MethodeTextFieldState,
    modifier: Modifier = Modifier,
    extensions: MethodeEditorExtensionSet = MethodeEditorExtensionSet.defaults(),
    quoteBackgroundColor: Color = Color.Transparent,
) {
    MethodeEditor(
        state = state.editor,
        modifier = modifier,
        renderers = MethodeEditorRendererSlots(byType = extensions.renderers),
        quoteBackgroundColor = quoteBackgroundColor,
    )
}

/** Read-only rich-text surface backed by a lazy viewport. */
@Composable
public fun MethodeEditor(
    state: MethodeEditorState,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    renderers: MethodeEditorRendererSlots = MethodeEditorRendererSlots(),
    editable: Boolean = state.editable,
    quoteBackgroundColor: Color = Color.Transparent,
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = contentPadding,
        verticalArrangement = verticalArrangement,
    ) {
        items(
            items = state.blockIds,
            key = { it.value },
        ) { id ->
            val block = state.blockState(id) ?: return@items
            RenderBlock(block, renderers, state, editable, quoteBackgroundColor)
        }
    }
}

@Composable
private fun RenderBlock(
    state: MethodeEditorBlockState,
    renderers: MethodeEditorRendererSlots,
    editor: MethodeEditorState,
    editable: Boolean,
    quoteBackgroundColor: Color,
) {
    val custom = renderers.byType[state.block.type]
    if (custom != null) {
        custom(state)
        return
    }
    when (state.block) {
        is ParagraphNode -> renderers.paragraph?.let { it(state); return }
        is HeadingNode -> renderers.heading?.let { it(state); return }
        is CodeBlockNode -> renderers.codeBlock?.let { it(state); return }
        is TodoNode -> renderers.todo?.let { it(state); return }
        is ToggleNode -> renderers.toggle?.let { it(state); return }
        is QuoteNode -> renderers.quote?.let { it(state); return }
        is TableNode -> renderers.table?.let { it(state); return }
        is DividerNode -> renderers.divider?.let { it(state); return }
        else -> Unit
    }
    when (state.block) {
        is ParagraphNode, is HeadingNode, is CodeBlockNode -> RenderTextBlock(state, editor, editable)
        is TodoNode -> RenderTodo(state, editor, editable)
        is ToggleNode -> RenderToggle(state, editor, editable, quoteBackgroundColor)
        is QuoteNode -> RenderQuote(state, editor, editable, quoteBackgroundColor)
        is TableNode -> RenderTable(state, editor, editable, quoteBackgroundColor)
        is DividerNode -> RenderDivider(state)
        is BulletListNode -> if (renderers.bulletList != null) renderers.bulletList.invoke(state) else RenderBulletList(state, editor, editable, quoteBackgroundColor)
        is OrderedListNode -> if (renderers.orderedList != null) renderers.orderedList.invoke(state) else RenderOrderedList(state, editor, editable, quoteBackgroundColor)
        else -> (renderers.fallback ?: ::RenderFallback)(state)
    }
}

@Composable
private fun RenderTextBlock(state: MethodeEditorBlockState, editor: MethodeEditorState, editable: Boolean) {
    val block = state.block
    val content = block.inlineContent() ?: return
    val (style, label) = when (block) {
        is ParagraphNode -> TextStyle.Default to "Paragraph"
        is HeadingNode -> when (block.level.coerceIn(1, 6)) {
            1 -> TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold)
            2 -> TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold)
            3 -> TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold)
            4 -> TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold)
            5 -> TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold)
            else -> TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold)
        } to "Heading ${block.level}"
        is CodeBlockNode -> TextStyle(
            fontFamily = FontFamily.Monospace,
            background = MethodeEditorDefaults.codeBackgroundColor,
        ) to "Code block"
        is TodoNode -> TextStyle.Default to "Todo"
        is ToggleNode -> TextStyle.Default to "Toggle"
        is QuoteNode -> TextStyle(fontStyle = FontStyle.Italic) to "Quote"
        else -> return
    }
    RenderInlineBlock(block, content, state, editor, editable, style, label)
}

@Composable
private fun RenderTodo(state: MethodeEditorBlockState, editor: MethodeEditorState, editable: Boolean) {
    val block = state.block as TodoNode
    Row(modifier = Modifier.fillMaxWidth()) {
        BasicText(
            text = if (block.checked) "☑" else "☐",
            modifier = Modifier
                .padding(end = 8.dp)
                .clickable(enabled = editable) { editor.dispatch(EditorCommand.ToggleTodo(block.id)) }
                .semantics { contentDescription = if (block.checked) "Checked todo" else "Unchecked todo" },
        )
        RenderInlineBlock(block, block.content, state, editor, editable, TextStyle.Default, "Todo")
    }
}

@Composable
private fun RenderToggle(
    state: MethodeEditorBlockState,
    editor: MethodeEditorState,
    editable: Boolean,
    quoteBackgroundColor: Color,
) {
    val block = state.block as ToggleNode
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth()) {
            BasicText(
                text = if (block.expanded) "▾" else "▸",
                modifier = Modifier
                    .padding(end = 8.dp)
                    .clickable(enabled = editable) { editor.dispatch(EditorCommand.ToggleToggle(block.id)) }
                    .semantics { contentDescription = if (block.expanded) "Collapse toggle" else "Expand toggle" },
            )
            RenderInlineBlock(block, block.content, state, editor, editable, TextStyle.Default, "Toggle")
        }
        if (block.expanded) {
            Column(modifier = Modifier.padding(start = 20.dp)) {
                block.children.forEach { child -> RenderNestedNode(child, state, editor, editable, quoteBackgroundColor) }
            }
        }
    }
}

@Composable
private fun RenderQuote(
    state: MethodeEditorBlockState,
    editor: MethodeEditorState,
    editable: Boolean,
    quoteBackgroundColor: Color,
) {
    val block = state.block as QuoteNode
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(quoteBackgroundColor)
            .padding(horizontal = 8.dp),
    ) {
        Box(
            modifier = Modifier
                .width(2.dp)
                .fillMaxHeight()
                .background(MethodeEditorDefaults.listMarkerColor),
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            block.children.forEach { child -> RenderNestedNode(child, state, editor, editable, quoteBackgroundColor) }
        }
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .width(2.dp)
                .fillMaxHeight()
                .background(MethodeEditorDefaults.listMarkerColor),
        )
    }
}

@Composable
private fun RenderTable(
    state: MethodeEditorBlockState,
    editor: MethodeEditorState,
    editable: Boolean,
    quoteBackgroundColor: Color,
) {
    val block = state.block as TableNode
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = "Table"
                selected = state.selection.isSelected
            },
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            BasicText(
                "+ row",
                modifier = Modifier
                    .padding(end = 8.dp)
                    .clickable(enabled = editable) { editor.insertTableRow(block.id) }
                    .semantics { contentDescription = "Add table row" },
            )
            BasicText(
                "+ column",
                modifier = Modifier
                    .clickable(enabled = editable) { editor.insertTableColumn(block.id) }
                    .semantics { contentDescription = "Add table column" },
            )
            BasicText(
                "- row",
                modifier = Modifier
                    .padding(start = 8.dp)
                    .clickable(enabled = editable && block.rows.size > 1) {
                        editor.deleteTableRow(block.id, block.rows.lastIndex)
                    }
                    .semantics { contentDescription = "Delete table row" },
            )
            BasicText(
                "- column",
                modifier = Modifier
                    .padding(start = 8.dp)
                    .clickable(enabled = editable && (block.rows.firstOrNull()?.cells?.size ?: 0) > 1) {
                        editor.deleteTableColumn(block.id, block.rows.first().cells.lastIndex)
                    }
                    .semantics { contentDescription = "Delete table column" },
            )
        }
        block.rows.forEachIndexed { rowIndex, row ->
            Row(modifier = Modifier.fillMaxWidth()) {
                row.cells.forEachIndexed { columnIndex, cell ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, MethodeEditorDefaults.listMarkerColor)
                            .padding(6.dp),
                    ) {
                        cell.blocks.forEach { child -> RenderNestedNode(child, state, editor, editable, quoteBackgroundColor) }
                    }
                }
            }
        }
    }
}

@Composable
private fun RenderDivider(state: MethodeEditorBlockState) {
    BasicText(
        text = "────────",
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = "Divider"
                selected = state.selection.isSelected
            },
    )
}

@Composable
private fun RenderBulletList(
    state: MethodeEditorBlockState,
    editor: MethodeEditorState,
    editable: Boolean,
    quoteBackgroundColor: Color,
) {
    val block = state.block as BulletListNode
    RenderList(state, editor, editable, block.items, quoteBackgroundColor, ordered = false, start = 1)
}

@Composable
private fun RenderOrderedList(
    state: MethodeEditorBlockState,
    editor: MethodeEditorState,
    editable: Boolean,
    quoteBackgroundColor: Color,
) {
    val block = state.block as OrderedListNode
    RenderList(state, editor, editable, block.items, quoteBackgroundColor, ordered = true, start = block.start)
}

@Composable
private fun RenderList(
    state: MethodeEditorBlockState,
    editor: MethodeEditorState,
    editable: Boolean,
    items: List<ListItemNode>,
    quoteBackgroundColor: Color,
    ordered: Boolean,
    start: Int,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = if (ordered) "Ordered list" else "Bullet list"
                selected = state.selection.isSelected
            },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items.forEachIndexed { index, item ->
            Row(modifier = Modifier.fillMaxWidth()) {
                BasicText(
                    text = if (ordered) "${start + index}." else "•",
                    style = TextStyle(color = MethodeEditorDefaults.listMarkerColor),
                    modifier = Modifier.padding(start = 8.dp, top = 1.dp),
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    item.content.forEach { child -> RenderNestedNode(child, state, editor, editable, quoteBackgroundColor) }
                }
            }
        }
    }
}

@Composable
private fun RenderNestedNode(
    node: RichTextNode,
    state: MethodeEditorBlockState,
    editor: MethodeEditorState,
    editable: Boolean,
    quoteBackgroundColor: Color,
) {
    when (node) {
        is ParagraphNode -> RenderInlineBlock(node, node.content, state, editor, editable, TextStyle.Default, "List item")
        is HeadingNode -> RenderInlineBlock(
            node,
            node.content,
            state,
            editor,
            editable,
            TextStyle(fontWeight = FontWeight.Bold),
            "List item heading",
        )
        is CodeBlockNode -> RenderInlineBlock(node, node.content, state, editor, editable, TextStyle(fontFamily = FontFamily.Monospace), "List item code")
        is TodoNode -> RenderTodoNested(node, state, editor, editable)
        is ToggleNode -> RenderToggleNested(node, state, editor, editable, quoteBackgroundColor)
        is QuoteNode -> RenderQuoteNested(node, state, editor, editable, quoteBackgroundColor)
        is TableNode -> RenderTableNested(node, state, editor, editable, quoteBackgroundColor)
        is DividerNode -> BasicText("────────", modifier = Modifier.fillMaxWidth())
        is BulletListNode -> RenderNestedList(node, state, editor, editable, quoteBackgroundColor, ordered = false, start = 1)
        is OrderedListNode -> RenderNestedList(node, state, editor, editable, quoteBackgroundColor, ordered = true, start = node.start)
        else -> Unit
    }
}

@Composable
private fun RenderQuoteNested(
    node: QuoteNode,
    state: MethodeEditorBlockState,
    editor: MethodeEditorState,
    editable: Boolean,
    quoteBackgroundColor: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(quoteBackgroundColor)
            .padding(horizontal = 8.dp),
    ) {
        Box(
            modifier = Modifier
                .width(2.dp)
                .fillMaxHeight()
                .background(MethodeEditorDefaults.listMarkerColor),
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            node.children.forEach { child -> RenderNestedNode(child, state, editor, editable, quoteBackgroundColor) }
        }
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .width(2.dp)
                .fillMaxHeight()
                .background(MethodeEditorDefaults.listMarkerColor),
        )
    }
}

@Composable
private fun RenderTableNested(
    node: TableNode,
    state: MethodeEditorBlockState,
    editor: MethodeEditorState,
    editable: Boolean,
    quoteBackgroundColor: Color,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(start = 8.dp)) {
        node.rows.forEach { row ->
            Row(modifier = Modifier.fillMaxWidth()) {
                row.cells.forEach { cell ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, MethodeEditorDefaults.listMarkerColor)
                            .padding(4.dp),
                    ) {
                        cell.blocks.forEach { child -> RenderNestedNode(child, state, editor, editable, quoteBackgroundColor) }
                    }
                }
            }
        }
    }
}

@Composable
private fun RenderTodoNested(node: TodoNode, state: MethodeEditorBlockState, editor: MethodeEditorState, editable: Boolean) {
    Row {
        BasicText(
            if (node.checked) "☑" else "☐",
            modifier = Modifier
                .padding(end = 8.dp)
                .clickable(enabled = editable) { editor.dispatch(EditorCommand.ToggleTodo(node.id)) },
        )
        RenderInlineBlock(node, node.content, state, editor, editable, TextStyle.Default, "Todo")
    }
}

@Composable
private fun RenderToggleNested(
    node: ToggleNode,
    state: MethodeEditorBlockState,
    editor: MethodeEditorState,
    editable: Boolean,
    quoteBackgroundColor: Color,
) {
    Column {
        Row {
            BasicText(
                if (node.expanded) "▾" else "▸",
                modifier = Modifier
                    .padding(end = 8.dp)
                    .clickable(enabled = editable) { editor.dispatch(EditorCommand.ToggleToggle(node.id)) },
            )
            RenderInlineBlock(node, node.content, state, editor, editable, TextStyle.Default, "Toggle")
        }
        if (node.expanded) node.children.forEach { RenderNestedNode(it, state, editor, editable, quoteBackgroundColor) }
    }
}

@Composable
private fun RenderNestedList(
    block: BlockNode,
    state: MethodeEditorBlockState,
    editor: MethodeEditorState,
    editable: Boolean,
    quoteBackgroundColor: Color,
    ordered: Boolean,
    start: Int,
) {
    val items = when (block) {
        is BulletListNode -> block.items
        is OrderedListNode -> block.items
        else -> emptyList()
    }
    Column(modifier = Modifier.padding(start = 16.dp)) {
        items.forEachIndexed { index, item ->
            Row {
                BasicText(if (ordered) "${start + index}." else "•")
                Spacer(Modifier.width(8.dp))
                Column { item.content.forEach { RenderNestedNode(it, state, editor, editable, quoteBackgroundColor) } }
            }
        }
    }
}

@Composable
private fun RenderInlineBlock(
    block: BlockNode,
    content: List<RichTextNode>,
    state: MethodeEditorBlockState,
    editor: MethodeEditorState,
    editable: Boolean,
    style: TextStyle,
    label: String,
) {
    val range = state.selection.rangeFor(block.id)
    val textState = editor.textBlockState(block.id)
    if (editable && textState != null) {
        EditableTextBlock(textState, content, editor, style, label)
    } else {
        BasicText(
            text = markedText(content, range),
            style = style,
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (state.selection.isSelected && state.selection.ranges.isEmpty()) {
                        Modifier.background(MethodeEditorDefaults.selectionColor)
                    } else {
                        Modifier
                    },
                )
                .semantics {
                    contentDescription = label
                    selected = state.selection.isSelected
                },
        )
    }
}

@Composable
private fun EditableTextBlock(
    state: MethodeEditorTextBlockState,
    content: List<RichTextNode>,
    editor: MethodeEditorState,
    style: TextStyle,
    label: String,
) {
    val requester = remember(state.id) { FocusRequester() }
    var compositionValue by remember(state.id) { mutableStateOf<TextFieldValue?>(null) }
    var compositionRevision by remember(state.id) { mutableStateOf<Long?>(null) }
    val request = editor.focusRequest
    LaunchedEffect(state, request) {
        if (request?.id == state.id) {
            requester.requestFocus()
            state.textFieldState.edit { selection = TextRange(request.offset) }
            editor.consumeFocusRequest(request)
        }
    }
    val canonicalValue = TextFieldValue(editableMarkedText(content), state.selection)
    val value = compositionValue
        ?.takeIf { compositionRevision == editor.snapshot.revision }
        ?: canonicalValue
    val placeholder = placeholderText(state.id, value.text, editor.selection, label)
    BasicTextField(
        // Canonical document content is the value. The only local exception is an
        // active IME composition, which must remain visible until it commits.
        value = value,
        onValueChange = { next ->
            val composing = next.composition != null
            compositionValue = next.takeIf { composing }
            compositionRevision = if (composing) editor.snapshot.revision else null
            if (editor.onTextFieldChange(state.id, next.text, next.selection, composing)) {
                compositionValue = null
                compositionRevision = null
            }
        },
        textStyle = style,
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(requester)
            .onFocusChanged { editor.onFocusChanged(state.id, it.isFocused) }
            .onPreviewKeyEvent { event -> editor.handleKey(state.id, event) }
            .semantics {
                contentDescription = label
            },
        decorationBox = { innerTextField ->
            Box {
                if (placeholder != null) {
                    BasicText(
                        text = placeholder,
                        style = style.copy(color = MethodeEditorDefaults.placeholderColor),
                    )
                }
                innerTextField()
            }
        },
    )
}

internal fun placeholderText(
    blockId: NodeId,
    text: String,
    selection: EditorSelection,
    label: String,
): String? {
    val textSelection = selection as? EditorSelection.Text ?: return null
    if (textSelection.anchor != textSelection.head || textSelection.head.parentId != blockId) return null
    if (text.isNotEmpty()) return null
    return label
}

private fun editableMarkedText(content: List<RichTextNode>): AnnotatedString =
    buildAnnotatedString {
        content.forEach { node ->
            when (node) {
                is TextNode -> appendStyled(node.text, node.marks, selected = false)
                is ChipNode -> {
                    pushStyle(
                        SpanStyle(
                            background = MethodeEditorDefaults.chipBackgroundColor,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    append('\uFFFC')
                    pop()
                }
                else -> Unit
            }
        }
    }

private fun markedText(content: List<RichTextNode>, selection: MethodeEditorTextRange?): AnnotatedString =
    buildAnnotatedString {
        var offset = 0
        content.forEach { node ->
            if (node is ChipNode) {
                val selected = selection != null && offset >= selection.start && offset < selection.endExclusive
                var chipStyle = SpanStyle(
                    background = MethodeEditorDefaults.chipBackgroundColor,
                    fontWeight = FontWeight.Bold,
                )
                if (selected) chipStyle = chipStyle.merge(SpanStyle(background = MethodeEditorDefaults.selectionColor))
                pushStyle(chipStyle)
                append(" ${node.label} ")
                pop()
                offset += 1
            } else if (node is TextNode) {
                val start = offset
                val end = start + node.text.length
                val pieces = listOfNotNull(
                    start to minOf(end, selection?.start ?: start),
                    maxOf(start, selection?.start ?: start) to minOf(end, selection?.endExclusive ?: start),
                    maxOf(start, selection?.endExclusive ?: start) to end,
                ).filter { it.first < it.second }
                if (pieces.isEmpty() && node.text.isNotEmpty()) appendStyled(node.text, node.marks, selected = false)
                pieces.forEach { (pieceStart, pieceEnd) ->
                    appendStyled(
                        node.text.substring(pieceStart - start, pieceEnd - start),
                        node.marks,
                        selected = selection != null && pieceStart >= selection.start && pieceEnd <= selection.endExclusive,
                    )
                }
                offset = end
            }
        }
    }

private fun AnnotatedString.Builder.appendStyled(
    text: String,
    marks: List<dev.methode.editor.core.Mark>,
    selected: Boolean,
) {
    var style = SpanStyle()
    if (Bold in marks) style = style.merge(SpanStyle(fontWeight = FontWeight.Bold))
    if (Italic in marks) style = style.merge(SpanStyle(fontStyle = FontStyle.Italic))
    if (InlineCode in marks) {
        style = style.merge(SpanStyle(fontFamily = FontFamily.Monospace, background = MethodeEditorDefaults.codeBackgroundColor))
    }
    marks.filterIsInstance<Link>().firstOrNull()?.let {
        style = style.merge(SpanStyle(color = MethodeEditorDefaults.linkColor, textDecoration = TextDecoration.Underline))
        addStringAnnotation("URL", it.href, length, length + text.length)
    }
    if (selected) style = style.merge(SpanStyle(background = MethodeEditorDefaults.selectionColor))
    pushStyle(style)
    append(text)
    pop()
}

@Composable
private fun RenderFallback(state: MethodeEditorBlockState) {
    BasicText(
        text = state.block.type.value,
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = "Unsupported block ${state.block.type.value}"
                selected = state.selection.isSelected
            },
    )
}

private fun selectionVisuals(snapshot: EditorSnapshot): Map<NodeId, MethodeEditorSelection> {
    val blocks = snapshot.document.blocks
    val result = blocks.associate { it.id to MethodeEditorSelection() }.toMutableMap()
    when (val selection = snapshot.selection) {
        is EditorSelection.Blocks -> selection.blockIds.forEach { id ->
            val owner = ownerBlockId(blocks, id) ?: return@forEach
            result[owner] = result.getValue(owner).copy(isSelected = true)
        }
        is EditorSelection.Node -> ownerBlockId(blocks, selection.nodeId)?.let { owner ->
            result[owner] = result.getValue(owner).copy(isSelected = true)
        }
        is EditorSelection.Text -> {
            val resolved = snapshot.document.resolveTextSelection(selection)
            if (resolved != null && resolved.start != resolved.end) {
                val hosts = snapshot.document.textHosts()
                val startIndex = hosts.indexOfFirst { it.id == resolved.start.parentId }
                val endIndex = hosts.indexOfFirst { it.id == resolved.end.parentId }
                if (startIndex >= 0 && endIndex >= startIndex) {
                    hosts.subList(startIndex, endIndex + 1).forEachIndexed { index, host ->
                        val absoluteIndex = startIndex + index
                        val from = if (absoluteIndex == startIndex) resolved.start.offset else 0
                        val to = if (absoluteIndex == endIndex) resolved.end.offset else host.length
                        if (from < to) {
                            ownerBlockId(blocks, host.id)?.let { owner ->
                                val current = result.getValue(owner)
                                result[owner] = current.copy(
                                    ranges = current.ranges + (host.id to MethodeEditorTextRange(from, to)),
                                    isSelected = true,
                                )
                            }
                        }
                    }
                }
            }
        }
        EditorSelection.All -> Unit
    }
    return result
}

private fun ownerBlockId(blocks: List<BlockNode>, id: NodeId): NodeId? =
    blocks.firstOrNull { containsNode(it, id) }?.id

private fun containsNode(node: RichTextNode, id: NodeId): Boolean = when (node) {
    is dev.methode.editor.core.IdentifiedNode -> node.id == id
    else -> false
} || when (node) {
    is BulletListNode -> node.items.any { containsNode(it, id) }
    is OrderedListNode -> node.items.any { containsNode(it, id) }
    is ListItemNode -> node.content.any { containsNode(it, id) }
    is ToggleNode -> node.children.any { containsNode(it, id) }
    is QuoteNode -> node.children.any { containsNode(it, id) }
    is TableNode -> node.rows.any { containsNode(it, id) }
    is dev.methode.editor.core.TableRow -> node.cells.any { containsNode(it, id) }
    is TableCell -> node.blocks.any { containsNode(it, id) }
    else -> false
}

private data class TableCellTarget(
    val tableId: NodeId,
    val row: Int,
    val column: Int,
)

private data class TableCellHosts(
    val row: Int,
    val column: Int,
    val hosts: List<NodeId>,
)

private fun tableCellForHost(node: RichTextNode, hostId: NodeId): TableCellTarget? = when (node) {
    is DocumentNode -> node.content.firstNotNullOfOrNull { tableCellForHost(it, hostId) }
    is TableNode -> node.rows.mapIndexedNotNull { rowIndex, row ->
        row.cells.mapIndexedNotNull { columnIndex, cell ->
            if (cell.blocks.any { containsNode(it, hostId) }) TableCellTarget(node.id, rowIndex, columnIndex) else null
        }.firstOrNull()
    }.firstOrNull() ?: node.rows.firstNotNullOfOrNull { tableCellForHost(it, hostId) }
    is dev.methode.editor.core.TableRow -> node.cells.firstNotNullOfOrNull { tableCellForHost(it, hostId) }
    is TableCell -> node.blocks.firstNotNullOfOrNull { tableCellForHost(it, hostId) }
    is BulletListNode -> node.items.firstNotNullOfOrNull { tableCellForHost(it, hostId) }
    is OrderedListNode -> node.items.firstNotNullOfOrNull { tableCellForHost(it, hostId) }
    is ListItemNode -> node.content.firstNotNullOfOrNull { tableCellForHost(it, hostId) }
    is ToggleNode -> node.children.firstNotNullOfOrNull { tableCellForHost(it, hostId) }
    is QuoteNode -> node.children.firstNotNullOfOrNull { tableCellForHost(it, hostId) }
    else -> null
}

private fun tableCells(node: RichTextNode, tableId: NodeId): List<TableCellHosts> {
    val table = findNode(node, tableId) as? TableNode ?: return emptyList()
    return table.rows.flatMapIndexed { rowIndex, row ->
        row.cells.mapIndexed { columnIndex, cell ->
            TableCellHosts(rowIndex, columnIndex, cell.blocks.flatMap(::textHostIds))
        }
    }
}

private fun textHostIds(node: RichTextNode): List<NodeId> = when (node) {
    is ParagraphNode -> listOf(node.id)
    is HeadingNode -> listOf(node.id)
    is CodeBlockNode -> listOf(node.id)
    is TodoNode -> listOf(node.id)
    is ToggleNode -> listOf(node.id) + node.children.flatMap(::textHostIds)
    is BulletListNode -> node.items.flatMap(::textHostIds)
    is OrderedListNode -> node.items.flatMap(::textHostIds)
    is ListItemNode -> node.content.flatMap(::textHostIds)
    is QuoteNode -> node.children.flatMap(::textHostIds)
    is TableNode -> node.rows.flatMap(::textHostIds)
    is dev.methode.editor.core.TableRow -> node.cells.flatMap(::textHostIds)
    is TableCell -> node.blocks.flatMap(::textHostIds)
    else -> emptyList()
}

private fun MethodeEditorState.selectedPlainText(range: ResolvedTextSelection): String {
    val hosts = document.textHosts()
    val startIndex = hosts.indexOfFirst { it.id == range.start.parentId }
    val endIndex = hosts.indexOfFirst { it.id == range.end.parentId }
    if (startIndex < 0 || endIndex < 0) return ""
    return hosts.subList(startIndex, endIndex + 1).mapIndexed { index, host ->
        val from = if (index == 0) range.start.offset else 0
        val to = if (index == endIndex - startIndex) range.end.offset else host.length
        host.text.substring(from.coerceIn(0, host.length), to.coerceIn(0, host.length))
    }.joinToString("\n")
}

private fun MethodeEditorState.selectedFragment(range: ResolvedTextSelection): MethodeEditorFragment? {
    val hosts = document.textHosts()
    val startIndex = hosts.indexOfFirst { it.id == range.start.parentId }
    val endIndex = hosts.indexOfFirst { it.id == range.end.parentId }
    if (startIndex < 0 || endIndex < 0) return null
    val blocks = hosts.subList(startIndex, endIndex + 1).mapIndexedNotNull { index, host ->
        val node = findNode(document.root, host.id) ?: return@mapIndexedNotNull null
        val content = node.inlineContent() ?: return@mapIndexedNotNull null
        val from = if (index == 0) range.start.offset else 0
        val to = if (index == endIndex - startIndex) range.end.offset else host.length
        val selected = sliceInline(content, from, to)
        when (node) {
            is HeadingNode -> HeadingNode(node.id, node.level, selected)
            is ParagraphNode -> ParagraphNode(node.id, selected)
            is CodeBlockNode -> CodeBlockNode(node.id, selected, node.language)
            else -> null
        }
    }
    return MethodeEditorFragment(blocks)
}

private fun fragmentText(fragment: MethodeEditorFragment): String = fragment.blocks.joinToString("\n") { nodeText(it) }

private fun plainTextFragment(text: String): MethodeEditorFragment {
    val lines = buildList {
        var start = 0
        while (start <= text.length) {
            val end = text.indexOf('\n', start).let { if (it < 0) text.length else it }
            add(text.substring(start, end))
            if (end == text.length) break
            start = end + 1
        }
    }
    return MethodeEditorFragment(
        lines.mapIndexed { index, line -> ParagraphNode(NodeId("clipboard-$index"), listOf(TextNode(line))) },
    )
}

private fun nodeText(node: RichTextNode): String = when (node) {
    is TextNode -> node.text
    is ChipNode -> node.label
    is CodeBlockNode -> node.content.joinToString("") { nodeText(it) }
    is TodoNode -> node.content.joinToString("") { nodeText(it) }
    is ToggleNode -> node.content.joinToString("") { nodeText(it) }
    is QuoteNode -> node.children.joinToString("\n") { nodeText(it) }
    is TableNode -> node.rows.joinToString("\n") { nodeText(it) }
    is dev.methode.editor.core.TableRow -> node.cells.joinToString(" | ") { nodeText(it) }
    is TableCell -> node.blocks.joinToString(" / ") { nodeText(it) }
    is DividerNode -> ""
    is ParagraphNode -> node.content.joinToString("") { nodeText(it) }
    is HeadingNode -> node.content.joinToString("") { nodeText(it) }
    is BulletListNode -> node.items.joinToString("\n") { nodeText(it) }
    is OrderedListNode -> node.items.joinToString("\n") { nodeText(it) }
    is ListItemNode -> node.content.joinToString("\n") { nodeText(it) }
    is DocumentNode -> node.content.joinToString("\n") { nodeText(it) }
    else -> ""
}

private fun RichTextNode.inlineContent(): List<RichTextNode>? = when (this) {
    is ParagraphNode -> content
    is HeadingNode -> content
    is CodeBlockNode -> content
    is TodoNode -> content
    is ToggleNode -> content
    else -> null
}

private fun sliceInline(content: List<RichTextNode>, from: Int, to: Int): List<RichTextNode> {
    var cursor = 0
    return content.mapNotNull { node ->
        if (node !is TextNode && node !is ChipNode) return@mapNotNull null
        if (node is ChipNode) {
            val start = cursor
            cursor += 1
            return@mapNotNull if (start in from until to) node else null
        }
        node as TextNode
        val start = cursor
        val end = cursor + node.text.length
        cursor = end
        val left = maxOf(start, from)
        val right = minOf(end, to)
        if (left >= right) null else node.copy(text = node.text.substring(left - start, right - start))
    }
}

private fun findNode(node: RichTextNode, id: NodeId): RichTextNode? {
    if ((node as? dev.methode.editor.core.IdentifiedNode)?.id == id) return node
    return when (node) {
        is dev.methode.editor.core.DocumentNode -> node.content.firstNotNullOfOrNull { findNode(it, id) }
        is BulletListNode -> node.items.firstNotNullOfOrNull { findNode(it, id) }
        is OrderedListNode -> node.items.firstNotNullOfOrNull { findNode(it, id) }
        is ListItemNode -> node.content.firstNotNullOfOrNull { findNode(it, id) }
        is ToggleNode -> node.children.firstNotNullOfOrNull { findNode(it, id) }
        is QuoteNode -> node.children.firstNotNullOfOrNull { findNode(it, id) }
        is TableNode -> node.rows.firstNotNullOfOrNull { findNode(it, id) }
        is dev.methode.editor.core.TableRow -> node.cells.firstNotNullOfOrNull { findNode(it, id) }
        is TableCell -> node.blocks.firstNotNullOfOrNull { findNode(it, id) }
        is CodeBlockNode -> node.content.firstNotNullOfOrNull { findNode(it, id) }
        else -> null
    }
}

private fun encodeInternalFragment(fragment: MethodeEditorFragment): String = buildString {
    append("{\"format\":\"methode-compose-editor-fragment\",\"version\":1,\"content\":[")
    fragment.blocks.forEachIndexed { index, block ->
        if (index > 0) append(',')
        appendNodeJson(block)
    }
    append("]}")
}

private fun StringBuilder.appendNodeJson(node: RichTextNode) {
    when (node) {
        is ParagraphNode -> {
            append("{\"type\":\"core:paragraph\",\"id\":")
            appendJsonString(node.id.value)
            append(",\"content\":[")
            node.content.forEachIndexed { index, child -> if (index > 0) append(','); appendNodeJson(child) }
            append("]}")
        }
        is HeadingNode -> {
            append("{\"type\":\"core:heading\",\"id\":")
            appendJsonString(node.id.value)
            append(",\"level\":${node.level},\"content\":[")
            node.content.forEachIndexed { index, child -> if (index > 0) append(','); appendNodeJson(child) }
            append("]}")
        }
        is CodeBlockNode -> {
            append("{\"type\":\"core:code-block\",\"id\":")
            appendJsonString(node.id.value)
            node.language?.let { append(",\"language\":"); appendJsonString(it) }
            append(",\"content\":[")
            node.content.forEachIndexed { index, child -> if (index > 0) append(','); appendNodeJson(child) }
            append("]}")
        }
        is TodoNode -> {
            append("{\"type\":\"core:todo\",\"id\":")
            appendJsonString(node.id.value)
            append(",\"checked\":${node.checked},\"content\":[")
            node.content.forEachIndexed { index, child -> if (index > 0) append(','); appendNodeJson(child) }
            append("]}")
        }
        is ToggleNode -> {
            append("{\"type\":\"core:toggle\",\"id\":")
            appendJsonString(node.id.value)
            append(",\"expanded\":${node.expanded},\"content\":[")
            node.content.forEachIndexed { index, child -> if (index > 0) append(','); appendNodeJson(child) }
            append("],\"children\":[")
            node.children.forEachIndexed { index, child -> if (index > 0) append(','); appendNodeJson(child) }
            append("]}")
        }
        is QuoteNode -> {
            append("{\"type\":\"core:quote\",\"id\":")
            appendJsonString(node.id.value)
            append(",\"children\":[")
            node.children.forEachIndexed { index, child -> if (index > 0) append(','); appendNodeJson(child) }
            append("]}")
        }
        is TableNode -> {
            append("{\"type\":\"core:table\",\"id\":")
            appendJsonString(node.id.value)
            append(",\"rows\":[")
            node.rows.forEachIndexed { index, row -> if (index > 0) append(','); appendNodeJson(row) }
            append("]}")
        }
        is dev.methode.editor.core.TableRow -> {
            append("{\"type\":\"core:table-row\",\"cells\":[")
            node.cells.forEachIndexed { index, cell -> if (index > 0) append(','); appendNodeJson(cell) }
            append("]}")
        }
        is TableCell -> {
            append("{\"type\":\"core:table-cell\",\"blocks\":[")
            node.blocks.forEachIndexed { index, block -> if (index > 0) append(','); appendNodeJson(block) }
            append("]}")
        }
        is DividerNode -> {
            append("{\"type\":\"core:divider\",\"id\":")
            appendJsonString(node.id.value)
            append('}')
        }
        is ChipNode -> {
            append("{\"type\":\"core:chip\",\"id\":")
            appendJsonString(node.id.value)
            append(",\"label\":")
            appendJsonString(node.label)
            append('}')
        }
        is TextNode -> {
            append("{\"type\":\"core:text\",\"text\":")
            appendJsonString(node.text)
            if (node.marks.isNotEmpty()) {
                append(",\"marks\":[")
                node.marks.forEachIndexed { index, mark ->
                    if (index > 0) append(',')
                    append("{\"type\":")
                    appendJsonString(mark.type.value)
                    when (mark) {
                        is Link -> {
                            append(",\"href\":")
                            appendJsonString(mark.href)
                            mark.title?.let { append(",\"title\":"); appendJsonString(it) }
                        }
                        else -> Unit
                    }
                    append('}')
                }
                append(']')
            }
            append('}')
        }
        else -> append("{\"type\":\"core:paragraph\",\"id\":\"clipboard\",\"content\":[]}")
    }
}

private fun StringBuilder.appendJsonString(value: String) {
    append('"')
    value.forEach { character ->
        when (character) {
            '\\' -> append("\\\\")
            '"' -> append("\\\"")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> if (character.code < 0x20) append("\\u${character.code.toString(16).padStart(4, '0')}") else append(character)
        }
    }
    append('"')
}
