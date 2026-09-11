@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package dev.methode.editor.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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
import dev.methode.editor.core.DispatchResult
import dev.methode.editor.core.Diagnostic
import dev.methode.editor.core.DiagnosticCode
import dev.methode.editor.core.DocumentNode
import dev.methode.editor.core.EditorBlock
import dev.methode.editor.core.EditorCapabilities
import dev.methode.editor.core.EditorCommand
import dev.methode.editor.core.EditorDocument
import dev.methode.editor.core.EditorSelection
import dev.methode.editor.core.EditorSession
import dev.methode.editor.core.EditorSnapshot
import dev.methode.editor.core.EditorSubscription
import dev.methode.editor.core.HeadingNode
import dev.methode.editor.core.InlineCode
import dev.methode.editor.core.Italic
import dev.methode.editor.core.Link
import dev.methode.editor.core.ListItemNode
import dev.methode.editor.core.NodeId
import dev.methode.editor.core.OrderedListNode
import dev.methode.editor.core.ParagraphBlock
import dev.methode.editor.core.ParagraphNode
import dev.methode.editor.core.RichTextDocument
import dev.methode.editor.core.RichTextNode
import dev.methode.editor.core.ResolvedTextSelection
import dev.methode.editor.core.TextNode
import dev.methode.editor.core.TextPosition
import dev.methode.editor.core.TypeId
import dev.methode.editor.core.resolveTextSelection

/** A range in a text host, expressed in UTF-16 offsets. */
@Immutable
public data class MethodeEditorTextRange(
    public val start: Int,
    public val endExclusive: Int,
)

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

    internal var committedText: String = initialText
    internal var compositionBaseText: String? = null
    internal var pendingText: String? = null

    internal fun reconcile(text: String, selection: TextRange?) {
        if (isComposing) return
        if (pendingText != null) {
            if (pendingText == text) {
                pendingText = null
                committedText = text
            }
            return
        }
        if (textFieldState.text.toString() != text || selection != null && textFieldState.selection != selection) {
            textFieldState.edit {
                replace(0, length, text)
                selection?.let { this.selection = it }
            }
        }
        committedText = text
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

/** Capability policy for the compact one-host editing surface. */
public object BasicSurfacePolicy {
    public fun diagnostic(command: EditorCommand): Diagnostic? = when (command) {
        is EditorCommand.InsertBlock,
        is EditorCommand.DeleteBlock,
        is EditorCommand.MergeBlock,
        is EditorCommand.SetBlockType,
        -> Diagnostic(
            code = DiagnosticCode.POLICY_REJECTED,
            message = "MethodeBasicTextField does not support independent document blocks.",
        )
        else -> null
    }
}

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
    public fun insertChip(chip: ChipDefinition): DispatchResult = editor.insertChip(chip)
}

/** Foundation-only colors used by the default renderer. */
public object MethodeEditorDefaults {
    public val selectionColor: Color = Color(0x663D7BFF)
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
    public val session: EditorSession,
) {
    private var singleHost: Boolean = false

    internal constructor(session: EditorSession, singleHost: Boolean) : this(session) {
        this.singleHost = singleHost
    }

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
    private var textHostTexts: Map<NodeId, String> = emptyMap()

    public val snapshot: EditorSnapshot get() = snapshotState
    public val document: RichTextDocument get() = snapshotState.document
    public val selection: EditorSelection get() = snapshotState.selection
    public val blockIds: List<NodeId> get() = blockIdsState
    public val editable: Boolean get() = session.isEditable
    public val canUndo: Boolean get() = canUndoState
    public val canRedo: Boolean get() = canRedoState
    public val focusedBlockId: NodeId? get() = focusedIdState
    public val focusRequest: FocusRequest? get() = focusRequestState
    public val clipboardAdapter: MethodeEditorClipboardAdapter? get() = clipboardAdapterState

    init {
        applySnapshot(session.snapshot)
        subscription = session.subscribe { change -> applySnapshot(change.snapshot) }
    }

    public fun blockState(id: NodeId): MethodeEditorBlockState? = holders[id]

    /** Returns the stable state-based text buffer for any editable text host, including list items. */
    public fun textBlockState(id: NodeId): MethodeEditorTextBlockState? {
        val text = textHostTexts[id] ?: return null
        return textStates.getOrPut(id) { MethodeEditorTextBlockState(id, text) }
    }

    internal val retainedTextBufferCount: Int get() = textStates.size

    /** Content type is intentionally the renderer type, not the block ID. */
    public fun contentType(id: NodeId): TypeId = holders[id]?.block?.type ?: TypeId("core:unknown")

    public fun dispatch(command: EditorCommand): DispatchResult {
        BasicSurfacePolicy.diagnostic(command)?.let { diagnostic ->
            if (singleHost) return DispatchResult.Rejected(dev.methode.editor.core.Rejection(listOf(diagnostic)))
        }
        if (singleHost && command is EditorCommand.SplitBlock && listItemIdForHost(document, command.blockId) == null) {
            return DispatchResult.Rejected(dev.methode.editor.core.Rejection(listOf(
                Diagnostic(DiagnosticCode.POLICY_REJECTED, "MethodeBasicTextField cannot create sibling document blocks."),
            )))
        }
        if (singleHost && (
                command is EditorCommand.DeleteText ||
                    command is EditorCommand.ReplaceText ||
                    command is EditorCommand.ReplaceInlineContent
                )
        ) {
            val selection = when (command) {
                is EditorCommand.DeleteText -> command.from?.let { from -> command.to?.let { to -> EditorSelection.Text(from, to) } }
                is EditorCommand.ReplaceText -> command.from?.let { from -> command.to?.let { to -> EditorSelection.Text(from, to) } }
                is EditorCommand.ReplaceInlineContent -> command.from?.let { from -> command.to?.let { to -> EditorSelection.Text(from, to) } }
            } ?: (session.snapshot.selection as? EditorSelection.Text)
            val resolved = selection?.let(document::resolveTextSelection)
            if (resolved != null && resolved.start.parentId != resolved.end.parentId) {
                return DispatchResult.Rejected(dev.methode.editor.core.Rejection(listOf(
                    Diagnostic(DiagnosticCode.POLICY_REJECTED, "MethodeBasicTextField does not support cross-block selection."),
                )))
            }
        }
        val result = session.dispatch(command)
        if (command is EditorCommand.InsertBlock && result is DispatchResult.Applied) {
            val caret = result.change.snapshot.selection as? EditorSelection.Text
            caret?.head?.let { requestFocus(it.parentId, it.offset) }
        }
        return result
    }

    public fun setSelection(selection: EditorSelection.Text): DispatchResult = dispatch(EditorCommand.SetSelection(selection))

    public fun toggleMark(mark: dev.methode.editor.core.Mark): DispatchResult = dispatch(EditorCommand.ToggleMark(mark))

    public fun setLink(href: String, title: String? = null): DispatchResult =
        dispatch(EditorCommand.SetLink(href, title))

    public fun removeLink(): DispatchResult = dispatch(EditorCommand.RemoveLink())

    public fun splitBlock(id: NodeId, offset: Int, newBlockId: NodeId = NodeId("${id.value}-split-${snapshot.revision + 1}")): DispatchResult =
        dispatch(EditorCommand.SplitBlock(id, offset, newBlockId))

    public fun wrapInList(blockIds: List<NodeId>, ordered: Boolean = false): DispatchResult =
        dispatch(EditorCommand.WrapList(blockIds, ordered = ordered))

    public fun liftListItem(itemId: NodeId): DispatchResult = dispatch(EditorCommand.LiftListItem(itemId))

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

    internal fun onTextFieldChange(id: NodeId, text: String, selection: TextRange, composing: Boolean) {
        val field = textStates[id] ?: return
        if (composing) {
            if (field.compositionBaseText == null) field.compositionBaseText = field.committedText
            return
        }
        val old = field.compositionBaseText ?: field.committedText
        field.compositionBaseText = null
        if (old != text) {
            val diff = textDelta(old, text)
            field.pendingText = text
            val result = dispatch(
                EditorCommand.ReplaceText(
                    text = diff.replacement,
                    from = TextPosition(id, diff.from),
                    to = TextPosition(id, diff.to),
                ),
            )
            if (result is DispatchResult.Applied) {
                field.committedText = textHostText(result.change.snapshot.document, id) ?: text
                applyRealtimeInputRule(id)
                field.pendingText = null
                field.reconcile(textHostText(document, id) ?: field.committedText, localSelection(snapshot, id))
            } else {
                field.pendingText = null
                field.reconcile(old, field.selection)
            }
        } else {
            val canonicalText = textHostText(document, id) ?: text
            if (canonicalText != text) {
                field.reconcile(canonicalText, localSelection(snapshot, id))
                return
            }
            val canonical = snapshot.selection as? EditorSelection.Text
            val next = TextPosition(id, selection.start)
            val end = TextPosition(id, selection.end)
            if (focusedIdState == id && (canonical == null || canonical.anchor != next || canonical.head != end)) {
                dispatch(EditorCommand.SetSelection(EditorSelection.Text(next, end)))
            }
            field.committedText = text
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

    private fun applyRealtimeInputRule(id: NodeId) {
        val text = textHostText(document, id) ?: return
        val end = text.length
        fun replaceFormatted(delimiter: String, mark: dev.methode.editor.core.Mark): Boolean {
            if (text.length <= delimiter.length * 2 || !text.startsWith(delimiter) || !text.endsWith(delimiter)) return false
            val inner = text.substring(delimiter.length, text.length - delimiter.length)
            if (inner.isEmpty()) return false
            val result = dispatch(
                EditorCommand.ReplaceText(
                    text = inner,
                    from = TextPosition(id, 0),
                    to = TextPosition(id, end),
                    marks = listOf(mark),
                ),
            ) is DispatchResult.Applied
            if (result) session.coalesceLastHistoryEntry()
            return result
        }
        val linkEnd = text.indexOf("](")
        if (text.startsWith("[") && linkEnd > 1 && text.endsWith(")")) {
            val label = text.substring(1, linkEnd)
            val href = text.substring(linkEnd + 2, text.length - 1)
            if (label.isNotEmpty() && href.isNotBlank()) {
                val result = dispatch(
                    EditorCommand.ReplaceText(
                        text = label,
                        from = TextPosition(id, 0),
                        to = TextPosition(id, end),
                        marks = listOf(Link(href)),
                    ),
                ) is DispatchResult.Applied
                if (result) session.coalesceLastHistoryEntry()
                if (result) return
            }
        }
        if (replaceFormatted("**", Bold)) return
        if (replaceFormatted("`", InlineCode)) return
        if (replaceFormatted("*", Italic)) return

        val block = findNode(document.root, id)
        val isTopLevelHost = document.blocks.any { it.id == id }
        if (!singleHost && isTopLevelHost && (block is ParagraphNode || block is HeadingNode)) {
            if (text.startsWith("```")) {
                dispatch(EditorCommand.ReplaceText("", TextPosition(id, 0), TextPosition(id, 3)))
                val result = dispatch(EditorCommand.SetBlockType(id, dev.methode.editor.core.BuiltInTypes.codeBlock))
                if (result is DispatchResult.Applied) {
                    session.coalesceLastHistoryEntry()
                    session.coalesceLastHistoryEntry()
                    val length = text.length - 3
                    setSelection(EditorSelection.Text(TextPosition(id, length), TextPosition(id, length)))
                }
                return
            }
            if (text.startsWith("# ") && text.length > 2) {
                dispatch(EditorCommand.ReplaceText("", TextPosition(id, 0), TextPosition(id, 2)))
                val result = dispatch(EditorCommand.SetBlockType(id, dev.methode.editor.core.BuiltInTypes.heading, headingLevel = 1))
                if (result is DispatchResult.Applied) {
                    session.coalesceLastHistoryEntry()
                    session.coalesceLastHistoryEntry()
                    val length = text.length - 2
                    setSelection(EditorSelection.Text(TextPosition(id, length), TextPosition(id, length)))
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

    internal fun handleKey(id: NodeId, event: androidx.compose.ui.input.key.KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        val field = textStates[id] ?: return false
        val selection = field.selection
        val collapsed = selection.collapsed
        val previous = if (singleHost) null else previousTextHost(id)
        val next = if (singleHost) null else nextTextHost(id)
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
        when (event.key) {
            Key.Enter -> {
                if (findNode(document.root, id) is CodeBlockNode) {
                    if (field.text.isEmpty() && collapsed && next == null) {
                        dispatch(EditorCommand.SetBlockType(id, dev.methode.editor.core.BuiltInTypes.paragraph))
                    } else {
                        if (!collapsed) dispatch(EditorCommand.DeleteText(TextPosition(id, selection.min), TextPosition(id, selection.max)))
                        dispatch(EditorCommand.InsertText("\n", TextPosition(id, selection.min)))
                    }
                    return true
                }
                val start = selection.min
                if (!collapsed) dispatch(EditorCommand.DeleteText(TextPosition(id, start), TextPosition(id, selection.max)))
                val itemId = listItemIdForHost(document, id)
                val result = if (collapsed && field.text.isEmpty() && itemId != null) {
                    dispatch(EditorCommand.LiftListItem(itemId))
                } else if (singleHost && itemId == null) {
                    dispatch(EditorCommand.InsertText("\n", TextPosition(id, start)))
                } else {
                    splitBlock(id, start)
                }
                if (result is DispatchResult.Applied) {
                    val caret = (result.change.snapshot.selection as? EditorSelection.Text)?.head
                    caret?.let { requestFocus(it.parentId, it.offset) }
                }
                return true
            }
            Key.Backspace -> if (collapsed && selection.start == 0 && previous != null) {
                val previousLength = textHostText(document, previous)?.length ?: 0
                val result = dispatch(EditorCommand.MergeBlock(previous, id))
                if (result is DispatchResult.Applied) requestFocus(previous, previousLength)
                return true
            }
            Key.Delete -> if (collapsed && selection.start == field.text.length && next != null) {
                val result = dispatch(EditorCommand.MergeBlock(id, next))
                if (result is DispatchResult.Applied) requestFocus(id, field.text.length)
                return true
            }
            Key.DirectionLeft -> {
                if (collapsed && selection.start == 0 && previous != null) {
                    val previousLength = textHostText(document, previous)?.length ?: 0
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

    /** Closes this adapter subscription. An explicitly supplied session remains usable. */
    public fun dispose() {
        if (disposed) return
        disposed = true
        subscription?.close()
        subscription = null
        holders.clear()
        textStates.clear()
        textHostTexts = emptyMap()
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
        val hosts = textHosts(next.document)
        textHostTexts = hosts.associate { it.id to it.text }
        val activeTextIds = hosts.mapTo(hashSetOf(), TextHost::id)
        textStates.keys.toList().filterNot(activeTextIds::contains).forEach(textStates::remove)
        hosts.forEach { host ->
            textStates[host.id]?.let { textState ->
                val localSelection = localSelection(next, host.id)
                // Critical IME invariant: canonical snapshots never replace an active composition buffer.
                textState.reconcile(host.text, localSelection)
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

@Immutable
public data class FocusRequest(
    public val id: NodeId,
    public val offset: Int,
    public val generation: Long,
)

/** Creates a stable adapter around an existing session. */
@Composable
public fun rememberMethodeEditorState(session: EditorSession): MethodeEditorState {
    val state = remember(session) { MethodeEditorState(session) }
    DisposableEffect(state) {
        onDispose(state::dispose)
    }
    return state
}

@Composable
private fun rememberMethodeEditorState(session: EditorSession, singleHost: Boolean): MethodeEditorState {
    val state = remember(session, singleHost) { MethodeEditorState(session, singleHost) }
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
    val state = remember(initialDocument, capabilities, selection) {
        MethodeEditorState(
            EditorSession.create(
                document = initialDocument,
                selection = selection,
                capabilities = capabilities,
            ),
        )
    }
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

/** Creates the document surface used by the full rich-text editor. */
@Composable
public fun rememberMethodeTextFieldState(
    initialDocument: RichTextDocument,
    selection: EditorSelection = EditorSelection.All,
): MethodeTextFieldState {
    val editor = rememberMethodeEditorState(initialDocument, selection = selection)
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
) {
    MethodeEditor(
        state = state.editor,
        modifier = modifier,
        renderers = MethodeEditorRendererSlots(byType = extensions.renderers),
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
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = contentPadding,
        verticalArrangement = verticalArrangement,
    ) {
        items(
            items = state.blockIds,
            key = { it.value },
            contentType = { state.contentType(it).value },
        ) { id ->
            val block = state.blockState(id) ?: return@items
            RenderBlock(block, renderers, state, editable)
        }
    }
}

/** Compatibility surface for the original paragraph-only prototype. */
@Composable
public fun MethodeEditor(
    document: EditorDocument,
    modifier: Modifier = Modifier,
    blockContent: @Composable (EditorBlock) -> Unit = { block ->
        when (block) {
            is ParagraphBlock -> BasicText(block.text)
        }
    },
) {
    LazyColumn(modifier = modifier) {
        items(
            items = document.blocks,
            key = { it.id.value },
            contentType = { "legacy-block" },
        ) { block -> blockContent(block) }
    }
}

@Composable
private fun RenderBlock(
    state: MethodeEditorBlockState,
    renderers: MethodeEditorRendererSlots,
    editor: MethodeEditorState,
    editable: Boolean,
) {
    val custom = renderers.byType[state.block.type]
    if (custom != null) {
        custom(state)
        return
    }
    when (state.block) {
        is ParagraphNode -> if (renderers.paragraph != null) renderers.paragraph.invoke(state) else RenderParagraph(state, editor, editable)
        is HeadingNode -> if (renderers.heading != null) renderers.heading.invoke(state) else RenderHeading(state, editor, editable)
        is CodeBlockNode -> if (renderers.codeBlock != null) renderers.codeBlock.invoke(state) else RenderCodeBlock(state, editor, editable)
        is BulletListNode -> if (renderers.bulletList != null) renderers.bulletList.invoke(state) else RenderBulletList(state, editor, editable)
        is OrderedListNode -> if (renderers.orderedList != null) renderers.orderedList.invoke(state) else RenderOrderedList(state, editor, editable)
        else -> (renderers.fallback ?: ::RenderFallback)(state)
    }
}

@Composable
private fun RenderParagraph(state: MethodeEditorBlockState, editor: MethodeEditorState, editable: Boolean) {
    val block = state.block as ParagraphNode
    RenderInlineBlock(block, block.content, state, editor, editable, TextStyle.Default, "Paragraph")
}

@Composable
private fun RenderHeading(state: MethodeEditorBlockState, editor: MethodeEditorState, editable: Boolean) {
    val block = state.block as HeadingNode
    RenderInlineBlock(
        block,
        block.content,
        state,
        editor,
        editable,
        when (block.level.coerceIn(1, 6)) {
            1 -> TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Bold)
            2 -> TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold)
            3 -> TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold)
            else -> TextStyle(fontSize = (18 - block.level).coerceAtLeast(14).sp, fontWeight = FontWeight.Bold)
        },
        "Heading ${block.level}",
    )
}

@Composable
private fun RenderCodeBlock(state: MethodeEditorBlockState, editor: MethodeEditorState, editable: Boolean) {
    val block = state.block as CodeBlockNode
    RenderInlineBlock(
        block = block,
        content = block.content,
        state = state,
        editor = editor,
        editable = editable,
        style = TextStyle(fontFamily = FontFamily.Monospace, background = MethodeEditorDefaults.codeBackgroundColor),
        label = "Code block",
    )
}

@Composable
private fun RenderBulletList(state: MethodeEditorBlockState, editor: MethodeEditorState, editable: Boolean) {
    val block = state.block as BulletListNode
    RenderList(state, editor, editable, block.items, ordered = false, start = 1)
}

@Composable
private fun RenderOrderedList(state: MethodeEditorBlockState, editor: MethodeEditorState, editable: Boolean) {
    val block = state.block as OrderedListNode
    RenderList(state, editor, editable, block.items, ordered = true, start = block.start)
}

@Composable
private fun RenderList(
    state: MethodeEditorBlockState,
    editor: MethodeEditorState,
    editable: Boolean,
    items: List<ListItemNode>,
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
                    item.content.forEach { child -> RenderNestedNode(child, state, editor, editable) }
                }
            }
        }
    }
}

@Composable
private fun RenderNestedNode(node: RichTextNode, state: MethodeEditorBlockState, editor: MethodeEditorState, editable: Boolean) {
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
        is BulletListNode -> RenderNestedList(node, state, editor, editable, ordered = false, start = 1)
        is OrderedListNode -> RenderNestedList(node, state, editor, editable, ordered = true, start = node.start)
        else -> Unit
    }
}

@Composable
private fun RenderNestedList(
    block: BlockNode,
    state: MethodeEditorBlockState,
    editor: MethodeEditorState,
    editable: Boolean,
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
                Column { item.content.forEach { RenderNestedNode(it, state, editor, editable) } }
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
    val request = editor.focusRequest
    LaunchedEffect(state, request) {
        if (request?.id == state.id) {
            requester.requestFocus()
            state.textFieldState.edit { selection = TextRange(request.offset) }
            editor.consumeFocusRequest(request)
        }
    }
    val canonicalValue = TextFieldValue(editableMarkedText(content), state.selection)
    BasicTextField(
        // Canonical document content is the value. The only local exception is an
        // active IME composition, which must remain visible until it commits.
        value = compositionValue ?: canonicalValue,
        onValueChange = { next ->
            compositionValue = next.takeIf { it.composition != null }
            editor.onTextFieldChange(state.id, next.text, next.selection, next.composition != null)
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
    )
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

private data class TextHost(val id: NodeId, val ownerId: NodeId, val text: String) {
    val length: Int get() = text.length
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
                val hosts = textHosts(snapshot.document)
                val startIndex = hosts.indexOfFirst { it.id == resolved.start.parentId }
                val endIndex = hosts.indexOfFirst { it.id == resolved.end.parentId }
                if (startIndex >= 0 && endIndex >= startIndex) {
                    hosts.subList(startIndex, endIndex + 1).forEachIndexed { index, host ->
                        val absoluteIndex = startIndex + index
                        val from = if (absoluteIndex == startIndex) resolved.start.offset else 0
                        val to = if (absoluteIndex == endIndex) resolved.end.offset else host.length
                        if (from < to) {
                            val current = result.getValue(host.ownerId)
                            result[host.ownerId] = current.copy(
                                ranges = current.ranges + (host.id to MethodeEditorTextRange(from, to)),
                                isSelected = true,
                            )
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
    else -> false
}

private fun textHosts(document: RichTextDocument): List<TextHost> {
    val result = mutableListOf<TextHost>()
    fun visit(node: RichTextNode, ownerId: NodeId) {
        when (node) {
            is ParagraphNode -> result += TextHost(node.id, ownerId, inlineText(node.content))
            is HeadingNode -> result += TextHost(node.id, ownerId, inlineText(node.content))
            is CodeBlockNode -> result += TextHost(node.id, ownerId, inlineText(node.content))
            is BulletListNode -> node.items.forEach { visit(it, ownerId) }
            is OrderedListNode -> node.items.forEach { visit(it, ownerId) }
            is ListItemNode -> node.content.forEach { visit(it, ownerId) }
            is dev.methode.editor.core.DocumentNode -> node.content.forEach { child ->
                val childOwner = (child as? BlockNode)?.id ?: ownerId
                visit(child, childOwner)
            }
            else -> Unit
        }
    }
    visit(document.root, document.root.content.firstOrNull()?.let { (it as? BlockNode)?.id } ?: NodeId(""))
    return result
}

private fun textHostText(document: RichTextDocument, id: NodeId): String? = textHosts(document).firstOrNull { it.id == id }?.text

private fun RichTextNode.textHostText(): String? = when (this) {
    is ParagraphNode -> inlineText(content)
    is HeadingNode -> inlineText(content)
    is CodeBlockNode -> inlineText(content)
    else -> null
}

private fun inlineText(content: List<RichTextNode>): String = buildString {
    content.forEach { node ->
        when (node) {
            is TextNode -> append(node.text)
            is ChipNode -> append('\uFFFC')
            else -> Unit
        }
    }
}

private fun MethodeEditorState.previousTextHost(id: NodeId): NodeId? {
    val hosts = textHosts(document)
    val index = hosts.indexOfFirst { it.id == id }
    return hosts.getOrNull(index - 1)?.id
}

private fun MethodeEditorState.nextTextHost(id: NodeId): NodeId? {
    val hosts = textHosts(document)
    val index = hosts.indexOfFirst { it.id == id }
    return hosts.getOrNull(index + 1)?.id
}

private fun listItemIdForHost(document: RichTextDocument, hostId: NodeId): NodeId? {
    fun visit(node: RichTextNode, itemId: NodeId? = null): NodeId? {
        if ((node as? dev.methode.editor.core.IdentifiedNode)?.id == hostId) return itemId
        return when (node) {
            is DocumentNode -> node.content.firstNotNullOfOrNull { visit(it) }
            is BulletListNode -> node.items.firstNotNullOfOrNull { visit(it, it.id) }
            is OrderedListNode -> node.items.firstNotNullOfOrNull { visit(it, it.id) }
            is ListItemNode -> node.content.firstNotNullOfOrNull { visit(it, node.id) }
            else -> null
        }
    }
    return visit(document.root)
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

private fun localSelection(snapshot: EditorSnapshot, id: NodeId): TextRange? {
    val selection = snapshot.selection as? EditorSelection.Text ?: return null
    val range = snapshot.document.resolveTextSelection(selection) ?: return null
    val hosts = textHosts(snapshot.document)
    val index = hosts.indexOfFirst { it.id == id }
    val startIndex = hosts.indexOfFirst { it.id == range.start.parentId }
    val endIndex = hosts.indexOfFirst { it.id == range.end.parentId }
    if (index < 0 || startIndex < 0 || endIndex < 0) return null
    return when {
        range.start.parentId == id && range.end.parentId == id -> TextRange(range.start.offset, range.end.offset)
        index in startIndex..endIndex && startIndex != endIndex -> TextRange(
            if (index == startIndex) range.start.offset else 0,
            if (index == endIndex) range.end.offset else hosts[index].length,
        )
        else -> null
    }
}

private fun MethodeEditorState.selectedPlainText(range: ResolvedTextSelection): String {
    val hosts = textHosts(document)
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
    val hosts = textHosts(document)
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
