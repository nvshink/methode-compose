@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.ui.ExperimentalComposeUiApi::class,
)

package dev.methode.editor.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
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
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.editableText
import androidx.compose.ui.semantics.isEditable
import androidx.compose.ui.semantics.textSelectionRange
import androidx.compose.ui.semantics.textCompositionRange
import androidx.compose.ui.semantics.setText
import androidx.compose.ui.semantics.setSelection as semanticsSetSelection
import androidx.compose.ui.semantics.insertTextAtCursor
import androidx.compose.ui.semantics.copyText
import androidx.compose.ui.semantics.cutText
import androidx.compose.ui.semantics.pasteText
import androidx.compose.ui.semantics.requestFocus as semanticsRequestFocus
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.em
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import dev.methode.editor.core.BlockNode
import dev.methode.editor.core.ClipboardCodec
import dev.methode.editor.core.Bold
import dev.methode.editor.core.BuiltInTypes
import dev.methode.editor.core.BulletListNode
import dev.methode.editor.core.ChipDefinition
import dev.methode.editor.core.CompiledSchema
import dev.methode.editor.core.ChipNode
import dev.methode.editor.core.CodeBlockNode
import dev.methode.editor.core.DividerNode
import dev.methode.editor.core.DispatchResult
import dev.methode.editor.core.EditorSyntaxMode
import dev.methode.editor.core.Diagnostic
import dev.methode.editor.core.DiagnosticCode
import dev.methode.editor.core.DocumentNode
import dev.methode.editor.core.DocumentPoint
import dev.methode.editor.core.DocumentTextIndex
import dev.methode.editor.core.DocumentInputController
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
import dev.methode.editor.core.TableColumnAlignment
import dev.methode.editor.core.TodoNode
import dev.methode.editor.core.ToggleNode
import dev.methode.editor.core.ExtensionTextNode
import dev.methode.editor.core.UnknownBlockNode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import dev.methode.editor.core.TypeId
import dev.methode.editor.core.resolveTextSelection
import dev.methode.editor.core.textHosts
import dev.methode.editor.core.normalizeDocumentSelection
import dev.methode.editor.format.json.CanonicalJsonFormat

/** Backwards-compatible Compose name for a UI-neutral text range. */
public typealias MethodeEditorTextRange = EditorTextRange

/** The two representations written by an editor clipboard adapter. */
@Immutable
public data class MethodeEditorClipboardContent(
    /** Encoded internal clipboard fragment, when available. */
    public val internalJson: String? = null,
    /** Plain-text clipboard representation. */
    public val plainText: String,
    /** Validated in-memory rich fragment, when available. */
    public val fragment: MethodeEditorFragment? = null,
    /** HTML representation for interoperating with rich-text applications. */
    public val html: String? = null,
)

/** Narrow platform glue: implementations map this payload to MIME/flavors. */
public interface MethodeEditorClipboardAdapter {
    /** Writes the supplied representations to the platform clipboard. */
    public fun write(content: MethodeEditorClipboardContent)
    /** Reads editor clipboard content, or returns null when unavailable. */
    public fun read(): MethodeEditorClipboardContent?
}

/** A validated in-memory fragment used when a platform can carry rich payloads. */
@Immutable
public data class MethodeEditorFragment(
    /** Blocks contained in the rich fragment. */
    public val blocks: List<BlockNode>,
)

/** Legacy input buffer used only by the compact single-host field. */
@Stable
internal class MethodeEditorTextBlockState internal constructor(
    /** Stable ID of the associated block. */
    public val id: NodeId,
    initialText: String,
) {
    /** Compose input buffer for this text host. */
    public val textFieldState: TextFieldState = TextFieldState(initialText)
    /** Current text or transient composition text. */
    public val text: String get() = textFieldState.text.toString()
    /** Current selection projected for this surface. */
    public val selection: TextRange get() = textFieldState.selection
    /** Whether an IME composition is active. */
    public val isComposing: Boolean get() = textFieldState.composition != null
    internal var textLayoutResult: TextLayoutResult? by mutableStateOf(null)
    internal var layoutCoordinates: LayoutCoordinates? by mutableStateOf(null)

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
    /** Whether the block is selected. */
    public val isSelected: Boolean = false,
    /** Selected text ranges keyed by text-host ID. */
    public val ranges: Map<NodeId, MethodeEditorTextRange> = emptyMap(),
) {
    /** Returns the projected selected range for a text host, or null. */
    public fun rangeFor(nodeId: NodeId): MethodeEditorTextRange? = ranges[nodeId]
}

/** Transient IME composition exposed to custom document block renderers. */
@Immutable
public data class MethodeEditorComposition(
    /** Stable ID of the block receiving composition. */
    public val blockId: NodeId,
    /** Current text or transient composition text. */
    public val text: String,
    /** Composition range in the local text, when provided. */
    public val range: MethodeEditorTextRange?,
    /** Canonical document range replaced by the composition, when available. */
    public val target: EditorSelection.Range?,
)

/** Stable state holder for one top-level block. Its identity is keyed by [block.id]. */
@Stable
public class MethodeEditorBlockState internal constructor(
    initialBlock: BlockNode,
    initialSelection: MethodeEditorSelection,
    private val textStateProvider: () -> MethodeEditorTextBlockState? = { null },
    /** Shared layout registry used for document hit testing and caret placement. */
    public val geometry: DocumentLayoutRegistry = MethodeEditorGeometry(),
    initialDocumentSelection: EditorSelection = EditorSelection.All,
) {
    private var blockState by mutableStateOf(initialBlock)
    private var selectionState by mutableStateOf(initialSelection)
    private var documentSelectionState by mutableStateOf(initialDocumentSelection)
    private var compositionState by mutableStateOf<MethodeEditorComposition?>(null)

    /** Current canonical block represented by this holder. */
    public val block: BlockNode get() = blockState
    /** Alias for the current canonical block. */
    public val node: BlockNode get() = blockState
    /** Stable ID of the associated block. */
    public val id: NodeId get() = blockState.id
    /** Current selection projected for this surface. */
    public val selection: MethodeEditorSelection get() = selectionState
    /** Canonical document-level selection, including cross-block and atomic ranges. */
    public val documentSelection: EditorSelection get() = documentSelectionState
    /** Active native composition projected for a custom renderer. */
    public val composition: MethodeEditorComposition? get() = compositionState
    internal val textFieldState: TextFieldState? get() = textStateProvider()?.textFieldState

    internal fun updateBlock(next: BlockNode) {
        if (blockState != next) blockState = next
    }

    internal fun updateSelection(next: MethodeEditorSelection) {
        if (selectionState != next) selectionState = next
    }

    internal fun updateDocumentInput(selection: EditorSelection, composition: MethodeEditorComposition?) {
        if (documentSelectionState != selection) documentSelectionState = selection
        if (compositionState != composition) compositionState = composition
    }
}

/** Renderer hooks for the built-in block types. Null hooks use the Foundation renderer. */
@Stable
public class MethodeEditorRendererSlots(
    /** Optional renderer for paragraph blocks. */
    public val paragraph: MethodeEditorBlockRenderer? = null,
    /** Optional renderer for heading blocks. */
    public val heading: MethodeEditorBlockRenderer? = null,
    /** Optional renderer for code blocks. */
    public val codeBlock: MethodeEditorBlockRenderer? = null,
    /** Optional renderer for bullet lists. */
    public val bulletList: MethodeEditorBlockRenderer? = null,
    /** Optional renderer for ordered lists. */
    public val orderedList: MethodeEditorBlockRenderer? = null,
    /** Additional renderers keyed by schema type. */
    public val byType: Map<TypeId, MethodeEditorBlockRenderer> = emptyMap(),
    /** Optional renderer used when no specific renderer is registered. */
    public val fallback: MethodeEditorBlockRenderer? = null,
    /** Optional renderer for todo blocks. */
    public val todo: MethodeEditorBlockRenderer? = null,
    /** Optional renderer for toggle blocks. */
    public val toggle: MethodeEditorBlockRenderer? = null,
    /** Optional renderer for quote blocks. */
    public val quote: MethodeEditorBlockRenderer? = null,
    /** Optional renderer for tables. */
    public val table: MethodeEditorBlockRenderer? = null,
    /** Optional renderer for divider blocks. */
    public val divider: MethodeEditorBlockRenderer? = null,
)

/** Composable renderer for a block state supplied by the editor. */
public typealias MethodeEditorBlockRenderer = @Composable (MethodeEditorBlockState) -> Unit

/** Material-free slot used by a host to render the block context menu. */
public typealias MethodeEditorBlockMenu = @Composable (BlockNode, () -> Unit) -> Unit

/** Compose-side extension registry. Core extensions must use the same TypeId. */
@Stable
public class MethodeEditorExtensionSet(
    /** Block renderers keyed by schema type. */
    public val renderers: Map<TypeId, MethodeEditorBlockRenderer> = emptyMap(),
) {
    /** Factory for the default renderer registry. */
    public companion object {
        /** Returns an extension set without custom block renderers. */
        public fun defaults(): MethodeEditorExtensionSet = MethodeEditorExtensionSet()
    }
}

/** Compatibility name for a Compose block-renderer extension set. */
public typealias MethodeEditorBlockRegistry = MethodeEditorExtensionSet

/** Compose state for the compact single-host editing surface. */
@Stable
public class MethodeBasicTextFieldState internal constructor(internal val shared: SingleHostTextFieldState) {
    /** Input shortcut mode; changing it preserves the current session. */
    public var syntaxMode: EditorSyntaxMode
        get() = shared.controller.syntaxMode
        set(value) { shared.controller.syntaxMode = value }
    internal constructor(
        controller: EditorTextController,
        chips: List<ChipDefinition> = emptyList(),
        clipboardCodec: ClipboardCodec? = CanonicalJsonFormat,
    ) : this(SingleHostTextFieldState(controller, chips, clipboardCodec))

    /** Available chip definitions. */
    public val chips: List<ChipDefinition> get() = shared.chips
    /** Backing editing session. */
    public val session: EditorSession get() = shared.session
    /** Current immutable snapshot. */
    public val snapshot: EditorSnapshot get() = shared.snapshot
    /** Current canonical document. */
    public val content: RichTextDocument get() = shared.content
    /** Current selection. */
    public val selection: EditorSelection get() = shared.selection
    /** Whether editing is enabled. */
    public val editable: Boolean get() = shared.editable
    /** Whether undo is available. */
    public val canUndo: Boolean get() = shared.canUndo
    /** Whether redo is available. */
    public val canRedo: Boolean get() = shared.canRedo
    /** Installs an application clipboard adapter. */
    public fun setClipboardAdapter(adapter: MethodeEditorClipboardAdapter?): Unit = shared.setClipboardAdapter(adapter)
    /** Copies rich, HTML and plain-text representations of the selection. */
    public fun copySelection(): MethodeEditorClipboardContent? = shared.copySelection()
    /** Inserts a compatible clipboard fragment. */
    public fun paste(content: MethodeEditorClipboardContent): DispatchResult = shared.paste(content)
    /** Inserts one atomic chip. */
    public fun insertChip(chip: ChipDefinition): DispatchResult = shared.insertChip(chip)
    /** Undoes the last edit. */
    public fun undo(): DispatchResult = shared.undo()
    /** Redoes the last undone edit. */
    public fun redo(): DispatchResult = shared.redo()
    /** Changes the selection. */
    public fun setSelection(selection: EditorSelection): DispatchResult = shared.setSelection(selection)
    /** Toggles formatting. */
    public fun toggleMark(mark: dev.methode.editor.core.Mark): DispatchResult = shared.toggleMark(mark)

    internal fun setPlatformClipboardAdapter(adapter: MethodeEditorClipboardAdapter?) = shared.setPlatformClipboardAdapter(adapter)
    internal fun performClipboardAction(action: NativeDocumentInputAction): Boolean = shared.performClipboardAction(action)
    internal fun deleteClipboardSelection(): DispatchResult = shared.deleteClipboardSelection()
    internal fun onValueChange(value: TextFieldValue): Boolean = shared.onValueChange(value)
    internal fun handleKey(event: androidx.compose.ui.input.key.KeyEvent): Boolean = shared.handleKey(event)
    internal fun dispose() = shared.dispose()
}

/** Compose state for the document editing surface. */
@Stable
public class MethodeTextFieldState internal constructor(
    /** Underlying document editor state. */
    public val editor: MethodeEditorState,
) {
    /** Input shortcut mode; changing it preserves document and history. */
    public var syntaxMode: EditorSyntaxMode
        get() = editor.syntaxMode
        set(value) { editor.syntaxMode = value }
    /** The current canonical document content. */
    public val content: RichTextDocument get() = editor.document

    /** Inserts an atomic chip at the current selection and returns the dispatch result. */
    public fun insertChip(chip: ChipDefinition): DispatchResult = editor.insertChip(chip)
}

/** Foundation-only colors used by the default renderer. */
public object MethodeEditorDefaults {
    /** Default selection highlight color. */
    public val selectionColor: Color = Color(0x663D7BFF)
    /** Default placeholder text color. */
    public val placeholderColor: Color = Color(0xFF757575)
    /** Default link text color. */
    public val linkColor: Color = Color(0xFF1565C0)
    /** Default background color for inline code. */
    public val codeBackgroundColor: Color = Color(0x14000000)
    /** Default chip background color. */
    public val chipBackgroundColor: Color = Color(0x223D7BFF)
    /** Default chip content color. */
    public val chipContentColor: Color = Color(0xFF174A9C)
    /** Default chip corner radius. */
    public val chipCornerRadius: androidx.compose.ui.unit.Dp = 4.dp
    /** Default horizontal padding inside a chip. */
    public val chipHorizontalPadding: androidx.compose.ui.unit.Dp = 4.dp
    /** Default vertical padding inside a chip. */
    public val chipVerticalPadding: androidx.compose.ui.unit.Dp = 1.dp
    /** Default list marker color. */
    public val listMarkerColor: Color = Color(0xFF616161)
}

/** Appearance used by the built-in inline chip renderer. */
@Immutable
public data class MethodeEditorChipStyle(
    /** Chip background color. */
    public val backgroundColor: Color = MethodeEditorDefaults.chipBackgroundColor,
    /** Chip label color. */
    public val contentColor: Color = MethodeEditorDefaults.chipContentColor,
    /** Chip corner radius. */
    public val cornerRadius: androidx.compose.ui.unit.Dp = MethodeEditorDefaults.chipCornerRadius,
    /** Horizontal padding inside a chip. */
    public val horizontalPadding: androidx.compose.ui.unit.Dp = MethodeEditorDefaults.chipHorizontalPadding,
    /** Vertical padding inside a chip. */
    public val verticalPadding: androidx.compose.ui.unit.Dp = MethodeEditorDefaults.chipVerticalPadding,
    /** Font weight used for the chip label. */
    public val fontWeight: FontWeight = FontWeight.Medium,
)

/** Composition-scoped appearance customization for the built-in inline renderer. */
public val LocalMethodeEditorChipStyle = staticCompositionLocalOf { MethodeEditorChipStyle() }

/** Provides a chip appearance to composables in its content. */
@Composable
public fun MethodeEditorChipStyleProvider(
    style: MethodeEditorChipStyle,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalMethodeEditorChipStyle provides style, content = content)
}

/** A standalone, accessible chip renderer that hosts may reuse or adapt. */
@Composable
public fun MethodeEditorChip(
    chip: ChipNode,
    modifier: Modifier = Modifier,
    style: MethodeEditorChipStyle = LocalMethodeEditorChipStyle.current,
    accessibilityDescription: String = chip.label,
    selected: Boolean = false,
) {
    androidx.compose.foundation.layout.Box(
        modifier = modifier
            .background(
                if (selected) MethodeEditorDefaults.selectionColor else style.backgroundColor,
                RoundedCornerShape(style.cornerRadius),
            )
            .padding(horizontal = style.horizontalPadding, vertical = style.verticalPadding)
            .semantics {
                contentDescription = accessibilityDescription
                this.selected = selected
            },
    ) {
        BasicText(
            text = chip.label,
            style = TextStyle(color = style.contentColor, fontWeight = style.fontWeight),
        )
    }
}

/**
 * Compose state adapter for the headless editor session.
 *
 * The session has one subscription and every top-level block keeps its holder
 * until its NodeId leaves the document.
 */
@Stable
public class MethodeEditorState public constructor(
    /** UI-neutral text controller backing this state. */
    public val controller: EditorTextController,
    /** Optional codec used for rich clipboard fragments. */
    public val clipboardCodec: ClipboardCodec? = CanonicalJsonFormat,
) {
    /** Input shortcut mode; changing it preserves document and history. */
    public var syntaxMode: EditorSyntaxMode
        get() = controller.syntaxMode
        set(value) { controller.syntaxMode = value }
    /** Backing editor session. */
    public val session: EditorSession get() = controller.session

    /** Creates a Compose adapter for an existing session and optional clipboard codec. */
    public constructor(
        session: EditorSession,
        clipboardCodec: ClipboardCodec? = CanonicalJsonFormat,
        markdownAutoformatEnabled: Boolean = true,
    ) : this(EditorTextController(session, markdownAutoformatEnabled = markdownAutoformatEnabled), clipboardCodec)

    internal constructor(
        session: EditorSession,
        singleHost: Boolean,
        sequentialBlocksOnly: Boolean = false,
        clipboardCodec: ClipboardCodec? = CanonicalJsonFormat,
        markdownAutoformatEnabled: Boolean = true,
    ) : this(EditorTextController(session, singleHost, sequentialBlocksOnly = sequentialBlocksOnly, markdownAutoformatEnabled = markdownAutoformatEnabled), clipboardCodec)

    /** Creates a session from an initial document and wraps it in Compose state. */
    public constructor(
        initialDocument: RichTextDocument,
        capabilities: EditorCapabilities = EditorCapabilities(editable = true),
        selection: EditorSelection = EditorSelection.All,
        clipboardCodec: ClipboardCodec? = CanonicalJsonFormat,
        markdownAutoformatEnabled: Boolean = true,
    ) : this(EditorTextController(EditorSession.create(initialDocument, selection = selection, capabilities = capabilities), markdownAutoformatEnabled = markdownAutoformatEnabled), clipboardCodec)

    private var subscription: EditorSubscription? = null
    internal val documentInputController: DocumentInputController = DocumentInputController(session)
    private var documentInputSubscription: EditorSubscription? = null
    private var documentInputVersionState by mutableStateOf(0)
    private var disposed = false
    private var snapshotState by mutableStateOf(session.snapshot)
    private var canUndoState by mutableStateOf(session.canUndo)
    private var canRedoState by mutableStateOf(session.canRedo)
    private var blockIdsState by mutableStateOf(emptyList<NodeId>())
    private var focusedIdState by mutableStateOf<NodeId?>(null)
    private var documentFocusedState by mutableStateOf(false)
    private var focusRequestState by mutableStateOf<FocusRequest?>(null)
    private var clipboardAdapterState by mutableStateOf<MethodeEditorClipboardAdapter?>(null)
    private var pendingClipboardCut: Pair<Long, EditorSelection>? = null

    internal fun prepareClipboardCut() {
        pendingClipboardCut = snapshot.revision to selection
    }

    internal fun commitClipboardCut() {
        val pending = pendingClipboardCut
        pendingClipboardCut = null
        if (pending != null && pending.first == snapshot.revision && pending.second == selection) deleteSelection()
    }
    private val holders = LinkedHashMap<NodeId, MethodeEditorBlockState>()
    private val textStates = LinkedHashMap<NodeId, MethodeEditorTextBlockState>()
    private var topLevelIndexes = emptyMap<NodeId, Int>()
    private var ownerByNodeId = emptyMap<NodeId, NodeId>()
    private var textHostIds = emptySet<NodeId>()
    private var cachedVisualSelection: EditorSelection? = null
    private var cachedSelectionVisuals = emptyMap<NodeId, MethodeEditorSelection>()
    /** Registry for visible text layouts, selection hit testing, and native caret anchors. */
    public val geometry: DocumentLayoutRegistry = DocumentLayoutRegistry()
    private var recognitionScope: CoroutineScope? = null
    private val blockInputJobs = LinkedHashMap<NodeId, Job>()
    private var pendingVerticalMove by mutableStateOf<PendingVerticalMove?>(null)
    private var crossBlockPointerSelectionActive by mutableStateOf(false)
    private var semanticTextDocument: RichTextDocument? = null
    private var semanticTextValue = ""

    /** Current immutable snapshot of the backing session. */
    public val snapshot: EditorSnapshot get() = snapshotState
    /** Current canonical document. */
    public val document: RichTextDocument get() = snapshotState.document
    /** Current selection projected for this surface. */
    public val selection: EditorSelection get() = snapshotState.selection
    /** IDs of top-level blocks in document order. */
    public val blockIds: List<NodeId> get() = blockIdsState
    /** Whether document-changing commands are enabled. */
    public val editable: Boolean get() = controller.session.isEditable
    /** Whether undo is currently available. */
    public val canUndo: Boolean get() = canUndoState
    /** Whether redo is currently available. */
    public val canRedo: Boolean get() = canRedoState
    /** ID of the focused block, or null. */
    public val focusedBlockId: NodeId? get() = focusedIdState
    internal val documentFocused: Boolean get() = documentFocusedState
    internal val documentInputVersion: Int get() = documentInputVersionState
    internal fun semanticTextProjection(): String {
        val currentDocument = document
        if (semanticTextDocument !== currentDocument) {
            semanticTextValue = DocumentTextIndex(currentDocument).text
            semanticTextDocument = currentDocument
        }
        return semanticTextValue
    }
    internal fun compositionProjection(): CompositionProjection? {
        val input = documentInputController
        val range = input.compositionRange ?: return null
        val preview = input.compositionPreview
        val activeId = input.activeBlockId
        if (preview == null) {
            val localId = activeId ?: return null
            return CompositionProjection(
                localId, input.text, MethodeEditorTextRange(range.start, range.endExclusive, range.backward),
                input.selection.head.coerceIn(0, input.text.length),
            )
        }
        val previewSelection = input.compositionPreviewSelection
            ?: (preview.selection as? EditorSelection.Range) ?: return null
        val head = previewSelection.head as? DocumentPoint.Text ?: return null
        val displayedNode = findNode(preview.document.root, head.blockId) as? BlockNode ?: return null
        val displayedLength = displayedNode.inlineContent()?.let { dev.methode.editor.core.TextHost(head.blockId, it).length } ?: return null
        val offsetDelta = head.offset - input.selection.head
        val localStart = (range.start + offsetDelta).coerceIn(0, displayedLength)
        val localEnd = (range.endExclusive + offsetDelta).coerceIn(localStart, displayedLength)
        return CompositionProjection(
            head.blockId,
            input.text,
            MethodeEditorTextRange(localStart, localEnd, range.backward),
            head.offset,
        )
    }
    /** Pending focus request, if any. */
    public val focusRequest: FocusRequest? get() = focusRequestState
    /** Current platform clipboard adapter, if installed. */
    public val clipboardAdapter: MethodeEditorClipboardAdapter? get() = clipboardAdapterState

    init {
        applySnapshot(controller.snapshot)
        subscription = controller.subscribe { state -> applySnapshot(state.snapshot, state.lastChange) }
        documentInputSubscription = documentInputController.subscribe {
            documentInputVersionState++
            updateDocumentProjections()
        }
    }

    /** Returns the stable state holder for a top-level block ID, or null. */
    public fun blockState(id: NodeId): MethodeEditorBlockState? = holders[id]

    /** Legacy single-host input buffer. Document rendering does not create these buffers. */
    internal fun textBlockState(id: NodeId): MethodeEditorTextBlockState? {
        val host = controller.host(id) ?: return null
        return textStates.getOrPut(id) {
            MethodeEditorTextBlockState(id, host.text).also { textState ->
                textState.textFieldState.edit {
                    selection = TextRange(host.selection.anchor, host.selection.head)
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

    /** Dispatches an editor command and returns its result. */
    public fun dispatch(command: EditorCommand): DispatchResult {
        val result = controller.dispatch(command)
        if (command is EditorCommand.InsertBlock ||
            command is EditorCommand.MoveBlock ||
            command is EditorCommand.DuplicateBlock ||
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

    /** Dispatches a change to the document selection. */
    public fun setSelection(selection: EditorSelection): DispatchResult = dispatch(EditorCommand.SetSelection(selection))

    /** Selects and focuses a text block, scrolling its top-level owner into view. */
    public fun focusBlock(id: NodeId, offset: Int = 0): DispatchResult {
        val length = controller.host(id)?.text?.length ?: 0
        val caret = TextPosition(id, offset.coerceIn(0, length))
        val result = if (controller.singleHost) setSelection(EditorSelection.Text(caret, caret))
        else dispatch(EditorCommand.SetSelection(EditorSelection.Range(
            DocumentPoint.Text(id, caret.offset), DocumentPoint.Text(id, caret.offset),
        )))
        if (result is DispatchResult.Applied) requestFocus(id, caret.offset)
        return result
    }

    /** Toggles a mark at the current selection. */
    public fun toggleMark(mark: dev.methode.editor.core.Mark): DispatchResult = dispatch(EditorCommand.ToggleMark(mark))

    /** Applies a link to the current selection. */
    public fun setLink(href: String, title: String? = null): DispatchResult =
        dispatch(EditorCommand.SetLink(href, title))

    /** Removes links from the current selection. */
    public fun removeLink(): DispatchResult = dispatch(EditorCommand.RemoveLink())

    /** Splits a text block at the specified UTF-16 offset. */
    public fun splitBlock(id: NodeId, offset: Int, newBlockId: NodeId = NodeId("${id.value}-split-${snapshot.revision + 1}")): DispatchResult {
        val newBlockType = (findNode(document.root, id) as? HeadingNode)?.let {
            dev.methode.editor.core.BuiltInTypes.paragraph
        }
        return dispatch(EditorCommand.SplitBlock(id, offset, newBlockId, newBlockType))
    }

    /** Wraps the supplied blocks in an ordered or bullet list. */
    public fun wrapInList(blockIds: List<NodeId>, ordered: Boolean = false): DispatchResult =
        dispatch(EditorCommand.WrapList(blockIds, ordered = ordered))

    /** Lifts a list item out of its list. */
    public fun liftListItem(itemId: NodeId): DispatchResult = dispatch(EditorCommand.LiftListItem(itemId))

    /** Indents a block when its structure allows it. */
    public fun indentBlock(blockId: NodeId): DispatchResult = dispatch(EditorCommand.IndentBlock(blockId))

    /** Outdents a block when its structure allows it. */
    public fun outdentBlock(blockId: NodeId): DispatchResult = dispatch(EditorCommand.OutdentBlock(blockId))

    /** Deletes the block with the supplied ID. */
    public fun deleteBlock(blockId: NodeId): DispatchResult = dispatch(EditorCommand.DeleteBlock(blockId))

    /** Inserts a row into the table at the given index. */
    public fun insertTableRow(tableId: NodeId, index: Int = Int.MAX_VALUE): DispatchResult {
        val table = findNode(document.root, tableId) as? TableNode
            ?: return dispatch(EditorCommand.InsertTableRow(tableId, index, emptyList()))
        val width = table.rows.firstOrNull()?.cells?.size ?: 0
        val ids = List(width) { column -> NodeId("${tableId.value}-row-${snapshot.revision + 1}-c$column") }
        return dispatch(EditorCommand.InsertTableRow(tableId, index, ids))
    }

    /** Inserts a column into the table at the given index. */
    public fun insertTableColumn(tableId: NodeId, index: Int = Int.MAX_VALUE): DispatchResult {
        val table = findNode(document.root, tableId) as? TableNode
            ?: return dispatch(EditorCommand.InsertTableColumn(tableId, index, emptyList()))
        val ids = List(table.rows.size) { row -> NodeId("${tableId.value}-column-${snapshot.revision + 1}-r$row") }
        return dispatch(EditorCommand.InsertTableColumn(tableId, index, ids))
    }

    /** Deletes the table row at the given index. */
    public fun deleteTableRow(tableId: NodeId, index: Int): DispatchResult =
        dispatch(EditorCommand.DeleteTableRow(tableId, index))

    /** Deletes the table column at the given index. */
    public fun deleteTableColumn(tableId: NodeId, index: Int): DispatchResult =
        dispatch(EditorCommand.DeleteTableColumn(tableId, index))

    /** Deletes the current selection and returns the command result. */
    public fun deleteSelection(): DispatchResult = when (val selected = selection) {
        is EditorSelection.Range -> dispatch(EditorCommand.DeleteDocumentRange(selected.anchor, selected.head))
        else -> dispatch(EditorCommand.DeleteText())
    }

    /** Dispatches undo and returns the result. */
    public fun undo(): DispatchResult = dispatch(EditorCommand.Undo)

    /** Dispatches redo and returns the result. */
    public fun redo(): DispatchResult = dispatch(EditorCommand.Redo)

    /** Installs or removes the platform clipboard adapter. */
    public fun setClipboardAdapter(adapter: MethodeEditorClipboardAdapter?) {
        clipboardAdapterState = adapter
    }

    /** Copies both rich internal data and the required plain-text fallback. */
    public fun copySelection(): MethodeEditorClipboardContent? {
        when (val selected = snapshot.selection) {
            is EditorSelection.Node -> {
                val block = findNode(document.root, selected.nodeId) as? BlockNode ?: return null
                val fragment = MethodeEditorFragment(listOf(block))
                return clipboardContent(fragment, fragmentText(fragment))
            }
            is EditorSelection.Blocks -> {
                val blocks = selected.blockIds.mapNotNull { findNode(document.root, it) as? BlockNode }
                if (blocks.isEmpty()) return null
                val fragment = MethodeEditorFragment(blocks)
                return clipboardContent(fragment, fragmentText(fragment))
            }
            EditorSelection.All -> {
                val fragment = MethodeEditorFragment(document.blocks)
                return clipboardContent(fragment, fragmentText(fragment))
            }
            else -> Unit
        }
        val documentRange = snapshot.selection as? EditorSelection.Range
        if (documentRange != null) {
            val projected = normalizeDocumentSelection(document, documentRange) ?: documentRange
            val anchor = projected.anchor
            val head = projected.head
            val anchorTable = (anchor as? DocumentPoint.Text)?.let { tableCellForHost(document.root, it.blockId)?.tableId }
            val headTable = (head as? DocumentPoint.Text)?.let { tableCellForHost(document.root, it.blockId)?.tableId }
            val tableId = anchorTable?.takeIf { it == headTable }
            val index = DocumentTextIndex(document, tableId)
            val from = index.globalOffset(anchor)?.toInt() ?: return null
            val to = index.globalOffset(head)?.toInt() ?: return null
            if (from == to) return null
            val fragment = selectedDocumentFragment(projected, tableId)
            val plainText = if (tableId != null) selectedTablePlainText(tableId, minOf(from, to), maxOf(from, to))
            else fragment?.let(::fragmentText) ?: index.text.substring(minOf(from, to), maxOf(from, to))
            return MethodeEditorClipboardContent(
                internalJson = fragment?.let(::encodeInternalFragment),
                plainText = plainText,
                fragment = fragment,
                html = fragment?.let(ClipboardHtml::encode),
            )
        }
        val selection = snapshot.selection as? EditorSelection.Text ?: return null
        val resolved = document.resolveTextSelection(selection) ?: return null
        if (resolved.start == resolved.end) return null
        val fragment = selectedFragment(resolved)
        val text = fragment?.let(::fragmentText) ?: selectedPlainText(resolved)
        return MethodeEditorClipboardContent(
            internalJson = fragment?.let(::encodeInternalFragment),
            plainText = text,
            fragment = fragment,
            html = fragment?.let(ClipboardHtml::encode),
        )
    }

    private fun clipboardContent(fragment: MethodeEditorFragment, text: String) = MethodeEditorClipboardContent(
        internalJson = encodeInternalFragment(fragment), plainText = text, fragment = fragment,
        html = ClipboardHtml.encode(fragment),
    )

    /** Pastes an in-process fragment when available, otherwise the plain text fallback. */
    public fun paste(content: MethodeEditorClipboardContent): DispatchResult {
        val fragment = content.fragment ?: content.internalJson?.let(::decodeInternalFragment)
            ?: content.html?.let(ClipboardHtml::decode)
            ?: plainTextFragment(content.plainText)
        fun freshInline(nodes: List<RichTextNode>): List<RichTextNode> {
            val prefix = "${document.id.value}-paste-${snapshot.revision + 1}"
            return nodes.map { cloneNodeWithFreshIds(it, prefix, clipboardCodec) }
        }
        val documentRange = snapshot.selection as? EditorSelection.Range
        if (documentRange != null) {
            val start = documentRange.anchor as? DocumentPoint.Text
            val end = documentRange.head as? DocumentPoint.Text
            if (start != null && end != null && start.blockId == end.blockId && fragment.blocks.size == 1) {
                val inline = fragment.blocks.single().clipboardInlineContent()
                if (inline != null) return dispatch(EditorCommand.ReplaceInlineContent(
                    freshInline(inline), TextPosition(start.blockId, start.offset), TextPosition(end.blockId, end.offset),
                ))
            }
            return pasteDocumentFragment(documentRange, fragment, content.plainText)
        }
        val selection = snapshot.selection as? EditorSelection.Text
        if (selection == null) {
            val range = selectionAsDocumentRange(snapshot.selection) ?: return dispatch(EditorCommand.SetSelection(EditorSelection.All))
            return pasteDocumentFragment(range, fragment, content.plainText)
        }
        val range = EditorSelection.Range(
            DocumentPoint.Text(selection.anchor.parentId, selection.anchor.offset),
            DocumentPoint.Text(selection.head.parentId, selection.head.offset),
        )
        val first = fragment.blocks.singleOrNull()?.clipboardInlineContent()
        if (first != null) return dispatch(EditorCommand.ReplaceInlineContent(freshInline(first), selection.anchor, selection.head))
        return pasteDocumentFragment(range, fragment, content.plainText)
    }

    private fun pasteDocumentFragment(
        range: EditorSelection.Range,
        fragment: MethodeEditorFragment,
        plainText: String,
    ): DispatchResult {
        if (fragment.blocks.isEmpty()) return dispatch(EditorCommand.ReplaceDocumentRange(plainText, range.anchor, range.head))
        val normalized = normalizeDocumentSelection(document, range) ?: range
        val tableId = ((normalized.anchor as? DocumentPoint.Text)?.blockId)?.let { first ->
            val firstTable = tableCellForHost(document.root, first)?.tableId
            val second = (normalized.head as? DocumentPoint.Text)?.blockId
            firstTable?.takeIf { second != null && tableCellForHost(document.root, second)?.tableId == it }
        }
        val index = DocumentTextIndex(document, tableId)
        val firstOffset = index.globalOffset(normalized.anchor)
        val secondOffset = index.globalOffset(normalized.head)
        if (firstOffset == null || secondOffset == null) return DispatchResult.Rejected(
            dev.methode.editor.core.Rejection(listOf(Diagnostic(
                DiagnosticCode.POLICY_REJECTED,
                "The selected location cannot accept this rich fragment.",
            ))),
        )
        val startPoint = index.pointAt(minOf(firstOffset, secondOffset))
        val insertion = when (startPoint) {
            is DocumentPoint.Text -> locateBlock(document.root, startPoint.blockId)?.let {
                PasteInsertion(startPoint.blockId, startPoint.offset, it.parentId, it.index + 1)
            }
            is DocumentPoint.NodeBoundary -> locateBlock(document.root, startPoint.nodeId)?.let {
                PasteInsertion(null, 0, it.parentId, it.index + if (startPoint.edge == DocumentPoint.Edge.AFTER) 1 else 0)
            }
            null -> null
        } ?: return DispatchResult.Rejected(
            dev.methode.editor.core.Rejection(listOf(Diagnostic(
                DiagnosticCode.POLICY_REJECTED,
                "The selected location cannot accept this rich fragment.",
            ))),
        )
        val nonce = "${document.id.value}-paste-${snapshot.revision + 1}"
        val cloned = fragment.blocks.mapIndexed { blockIndex, block ->
            cloneWithFreshIds(block, "$nonce-$blockIndex", clipboardCodec)
        }
        val pastedEndHost = cloned.lastOrNull()?.let(::textHostIds)?.lastOrNull()
        val pastedEndOffset = pastedEndHost?.let { id ->
            (findNode(cloned.last(), id) as? BlockNode)?.inlineContent()?.let { dev.methode.editor.core.TextHost(id, it).length }
        }
        val splitHost = insertion.splitBlockId?.let { findNode(document.root, it) as? BlockNode }
        val firstPasted = cloned.first()
        val lastPasted = cloned.last()
        val mergePrefixId = insertion.splitBlockId?.takeIf {
            splitHost != null && canSpliceClipboardEdge(splitHost, firstPasted)
        }
        val canMergeSuffix = splitHost != null && canSpliceClipboardEdge(lastPasted, splitHost)
        val finalSelection = if (pastedEndHost != null && pastedEndOffset != null) {
            val finalHost = if (cloned.size == 1 && mergePrefixId != null) mergePrefixId else pastedEndHost
            val finalOffset = if (finalHost == insertion.splitBlockId) insertion.offset + pastedEndOffset else pastedEndOffset
            val caret = DocumentPoint.Text(finalHost, finalOffset)
            EditorSelection.Range(caret, caret)
        } else null
        val commands = buildList {
            if (range.anchor != range.head) add(EditorCommand.DeleteDocumentRange(range.anchor, range.head))
            if (insertion.splitBlockId != null) {
                add(EditorCommand.SplitBlock(
                    insertion.splitBlockId,
                    insertion.offset,
                    NodeId("$nonce-suffix"),
                ))
            }
            cloned.forEachIndexed { offset, block ->
                add(EditorCommand.InsertBlock(block, insertion.index + offset, insertion.parentId))
            }
            mergePrefixId?.let { add(EditorCommand.MergeBlock(it, firstPasted.id)) }
            if (canMergeSuffix) {
                val suffixId = NodeId("$nonce-suffix")
                val retainedLastId = if (cloned.size == 1 && mergePrefixId != null) mergePrefixId else lastPasted.id
                add(EditorCommand.MergeBlock(retainedLastId, suffixId))
            }
        }
        return dispatch(EditorCommand.Atomic(commands, finalSelection))
    }

    internal fun onFocusChanged(id: NodeId, focused: Boolean) {
        if (focused) focusedIdState = id else if (focusedIdState == id) focusedIdState = null
    }

    internal fun onDocumentFocusChanged(focused: Boolean) {
        documentFocusedState = focused
        focusedIdState = if (focused) selection.textHead()?.parentId else null
        if (focused) {
            val currentSelection = selection
            currentSelection.textHead()?.let { head ->
                documentInputController.setActiveBlock(head.parentId)
                if (currentSelection is EditorSelection.Text) {
                    documentInputController.dispatch(EditorCommand.SetSelection(
                        EditorSelection.Range(DocumentPoint.Text(currentSelection.anchor.parentId, currentSelection.anchor.offset),
                            DocumentPoint.Text(currentSelection.head.parentId, currentSelection.head.offset)),
                    ))
                }
            }
        }
    }

    internal fun requestFocus(id: NodeId, offset: Int = 0) {
        focusRequestState = FocusRequest(id, offset, focusRequestState?.generation?.plus(1) ?: 1L)
    }

    internal fun consumeFocusRequest(request: FocusRequest) {
        if (focusRequestState == request) focusRequestState = null
    }

    internal fun setCrossBlockPointerSelectionActive(active: Boolean) {
        crossBlockPointerSelectionActive = active
    }

    internal fun textPositionAt(windowPosition: Offset, allowNearest: Boolean = true): TextPosition? =
        geometry.positionAt(windowPosition, allowNearest) ?: textStates.values
        .mapNotNull { field ->
            val coordinates = field.layoutCoordinates?.takeIf { it.isAttached } ?: return@mapNotNull null
            val layout = field.textLayoutResult ?: return@mapNotNull null
            val bounds = coordinates.boundsInWindow()
            val containsPosition = windowPosition.x in bounds.left..bounds.right && windowPosition.y in bounds.top..bounds.bottom
            if (!allowNearest && !containsPosition) return@mapNotNull null
            val x = windowPosition.x.coerceIn(bounds.left, bounds.right)
            val y = windowPosition.y.coerceIn(bounds.top, bounds.bottom)
            val local = coordinates.windowToLocal(Offset(x, y))
            val distanceX = when {
                windowPosition.x < bounds.left -> bounds.left - windowPosition.x
                windowPosition.x > bounds.right -> windowPosition.x - bounds.right
                else -> 0f
            }
            val distanceY = when {
                windowPosition.y < bounds.top -> bounds.top - windowPosition.y
                windowPosition.y > bounds.bottom -> windowPosition.y - bounds.bottom
                else -> 0f
            }
            (distanceX * distanceX + distanceY * distanceY) to TextPosition(
                field.id,
                layout.getOffsetForPosition(local).coerceIn(0, field.text.length),
            )
        }
        .minByOrNull { it.first }
        ?.second

    internal fun pendingVerticalMove(id: NodeId): PendingVerticalMove? = pendingVerticalMove?.takeIf { it.targetId == id }

    internal fun completeVerticalMove(move: PendingVerticalMove, layout: TextLayoutResult) {
        if (pendingVerticalMove != move) return
        val line = if (move.toLastLine) layout.lineCount - 1 else 0
        val y = (layout.getLineTop(line) + layout.getLineBottom(line)) / 2f
        val position = TextPosition(move.targetId, layout.getOffsetForPosition(Offset(move.x, y)))
        val anchor = move.anchor ?: position
        setSelection(EditorSelection.Text(anchor, position))
        textStates[move.targetId]?.textFieldState?.edit { selection = TextRange(position.offset) }
        pendingVerticalMove = null
    }

    internal fun onTextFieldChange(id: NodeId, text: String, selection: TextRange, composing: Boolean): Boolean {
        val beforeRevision = snapshot.revision
        val beforeDocument = document
        val wasFocused = focusedIdState == id
        val canonicalText = controller.host(id)?.text
        val canonicalTextSelection = snapshot.selection as? EditorSelection.Text
        val crossSelection = (snapshot.selection as? EditorSelection.Text)
            ?.takeIf { it.anchor.parentId != it.head.parentId }
            ?.let(document::resolveTextSelection)
        if (crossSelection != null && id in setOf(crossSelection.start.parentId, crossSelection.end.parentId)) {
            if (composing) return false
            if (text == canonicalText) {
                // BasicTextField reports the focused host's local projection of
                // a document-wide selection. Do not collapse that projection
                // back to a same-host selection while dragging between hosts.
                val projected = localSelection(controller, snapshot, id)
                if (crossBlockPointerSelectionActive || selection == projected) return false
                controller.applyTextChange(
                    id,
                    text,
                    selection.toEditorTextRange(),
                    composing = false,
                )
                return snapshot.revision != beforeRevision
            }
            val replacement = textChangeReplacement(canonicalText.orEmpty(), text)
            if (replacement == "\n" && findNode(document.root, crossSelection.start.parentId) !is CodeBlockNode) {
                val deleted = deleteSelection()
                val caret = (snapshot.selection as? EditorSelection.Text)?.head
                if (deleted is DispatchResult.Applied && caret != null) {
                    requestFocus(caret.parentId, caret.offset)
                    handleEnter(caret.parentId, TextRange(caret.offset))
                    return snapshot.revision != beforeRevision
                }
            }
            val result = dispatch(EditorCommand.ReplaceText(replacement, crossSelection.start, crossSelection.end))
            if (result is DispatchResult.Rejected) {
                textStates[id]?.reconcile(canonicalText.orEmpty(), null)
                return false
            }
            textStates[id]?.reconcile(controller.host(id)?.text.orEmpty(), null)
            (snapshot.selection as? EditorSelection.Text)?.head?.let { requestFocus(it.parentId, it.offset) }
            return snapshot.revision != beforeRevision
        }
        // Some software keyboards update TextFieldValue rather than dispatching
        // directional KeyEvents. They can report an unchanged caret when the
        // user presses an arrow at a host boundary; interpret that as a move to
        // the adjacent editable host.
        if (text == canonicalText && selection.collapsed &&
            canonicalTextSelection?.anchor == canonicalTextSelection?.head &&
            canonicalTextSelection?.head?.parentId == id &&
            canonicalTextSelection.head.offset == selection.start
        ) {
            val adjacent = when {
                selection.start == 0 -> controller.previousHostId(id)?.takeIf {
                    canSelectBetweenHosts(document, id, it)
                }
                selection.start == canonicalText.orEmpty().length -> controller.nextHostId(id)?.takeIf {
                    canSelectBetweenHosts(document, id, it)
                }
                else -> null
            }
            if (adjacent != null) {
                val offset = if (selection.start == 0) controller.host(adjacent)?.text?.length ?: 0 else 0
                val caret = TextPosition(adjacent, offset)
                setSelection(EditorSelection.Text(caret, caret))
                requestFocus(adjacent, offset)
                return snapshot.revision != beforeRevision
            }
        }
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
                selection = sanitizedSelection.toEditorTextRange(),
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
            selection = selection.toEditorTextRange(),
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
        if (changed && wasFocused) {
            (snapshot.selection as? EditorSelection.Text)?.head?.let { head ->
                if (head.parentId != id || blockInputChanged(beforeDocument, document, id)) {
                    requestFocus(head.parentId, head.offset)
                }
            }
        }
        return changed
    }

    internal fun onDocumentTextChange(id: NodeId?, text: String, selection: TextRange, composition: TextRange?) {
        if (id == null) {
            val result = documentInputController.applyTextChange(
                text,
                EditorTextRange(selection.min, selection.max, backward = selection.reversed),
                composing = composition != null,
                compositionRange = composition?.let { EditorTextRange(it.min, it.max, backward = it.reversed) },
            )
            if (result is DispatchResult.Rejected) documentInputController.cancelComposition()
            return
        }
        // Native callbacks may arrive one event-loop turn after a structural
        // command changed the canonical caret and active host. Never let an old
        // textarea value switch the shared controller back to its former block.
        if (documentInputController.activeBlockId != id) return
        val canonical = documentInputController.text
        val newlineOffset = if (composition == null && findNode(document.root, id) !is CodeBlockNode) {
            insertedNewlineOffset(canonical, text)
        } else null
        val submittedText = if (newlineOffset == null) text else text.removeRange(newlineOffset, newlineOffset + 1)
        val submittedSelection = if (newlineOffset == null) selection else TextRange(
            selection.start.mapAfterRemoved(newlineOffset), selection.end.mapAfterRemoved(newlineOffset),
        )
        if (newlineOffset != null) {
            handleDocumentSoftEnter(id, canonical, submittedText, submittedSelection)
            return
        }
        val editorSelection = EditorTextRange(
            submittedSelection.min, submittedSelection.max, backward = submittedSelection.reversed,
        )
        val editorComposition = composition?.let { EditorTextRange(it.min, it.max, backward = it.reversed) }
        val beforeDocument = document
        val result = documentInputController.applyTextChange(
            submittedText, editorSelection, composing = composition != null, compositionRange = editorComposition,
        )
        if (result is DispatchResult.Rejected) {
            documentInputController.cancelComposition()
            return
        }
        if (composition == null && result is DispatchResult.Applied && beforeDocument !== document) controller.applyCommittedInputRules(id)
        snapshot.selection.textHead()?.let { head ->
            if (head.parentId != id || blockInputChanged(beforeDocument, document, id)) {
                requestFocus(head.parentId, head.offset)
            }
        }
    }

    private fun handleDocumentSoftEnter(id: NodeId, oldText: String, submittedText: String, selection: TextRange) {
        if (selection.start !in 0..submittedText.length || selection.end !in 0..submittedText.length) return
        if (controller.host(id) == null) return
        // A soft-IME Enter replaces the active range and splits in one atomic
        // transaction so undo restores both the deleted text and block shape.
        val replacement = textChangeReplacement(oldText, submittedText)
        var from = 0
        while (from < oldText.length && from < submittedText.length && oldText[from] == submittedText[from]) from++
        var oldEnd = oldText.length
        var newEnd = submittedText.length
        while (oldEnd > from && newEnd > from && oldText[oldEnd - 1] == submittedText[newEnd - 1]) {
            oldEnd--
            newEnd--
        }
        val to = oldEnd
        val caret = selection.end
        val enter = enterCommand(id, caret) ?: return
        val commands = buildList {
            if (from != to || replacement.isNotEmpty()) add(
                EditorCommand.ReplaceDocumentRange(
                    replacement,
                    DocumentPoint.Text(id, from),
                    DocumentPoint.Text(id, to),
                ),
            )
            add(enter)
        }
        var result = dispatch(EditorCommand.Atomic(commands))
        if (result is DispatchResult.Rejected && enter is EditorCommand.ApplyBlockInputRule) {
            val fallback = enterCommand(id, caret, allowFence = false) ?: return
            result = dispatch(EditorCommand.Atomic(commands.dropLast(1) + fallback))
        }
        if (result is DispatchResult.Applied) {
            controller.applyCommittedInputRules(id)
            snapshot.selection.textHead()?.let { requestFocus(it.parentId, it.offset) }
        }
    }

    internal fun onDocumentSelectionChange(id: NodeId, next: TextRange) {
        if (crossBlockPointerSelectionActive) return
        val range = EditorTextRange(next.min, next.max, backward = next.reversed)
        if (documentInputController.activeBlockId != id) return
        // Some browser/native clients emit `select` after synchronizing the
        // textarea. Its local projection can be 0..0 while the document still
        // has a cross-host Range; that callback is only an echo.
        if (range == documentInputController.selection) return
        documentInputController.setSelection(range)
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
                selection = selection.toEditorTextRange(),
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
        val positions = when (val selected = snapshot.selection) {
            is EditorSelection.Text -> selected.anchor to selected.head
            is EditorSelection.Range -> {
                val anchor = selected.anchor as? DocumentPoint.Text ?: return invalidChipSelection()
                val head = selected.head as? DocumentPoint.Text ?: return invalidChipSelection()
                TextPosition(anchor.blockId, anchor.offset) to TextPosition(head.blockId, head.offset)
            }
            else -> return invalidChipSelection()
        }
        val node = ChipNode(
            id = NodeId("chip-${snapshot.revision + 1}-${chip.id}"),
            label = chip.label,
            payload = chip.payload,
            chipType = chip.type,
        )
        val result = dispatch(EditorCommand.ReplaceInlineContent(listOf(node), positions.first, positions.second))
        if (!controller.singleHost && result is DispatchResult.Applied) {
            (snapshot.selection as? EditorSelection.Text)?.let { textSelection ->
                dispatch(EditorCommand.SetSelection(EditorSelection.Range(
                    DocumentPoint.Text(textSelection.anchor.parentId, textSelection.anchor.offset),
                    DocumentPoint.Text(textSelection.head.parentId, textSelection.head.offset),
                )))
            }
        }
        return result
    }

    private fun invalidChipSelection(): DispatchResult.Rejected = DispatchResult.Rejected(
        dev.methode.editor.core.Rejection(listOf(dev.methode.editor.core.Diagnostic(
            dev.methode.editor.core.DiagnosticCode.INVALID_FIELD,
            "Chip insertion requires a text range.",
        ))),
    )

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
                Key.X -> clipboardAdapter?.let { adapter -> copySelection()?.let { adapter.write(it); deleteSelection() }; return true }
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
        if (event.key == Key.Enter && canonicalSelection?.anchor?.parentId != canonicalSelection?.head?.parentId) {
            val deleted = deleteSelection()
            val caret = (snapshot.selection as? EditorSelection.Text)?.head
            if (deleted is DispatchResult.Applied && caret != null) {
                requestFocus(caret.parentId, caret.offset)
                handleEnter(caret.parentId, TextRange(caret.offset))
            }
            return true
        }
        val resolvedSelection = canonicalSelection
            ?.takeIf { it.anchor.parentId != it.head.parentId }
            ?.let(document::resolveTextSelection)
        if (resolvedSelection != null && event.key in setOf(Key.DirectionLeft, Key.DirectionRight, Key.DirectionUp, Key.DirectionDown)) {
            if (!event.isShiftPressed) {
                val position = when (event.key) {
                    Key.DirectionLeft, Key.DirectionUp -> resolvedSelection.start
                    else -> resolvedSelection.end
                }
                setSelection(EditorSelection.Text(position, position))
                requestFocus(position.parentId, position.offset)
                return true
            }
            if (event.key == Key.DirectionLeft || event.key == Key.DirectionRight) {
                val head = canonicalSelection.head
                if (head.parentId != id) {
                    requestFocus(head.parentId, head.offset)
                    return true
                }
                val destination = adjacentCaret(head, event.key == Key.DirectionRight)
                if (destination != null) {
                    setSelection(EditorSelection.Text(canonicalSelection.anchor, destination))
                    if (destination.parentId != id) requestFocus(destination.parentId, destination.offset)
                    return true
                }
            }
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
                if (collapsed && selection.start == 0 && previous != null && canSelectBetweenHosts(document, id, previous)) {
                val previousLength = controller.host(previous)?.text?.length ?: 0
                    if (event.isShiftPressed) {
                        val head = TextPosition(previous, previousLength)
                        setSelection(EditorSelection.Text(TextPosition(id, 0), head))
                        requestFocus(head.parentId, head.offset)
                    } else {
                        setSelection(EditorSelection.Text(TextPosition(previous, previousLength), TextPosition(previous, previousLength)))
                        requestFocus(previous, previousLength)
                    }
                    return true
                }
            }
            Key.DirectionRight -> {
                if (collapsed && selection.end == field.text.length && next != null && canSelectBetweenHosts(document, id, next)) {
                    if (event.isShiftPressed) {
                        val head = TextPosition(next, 0)
                        setSelection(EditorSelection.Text(TextPosition(id, field.text.length), head))
                        requestFocus(head.parentId, head.offset)
                    } else {
                        setSelection(EditorSelection.Text(TextPosition(next, 0), TextPosition(next, 0)))
                        requestFocus(next, 0)
                    }
                    return true
                }
            }
            Key.DirectionUp, Key.DirectionDown -> {
                val moveUp = event.key == Key.DirectionUp
                val active = canonicalSelection?.head?.takeIf {
                    canonicalSelection.anchor != canonicalSelection.head && event.isShiftPressed
                } ?: TextPosition(id, selection.end)
                if (active.parentId == id) {
                    val layout = field.textLayoutResult
                    if (layout != null) {
                        val line = layout.getLineForOffset(active.offset.coerceIn(0, field.text.length))
                        val atBoundary = if (moveUp) line == 0 else line == layout.lineCount - 1
                        val destinationId = if (moveUp) previous else next
                        if (atBoundary && destinationId != null && canSelectBetweenHosts(document, id, destinationId)) {
                            val cursorX = layout.getCursorRect(active.offset.coerceIn(0, field.text.length)).left
                            val destinationLayout = textStates[destinationId]?.textLayoutResult
                            val targetLine = if (moveUp) destinationLayout?.lineCount?.minus(1) ?: 0 else 0
                            val targetOffset = destinationLayout?.let { target ->
                                val y = (target.getLineTop(targetLine) + target.getLineBottom(targetLine)) / 2f
                                target.getOffsetForPosition(Offset(cursorX, y))
                            } ?: if (moveUp) controller.host(destinationId)?.text?.length ?: 0 else 0
                            val target = TextPosition(destinationId, targetOffset)
                            val anchor = if (event.isShiftPressed) canonicalSelection?.anchor else null
                            if (destinationLayout == null) {
                                pendingVerticalMove = PendingVerticalMove(
                                    targetId = destinationId,
                                    x = cursorX,
                                    toLastLine = moveUp,
                                    anchor = anchor,
                                )
                            }
                            val selectionAnchor = anchor ?: target
                            setSelection(EditorSelection.Text(selectionAnchor, target))
                            requestFocus(destinationId, targetOffset)
                            return true
                        }
                    }
                }
            }
            else -> Unit
        }
        return false
    }

    private fun adjacentCaret(position: TextPosition, right: Boolean): TextPosition? {
        val host = controller.host(position.parentId) ?: return null
        if (right && position.offset < host.text.length) {
            var offset = position.offset + 1
            if (offset < host.text.length && host.text[position.offset].isHighSurrogate() && host.text[offset].isLowSurrogate()) offset++
            return TextPosition(position.parentId, offset)
        }
        if (!right && position.offset > 0) {
            var offset = position.offset - 1
            if (offset > 0 && host.text[offset - 1].isHighSurrogate() && host.text[offset].isLowSurrogate()) offset--
            return TextPosition(position.parentId, offset)
        }
        val adjacent = (if (right) controller.nextHostId(position.parentId) else controller.previousHostId(position.parentId))
            ?: return null
        if (!canSelectBetweenHosts(document, position.parentId, adjacent)) return null
        return TextPosition(adjacent, if (right) 0 else controller.host(adjacent)?.text?.length ?: 0)
    }

    /** Key handling for the document's one native input session. */
    internal fun handleDocumentInputKey(key: NativeDocumentInputKey, modifiers: NativeDocumentInputModifiers = NativeDocumentInputModifiers()) {
        // IME owns keys while it has transient text; structural commands must not
        // race the pending composition commit/cancel decision.
        if (documentInputController.isComposing) return
        val selected = selection
        val anchor = selected.documentAnchor() ?: return
        val head = selected.documentHead() ?: return
        val tableId = selectionTableScope(document, anchor, head)
        val index = DocumentTextIndex(document, tableId)
        val anchorOffset = index.globalOffset(anchor) ?: return
        val headOffset = index.globalOffset(head) ?: return
        val collapsed = anchorOffset == headOffset
        when (key) {
            NativeDocumentInputKey.Enter -> {
                val caret = head as? DocumentPoint.Text
                if (collapsed && caret != null) {
                    handleEnter(caret.blockId, TextRange(caret.offset))
                } else {
                    // A node boundary or a range touching an atom is replaced in
                    // one history entry; the core creates the adjacent paragraph.
                    dispatch(EditorCommand.ReplaceDocumentRange("\n", anchor, head))
                }
            }
            NativeDocumentInputKey.Backspace, NativeDocumentInputKey.Delete -> {
                if (!collapsed) {
                    deleteSelection()
                    return
                }
                val backwards = key == NativeDocumentInputKey.Backspace
                val from = if (backwards) index.previous(head) else head
                val to = if (backwards) head else index.next(head)
                if (from != null && to != null && from != to) {
                    val result = dispatch(EditorCommand.DeleteDocumentRange(from, to))
                    if (result is DispatchResult.Applied) {
                        result.change.snapshot.selection.textHead()?.let { requestFocus(it.parentId, it.offset) }
                    }
                }
            }
            NativeDocumentInputKey.ArrowLeft, NativeDocumentInputKey.ArrowRight -> {
                val right = key == NativeDocumentInputKey.ArrowRight
                val target = if (!collapsed && !modifiers.shift) {
                    index.pointAt(if (right) maxOf(anchorOffset, headOffset) else minOf(anchorOffset, headOffset))
                } else if (right) index.next(head) else index.previous(head)
                if (target != null) {
                    val destination = target
                    setDocumentSelection(if (modifiers.shift) anchor else destination, destination)
                    (destination as? DocumentPoint.Text)?.let { requestFocus(it.blockId, it.offset) }
                }
            }
            NativeDocumentInputKey.ArrowUp, NativeDocumentInputKey.ArrowDown -> {
                val up = key == NativeDocumentInputKey.ArrowUp
                val textHead = head as? DocumentPoint.Text
                val host = textHead?.let { controller.host(it.blockId) }
                val layout = textHead?.let { geometry.layout(it.blockId) }
                var target: DocumentPoint? = null
                if (textHead != null && host != null && layout != null) {
                    val offset = textHead.offset.coerceIn(0, host.text.length)
                    val line = layout.getLineForOffset(offset)
                    val targetLine = line + if (up) -1 else 1
                    if (targetLine in 0 until layout.lineCount) {
                        val x = layout.getCursorRect(offset).left
                        val y = (layout.getLineTop(targetLine) + layout.getLineBottom(targetLine)) / 2f
                        val targetOffset = safeTextOffset(host.text, layout.getOffsetForPosition(Offset(x, y)))
                        target = DocumentPoint.Text(textHead.blockId, targetOffset)
                    }
                }
                if (target == null) {
                    // At a visual block edge, use the canonical index so atoms,
                    // table edges, and nested hosts participate in navigation.
                    target = if (up) index.previous(head) else index.next(head)
                    if (target is DocumentPoint.Text && textHead != null && target.blockId == textHead.blockId) {
                        target = null
                    }
                }
                val destination = target
                if (destination != null) {
                    setDocumentSelection(if (modifiers.shift) anchor else destination, destination)
                    (destination as? DocumentPoint.Text)?.let { requestFocus(it.blockId, it.offset) }
                }
            }
            NativeDocumentInputKey.Tab -> {
                val caret = head as? DocumentPoint.Text
                if (caret != null) {
                    val cell = tableCellForHost(document.root, caret.blockId)
                    if (cell != null) {
                        val cells = tableCells(document.root, cell.tableId)
                        val currentIndex = cells.indexOfFirst { it.row == cell.row && it.column == cell.column }
                        val nextIndex = currentIndex + if (modifiers.shift) -1 else 1
                        val nextCell = cells.getOrNull(nextIndex)
                        val targetId = nextCell?.hosts?.let { if (modifiers.shift) it.lastOrNull() else it.firstOrNull() }
                        if (targetId != null) focusBlock(targetId, if (modifiers.shift) controller.host(targetId)?.text?.length ?: 0 else 0)
                        else if (!modifiers.shift && currentIndex == cells.lastIndex) {
                            val result = insertTableColumn(cell.tableId)
                            if (result is DispatchResult.Applied) {
                                tableCells(document.root, cell.tableId).lastOrNull()?.hosts?.firstOrNull()?.let { focusBlock(it) }
                            }
                        }
                    } else {
                        dispatch(if (modifiers.shift) EditorCommand.OutdentBlock(caret.blockId) else EditorCommand.IndentBlock(caret.blockId))
                    }
                }
            }
        }
    }

    private fun safeTextOffset(text: String, requested: Int): Int {
        val offset = requested.coerceIn(0, text.length)
        return if (offset > 0 && offset < text.length &&
            text[offset - 1].isHighSurrogate() && text[offset].isLowSurrogate()
        ) offset - 1 else offset
    }

    internal fun handleDocumentAction(action: NativeDocumentInputAction) {
        when (action) {
            NativeDocumentInputAction.Copy -> clipboardAdapter?.let { copySelection()?.also(it::write) }
            NativeDocumentInputAction.Cut -> clipboardAdapter?.let { adapter -> copySelection()?.let { adapter.write(it); deleteSelection() } }
            NativeDocumentInputAction.Paste -> clipboardAdapter?.read()?.let(::paste)
            NativeDocumentInputAction.SelectAll -> selectAllDocument()
            NativeDocumentInputAction.Undo -> undo()
            NativeDocumentInputAction.Redo -> redo()
        }
    }

    internal fun setDocumentSelection(anchor: DocumentPoint, head: DocumentPoint): DispatchResult {
        (head as? DocumentPoint.Text)?.let { documentInputController.setActiveBlock(it.blockId) }
        return documentInputController.dispatch(EditorCommand.SetSelection(EditorSelection.Range(anchor, head)))
    }

    private fun selectAllDocument(): DispatchResult {
        val index = DocumentTextIndex(document)
        val start = index.pointAt(0) ?: return dispatch(EditorCommand.SetSelection(EditorSelection.All))
        val end = index.pointAt(index.length) ?: return dispatch(EditorCommand.SetSelection(EditorSelection.All))
        val result = dispatch(EditorCommand.SetSelection(EditorSelection.Range(start, end)))
        (end as? DocumentPoint.Text)?.let { requestFocus(it.blockId, it.offset) }
        return result
    }

    private fun encodeInternalFragment(fragment: MethodeEditorFragment): String? = clipboardCodec?.encode(
        RichTextDocument(
            id = dev.methode.editor.core.DocumentId("${document.id.value}-clipboard"),
            schema = document.schema,
            root = DocumentNode(fragment.blocks),
        ),
        session.compiledSchema,
    )

    internal fun decodeInternalFragment(json: String): MethodeEditorFragment? = runCatching {
        MethodeEditorFragment(clipboardCodec?.decode(json, session.compiledSchema)?.blocks ?: return null)
    }.getOrNull()

    internal fun handleDocumentShortcut(event: androidx.compose.ui.input.key.KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        val shortcut = event.isCtrlPressed || event.isMetaPressed
        if (shortcut) {
            when (event.key) {
                Key.Z -> { if (event.isShiftPressed) redo() else undo(); return true }
                Key.Y -> { redo(); return true }
                Key.B -> { toggleMark(Bold); return true }
                Key.I -> { toggleMark(Italic); return true }
                Key.C -> clipboardAdapter?.let { copySelection()?.also(it::write); return true }
                Key.X -> clipboardAdapter?.let { adapter -> copySelection()?.let { adapter.write(it); deleteSelection() }; return true }
                Key.V -> clipboardAdapter?.read()?.let { paste(it); return true }
                Key.A -> { selectAllDocument(); return true }
                else -> Unit
            }
        }
        if (event.key == Key.Tab) {
            val selected = selection as? EditorSelection.Text ?: return false
            val id = selected.head.parentId
            tableCellForHost(document.root, id)?.let { current ->
                val cells = tableCells(document.root, current.tableId)
                val index = cells.indexOfFirst { it.row == current.row && it.column == current.column }
                val next = cells.getOrNull(index + if (event.isShiftPressed) -1 else 1)
                val nextId = next?.hosts?.let { if (event.isShiftPressed) it.lastOrNull() else it.firstOrNull() }
                if (nextId != null) focusBlock(nextId, if (event.isShiftPressed) controller.host(nextId)?.text?.length ?: 0 else 0)
                else if (!event.isShiftPressed && index == cells.lastIndex) insertTableColumn(current.tableId)
                return true
            }
            dispatch(if (event.isShiftPressed) EditorCommand.OutdentBlock(id) else EditorCommand.IndentBlock(id))
            return true
        }
        return false
    }

    internal fun handleEnter(id: NodeId, selectionOverride: TextRange? = null): Boolean {
        val field = textStates[id]
        var selection = selectionOverride ?: field?.selection ?: localSelection(controller, snapshot, id) ?: TextRange(0)
        if (!selection.collapsed) {
            val deleted = dispatch(EditorCommand.DeleteText(TextPosition(id, selection.min), TextPosition(id, selection.max)))
            if (deleted !is DispatchResult.Applied) return true
            selection = localSelection(controller, snapshot, id) ?: TextRange(selection.min)
        }
        val start = selection.min
        val command = enterCommand(id, start) ?: return true
        var result = dispatch(command)
        if (result is DispatchResult.Rejected && command is EditorCommand.ApplyBlockInputRule) {
            result = dispatch(enterCommand(id, start, allowFence = false) ?: return true)
        }
        if (result is DispatchResult.Applied) {
            result.change.snapshot.selection.textHead()?.let { requestFocus(it.parentId, it.offset) }
        }
        return true
    }

    private fun handleDocumentEnter(range: EditorSelection.Range): Boolean {
        val tableId = (range.anchor as? DocumentPoint.Text)?.let { tableCellForHost(document.root, it.blockId)?.tableId }
        val index = DocumentTextIndex(document, tableId)
        val anchor = index.globalOffset(range.anchor) ?: return false
        val head = index.globalOffset(range.head) ?: return false
        val start = index.pointAt(minOf(anchor, head)) as? DocumentPoint.Text ?: return false
        val command = enterCommand(start.blockId, start.offset) ?: return false
        var result = dispatch(EditorCommand.Atomic(listOf(
            EditorCommand.DeleteDocumentRange(range.anchor, range.head),
            command,
        )))
        if (result is DispatchResult.Rejected && command is EditorCommand.ApplyBlockInputRule) {
            val fallback = enterCommand(start.blockId, start.offset, allowFence = false) ?: return false
            result = dispatch(EditorCommand.Atomic(listOf(EditorCommand.DeleteDocumentRange(range.anchor, range.head), fallback)))
        }
        if (result is DispatchResult.Applied) {
            result.change.snapshot.selection.textHead()?.let { requestFocus(it.parentId, it.offset) }
        }
        return true
    }

    private fun enterCommand(id: NodeId, start: Int, allowFence: Boolean = true): EditorCommand? {
        val node = findNode(document.root, id)
        val itemId = controller.listItemIdForHost(id)
        val text = controller.host(id)?.text.orEmpty()
        if (allowFence && controller.syntaxMode == EditorSyntaxMode.MARKDOWN && node is ParagraphNode && start == text.length) {
            val fence = Regex("^```([^`\\s]*)$").matchEntire(text)
            if (fence != null) return EditorCommand.ApplyBlockInputRule(
                id, text, EditorCommand.SetBlockType(id, BuiltInTypes.codeBlock, language = fence.groupValues[1].ifEmpty { null }),
            )
        }
        return when {
            node is CodeBlockNode -> EditorCommand.InsertText("\n", TextPosition(id, start))
            itemId != null -> if (text.isEmpty()) {
                EditorCommand.LiftListItem(itemId)
            } else {
                val suffix = snapshot.revision + 1
                EditorCommand.SplitListItem(
                    itemId = itemId,
                    blockId = id,
                    offset = start,
                    newItemId = NodeId("${itemId.value}-split-$suffix"),
                    newBlockId = NodeId("${id.value}-split-$suffix"),
                )
            }
            controller.singleHost -> EditorCommand.InsertText("\n", TextPosition(id, start))
            node is HeadingNode -> EditorCommand.SplitBlock(
                blockId = id,
                offset = start,
                newBlockId = NodeId("${id.value}-split-${snapshot.revision + 1}"),
                newBlockType = dev.methode.editor.core.BuiltInTypes.paragraph,
            )
            node is ExtensionTextNode -> EditorCommand.SplitBlock(
                blockId = id,
                offset = start,
                newBlockId = NodeId("${id.value}-split-${snapshot.revision + 1}"),
            )
            node is ParagraphNode -> {
                val newBlockId = NodeId("${id.value}-split-${snapshot.revision + 1}")
                EditorCommand.SplitBlock(id, start, newBlockId)
            }
            node is TodoNode -> EditorCommand.SplitBlock(
                blockId = id,
                offset = start,
                newBlockId = NodeId("${id.value}-split-${snapshot.revision + 1}"),
                newBlockType = if (text.isEmpty()) {
                    dev.methode.editor.core.BuiltInTypes.paragraph
                } else {
                    dev.methode.editor.core.BuiltInTypes.todo
                },
            )
            node is ToggleNode -> EditorCommand.SplitBlock(
                blockId = id,
                offset = start,
                newBlockId = NodeId("${id.value}-split-${snapshot.revision + 1}"),
                newBlockType = if (text.isEmpty() && node.children.isEmpty()) {
                    dev.methode.editor.core.BuiltInTypes.paragraph
                } else {
                    dev.methode.editor.core.BuiltInTypes.toggle
                },
            )
            else -> null
        }
    }

    /** Closes this adapter subscription. An explicitly supplied session remains usable. */
    public fun dispose() {
        if (disposed) return
        disposed = true
        blockInputJobs.values.forEach(Job::cancel)
        blockInputJobs.clear()
        subscription?.close()
        subscription = null
        documentInputSubscription?.close()
        documentInputSubscription = null
        documentInputController.dispose()
        controller.dispose()
        holders.clear()
        textStates.clear()
        topLevelIndexes = emptyMap()
        ownerByNodeId = emptyMap()
        textHostIds = emptySet()
        semanticTextDocument = null
        semanticTextValue = ""
    }

    private fun applySnapshot(next: EditorSnapshot, change: dev.methode.editor.core.EditorChange? = null) {
        if (disposed) return
        val previousSelection = snapshotState.selection
        if (semanticTextDocument !== next.document) {
            semanticTextDocument = null
            semanticTextValue = ""
        }
        snapshotState = next
        canUndoState = session.canUndo
        canRedoState = session.canRedo
        val localChange = change?.takeIf {
            (it.transaction.command is EditorCommand.InsertText ||
                it.transaction.command is EditorCommand.ReplaceText ||
                it.transaction.command is EditorCommand.DeleteText) &&
                it.changedNodeIds.isNotEmpty() &&
                it.changedNodeIds.all(ownerByNodeId::containsKey) &&
                topLevelIndexes.isNotEmpty() &&
                next.selection.isCollapsedTextCaret()
        }
        val localTextEdit = localChange != null

        val affectedBlockIds: Set<NodeId>
        if (localChange != null) {
            affectedBlockIds = localChange.changedNodeIds.mapNotNullTo(linkedSetOf()) { ownerByNodeId[it] }
        } else {
            val blocks = next.document.blocks
            val ids = blocks.map { it.id }
            if (blockIdsState != ids) blockIdsState = ids
            cachedVisualSelection = null
            topLevelIndexes = next.document.root.content.mapIndexedNotNull { index, node ->
                (node as? BlockNode)?.let { it.id to index }
            }.toMap()
            ownerByNodeId = indexBlockOwners(blocks)
            textHostIds = next.document.textHosts().mapTo(hashSetOf()) { it.id }
            val activeIds = ids.toSet()
            holders.keys.toList().filterNot(activeIds::contains).forEach(holders::remove)
            geometry.retain(textHostIds)
            textStates.keys.toList().filterNot(textHostIds::contains).forEach(textStates::remove)
            affectedBlockIds = activeIds
        }

        val changedHostIds = localChange?.changedNodeIds?.intersect(textHostIds) ?: textHostIds
        changedHostIds.forEach { id ->
            textStates[id]?.let { textState ->
                val host = controller.host(id) ?: return@forEach
                // A collapsed local caret needs no document index projection.
                val selection = next.selection.textHead()?.takeIf { it.parentId == id && next.selection.isCollapsedTextCaret() }
                    ?.let { TextRange(it.offset, it.offset) }
                    ?: localSelection(controller, next, id)
                // Critical IME invariant: canonical snapshots never replace an active composition buffer.
                textState.reconcile(host.text, selection)
            }
        }

        if (cachedVisualSelection != next.selection) {
            cachedVisualSelection = next.selection
            cachedSelectionVisuals = if (next.selection.isCollapsedTextCaret()) {
                emptyMap()
            } else {
                selectionVisuals(next)
            }
        }
        val visuals = cachedSelectionVisuals
        val composition = currentComposition()
        affectedBlockIds.forEach { blockId ->
            val rootIndex = topLevelIndexes[blockId] ?: return@forEach
            val block = next.document.root.content.getOrNull(rootIndex) as? BlockNode ?: return@forEach
            val holder = holders.getOrPut(block.id) {
                MethodeEditorBlockState(
                    block,
                    visuals[block.id] ?: MethodeEditorSelection(),
                    textStateProvider = { textBlockState(block.id) },
                    geometry = geometry,
                )
            }
            holder.updateBlock(block)
            holder.updateSelection(visuals[block.id] ?: MethodeEditorSelection())
            holder.updateDocumentInput(next.selection, composition.forBlock(block))
        }
        if (localTextEdit && previousSelection != next.selection) {
            holders.values.forEach { holder ->
                if (holder.id !in affectedBlockIds) {
                    holder.updateDocumentInput(next.selection, composition.forBlock(holder.block))
                }
            }
        }
    }

    internal fun compositionFor(block: BlockNode): MethodeEditorComposition? = currentComposition().forBlock(block)

    private fun currentComposition(): MethodeEditorComposition? {
        val projection = compositionProjection() ?: return null
        return MethodeEditorComposition(
            blockId = projection.blockId,
            text = projection.text,
            range = projection.range,
            target = documentInputController.compositionTarget,
        )
    }

    private fun MethodeEditorComposition?.forBlock(block: BlockNode): MethodeEditorComposition? =
        this?.takeIf { containsNode(block, it.blockId) }

    private fun updateDocumentProjections() {
        val currentSelection = snapshot.selection
        val composition = currentComposition()
        // `holders` is reconciled from this snapshot before controller input
        // notifications. Reuse each holder's current block rather than looking
        // it up in the complete block list once per holder.
        holders.values.forEach { holder ->
            holder.updateDocumentInput(currentSelection, composition.forBlock(holder.block))
        }
    }
}

internal fun TextRange.toEditorTextRange(): EditorTextRange =
    EditorTextRange(min, max, backward = reversed)

private fun localSelection(controller: EditorTextController, snapshot: EditorSnapshot, id: NodeId): TextRange? {
    val documentRange = snapshot.selection as? EditorSelection.Range
    if (documentRange != null) {
        val tableId = tableCellForHost(snapshot.document.root, id)?.tableId
        val index = DocumentTextIndex(snapshot.document, tableId)
        val base = index.globalOffset(DocumentPoint.Text(id, 0)) ?: return null
        val length = controller.host(id)?.text?.length ?: return null
        val anchor = index.globalOffset(documentRange.anchor) ?: return null
        val head = index.globalOffset(documentRange.head) ?: return null
        val from = (minOf(anchor, head) - base).coerceIn(0L, length.toLong()).toInt()
        val to = (maxOf(anchor, head) - base).coerceIn(0L, length.toLong()).toInt()
        if (maxOf(anchor, head) < base || minOf(anchor, head) > base + length) return null
        return TextRange(from, to)
    }
    val selection = snapshot.selection as? EditorSelection.Text ?: return null
    val range = snapshot.document.resolveTextSelection(selection) ?: return null
    val hosts = controller.hosts
    val index = hosts.indexOfFirst { it.id == id }
    val startIndex = hosts.indexOfFirst { it.id == range.start.parentId }
    val endIndex = hosts.indexOfFirst { it.id == range.end.parentId }
    if (index < 0 || startIndex < 0 || endIndex < 0) return null
    return when {
        startIndex == endIndex && index == startIndex -> TextRange(selection.anchor.offset, selection.head.offset)
        startIndex != endIndex && index in startIndex..endIndex -> TextRange(
            if (index == startIndex) range.start.offset else 0,
            if (index == endIndex) range.end.offset else hosts[index].text.length,
        )
        else -> null
    }
}

private fun MethodeEditorState.selectionAsDocumentRange(selection: EditorSelection): EditorSelection.Range? = when (selection) {
    is EditorSelection.Node -> (findNode(document.root, selection.nodeId) as? BlockNode)?.let(::rangeForBlock)
    is EditorSelection.Blocks -> {
        val first = selection.blockIds.firstOrNull()?.let { findNode(document.root, it) as? BlockNode }
        val last = selection.blockIds.lastOrNull()?.let { findNode(document.root, it) as? BlockNode }
        val firstRange = first?.let(::rangeForBlock)
        val lastRange = last?.let(::rangeForBlock)
        if (firstRange != null && lastRange != null) EditorSelection.Range(firstRange.anchor, lastRange.head) else null
    }
    EditorSelection.All -> {
        val index = DocumentTextIndex(document)
        val start = index.pointAt(0)
        val end = index.pointAt(index.length)
        if (start != null && end != null) EditorSelection.Range(start, end) else null
    }
    else -> null
}

private fun MethodeEditorState.semanticDocumentRange(): EditorSelection.Range? {
    val raw = when (val selected = selection) {
        is EditorSelection.Range -> selected
        is EditorSelection.Text -> EditorSelection.Range(
            DocumentPoint.Text(selected.anchor.parentId, selected.anchor.offset),
            DocumentPoint.Text(selected.head.parentId, selected.head.offset),
        )
        else -> selectionAsDocumentRange(selected)
    } ?: return null
    val normalized = normalizeDocumentSelection(document, raw) ?: raw
    fun toOuter(point: DocumentPoint): DocumentPoint? {
        if (point !is DocumentPoint.Text) return point
        val tableId = tableCellForHost(document.root, point.blockId)?.tableId ?: return point
        val inner = DocumentTextIndex(document, tableId)
        val offset = inner.globalOffset(point) ?: return null
        return DocumentPoint.NodeBoundary(
            tableId,
            if (offset * 2 <= inner.length) DocumentPoint.Edge.BEFORE else DocumentPoint.Edge.AFTER,
        )
    }
    val anchor = toOuter(normalized.anchor) ?: return null
    val head = toOuter(normalized.head) ?: return null
    return EditorSelection.Range(anchor, head)
}

private fun MethodeEditorState.rangeForBlock(block: BlockNode): EditorSelection.Range? = when (block) {
    is TableNode, is DividerNode -> EditorSelection.Range(
        DocumentPoint.NodeBoundary(block.id, DocumentPoint.Edge.BEFORE),
        DocumentPoint.NodeBoundary(block.id, DocumentPoint.Edge.AFTER),
    )
    else -> {
        val hosts = textHostIds(block)
        val first = hosts.firstOrNull()?.let { id -> DocumentPoint.Text(id, 0) }
        val last = hosts.lastOrNull()?.let { id ->
            DocumentPoint.Text(id, document.textHosts().firstOrNull { it.id == id }?.length ?: 0)
        }
        if (first != null && last != null) EditorSelection.Range(first, last) else null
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

private fun textChangeReplacement(old: String, next: String): String {
    var prefix = 0
    while (prefix < old.length && prefix < next.length && old[prefix] == next[prefix]) prefix++
    var oldEnd = old.length
    var nextEnd = next.length
    while (oldEnd > prefix && nextEnd > prefix && old[oldEnd - 1] == next[nextEnd - 1]) {
        oldEnd--
        nextEnd--
    }
    return next.substring(prefix, nextEnd)
}

private fun Int.mapAfterRemoved(removedOffset: Int): Int = when {
    this <= removedOffset -> this
    else -> this - 1
}

/** Pending request to focus a block at a UTF-16 offset. */
@Immutable
public data class FocusRequest(
    /** Stable ID of the associated block. */
    public val id: NodeId,
    /** Requested caret offset in UTF-16 code units. */
    public val offset: Int,
    /** Generation used to distinguish repeated focus requests. */
    public val generation: Long,
)

/**
 * Creates a composition-scoped adapter around an existing session. The caller owns
 * the session and its persistence; replacing the session creates a new adapter.
 */
@Composable
public fun rememberMethodeEditorState(
    session: EditorSession,
    clipboardCodec: ClipboardCodec? = CanonicalJsonFormat,
    markdownAutoformatEnabled: Boolean = true,
): MethodeEditorState {
    val recognitionScope = rememberCoroutineScope()
    val state = remember(session, clipboardCodec, markdownAutoformatEnabled) { MethodeEditorState(session, clipboardCodec, markdownAutoformatEnabled) }
    state.attachRecognitionScope(recognitionScope)
    DisposableEffect(state) {
        onDispose(state::dispose)
    }
    return state
}

@Composable
private fun rememberMethodeEditorState(
    session: EditorSession,
    sequentialBlocksOnly: Boolean = false,
    clipboardCodec: ClipboardCodec? = CanonicalJsonFormat,
    markdownAutoformatEnabled: Boolean = true,
): MethodeEditorState {
    val recognitionScope = rememberCoroutineScope()
    val state = remember(session, sequentialBlocksOnly, clipboardCodec, markdownAutoformatEnabled) {
        MethodeEditorState(
            session,
            singleHost = false,
            sequentialBlocksOnly = sequentialBlocksOnly,
            clipboardCodec = clipboardCodec,
            markdownAutoformatEnabled = markdownAutoformatEnabled,
        )
    }
    state.attachRecognitionScope(recognitionScope)
    DisposableEffect(state) {
        onDispose(state::dispose)
    }
    return state
}

/**
 * Creates a composition-scoped session. [initialDocument] and [selection] are read
 * only when the session is created; changing them during recomposition does not
 * replace edited content. Changing [capabilities] or [clipboardCodec] creates a
 * new session. Wrap the call in `key(documentVersion)` to explicitly replace it.
 * State is not automatically saveable; see the README for restoration semantics.
 */
@Composable
public fun rememberMethodeEditorState(
    initialDocument: RichTextDocument,
    capabilities: EditorCapabilities = EditorCapabilities(editable = true),
    selection: EditorSelection = EditorSelection.All,
    clipboardCodec: ClipboardCodec? = CanonicalJsonFormat,
    markdownAutoformatEnabled: Boolean = true,
): MethodeEditorState {
    val recognitionScope = rememberCoroutineScope()
    val state = remember(capabilities, clipboardCodec, markdownAutoformatEnabled) {
        MethodeEditorState(
            EditorSession.create(
                document = initialDocument,
                selection = selection,
                capabilities = capabilities,
            ),
            clipboardCodec,
            markdownAutoformatEnabled,
        )
    }
    state.attachRecognitionScope(recognitionScope)
    DisposableEffect(state) {
        onDispose(state::dispose)
    }
    return state
}

/**
 * Creates the one-host surface used by compact rich-text inputs. [initialContent]
 * is used only when the session is created. Use a Compose `key` to replace it.
 * This state is not automatically restored after the composition is destroyed.
 */
@Composable
public fun rememberMethodeBasicTextFieldState(
    initialContent: List<RichTextNode> = emptyList(),
    chips: List<ChipDefinition> = emptyList(),
    clipboardCodec: ClipboardCodec? = CanonicalJsonFormat,
    markdownAutoformatEnabled: Boolean = true,
): MethodeBasicTextFieldState {
    val document = remember {
        RichTextDocument(
            id = dev.methode.editor.core.DocumentId("basic-text-field"),
            root = DocumentNode(listOf(ParagraphNode(basicTextHostId, initialContent))),
        )
    }
    val session = remember(document) {
        EditorSession.create(
            document,
            selection = EditorSelection.Text(TextPosition(basicTextHostId, 0), TextPosition(basicTextHostId, 0)),
        )
    }
    val state = remember(session, chips, clipboardCodec, markdownAutoformatEnabled) {
        MethodeBasicTextFieldState(EditorTextController(session, singleHost = true, markdownAutoformatEnabled = markdownAutoformatEnabled), chips, clipboardCodec)
    }
    DisposableEffect(state) {
        onDispose(state::dispose)
    }
    return state
}

/**
 * Creates a composition-scoped document surface. [initialDocument] and [selection]
 * are initial values, not controlled inputs. Changing [schema] creates a new
 * session; changing [clipboardCodec] creates a new adapter for that session.
 * Use a Compose `key` to explicitly replace the session. This state is not
 * automatically restored after the composition is destroyed.
 */
@Composable
public fun rememberMethodeTextFieldState(
    initialDocument: RichTextDocument,
    selection: EditorSelection = EditorSelection.All,
    schema: CompiledSchema = dev.methode.editor.core.RichTextSchemas.compiled,
    clipboardCodec: ClipboardCodec? = CanonicalJsonFormat,
    markdownAutoformatEnabled: Boolean = true,
): MethodeTextFieldState {
    val session = remember(schema) {
        val initialRange = if (selection != EditorSelection.All) selection else {
            DocumentTextIndex(initialDocument).firstTextPoint()?.let { point ->
                EditorSelection.Range(point, point)
            } ?: selection
        }
        EditorSession.create(initialDocument, schema = schema, selection = initialRange)
    }
    val editor = rememberMethodeEditorState(
        session = session,
        sequentialBlocksOnly = false,
        clipboardCodec = clipboardCodec,
        markdownAutoformatEnabled = markdownAutoformatEnabled,
    )
    return remember(editor) { MethodeTextFieldState(editor) }
}

/**
 * Compact one-host editor. It deliberately has no document-level block navigation.
 * [chipRenderer] maps each inline chip to the annotated text shown by this single-line/multiline
 * text host. Use [MethodeEditorChip] when rendering composable chips in a custom surface.
 */
@Composable
public fun MethodeBasicTextField(
    state: MethodeBasicTextFieldState,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    textStyle: TextStyle = TextStyle.Default,
    placeholder: (@Composable () -> Unit)? = null,
    decorationBox: (@Composable (@Composable () -> Unit) -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    selectionColor: Color = MethodeEditorDefaults.selectionColor,
    placeholderColor: Color = MethodeEditorDefaults.placeholderColor,
    chipStyle: MethodeEditorChipStyle = LocalMethodeEditorChipStyle.current,
    chipRenderer: (ChipNode) -> AnnotatedString = { chip ->
        buildAnnotatedString {
            pushStyle(SpanStyle(
                color = chipStyle.contentColor,
                background = chipStyle.backgroundColor,
                fontWeight = chipStyle.fontWeight,
            ))
            append(chip.label)
            pop()
        }
    },
) {
    val platformClipboard = rememberBasicClipboardAdapter()
    SideEffect { state.setPlatformClipboardAdapter(platformClipboard) }
    var basicFocused by remember(state) { mutableStateOf(false) }
    BasicClipboardEvents(state.shared, basicFocused)
    val paragraph = findNode(state.content.root, basicTextHostId) as? ParagraphNode
    val content = paragraph?.content.orEmpty()
    var compositionValue by remember(state) { mutableStateOf<TextFieldValue?>(null) }
    var compositionRevision by remember(state) { mutableStateOf<Long?>(null) }
    val selection = (state.selection as? EditorSelection.Text)?.takeIf {
        it.anchor.parentId == basicTextHostId && it.head.parentId == basicTextHostId
    }
    val canonicalValue = TextFieldValue(
        annotatedString = editableMarkedText(content),
        selection = selection?.let { TextRange(it.anchor.offset, it.head.offset) } ?: TextRange(0),
    )
    val value = compositionValue
        ?.takeIf { compositionRevision == state.session.snapshot.revision }
        ?: canonicalValue
    val showDefaultPlaceholder = placeholderText(basicTextHostId, value.text, state.selection, "Paragraph") != null

    CompositionLocalProvider(
        LocalTextSelectionColors provides TextSelectionColors(
            handleColor = selectionColor,
            backgroundColor = selectionColor,
        ),
    ) {
        BasicTextField(
            value = value,
            enabled = enabled && state.editable,
            textStyle = textStyle,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            singleLine = singleLine,
            maxLines = maxLines,
            minLines = minLines,
            visualTransformation = chipVisualTransformation(content, chipRenderer),
            onValueChange = { next ->
                compositionValue = next.takeIf { it.composition != null }
                compositionRevision = compositionValue?.let { state.session.snapshot.revision }
                if (state.onValueChange(next)) {
                    compositionValue = null
                    compositionRevision = null
                }
            },
            modifier = modifier
                .fillMaxWidth()
                .basicClipboardMenu(state.shared)
                .onFocusChanged { basicFocused = it.isFocused }
                .onPreviewKeyEvent(state::handleKey)
                .semantics { contentDescription = inlineAccessibilityDescription("Paragraph", content) },
            decorationBox = decorationBox ?: { innerTextField ->
                Box {
                    if (placeholder != null) placeholder()
                    else if (showDefaultPlaceholder) {
                        BasicText(text = "Paragraph", style = textStyle.copy(color = placeholderColor))
                    }
                    innerTextField()
                }
            },
        )
    }
}

/** Full document editor with cross-block selection and block renderers. */
@Composable
public fun MethodeTextField(
    state: MethodeTextFieldState,
    modifier: Modifier = Modifier,
    extensions: MethodeEditorExtensionSet = MethodeEditorExtensionSet.defaults(),
    quoteBackgroundColor: Color = Color.Transparent,
    blockMenu: MethodeEditorBlockMenu? = null,
    onBlockMove: (DispatchResult) -> Unit = {},
    contextMenu: (@Composable (MethodeEditorContextMenuScope) -> Unit)? = null,
) {
    MethodeEditor(
        state = state.editor,
        modifier = modifier,
        renderers = MethodeEditorRendererSlots(byType = extensions.renderers),
        quoteBackgroundColor = quoteBackgroundColor,
        blockMenu = blockMenu,
        onBlockMove = onBlockMove,
        contextMenu = contextMenu,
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
    blockMenu: MethodeEditorBlockMenu? = null,
    onBlockMove: (DispatchResult) -> Unit = {},
    contextMenu: (@Composable (MethodeEditorContextMenuScope) -> Unit)? = null,
) {
    var hoveredBlockId by remember { mutableStateOf<NodeId?>(null) }
    var menuBlockId by remember { mutableStateOf<NodeId?>(null) }
    var menuAnchor by remember { mutableStateOf<IntRect?>(null) }
    var draggingBlockId by remember { mutableStateOf<NodeId?>(null) }
    var dragY by remember { mutableStateOf(0f) }
    var dragTarget by remember { mutableStateOf<DropTarget?>(null) }
    val blockBounds = remember { mutableStateMapOf<NodeId, Rect>() }
    val listState = rememberLazyListState()
    val pointerAutoscrollScope = rememberCoroutineScope()
    val autoscrollEdgePx = with(androidx.compose.ui.platform.LocalDensity.current) { 32.dp.toPx() }
    var rootCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    val focusRequest = state.focusRequest
    val geometryRevision = state.geometry.revision
    val documentInput = editable && !state.controller.singleHost
    val inputCommands = remember(state) { NativeDocumentInputCommands() }
    var editMenuRect by remember(state) { mutableStateOf<Rect?>(null) }
    fun showEditMenu(at: Rect? = null) {
        if (!documentInput) return
        val range = state.semanticDocumentRange()
        val endpoints = listOfNotNull(range?.anchor as? DocumentPoint.Text, range?.head as? DocumentPoint.Text)
            .mapNotNull { state.geometry.caretRectInWindow(TextPosition(it.blockId, it.offset)) }
        val viewport = rootCoordinates?.takeIf { it.isAttached }?.boundsInWindow()
        val bounds = endpoints.reduceOrNull { a, b -> Rect(minOf(a.left, b.left), minOf(a.top, b.top), maxOf(a.right, b.right), maxOf(a.bottom, b.bottom)) }
        editMenuRect = at ?: bounds?.let { if (viewport != null) it.intersect(viewport) else it }
            ?: viewport?.let { Rect(it.left, it.top, it.left + 1, it.top + 1) }
    }
    SideEffect { inputCommands.showContextMenu = { showEditMenu() } }
    val displayDocument = state.documentInputController.compositionPreviewDocument ?: state.document

    val inputVersion = state.documentInputVersion
    val compositionCaret = state.compositionProjection()?.let { projection ->
        projection.caretOffset?.let { TextPosition(projection.blockId, it) }
    }
    val visibleCaretTarget = if (documentInput && state.selection.isCollapsedTextCaret()) {
        compositionCaret ?: state.selection.textHead()
    } else null
    // A keyboard or window resize can unmount the focused block after its
    // explicit focus request was consumed. Keep a collapsed input caret visible
    // on input/viewport changes, without snapping back during manual scrolling.
    LaunchedEffect(visibleCaretTarget, state.documentFocused, viewportSize, inputVersion, focusRequest) {
        val target = visibleCaretTarget ?: return@LaunchedEffect
        if (focusRequest != null || !state.documentFocused || viewportSize.height == 0) return@LaunchedEffect
        val ownerIndex = displayDocument.blocks.indexOfFirst { containsNode(it, target.parentId) }
        if (ownerIndex < 0) return@LaunchedEffect
        val ownerId = displayDocument.blocks[ownerIndex].id
        if (listState.layoutInfo.visibleItemsInfo.none { it.key == ownerId.value }) {
            listState.scrollToItem(ownerIndex)
        }
        yield()
        val caret = state.geometry.caretRectInWindow(target) ?: return@LaunchedEffect
        val viewport = rootCoordinates?.takeIf { it.isAttached }?.boundsInWindow() ?: return@LaunchedEffect
        val overflow = when {
            caret.bottom > viewport.bottom -> caret.bottom - viewport.bottom + 8f
            caret.top < viewport.top -> caret.top - viewport.top - 8f
            else -> 0f
        }
        if (overflow != 0f) listState.scrollBy(overflow)
    }

    LaunchedEffect(focusRequest, state.blockIds, geometryRevision) {
        val targetId = focusRequest?.id ?: return@LaunchedEffect
        val ownerIndex = state.document.blocks.indexOfFirst { containsNode(it, targetId) }
        val ownerId = state.document.blocks.getOrNull(ownerIndex)?.id
        val alreadyVisible = listState.layoutInfo.visibleItemsInfo.any { it.key == ownerId?.value }
        if (ownerIndex >= 0 && !alreadyVisible) listState.animateScrollToItem(ownerIndex)
        if (documentInput && ownerIndex >= 0) {
            yield()
            val caret = state.geometry.caretRectInWindow(TextPosition(targetId, focusRequest.offset))
            val viewport = rootCoordinates?.takeIf { it.isAttached }?.boundsInWindow()
            if (caret != null && viewport != null) {
                val overflow = when {
                    caret.bottom > viewport.bottom -> caret.bottom - viewport.bottom + 8f
                    caret.top < viewport.top -> caret.top - viewport.top - 8f
                    else -> 0f
                }
                if (overflow != 0f) listState.scrollBy(overflow)
            }
            state.consumeFocusRequest(focusRequest)
        }
    }

    Box(modifier = modifier) {
    LazyColumn(
        modifier = Modifier.fillMaxSize()
            .onGloballyPositioned {
                rootCoordinates = it
                viewportSize = it.size
            }
            .onPreviewKeyEvent { event ->
                if (documentInput && event.type == KeyEventType.KeyDown &&
                    (event.key == Key.Menu || event.key == Key.F10 && event.isShiftPressed)) {
                    showEditMenu()
                    return@onPreviewKeyEvent true
                }
                val nativeClipboardShortcut = documentInput && (event.isCtrlPressed || event.isMetaPressed) &&
                    event.key in setOf(Key.C, Key.X, Key.V)
                documentInput && !nativeClipboardShortcut && state.handleDocumentShortcut(event)
            }
            .semantics {
                if (documentInput) {
                    val index = DocumentTextIndex(state.document)
                    editableText = AnnotatedString(state.semanticTextProjection())
                    isEditable = editable
                    val range = state.semanticDocumentRange()
                    val from = range?.let { index.globalOffset(it.anchor) }
                    val to = range?.let { index.globalOffset(it.head) }
                    textSelectionRange = if (from != null && to != null &&
                        from in 0..Int.MAX_VALUE.toLong() && to in 0..Int.MAX_VALUE.toLong()
                    ) TextRange(from.toInt(), to.toInt()) else TextRange(0)
                    val projection = state.compositionProjection()
                    val projectedBase = projection?.let { index.globalOffset(DocumentPoint.Text(it.blockId, 0)) }
                    val projectedRange = projection?.range
                    textCompositionRange = if (projectedRange != null && projectedBase != null &&
                        projectedBase + projectedRange.start in 0..Int.MAX_VALUE.toLong() &&
                        projectedBase + projectedRange.endExclusive in 0..Int.MAX_VALUE.toLong()
                    ) {
                        TextRange((projectedBase + projectedRange.start).toInt(),
                            (projectedBase + projectedRange.endExclusive).toInt())
                    } else null
                    setText { next ->
                        val first = index.pointAt(0) ?: return@setText false
                        val last = index.pointAt(index.length) ?: return@setText false
                        val result = state.dispatch(EditorCommand.ReplaceDocumentRange(next.text, first, last))
                        result is DispatchResult.Applied
                    }
                    semanticsSetSelection { start, end, _ ->
                        val first = index.pointAt(start.toLong()) ?: return@semanticsSetSelection false
                        val last = index.pointAt(end.toLong()) ?: return@semanticsSetSelection false
                        state.setDocumentSelection(first, last) is DispatchResult.Applied
                    }
                    insertTextAtCursor { inserted ->
                        val current = state.semanticDocumentRange() ?: return@insertTextAtCursor false
                        state.dispatch(EditorCommand.ReplaceDocumentRange(inserted.text, current.anchor, current.head)) is DispatchResult.Applied
                    }
                    copyText { state.copySelection()?.also { state.clipboardAdapter?.write(it) } != null }
                    cutText {
                        val copied = state.copySelection() ?: return@cutText false
                        val adapter = state.clipboardAdapter ?: return@cutText false
                        adapter.write(copied)
                        state.deleteSelection() is DispatchResult.Applied
                    }
                    pasteText {
                        val pasted = state.clipboardAdapter?.read() ?: return@pasteText false
                        state.paste(pasted) is DispatchResult.Applied
                    }
                    semanticsRequestFocus {
                        val head = state.selection.textHead() ?: return@semanticsRequestFocus false
                        state.onDocumentFocusChanged(true)
                        state.requestFocus(head.parentId, head.offset)
                        true
                    }
                }
            }
            .pointerInput(state, editable) {
                var anchor: TextPosition? = null
                var atomicAnchor: DocumentPoint? = null
                var crossBlockDrag = false
                var dragHead: TextPosition? = null
                var dragPointerType: PointerType? = null
                var touchLongPressReady = false
                var touchMovedTooFar = false
                var touchStartWindow: Offset? = null
                var longPressJob: Job? = null
                var autoScrollJob: Job? = null
                var lastPointerWindow: Offset? = null
                var dragSelectionActive = false
                fun updateDragAt(windowPoint: Offset) {
                    val fixed = atomicAnchor ?: anchor?.let { DocumentPoint.Text(it.parentId, it.offset) } ?: return
                    val exactText = state.textPositionAt(windowPoint, allowNearest = false)
                    val atomic = atomicPointAt(state.document, state.geometry, windowPoint) as? DocumentPoint.NodeBoundary
                    val cellTable = exactText?.let { tableCellForHost(state.document.root, it.parentId)?.tableId }
                    val target = exactText?.let { DocumentPoint.Text(it.parentId, it.offset) }
                        ?: atomic?.takeUnless { cellTable == it.nodeId }
                        ?: state.textPositionAt(windowPoint, allowNearest = true)?.let {
                            DocumentPoint.Text(it.parentId, it.offset)
                        } ?: return
                    state.setDocumentSelection(fixed, target)
                    dragHead = (target as? DocumentPoint.Text)?.let { TextPosition(it.blockId, it.offset) }
                }
                fun edgeScrollDelta(windowPoint: Offset, viewport: Rect): Float = when {
                    windowPoint.y < viewport.top + autoscrollEdgePx ->
                        -((viewport.top + autoscrollEdgePx - windowPoint.y) / 2f).coerceIn(4f, 28f)
                    windowPoint.y > viewport.bottom - autoscrollEdgePx ->
                        ((windowPoint.y - (viewport.bottom - autoscrollEdgePx)) / 2f).coerceIn(4f, 28f)
                    else -> 0f
                }
                fun startOrStopAutoscroll(windowPoint: Offset) {
                    lastPointerWindow = windowPoint
                    val coordinates = rootCoordinates?.takeIf { it.isAttached } ?: return
                    if (!dragSelectionActive || edgeScrollDelta(windowPoint, coordinates.boundsInWindow()) == 0f) {
                        autoScrollJob?.cancel()
                        autoScrollJob = null
                        return
                    }
                    if (autoScrollJob?.isActive == true) return
                    autoScrollJob = pointerAutoscrollScope.launch {
                        while (dragSelectionActive) {
                            val point = lastPointerWindow
                            val root = rootCoordinates?.takeIf { it.isAttached } ?: break
                            val delta = edgeScrollDelta(point, root.boundsInWindow())
                            if (delta == 0f) break
                            listState.scrollBy(delta)
                            updateDragAt(point)
                            delay(16)
                        }
                    }
                }
                try {
                  awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull() ?: continue
                        val coordinates = rootCoordinates?.takeIf { it.isAttached } ?: continue
                        val windowPoint = coordinates.localToWindow(change.position)
                        val exactPosition = state.textPositionAt(windowPoint, allowNearest = false)
                        val position = exactPosition ?: if (event.type != PointerEventType.Press) {
                            state.textPositionAt(windowPoint, allowNearest = true)
                        } else null
                        val atomicCandidate = if (documentInput) atomicPointAt(state.document, state.geometry, windowPoint) else null
                        val atomic = atomicCandidate?.takeUnless { candidate ->
                            val boundary = candidate as? DocumentPoint.NodeBoundary
                            boundary != null && exactPosition?.let { tableCellForHost(state.document.root, it.parentId)?.tableId == boundary.nodeId } == true
                        }
                        when (event.type) {
                            PointerEventType.Press -> {
                                if (documentInput && change.type == PointerType.Mouse && event.buttons.isSecondaryPressed) {
                                    position?.let { state.prepareContextMenuSelection(it) }
                                    if (position == null) (atomic as? DocumentPoint.NodeBoundary)?.let(state::selectAtomicForPointer)
                                    state.onDocumentFocusChanged(true)
                                    showEditMenu(Rect(windowPoint, windowPoint + Offset(1f, 1f)))
                                    change.consume()
                                    continue
                                }
                                if ((change.type == PointerType.Mouse && event.buttons.isPrimaryPressed) ||
                                    change.type == PointerType.Touch
                                ) {
                                    editMenuRect = null
                                    anchor = position?.takeUnless { atomic != null }
                                    atomicAnchor = atomic
                                    crossBlockDrag = false
                                    dragHead = position
                                    dragPointerType = change.type
                                    dragSelectionActive = change.type == PointerType.Mouse
                                    if (change.type == PointerType.Touch) {
                                        touchLongPressReady = false
                                        touchMovedTooFar = false
                                        touchStartWindow = windowPoint
                                        longPressJob?.cancel()
                                        longPressJob = pointerAutoscrollScope.launch {
                                            delay(500)
                                            if (!touchMovedTooFar && dragPointerType == PointerType.Touch) {
                                                touchLongPressReady = true
                                                if (documentInput && atomicAnchor != null) {
                                                    (atomicAnchor as? DocumentPoint.NodeBoundary)?.let(state::selectAtomicForPointer)
                                                    state.onDocumentFocusChanged(true)
                                                } else if (documentInput && anchor != null) {
                                                    val start = anchor!!
                                                    val word = state.geometry.layout(start.parentId)?.let { layout ->
                                                        if (layout.layoutInput.text.isEmpty()) null else
                                                            layout.getWordBoundary(start.offset.coerceAtMost(layout.layoutInput.text.length - 1))
                                                    }
                                                    val from = word?.start ?: start.offset
                                                    val to = word?.end ?: start.offset
                                                    anchor = TextPosition(start.parentId, from)
                                                    state.setDocumentSelection(DocumentPoint.Text(start.parentId, from), DocumentPoint.Text(start.parentId, to))
                                                    state.onDocumentFocusChanged(true)
                                                    state.requestFocus(anchor!!.parentId, anchor!!.offset)
                                                }
                                            }
                                        }
                                    }
                                    if (change.type == PointerType.Mouse && documentInput && atomic != null) {
                                        (atomic as? DocumentPoint.NodeBoundary)?.let(state::selectAtomicForPointer)
                                        state.onDocumentFocusChanged(true)
                                    } else if (change.type == PointerType.Mouse && documentInput && position != null) {
                                        state.setDocumentSelection(DocumentPoint.Text(position.parentId, position.offset),
                                            DocumentPoint.Text(position.parentId, position.offset))
                                        state.onDocumentFocusChanged(true)
                                        state.requestFocus(position.parentId, position.offset)
                                    }
                                }
                            }
                            PointerEventType.Move -> {
                                val start = anchor
                                val atomicStart = atomicAnchor
                                val isDragging = when (dragPointerType) {
                                    PointerType.Mouse -> event.buttons.isPrimaryPressed
                                    PointerType.Touch -> change.pressed && touchLongPressReady
                                    else -> false
                                }
                                if (dragPointerType == PointerType.Touch && !touchLongPressReady && change.pressed) {
                                    val startWindow = touchStartWindow
                                    if (startWindow != null && (windowPoint - startWindow).getDistance() > autoscrollEdgePx / 2f) {
                                        touchMovedTooFar = true
                                        longPressJob?.cancel()
                                    }
                                }
                                if (start != null && isDragging && position != null) {
                                    if (position.parentId != start.parentId) {
                                        crossBlockDrag = true
                                        state.setCrossBlockPointerSelectionActive(true)
                                    }
                                    if (documentInput) {
                                        updateDragAt(windowPoint)
                                        dragHead = position
                                        change.consume()
                                    }
                                    dragSelectionActive = documentInput
                                    startOrStopAutoscroll(windowPoint)
                                } else if (atomicStart != null && isDragging && position != null) {
                                    updateDragAt(windowPoint)
                                    dragHead = position
                                    change.consume()
                                    dragSelectionActive = documentInput
                                    startOrStopAutoscroll(windowPoint)
                                } else if (isDragging && documentInput && (anchor != null || atomicAnchor != null)) {
                                    updateDragAt(windowPoint)
                                    change.consume()
                                    dragSelectionActive = true
                                    startOrStopAutoscroll(windowPoint)
                                }
                            }
                            PointerEventType.Release -> {
                                val completedTouchTap = dragPointerType == PointerType.Touch &&
                                    !touchLongPressReady && !touchMovedTooFar && documentInput
                                if (completedTouchTap) {
                                    if (atomicAnchor != null) {
                                        (atomicAnchor as? DocumentPoint.NodeBoundary)?.let(state::selectAtomicForPointer)
                                    } else position?.let { tap ->
                                        val point = DocumentPoint.Text(tap.parentId, tap.offset)
                                        state.setDocumentSelection(point, point)
                                    }
                                }
                                val completedSelectionGesture = documentInput && (
                                    dragPointerType == PointerType.Mouse && (anchor != null || atomicAnchor != null) ||
                                        dragPointerType == PointerType.Touch && (touchLongPressReady || completedTouchTap)
                                    )
                                if (completedSelectionGesture) {
                                    val showTouchMenu = dragPointerType == PointerType.Touch && touchLongPressReady
                                    val focusTarget = dragHead
                                        ?: state.selection.textHead()?.let { TextPosition(it.parentId, it.offset) }
                                    // The platform can focus its canvas after the press callback.
                                    // Restore input after that event without deliberately blurring an
                                    // already focused native responder or restarting its IME session.
                                    pointerAutoscrollScope.launch {
                                        delay(16)
                                        state.onDocumentFocusChanged(true)
                                        val target = focusTarget ?: state.selection.textHead()?.let {
                                            TextPosition(it.parentId, it.offset)
                                        }
                                        target?.let { state.requestFocus(it.parentId, it.offset) }
                                        inputCommands.revealKeyboard()
                                        if (showTouchMenu) showEditMenu()
                                    }
                                }
                                if (crossBlockDrag) {
                                    change.consume()
                                }
                                anchor = null
                                atomicAnchor = null
                                dragHead = null
                                crossBlockDrag = false
                                dragPointerType = null
                                dragSelectionActive = false
                                touchLongPressReady = false
                                touchMovedTooFar = false
                                touchStartWindow = null
                                longPressJob?.cancel()
                                longPressJob = null
                                autoScrollJob?.cancel()
                                autoScrollJob = null
                                state.setCrossBlockPointerSelectionActive(false)
                            }
                            else -> Unit
                        }
                    }
                }
                } finally {
                    longPressJob?.cancel()
                    autoScrollJob?.cancel()
                }
            },
        state = listState,
        contentPadding = contentPadding,
        verticalArrangement = verticalArrangement,
    ) {
        items(
            items = displayDocument.blocks,
            key = { it.id.value },
        ) { displayedBlock ->
            val id = displayedBlock.id
            val blockState = state.blockState(id) ?: remember(state, id) {
                MethodeEditorBlockState(
                    initialBlock = displayedBlock,
                    initialSelection = MethodeEditorSelection(),
                    geometry = state.geometry,
                    initialDocumentSelection = state.selection,
                )
            }
            blockState.updateBlock(displayedBlock)
            blockState.updateDocumentInput(state.selection, state.compositionFor(displayedBlock))
            val block = blockState
            DisposableEffect(id) {
                onDispose {
                    blockBounds.remove(id)
                    if (hoveredBlockId == id) hoveredBlockId = null
                    if (menuBlockId == id) {
                        menuBlockId = null
                        menuAnchor = null
                    }
                }
            }
            val isDragging = draggingBlockId == id
            val isDropTarget = dragTarget?.visualId == id
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 36.dp)
                    .onPointerEvent(PointerEventType.Enter) { hoveredBlockId = id }
                    .onPointerEvent(PointerEventType.Exit) {
                        if (hoveredBlockId == id) hoveredBlockId = null
                    }
                    .onGloballyPositioned {
                        blockBounds[id] = it.boundsInWindow()
                        if (menuBlockId == id) menuAnchor = it.boundsInWindow().toIntRect()
                    }
                    .then(if (isDropTarget) Modifier.border(1.dp, MethodeEditorDefaults.selectionColor) else Modifier),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                BlockHandle(
                    visible = editable && canShowBlockHandle(state.selection) &&
                        (hoveredBlockId == id || isDragging || hasCollapsedCaretInBlock(state.selection, block.block)),
                    enabled = editable,
                    onGloballyPositioned = { coordinates ->
                        if (menuBlockId == id) {
                            val bounds = coordinates.boundsInWindow()
                            menuAnchor = IntRect(
                                bounds.left.toInt(), bounds.top.toInt(),
                                bounds.right.toInt(), bounds.bottom.toInt(),
                            )
                        }
                    },
                    onClick = blockMenu?.let { { menuBlockId = id; menuAnchor = blockBounds[id]?.toIntRect() } },
                    onDragStart = {
                        draggingBlockId = id
                        dragY = blockBounds[id]?.center?.y ?: 0f
                        dragTarget = resolveDropTarget(state, id, dragY, blockBounds)
                    },
                    onDrag = { amount ->
                        dragY += amount.y
                        dragTarget = resolveDropTarget(state, id, dragY, blockBounds)
                    },
                    onDragEnd = {
                        val target = dragTarget
                        if (target != null) {
                            onBlockMove(state.dispatch(EditorCommand.MoveBlock(id, target.parentId, target.index)))
                        }
                        draggingBlockId = null
                        dragTarget = null
                    },
                    onDragCancel = {
                        draggingBlockId = null
                        dragTarget = null
                    },
                )
                Box(modifier = Modifier.weight(1f)) {
                    RenderBlock(block, renderers, state, editable, quoteBackgroundColor)
                }
            }
        }
    }
    if (documentInput) {
        val inputVersion = state.documentInputVersion
        val geometryVersion = geometryRevision
        val activeId = state.documentInputController.activeBlockId
        val activeText = state.documentInputController.text
        val inputSelection = state.documentInputController.selection
        val activeSelection = TextRange(
            if (inputSelection.backward) inputSelection.endExclusive else inputSelection.start,
            if (inputSelection.backward) inputSelection.start else inputSelection.endExclusive,
        )
        val composition = state.documentInputController.compositionRange?.let {
            TextRange(if (it.backward) it.endExclusive else it.start, if (it.backward) it.start else it.endExclusive)
        }
        val compositionProjection = state.compositionProjection()
        val caret = if (compositionProjection != null) {
            compositionProjection.caretOffset?.let { state.geometry.caretRectInWindow(TextPosition(compositionProjection.blockId, it)) }
        } else when (val head = state.selection.documentHead()) {
            is DocumentPoint.Text -> state.geometry.caretRectInWindow(TextPosition(head.blockId, head.offset))
            is DocumentPoint.NodeBoundary -> state.geometry.boundsInWindow(head.nodeId)?.let { bounds ->
                val x = if (head.edge == DocumentPoint.Edge.BEFORE) bounds.left else bounds.right
                Rect(x, bounds.top, x, bounds.bottom)
            }
            null -> null
        }
        NativeDocumentInputBridge(
            NativeDocumentInputState(
                commands = inputCommands,
                activeBlockId = activeId,
                text = activeText,
                selection = activeSelection,
                composition = composition,
                documentSelection = state.selection is EditorSelection.Range || state.selection is EditorSelection.Blocks ||
                    state.selection is EditorSelection.Node || state.selection == EditorSelection.All,
                caretRectInWindow = caret,
                focused = state.documentFocused,
                onTextChange = { nextText, nextSelection, nextComposition ->
                    state.onDocumentTextChange(activeId, nextText, nextSelection, nextComposition)
                },
                onSelectionChange = { nextSelection ->
                    if (activeId != null) state.onDocumentSelectionChange(activeId, nextSelection)
                },
                onKey = state::handleDocumentInputKey,
                onAction = state::handleDocumentAction,
                onClipboardWrite = { cut, setData ->
                    val content = state.copySelection()
                    if (content == null) false else {
                        setData("text/plain", content.plainText)
                        content.internalJson?.let { setData("application/x-methode+json", it) }
                        content.html?.let { setData("text/html", it) }
                        if (cut) state.prepareClipboardCut()
                        true
                    }
                },
                onClipboardCutCommitted = state::commitClipboardCut,
                onClipboardRead = { text, internalJson, html ->
                    if (text.isNotEmpty() || internalJson != null || html != null) {
                        state.paste(MethodeEditorClipboardContent(
                            internalJson = internalJson,
                            plainText = text,
                            fragment = internalJson?.let(state::decodeInternalFragment),
                            html = html,
                        ))
                    }
                },
                onFocusChange = { focused -> if (focused || editMenuRect == null) state.onDocumentFocusChanged(focused) },
            ),
        )
        if (state.documentInputController.compositionTarget == null) {
            DocumentSelectionHandles(state, rootCoordinates, listState,
                onDragStart = { editMenuRect = null },
                onDragEnd = { showEditMenu() })
        }
        val hasSelection = state.semanticDocumentRange()?.let { it.anchor != it.head } == true
        if (contextMenu == null) {
            DocumentEditMenu(inputCommands, editMenuRect, hasSelection,
                onDismiss = { editMenuRect = null },
                onAction = { action ->
                    editMenuRect = null
                    inputCommands.performAction(action)
                    state.onDocumentFocusChanged(true)
                })
        } else if (editMenuRect != null) {
            contextMenu(
                MethodeEditorContextMenuScope(
                    anchorBounds = editMenuRect!!,
                    hasSelection = hasSelection,
                    onAction = { action ->
                        editMenuRect = null
                        inputCommands.performAction(
                            when (action) {
                                MethodeEditorContextMenuAction.Cut -> NativeDocumentInputAction.Cut
                                MethodeEditorContextMenuAction.Copy -> NativeDocumentInputAction.Copy
                                MethodeEditorContextMenuAction.Paste -> NativeDocumentInputAction.Paste
                                MethodeEditorContextMenuAction.SelectAll -> NativeDocumentInputAction.SelectAll
                            },
                        )
                        state.onDocumentFocusChanged(true)
                    },
                    onDismiss = { editMenuRect = null },
                ),
            )
        }
    }
    }
    if (blockMenu != null && menuBlockId != null && menuAnchor != null) {
        val block = state.blockState(menuBlockId!!)?.block
        if (block != null) {
            Popup(
                popupPositionProvider = BlockMenuPositionProvider,
                onDismissRequest = { menuBlockId = null },
                properties = PopupProperties(focusable = true),
            ) {
                blockMenu.invoke(block) { menuBlockId = null }
            }
        }
    }
}

private data class DropTarget(
    val parentId: NodeId?,
    val index: Int,
    val visualId: NodeId?,
)

private data class PasteInsertion(
    val splitBlockId: NodeId?,
    val offset: Int,
    val parentId: NodeId?,
    val index: Int,
)

/** Only splice edges whose block semantics survive concatenating their inline content. */
private fun canSpliceClipboardEdge(first: BlockNode, second: BlockNode): Boolean = when {
    first is ParagraphNode && second is ParagraphNode -> true
    first is HeadingNode && second is HeadingNode -> first.level == second.level
    first is CodeBlockNode && second is CodeBlockNode -> first.language == second.language
    first is TodoNode && second is TodoNode -> first.checked == second.checked
    // Toggle text owns its descendants; keeping the node also preserves their document order.
    else -> false
}

internal fun BlockNode.clipboardInlineContent(): List<RichTextNode>? =
    if (this is ToggleNode || this is ExtensionTextNode) null else inlineContent()

private data class BlockLocation(val parentId: NodeId?, val index: Int)

private fun locateBlock(root: RichTextNode, targetId: NodeId): BlockLocation? {
    fun locate(children: List<RichTextNode>, parentId: NodeId?): BlockLocation? {
        children.forEachIndexed { index, child ->
            if ((child as? dev.methode.editor.core.IdentifiedNode)?.id == targetId) return BlockLocation(parentId, index)
            locateChildren(child)?.let { nested -> locate(nested, containerId(child))?.let { return it } }
        }
        return null
    }
    return locateChildren(root)?.let { locate(it, null) }
}

private fun locateChildren(node: RichTextNode): List<RichTextNode>? = when (node) {
    is DocumentNode -> node.content
    is QuoteNode -> node.children
    is TableNode -> node.rows
    is dev.methode.editor.core.TableRow -> node.cells
    is BulletListNode -> node.items
    is OrderedListNode -> node.items
    is ListItemNode -> node.content
    is ToggleNode -> node.children
    is TableCell -> node.blocks
    else -> null
}

private fun containerId(node: RichTextNode): NodeId? = (node as? dev.methode.editor.core.IdentifiedNode)?.id

private fun cloneWithFreshIds(block: BlockNode, prefix: String, codec: ClipboardCodec?): BlockNode =
    cloneNodeWithFreshIds(block, prefix, codec) as BlockNode

internal fun cloneNodeWithFreshIds(node: RichTextNode, prefix: String, codec: ClipboardCodec?): RichTextNode {
    fun fresh(id: NodeId): NodeId = NodeId("$prefix-${id.value}")
    fun copyNodes(nodes: List<RichTextNode>): List<RichTextNode> = nodes.map { cloneNodeWithFreshIds(it, prefix, codec) }
    return when (node) {
        is TextNode -> node
        is ChipNode -> node.copy(id = fresh(node.id))
        is ParagraphNode -> node.copy(id = fresh(node.id), content = copyNodes(node.content))
        is HeadingNode -> node.copy(id = fresh(node.id), content = copyNodes(node.content))
        is CodeBlockNode -> node.copy(id = fresh(node.id), content = copyNodes(node.content))
        is TodoNode -> node.copy(id = fresh(node.id), content = copyNodes(node.content))
        is ToggleNode -> node.copy(id = fresh(node.id), content = copyNodes(node.content), children = copyNodes(node.children))
        is ExtensionTextNode -> node.copy(id = fresh(node.id), content = copyNodes(node.content))
        is BulletListNode -> node.copy(id = fresh(node.id), items = node.items.map { cloneNodeWithFreshIds(it, prefix, codec) as ListItemNode })
        is OrderedListNode -> node.copy(id = fresh(node.id), items = node.items.map { cloneNodeWithFreshIds(it, prefix, codec) as ListItemNode })
        is ListItemNode -> node.copy(id = fresh(node.id), content = copyNodes(node.content))
        is QuoteNode -> node.copy(id = fresh(node.id), children = node.children.map { cloneNodeWithFreshIds(it, prefix, codec) as BlockNode })
        is TableNode -> node.copy(id = fresh(node.id), rows = node.rows.map { row ->
            row.copy(cells = row.cells.map { cell -> cell.copy(blocks = cell.blocks.map { cloneNodeWithFreshIds(it, prefix, codec) as BlockNode }) })
        })
        is DividerNode -> node.copy(id = fresh(node.id))
        is dev.methode.editor.core.OpaqueNode -> codec?.withNodeId(node, fresh(node.id)) ?: node
        else -> node
    }
}

@Composable
private fun DocumentSelectionHandles(
    state: MethodeEditorState,
    rootCoordinates: LayoutCoordinates?,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onDragStart: () -> Unit,
    onDragEnd: () -> Unit,
) {
    val selection = state.selection as? EditorSelection.Range ?: return
    if (selection.anchor == selection.head) return
    val anchor = selection.anchor as? DocumentPoint.Text ?: return
    val head = selection.head as? DocumentPoint.Text ?: return
    val coordinates = rootCoordinates?.takeIf { it.isAttached } ?: return
    val anchorRect = state.geometry.caretRectInWindow(TextPosition(anchor.blockId, anchor.offset))
    val headRect = state.geometry.caretRectInWindow(TextPosition(head.blockId, head.offset))
    val index = DocumentTextIndex(state.document)
    val backward = (index.globalOffset(anchor) ?: 0) > (index.globalOffset(head) ?: 0)
    val anchorRtl = state.geometry.layout(anchor.blockId)?.getBidiRunDirection(anchor.offset) == androidx.compose.ui.text.style.ResolvedTextDirection.Rtl
    val headRtl = state.geometry.layout(head.blockId)?.getBidiRunDirection(head.offset) == androidx.compose.ui.text.style.ResolvedTextDirection.Rtl
    if (anchorRect != null && anchorRect.bottom in coordinates.boundsInWindow().top..coordinates.boundsInWindow().bottom) SelectionHandle(
        rootPoint = coordinates.windowToLocal(Offset(anchorRect.center.x, anchorRect.bottom)),
        fixedPoint = DocumentPoint.Text(head.blockId, head.offset),
        anchorHandle = true,
        coordinates = coordinates,
        state = state,
        listState = listState,
        isLeft = (!backward) != anchorRtl,
        onDragStart = onDragStart,
        onDragEnd = onDragEnd,
    )
    if (headRect != null && headRect.bottom in coordinates.boundsInWindow().top..coordinates.boundsInWindow().bottom) SelectionHandle(
        rootPoint = coordinates.windowToLocal(Offset(headRect.center.x, headRect.bottom)),
        fixedPoint = DocumentPoint.Text(anchor.blockId, anchor.offset),
        anchorHandle = false,
        coordinates = coordinates,
        state = state,
        listState = listState,
        isLeft = backward != headRtl,
        onDragStart = onDragStart,
        onDragEnd = onDragEnd,
    )
}

@Composable
private fun SelectionHandle(
    rootPoint: Offset,
    fixedPoint: DocumentPoint,
    anchorHandle: Boolean,
    coordinates: LayoutCoordinates,
    state: MethodeEditorState,
    listState: androidx.compose.foundation.lazy.LazyListState,
    isLeft: Boolean,
    onDragStart: () -> Unit,
    onDragEnd: () -> Unit,
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val targetPx = with(density) { 48.dp.toPx() }
    val latestRootPoint by rememberUpdatedState(rootPoint)
    val latestFixedPoint by rememberUpdatedState(fixedPoint)
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnDragEnd by rememberUpdatedState(onDragEnd)
    val edgePx = with(androidx.compose.ui.platform.LocalDensity.current) { 32.dp.toPx() }
    val scope = rememberCoroutineScope()
    Box(
        Modifier
            .offset { IntOffset(rootPoint.x.roundToInt() - if (isLeft) targetPx.roundToInt() else 0, rootPoint.y.roundToInt()) }
            .size(48.dp)
            .semantics { contentDescription = if (anchorHandle) "Selection anchor" else "Selection end" }
            .pointerInput(anchorHandle, state) {
                var dragWindow = Offset.Zero
                var latestWindow: Offset? = null
                var autoScrollJob: Job? = null
                fun updateSelection(window: Offset) {
                    val target = state.textPositionAt(window, allowNearest = true) ?: return
                    val targetPoint = DocumentPoint.Text(target.parentId, target.offset)
                    if (anchorHandle) state.setDocumentSelection(targetPoint, latestFixedPoint)
                    else state.setDocumentSelection(latestFixedPoint, targetPoint)
                }
                fun delta(y: Float, viewport: Rect): Float = when {
                    y < viewport.top + edgePx -> -((viewport.top + edgePx - y) / 2f).coerceIn(4f, 28f)
                    y > viewport.bottom - edgePx -> ((y - (viewport.bottom - edgePx)) / 2f).coerceIn(4f, 28f)
                    else -> 0f
                }
                fun autoscrollAt(window: Offset) {
                    latestWindow = window
                    if (delta(window.y, coordinates.boundsInWindow()) == 0f) {
                        autoScrollJob?.cancel()
                        autoScrollJob = null
                    } else if (autoScrollJob?.isActive != true) {
                        autoScrollJob = scope.launch {
                            while (true) {
                                val pointer = latestWindow
                                val amount = delta(pointer.y, coordinates.boundsInWindow())
                                if (amount == 0f) break
                                listState.scrollBy(amount)
                                updateSelection(pointer)
                                delay(16)
                            }
                        }
                    }
                }
                try {
                    detectDragGestures(
                        onDragStart = { dragWindow = coordinates.localToWindow(latestRootPoint); latestOnDragStart() },
                        onDragEnd = { autoScrollJob?.cancel(); autoScrollJob = null; latestOnDragEnd() },
                        onDragCancel = { autoScrollJob?.cancel(); autoScrollJob = null },
                    ) { change, amount ->
                        dragWindow += amount
                        change.consume()
                        val window = dragWindow
                        updateSelection(window)
                        autoscrollAt(window)
                    }
                } finally {
                    autoScrollJob?.cancel()
                }
            },
    ) {
        DocumentSelectionHandleIcon(isLeft,
            Modifier.align(if (isLeft) androidx.compose.ui.Alignment.TopEnd else androidx.compose.ui.Alignment.TopStart))
    }
}

internal data class PendingVerticalMove(
    val targetId: NodeId,
    val x: Float,
    val toLastLine: Boolean,
    val anchor: TextPosition?,
)

internal data class CompositionProjection(
    val blockId: NodeId,
    val text: String,
    val range: MethodeEditorTextRange?,
    val caretOffset: Int?,
)

private object BlockMenuPositionProvider : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset = IntOffset(anchorBounds.left, anchorBounds.bottom)
}

private fun Modifier.onPointerEvent(
    eventType: PointerEventType,
    onEvent: () -> Unit,
): Modifier = pointerInput(eventType) {
    awaitPointerEventScope {
        while (true) {
            if (awaitPointerEvent().type == eventType) onEvent()
        }
    }
}

private fun Rect.toIntRect(): IntRect = IntRect(left.toInt(), top.toInt(), right.toInt(), bottom.toInt())

@Composable
private fun BlockHandle(
    visible: Boolean,
    enabled: Boolean,
    onGloballyPositioned: (androidx.compose.ui.layout.LayoutCoordinates) -> Unit,
    onClick: (() -> Unit)?,
    onDragStart: () -> Unit,
    onDrag: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
) {
    Box(
        modifier = Modifier
            .width(36.dp)
            .fillMaxHeight()
            .onGloballyPositioned(onGloballyPositioned)
            .then(if (onClick != null) Modifier.clickable(enabled = enabled, onClick = onClick) else Modifier)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectDragGesturesAfterLongPress(
                    onDragStart = { onDragStart() },
                    onDrag = { _, amount -> onDrag(amount) },
                    onDragEnd = onDragEnd,
                    onDragCancel = onDragCancel,
                )
            }
            .semantics { contentDescription = "Drag block" },
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) {
        if (visible) BasicText("⠿", style = TextStyle(color = MethodeEditorDefaults.listMarkerColor))
    }
}

private fun resolveDropTarget(
    editor: MethodeEditorState,
    sourceId: NodeId,
    y: Float,
    bounds: Map<NodeId, Rect>,
): DropTarget? {
    val blocks = editor.blockIds.mapNotNull { id -> editor.blockState(id)?.block?.let { id to it } }
    val hovered = blocks.firstOrNull { (id, _) -> bounds[id]?.let { it.contains(Offset(it.center.x, y)) } == true }
    val hoveredBlock = hovered?.second
    if (hovered?.first == sourceId) return null
    when (hoveredBlock) {
        is ToggleNode -> return DropTarget(hoveredBlock.id, hoveredBlock.children.size, hoveredBlock.id)
        is QuoteNode -> return DropTarget(hoveredBlock.id, hoveredBlock.children.size, hoveredBlock.id)
        is TableNode -> return DropTarget(hoveredBlock.id, hoveredBlock.rows.firstOrNull()?.cells?.firstOrNull()?.blocks?.size ?: 0, hoveredBlock.id)
        else -> Unit
    }
    val index = blocks.indexOfFirst { (id, _) -> bounds[id]?.center?.y?.let { y < it } == true }
    return DropTarget(null, if (index >= 0) index else blocks.size, hovered?.first)
}

@Composable
private fun RenderBlock(
    state: MethodeEditorBlockState,
    renderers: MethodeEditorRendererSlots,
    editor: MethodeEditorState,
    editable: Boolean,
    quoteBackgroundColor: Color,
) {
    DisposableEffect(editor, state.id) {
        onDispose { editor.geometry.forget(state.id) }
    }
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
            .then(editor.geometry.modifier(block.id))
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
                        editor.deleteTableRow(block.id, if (block.hasHeader) 1 else block.rows.lastIndex)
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
                        cell.blocks.forEach { child ->
                            RenderNestedNode(
                                child, state, editor, editable, quoteBackgroundColor,
                                tableCellTextStyle(block, rowIndex, columnIndex),
                            )
                        }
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
            .then(state.geometry.modifier(state.id))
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
    tableCellStyle: TextStyle? = null,
) {
    val nestedId = containerId(node)
    DisposableEffect(editor.geometry, nestedId) {
        onDispose { nestedId?.let(editor.geometry::forget) }
    }
    when (node) {
        is ParagraphNode -> RenderInlineBlock(node, node.content, state, editor, editable, TextStyle.Default.merge(tableCellStyle ?: TextStyle.Default), "List item")
        is HeadingNode -> RenderInlineBlock(
            node,
            node.content,
            state,
            editor,
            editable,
            TextStyle(fontWeight = FontWeight.Bold).merge(tableCellStyle ?: TextStyle.Default),
            "List item heading",
        )
        is CodeBlockNode -> RenderInlineBlock(node, node.content, state, editor, editable, TextStyle(fontFamily = FontFamily.Monospace).merge(tableCellStyle ?: TextStyle.Default), "List item code")
        is TodoNode -> RenderTodoNested(node, state, editor, editable, tableCellStyle)
        is ToggleNode -> RenderToggleNested(node, state, editor, editable, quoteBackgroundColor, tableCellStyle)
        is QuoteNode -> RenderQuoteNested(node, state, editor, editable, quoteBackgroundColor, tableCellStyle)
        is TableNode -> RenderTableNested(node, state, editor, editable, quoteBackgroundColor)
        is DividerNode -> BasicText("────────", modifier = Modifier.fillMaxWidth().then(editor.geometry.modifier(node.id)))
        is UnknownBlockNode -> Column(
            modifier = Modifier.fillMaxWidth().then(editor.geometry.modifier(node.id))
                .background(Color(0xFFF4F4F4)).padding(8.dp),
        ) {
            BasicText("Unsupported block · ${node.type.value}")
            BasicText(node.rawJson.take(160), style = TextStyle(fontFamily = FontFamily.Monospace))
        }
        is BulletListNode -> RenderNestedList(node, state, editor, editable, quoteBackgroundColor, ordered = false, start = 1, tableCellStyle = tableCellStyle)
        is OrderedListNode -> RenderNestedList(node, state, editor, editable, quoteBackgroundColor, ordered = true, start = node.start, tableCellStyle = tableCellStyle)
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
    tableCellStyle: TextStyle? = null,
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
            node.children.forEach { child -> RenderNestedNode(child, state, editor, editable, quoteBackgroundColor, tableCellStyle) }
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
    Column(modifier = Modifier.fillMaxWidth().padding(start = 8.dp).then(editor.geometry.modifier(node.id))) {
        node.rows.forEachIndexed { rowIndex, row ->
            Row(modifier = Modifier.fillMaxWidth()) {
                row.cells.forEachIndexed { columnIndex, cell ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, MethodeEditorDefaults.listMarkerColor)
                            .padding(4.dp),
                    ) {
                        cell.blocks.forEach { child ->
                            RenderNestedNode(
                                child, state, editor, editable, quoteBackgroundColor,
                                tableCellTextStyle(node, rowIndex, columnIndex),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun tableCellTextStyle(table: TableNode, row: Int, column: Int): TextStyle = TextStyle(
    fontWeight = if (table.hasHeader && row == 0) FontWeight.Bold else null,
    textAlign = when (table.alignments.getOrElse(column) { TableColumnAlignment.LEFT }) {
        TableColumnAlignment.LEFT -> TextAlign.Left
        TableColumnAlignment.CENTER -> TextAlign.Center
        TableColumnAlignment.RIGHT -> TextAlign.Right
    },
)

@Composable
private fun RenderTodoNested(node: TodoNode, state: MethodeEditorBlockState, editor: MethodeEditorState, editable: Boolean, tableCellStyle: TextStyle? = null) {
    Row {
        BasicText(
            if (node.checked) "☑" else "☐",
            modifier = Modifier
                .padding(end = 8.dp)
                .clickable(enabled = editable) { editor.dispatch(EditorCommand.ToggleTodo(node.id)) },
        )
        RenderInlineBlock(node, node.content, state, editor, editable, TextStyle.Default.merge(tableCellStyle ?: TextStyle.Default), "Todo")
    }
}

@Composable
private fun RenderToggleNested(
    node: ToggleNode,
    state: MethodeEditorBlockState,
    editor: MethodeEditorState,
    editable: Boolean,
    quoteBackgroundColor: Color,
    tableCellStyle: TextStyle? = null,
) {
    Column {
        Row {
            BasicText(
                if (node.expanded) "▾" else "▸",
                modifier = Modifier
                    .padding(end = 8.dp)
                    .clickable(enabled = editable) { editor.dispatch(EditorCommand.ToggleToggle(node.id)) },
            )
            RenderInlineBlock(node, node.content, state, editor, editable, TextStyle.Default.merge(tableCellStyle ?: TextStyle.Default), "Toggle")
        }
        if (node.expanded) node.children.forEach { RenderNestedNode(it, state, editor, editable, quoteBackgroundColor, tableCellStyle) }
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
    tableCellStyle: TextStyle? = null,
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
                Column { item.content.forEach { RenderNestedNode(it, state, editor, editable, quoteBackgroundColor, tableCellStyle) } }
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
    DisposableEffect(editor, block.id) {
        onDispose { editor.geometry.forget(block.id) }
    }
    val compositionTarget = editor.documentInputController.compositionTarget
    val previewDocument = editor.documentInputController.compositionPreviewDocument
    val compositionProjection = editor.compositionProjection()
    val compositionRange = editor.documentInputController.compositionRange
    val displayedNode = (previewDocument?.let { findNode(it.root, block.id) } as? BlockNode) ?: block
    val displayedContent = displayedNode.inlineContent() ?: content
    val compositionHost = editor.documentInputController.activeBlockId == block.id &&
        editor.documentInputController.compositionRange != null && previewDocument == null
    val compositionOnBlock = compositionProjection?.takeIf { it.blockId == block.id }
    val range = if (compositionTarget != null) null else state.selection.rangeFor(block.id)
    val textState = if (editable && editor.controller.singleHost) editor.textBlockState(block.id) else null
    if (textState != null) {
        EditableTextBlock(textState, content, editor, style, label)
    } else {
        val caret = if (compositionProjection != null) compositionOnBlock?.caretOffset?.let { TextPosition(block.id, it) }
            else editor.selection.textHead()
            ?.takeIf { editor.selection.isCollapsedTextCaret() && it.parentId == block.id && editor.documentFocused }
        val renderedText = if (compositionHost && compositionRange != null) {
            buildAnnotatedString {
                append(editor.documentInputController.text)
                val start = compositionRange.start.coerceIn(0, length)
                val end = compositionRange.endExclusive.coerceIn(start, length)
                if (start < end) addStyle(SpanStyle(textDecoration = TextDecoration.Underline), start, end)
            }
        } else {
            val base = markedText(displayedContent, range)
            val underline = compositionOnBlock?.range
            if (underline == null) base else buildAnnotatedString {
                append(base)
                val start = underline.start.coerceIn(0, length)
                val end = underline.endExclusive.coerceIn(start, length)
                if (start < end) addStyle(SpanStyle(textDecoration = TextDecoration.Underline), start, end)
            }
        }
        BasicText(
            text = renderedText,
            inlineContent = inlineChipContent(displayedContent, LocalMethodeEditorChipStyle.current, range),
            style = style,
            onTextLayout = { editor.geometry.onTextLayout(block.id, it) },
            modifier = Modifier
                .fillMaxWidth()
                .then(editor.geometry.modifier(block.id))
                .drawWithContent {
                    drawContent()
                    val layout = editor.geometry.layout(block.id)
                    if (caret != null && layout != null) {
                        val rect = layout.getCursorRect(caret.offset.coerceIn(0, layout.layoutInput.text.length))
                        drawLine(
                            color = MethodeEditorDefaults.linkColor,
                            start = Offset(rect.left, rect.top),
                            end = Offset(rect.left, rect.bottom),
                            strokeWidth = 1.5.dp.toPx(),
                        )
                    }
                }
                .then(
                    if (compositionTarget == null && state.selection.isSelected && state.selection.ranges.isEmpty()) {
                        Modifier.background(MethodeEditorDefaults.selectionColor)
                    } else {
                        Modifier
                    },
                )
                .semantics {
                    contentDescription = inlineAccessibilityDescription(label, displayedContent)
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
    DisposableEffect(state) {
        onDispose {
            state.layoutCoordinates = null
            state.textLayoutResult = null
        }
    }
    var compositionValue by remember(state.id) { mutableStateOf<TextFieldValue?>(null) }
    var compositionRevision by remember(state.id) { mutableStateOf<Long?>(null) }
    val request = editor.focusRequest
    val chipStyle = LocalMethodeEditorChipStyle.current
    LaunchedEffect(state, request, state.textLayoutResult, editor.pendingVerticalMove(state.id)) {
        if (request?.id == state.id) {
            requester.requestFocus()
            val verticalMove = editor.pendingVerticalMove(state.id)
            if (verticalMove != null) {
                val layout = state.textLayoutResult ?: return@LaunchedEffect
                editor.completeVerticalMove(verticalMove, layout)
            } else {
                val canonicalSelection = editor.selection as? EditorSelection.Text
                if (canonicalSelection?.anchor == canonicalSelection?.head && canonicalSelection?.head?.parentId == state.id) {
                    state.textFieldState.edit { selection = TextRange(request.offset) }
                }
            }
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
        visualTransformation = chipVisualTransformation(content) { chip ->
            buildAnnotatedString {
                pushStyle(
                    SpanStyle(
                        color = chipStyle.contentColor,
                        background = chipStyle.backgroundColor,
                        fontWeight = chipStyle.fontWeight,
                    ),
                )
                append(chip.label)
                pop()
            }
        },
        onTextLayout = { state.textLayoutResult = it },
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
            .drawBehind {
                if (editor.focusedBlockId != state.id) {
                    val range = localSelection(editor.controller, editor.snapshot, state.id)
                    val layout = state.textLayoutResult
                    if (range != null && !range.collapsed && layout != null) {
                        drawPath(
                            path = layout.getPathForRange(range.min, range.max),
                            color = MethodeEditorDefaults.selectionColor,
                        )
                    }
                }
            }
            .focusRequester(requester)
            .onFocusChanged { editor.onFocusChanged(state.id, it.isFocused) }
            .onGloballyPositioned { state.layoutCoordinates = it }
            .onPreviewKeyEvent { event -> editor.handleKey(state.id, event) }
            .semantics {
                contentDescription = inlineAccessibilityDescription(label, content)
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

internal fun editableMarkedText(content: List<RichTextNode>): AnnotatedString =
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

private fun inlineAccessibilityDescription(label: String, content: List<RichTextNode>): String {
    val chips = content.filterIsInstance<ChipNode>().map { it.label }.filter { it.isNotBlank() }
    return if (chips.isEmpty()) label else "$label: ${chips.joinToString(", ")}"
}

private fun inlineChipContent(
    content: List<RichTextNode>,
    style: MethodeEditorChipStyle,
    selection: MethodeEditorTextRange?,
): Map<String, InlineTextContent> =
    content.mapIndexedNotNull { index, node -> (index to node).takeIf { node is ChipNode } }
        .associate { (index, node) ->
        val chip = node as ChipNode
        "methode-chip:${chip.id.value}" to InlineTextContent(
            placeholder = Placeholder(
                width = (chip.label.length.coerceAtLeast(1) * 0.65f + 0.9f).em,
                height = 1.4.em,
                placeholderVerticalAlign = PlaceholderVerticalAlign.Center,
            ),
        ) {
            var offset = 0
            for (preceding in content.take(index)) offset += if (preceding is TextNode) preceding.text.length else 1
            val selected = selection != null && offset >= selection.start && offset < selection.endExclusive
            MethodeEditorChip(chip = chip, style = style, accessibilityDescription = chip.label, selected = selected)
        }
    }

internal fun chipVisualTransformation(
    content: List<RichTextNode>,
    chipRenderer: (ChipNode) -> AnnotatedString,
): VisualTransformation {
    val chipOffsets = buildList {
        var offset = 0
        content.forEach { node ->
            when (node) {
                is ChipNode -> { add(offset to node); offset++ }
                is TextNode -> offset += node.text.length
                else -> Unit
            }
        }
    }
    if (chipOffsets.isEmpty()) return VisualTransformation.None
    return VisualTransformation { source ->
        val replacements = chipOffsets.mapNotNull { (offset, chip) ->
            if (source.text.getOrNull(offset) == '\uFFFC') offset to chipRenderer(chip) else null
        }
        val transformedStarts = mutableMapOf<Int, Int>()
        var delta = 0
        replacements.forEach { (sourceOffset, rendered) ->
            transformedStarts[sourceOffset] = sourceOffset + delta
            delta += rendered.length - 1
        }
        val transformed = buildAnnotatedString {
            var start = 0
            replacements.forEach { (offset, rendered) ->
                append(source.subSequence(start, offset))
                append(rendered)
                start = offset + 1
            }
            append(source.subSequence(start, source.length))
        }
        TransformedText(transformed, object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val chipAtEnd = replacements.firstOrNull { it.first + 1 == offset }
                if (chipAtEnd != null) return transformedStarts.getValue(chipAtEnd.first) + chipAtEnd.second.length
                return (offset + replacements.filter { it.first < offset }.sumOf { it.second.length - 1 })
                    .coerceIn(0, transformed.length)
            }

            override fun transformedToOriginal(offset: Int): Int {
                replacements.forEach { (sourceOffset, rendered) ->
                    val start = transformedStarts.getValue(sourceOffset)
                    val end = start + rendered.length
                    if (offset in (start + 1) until end) return sourceOffset
                    if (offset == end) return sourceOffset + 1
                }
                var mapped = offset
                replacements.forEach { (sourceOffset, rendered) ->
                    val end = transformedStarts.getValue(sourceOffset) + rendered.length
                    if (offset >= end) mapped -= rendered.length - 1
                }
                return mapped.coerceIn(0, source.text.length)
            }
        })
    }
}

internal fun markedText(content: List<RichTextNode>, selection: MethodeEditorTextRange?): AnnotatedString =
    buildAnnotatedString {
        var offset = 0
        content.forEach { node ->
            if (node is ChipNode) {
                appendInlineContent("methode-chip:${node.id.value}", "\uFFFC")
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
    val opaque = state.block as? UnknownBlockNode
    Column(
        modifier = Modifier.fillMaxWidth()
            .then(state.geometry.modifier(state.id))
            .background(if (state.selection.isSelected) MethodeEditorDefaults.selectionColor else Color(0xFFF4F4F4))
            .padding(10.dp)
            .semantics {
                contentDescription = "Unsupported block ${state.block.type.value}"
                selected = state.selection.isSelected
            },
    ) {
        BasicText("Unsupported block · ${state.block.type.value}", style = TextStyle(fontWeight = FontWeight.Medium))
        if (opaque != null) BasicText(opaque.rawJson.take(160), style = TextStyle(fontFamily = FontFamily.Monospace))
    }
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
        is EditorSelection.Range -> {
            val normalized = normalizeDocumentSelection(snapshot.document, selection) ?: selection
            val tableId = selectionTableScope(snapshot.document, normalized.anchor, normalized.head)
            val index = DocumentTextIndex(snapshot.document, tableId)
            val anchor = index.globalOffset(normalized.anchor)
            val head = index.globalOffset(normalized.head)
            if (anchor != null && head != null && anchor != head) {
                val from = minOf(anchor, head)
                val to = maxOf(anchor, head)
                snapshot.document.textHosts().forEach { host ->
                    val start = index.globalOffset(DocumentPoint.Text(host.id, 0)) ?: return@forEach
                    val overlapStart = maxOf(from, start)
                    val overlapEnd = minOf(to, start + host.length)
                    if (overlapStart < overlapEnd) ownerBlockId(blocks, host.id)?.let { owner ->
                        val current = result.getValue(owner)
                        result[owner] = current.copy(
                            ranges = current.ranges + (host.id to MethodeEditorTextRange(
                                (overlapStart - start).toInt(), (overlapEnd - start).toInt(),
                            )),
                            isSelected = true,
                        )
                    }
                }
                index.atomsBetween(normalized.anchor, normalized.head).forEach { atomId ->
                    ownerBlockId(blocks, atomId)?.let { owner ->
                        result[owner] = result.getValue(owner).copy(isSelected = true)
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

private fun indexBlockOwners(blocks: List<BlockNode>): Map<NodeId, NodeId> = buildMap {
    fun visit(node: RichTextNode, owner: NodeId) {
        (node as? dev.methode.editor.core.IdentifiedNode)?.let { put(it.id, owner) }
        when (node) {
            is DocumentNode -> node.content.forEach { visit(it, owner) }
            is ParagraphNode -> node.content.forEach { visit(it, owner) }
            is HeadingNode -> node.content.forEach { visit(it, owner) }
            is CodeBlockNode -> node.content.forEach { visit(it, owner) }
            is TodoNode -> node.content.forEach { visit(it, owner) }
            is BulletListNode -> node.items.forEach { visit(it, owner) }
            is OrderedListNode -> node.items.forEach { visit(it, owner) }
            is ListItemNode -> node.content.forEach { visit(it, owner) }
            is ToggleNode -> {
                node.content.forEach { visit(it, owner) }
                node.children.forEach { visit(it, owner) }
            }
            is QuoteNode -> node.children.forEach { visit(it, owner) }
            is TableNode -> node.rows.forEach { visit(it, owner) }
            is dev.methode.editor.core.TableRow -> node.cells.forEach { visit(it, owner) }
            is TableCell -> node.blocks.forEach { visit(it, owner) }
            else -> Unit
        }
    }
    blocks.forEach { block -> visit(block, block.id) }
}

private fun EditorSelection.textHead(): TextPosition? = when (this) {
    is EditorSelection.Text -> head
    is EditorSelection.Range -> (head as? DocumentPoint.Text)?.let { TextPosition(it.blockId, it.offset) }
    else -> null
}

private fun EditorSelection.isCollapsedTextCaret(): Boolean = when (this) {
    is EditorSelection.Text -> anchor == head
    is EditorSelection.Range -> anchor == head && head is DocumentPoint.Text
    else -> false
}

private fun canShowBlockHandle(selection: EditorSelection): Boolean = when (selection) {
    EditorSelection.All -> true
    is EditorSelection.Text -> selection.anchor.parentId == selection.head.parentId &&
        selection.anchor.offset == selection.head.offset
    is EditorSelection.Range -> selection.isCollapsedTextCaret()
    is EditorSelection.Node,
    is EditorSelection.Blocks,
    -> false
}

private fun hasCollapsedCaretInBlock(selection: EditorSelection, block: BlockNode): Boolean {
    val caret = selection.textHead() ?: return false
    return selection.isCollapsedTextCaret() && containsNode(block, caret.parentId)
}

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

private fun canSelectBetweenHosts(document: RichTextDocument, firstId: NodeId, secondId: NodeId): Boolean =
    tableCellForHost(document.root, firstId)?.tableId == tableCellForHost(document.root, secondId)?.tableId

private fun pointerSelection(document: RichTextDocument, anchor: TextPosition, head: TextPosition): EditorSelection =
    if (canSelectBetweenHosts(document, anchor.parentId, head.parentId)) EditorSelection.Range(
        DocumentPoint.Text(anchor.parentId, anchor.offset),
        DocumentPoint.Text(head.parentId, head.offset),
    ) else EditorSelection.Text(anchor, anchor)

private fun atomicPointAt(document: RichTextDocument, geometry: MethodeEditorGeometry, position: Offset): DocumentPoint? {
    val block = atomicBlocks(document.root).asSequence().filter { candidate ->
        val rect = geometry.boundsInWindow(candidate.id) ?: return@filter false
        position.x in rect.left..rect.right && position.y in rect.top..rect.bottom
    }.minByOrNull { candidate ->
        val rect = geometry.boundsInWindow(candidate.id)!!
        rect.width * rect.height
    } ?: return null
    val rect = geometry.boundsInWindow(block.id) ?: return null
    return DocumentPoint.NodeBoundary(
        block.id,
        if (position.x < rect.center.x) DocumentPoint.Edge.BEFORE else DocumentPoint.Edge.AFTER,
    )
}

private fun atomicBlocks(node: RichTextNode): List<BlockNode> = when (node) {
    is TableNode -> listOf(node) + node.rows.flatMap(::atomicBlocks)
    is DividerNode -> listOf(node)
    is UnknownBlockNode -> listOf(node)
    is ToggleNode -> node.children.flatMap(::atomicBlocks)
    is QuoteNode -> node.children.flatMap(::atomicBlocks)
    is BulletListNode -> node.items.flatMap(::atomicBlocks)
    is OrderedListNode -> node.items.flatMap(::atomicBlocks)
    is ListItemNode -> node.content.flatMap(::atomicBlocks)
    is TableCell -> node.blocks.flatMap(::atomicBlocks)
    is dev.methode.editor.core.TableRow -> node.cells.flatMap(::atomicBlocks)
    else -> emptyList()
}

private fun EditorSelection.documentAnchor(): DocumentPoint? = when (this) {
    is EditorSelection.Range -> anchor
    is EditorSelection.Text -> DocumentPoint.Text(anchor.parentId, anchor.offset)
    else -> null
}

private fun EditorSelection.documentHead(): DocumentPoint? = when (this) {
    is EditorSelection.Range -> head
    is EditorSelection.Text -> DocumentPoint.Text(head.parentId, head.offset)
    else -> null
}

private fun MethodeEditorState.selectAtomicForPointer(boundary: DocumentPoint.NodeBoundary): DispatchResult =
    setDocumentSelection(
        DocumentPoint.NodeBoundary(boundary.nodeId, DocumentPoint.Edge.BEFORE),
        DocumentPoint.NodeBoundary(boundary.nodeId, DocumentPoint.Edge.AFTER),
    )

private fun selectionTableScope(
    document: RichTextDocument,
    anchor: DocumentPoint,
    head: DocumentPoint,
): NodeId? {
    val anchorId = (anchor as? DocumentPoint.Text)?.blockId ?: return null
    val headId = (head as? DocumentPoint.Text)?.blockId ?: return null
    val first = tableCellForHost(document.root, anchorId)?.tableId
    val second = tableCellForHost(document.root, headId)?.tableId
    return first?.takeIf { it == second }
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
    return selectedDocumentFragment(
        EditorSelection.Range(
            DocumentPoint.Text(range.start.parentId, range.start.offset),
            DocumentPoint.Text(range.end.parentId, range.end.offset),
        ),
        tableId = null,
    )
}

private fun MethodeEditorState.selectedDocumentFragment(
    range: EditorSelection.Range,
    tableId: NodeId?,
): MethodeEditorFragment? {
    val normalized = normalizeDocumentSelection(document, range) ?: range
    val index = DocumentTextIndex(document, tableId)
    val first = index.globalOffset(normalized.anchor) ?: return null
    val second = index.globalOffset(normalized.head) ?: return null
    val start = minOf(first, second)
    val end = maxOf(first, second)
    val selectedIds = index.blocksBetween(normalized.anchor, normalized.head).toSet()

    fun clipInlineBlock(block: BlockNode): BlockNode? {
        val host = document.textHosts().firstOrNull { it.id == block.id } ?: return null
        val base = index.globalOffset(DocumentPoint.Text(block.id, 0)) ?: return null
        val localStart = (start - base).coerceIn(0L, host.length.toLong()).toInt()
        val localEnd = (end - base).coerceIn(localStart.toLong(), host.length.toLong()).toInt()
        return cloneInlineBlock(block, sliceInline(block.inlineContent() ?: return null, localStart, localEnd))
    }

    fun clipNode(node: RichTextNode): RichTextNode? {
        val id = (node as? dev.methode.editor.core.IdentifiedNode)?.id
        when (node) {
            is ToggleNode -> {
                val title = if (id != null && id in selectedIds) clipInlineBlock(node) as? ToggleNode else null
                val children = node.children.mapNotNull(::clipNode).filterIsInstance<BlockNode>()
                if (title == null && children.isEmpty()) return null
                return (title ?: node.copy(content = emptyList(), children = emptyList())).copy(children = children)
            }
            is ParagraphNode, is HeadingNode, is CodeBlockNode, is TodoNode, is ExtensionTextNode -> {
                if (id == null || id !in selectedIds) return null
                                 return clipInlineBlock(node)
            }
            is DividerNode, is UnknownBlockNode -> return if (id != null && id in selectedIds) node else null
            is TableNode -> {
                // In outer-document scope a table is an atom. In table scope it
                // retains its grid while recursively slicing nested cell blocks.
                if (tableId == null) return if (id != null && id in selectedIds) node else null
                return node.copy(rows = node.rows.mapIndexed { rowIndex, row ->
                    row.copy(cells = row.cells.mapIndexed { cellIndex, cell ->
                        val clipped = cell.blocks.mapNotNull(::clipNode).filterIsInstance<BlockNode>()
                        val emptyCell = ParagraphNode(NodeId("${node.id.value}-clip-$rowIndex-$cellIndex"), emptyList())
                        cell.copy(blocks = clipped.ifEmpty { listOf(emptyCell) })
                    })
                })
            }
            is QuoteNode -> {
                val children = node.children.mapNotNull(::clipNode).filterIsInstance<BlockNode>()
                return if (children.isEmpty()) null else node.copy(children = children)
            }
            is BulletListNode -> {
                val items = node.items.mapNotNull { clipNode(it) as? ListItemNode }
                return if (items.isEmpty()) null else node.copy(items = items)
            }
            is OrderedListNode -> {
                val items = node.items.mapNotNull { clipNode(it) as? ListItemNode }
                return if (items.isEmpty()) null else node.copy(items = items)
            }
            is ListItemNode -> {
                val content = node.content.mapNotNull(::clipNode).filterIsInstance<BlockNode>()
                return if (content.isEmpty()) null else node.copy(content = content)
            }
            is dev.methode.editor.core.TableRow -> return node.copy(cells = node.cells.mapNotNull(::clipNode).filterIsInstance<TableCell>())
            is TableCell -> {
                val blocks = node.blocks.mapNotNull(::clipNode).filterIsInstance<BlockNode>()
                return node.copy(blocks = blocks)
            }
            else -> return null
        }
    }

    if (tableId != null) {
        val table = findNode(document.root, tableId) as? TableNode ?: return null
        return MethodeEditorFragment(listOfNotNull(clipNode(table) as? BlockNode))
    }
    val blocks = document.blocks.mapNotNull { clipNode(it) as? BlockNode }
    return MethodeEditorFragment(blocks)
}

private fun cloneInlineBlock(block: BlockNode, selected: List<RichTextNode>): BlockNode? = when (block) {
    is HeadingNode -> HeadingNode(block.id, block.level, selected)
    is ParagraphNode -> ParagraphNode(block.id, selected)
    is CodeBlockNode -> CodeBlockNode(block.id, selected, block.language)
    is TodoNode -> TodoNode(block.id, selected, block.checked)
    is ToggleNode -> ToggleNode(block.id, selected, block.children, block.expanded)
    is ExtensionTextNode -> block.copy(content = selected)
    else -> null
}

private fun MethodeEditorState.selectedTablePlainText(tableId: NodeId, from: Int, to: Int): String {
    val table = findNode(document.root, tableId) as? TableNode ?: return ""
    val index = DocumentTextIndex(document, tableId)
    return table.rows.joinToString("\n") { row ->
        row.cells.joinToString("\t") { cell ->
            cell.blocks.flatMap(::textHostIds).mapNotNull { hostId ->
                val host = document.textHosts().firstOrNull { it.id == hostId } ?: return@mapNotNull null
                val base = index.globalOffset(DocumentPoint.Text(hostId, 0))?.toInt() ?: return@mapNotNull null
                val localStart = (from - base).coerceIn(0, host.length)
                val localEnd = (to - base).coerceIn(localStart, host.length)
                val inline = (findNode(document.root, hostId) as? BlockNode)?.inlineContent()
                if (inline != null) sliceInline(inline, localStart, localEnd).joinToString("") { nodeText(it) }
                else host.text.substring(localStart, localEnd)
            }.joinToString("\n")
        }
    }
}

internal fun fragmentText(fragment: MethodeEditorFragment): String = fragment.blocks.joinToString("\n") { nodeText(it) }

internal fun plainTextFragment(text: String): MethodeEditorFragment {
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

internal fun nodeText(node: RichTextNode): String = when (node) {
    is TextNode -> node.text
    is ChipNode -> node.label
    is CodeBlockNode -> node.content.joinToString("") { nodeText(it) }
    is TodoNode -> node.content.joinToString("") { nodeText(it) }
    is ToggleNode -> node.content.joinToString("") { nodeText(it) }
    is QuoteNode -> node.children.joinToString("\n") { nodeText(it) }
    is TableNode -> node.rows.joinToString("\n") { nodeText(it) }
    is dev.methode.editor.core.TableRow -> node.cells.joinToString("\t") { nodeText(it) }
    is TableCell -> node.blocks.joinToString("\n") { nodeText(it) }
    is DividerNode -> ""
    is ParagraphNode -> node.content.joinToString("") { nodeText(it) }
    is HeadingNode -> node.content.joinToString("") { nodeText(it) }
    is UnknownBlockNode -> "\uFFFC"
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
    is ExtensionTextNode -> content
    is TodoNode -> content
    is ToggleNode -> content
    else -> null
}

internal fun sliceInline(content: List<RichTextNode>, from: Int, to: Int): List<RichTextNode> {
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

internal fun findNode(node: RichTextNode, id: NodeId): RichTextNode? {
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
