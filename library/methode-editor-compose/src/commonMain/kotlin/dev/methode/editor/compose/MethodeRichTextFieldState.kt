package dev.methode.editor.compose

import androidx.compose.runtime.*
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import dev.methode.editor.core.*
import dev.methode.editor.format.json.CanonicalJsonFormat

/** The input surface is experimental until the device IME and accessibility matrix is verified. */
@RequiresOptIn(level = RequiresOptIn.Level.WARNING)
@Retention(AnnotationRetention.BINARY)
public annotation class ExperimentalMethodeRichTextApi

/** A single inline stream. Offsets use UTF-16; a chip occupies one offset. */
@ExperimentalMethodeRichTextApi
@Stable
public class MethodeRichTextFieldState internal constructor(internal val shared: SingleHostTextFieldState) {
    /** Input shortcut mode; changing it preserves the current session. */
    public var syntaxMode: EditorSyntaxMode
        get() = shared.controller.syntaxMode
        set(value) { shared.controller.syntaxMode = value }
    private var transientValue by mutableStateOf<TextFieldValue?>(null)
    private var transientRevision: Long = -1

    /** Current committed inline nodes. Newlines remain text inside this stream. */
    public val content: List<RichTextNode> get() = (shared.content.blocks.single() as ParagraphNode).content
    /** Directed selection, including the active IME composition when present. */
    public val selection: TextRange get() = inputValue.selection
    /** Whether undo is available. */
    public val canUndo: Boolean get() = shared.canUndo
    /** Whether redo is available. */
    public val canRedo: Boolean get() = shared.canRedo
    /** Whether the session allows changes. */
    public val editable: Boolean get() = shared.editable

    internal val inputValue: TextFieldValue get() {
        transientValue?.takeIf { transientRevision == shared.snapshot.revision }?.let { return it }
        val selection = shared.selection as EditorSelection.Text
        return TextFieldValue(editableMarkedText(content), TextRange(selection.anchor.offset, selection.head.offset))
    }

    internal fun onInput(value: TextFieldValue) {
        if (!editable) return
        if (value.composition != null) {
            // Keep preedit out of the canonical session and undo history. An external
            // selection/edit changes the revision and invalidates this projection.
            transientRevision = shared.snapshot.revision
            transientValue = value
        } else {
            transientValue = null
            shared.onValueChange(value)
        }
    }

    internal fun finishComposition() {
        val value = inputValue
        if (value.composition != null) onInput(value.copy(composition = null))
        transientValue = null
    }

    /** Changes the directed selection, committing any current preedit first. */
    public fun setSelection(selection: TextRange): DispatchResult {
        finishComposition()
        return shared.setSelection(EditorSelection.Text(
            TextPosition(basicTextHostId, selection.start), TextPosition(basicTextHostId, selection.end),
        ))
    }

    /** Inserts a chip, replacing the selection atomically. */
    public fun insertChip(chip: ChipDefinition): DispatchResult {
        finishComposition()
        return shared.insertChip(chip)
    }

    /** Toggles formatting on the selection or subsequent input. */
    public fun toggleMark(mark: Mark): DispatchResult {
        finishComposition()
        return shared.toggleMark(mark)
    }

    /** Applies a mark to all selected text, retaining the directed selection. */
    public fun applyMark(mark: Mark): DispatchResult { finishComposition(); return shared.setMark(mark, true) }

    /** Removes this mark type from selected text or subsequent input. */
    public fun removeMark(mark: Mark): DispatchResult { finishComposition(); return shared.setMark(mark, false) }

    /** Undoes a committed edit. */
    public fun undo(): DispatchResult { finishComposition(); return shared.undo() }
    /** Redoes an undone edit. */
    public fun redo(): DispatchResult { finishComposition(); return shared.redo() }
    /** Copies structured, HTML and plain-text representations. Plain text uses chip labels. */
    public fun copySelection(): MethodeEditorClipboardContent? { finishComposition(); return shared.copySelection() }
    /** Pastes supported inline content; block boundaries become newlines. */
    public fun paste(content: MethodeEditorClipboardContent): DispatchResult { finishComposition(); return shared.paste(content) }
    /** Installs an application clipboard adapter. Null restores the platform adapter. */
    public fun setClipboardAdapter(adapter: MethodeEditorClipboardAdapter?): Unit = shared.setClipboardAdapter(adapter)

    internal fun replaceSelection(text: String) {
        finishComposition()
        shared.controller.dispatch(EditorCommand.ReplaceText(text))
    }

    internal fun deleteRange(range: TextRange) {
        finishComposition()
        shared.controller.dispatch(EditorCommand.DeleteText(basicTextHostId, range.min, range.max))
    }
}

/** Creates composition-scoped state. Initial content is read once; use a Compose key to reset it. */
@ExperimentalMethodeRichTextApi
@Composable
public fun rememberMethodeRichTextFieldState(
    initialContent: List<RichTextNode> = emptyList(),
    chips: List<ChipDefinition> = emptyList(),
    clipboardCodec: ClipboardCodec? = CanonicalJsonFormat,
    markdownAutoformatEnabled: Boolean = true,
): MethodeRichTextFieldState {
    val document = remember {
        require(initialContent.all { it is TextNode || it is ChipNode }) { "Only text and chips are supported." }
        RichTextDocument(DocumentId("rich-text-field"), listOf(ParagraphNode(basicTextHostId, initialContent)))
    }
    val session = remember(document) {
        EditorSession.create(document, selection = EditorSelection.Text(TextPosition(basicTextHostId, 0), TextPosition(basicTextHostId, 0)))
    }
    val shared = remember(session, chips, clipboardCodec, markdownAutoformatEnabled) {
        SingleHostTextFieldState(EditorTextController(session, singleHost = true, markdownAutoformatEnabled = markdownAutoformatEnabled), chips, clipboardCodec)
    }
    DisposableEffect(shared) { onDispose(shared::dispose) }
    return remember(shared) { MethodeRichTextFieldState(shared) }
}
