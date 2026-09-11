package dev.methode.editor.core

/**
 * A logical UTF-16 position in the text content of a block. UTF-16 keeps the
 * contract compatible with Compose text fields, but positions inside a
 * surrogate pair are rejected. [pathHint] is never authoritative.
 */
public data class TextPosition(
    public val parentId: NodeId,
    public val offset: Int,
    public val pathHint: List<Int> = emptyList(),
)

/** Logical/document-order direction. It is independent of visual bidi direction. */
public enum class SelectionDirection { FORWARD, BACKWARD, COLLAPSED }

public data class ResolvedTextSelection(
    public val anchor: TextPosition,
    public val head: TextPosition,
    public val start: TextPosition,
    public val end: TextPosition,
    public val direction: SelectionDirection,
)

public typealias MarkType = TypeId

public sealed interface EditorSelection {
    public data class Text(public val anchor: TextPosition, public val head: TextPosition) : EditorSelection
    public data class Node(public val nodeId: NodeId) : EditorSelection
    public data class Blocks(public val blockIds: List<NodeId>) : EditorSelection
    public data object All : EditorSelection
}

public typealias TextSelection = EditorSelection.Text

public enum class EditorTransactionState { APPLIED, REJECTED }

public typealias TransactionState = EditorTransactionState

public enum class TransactionOrigin { LOCAL, REMOTE, SYSTEM }

public data class EditorTransaction(
    public val command: EditorCommand,
    public val baseRevision: Long,
    public val revision: Long,
    public val state: EditorTransactionState = EditorTransactionState.APPLIED,
    public val origin: TransactionOrigin = TransactionOrigin.LOCAL,
)

public data class Rejection(
    public val diagnostics: List<Diagnostic>,
    public val transaction: EditorTransaction? = null,
) {
    public val reason: Diagnostic get() = diagnostics.first()
    public val message: String get() = reason.message
}

public data class EditorSnapshot(
    public val document: RichTextDocument,
    public val selection: EditorSelection = EditorSelection.All,
    public val activeMarks: Set<MarkType> = emptySet(),
    public val revision: Long = 0L,
)

public data class EditorChange(
    public val transaction: EditorTransaction,
    public val snapshot: EditorSnapshot,
    public val changedNodeIds: Set<NodeId>,
    public val selectionChanged: Boolean,
    public val diagnostics: List<Diagnostic> = emptyList(),
)

public val EditorChange.selectionDiagnostics: List<Diagnostic>
    get() = diagnostics.filter { it.code == DiagnosticCode.SELECTION_FALLBACK }

public sealed interface DispatchResult {
    public data class Applied(public val change: EditorChange) : DispatchResult
    public data class Rejected(public val reason: Rejection) : DispatchResult
}

public typealias TransactionResult = DispatchResult
public typealias OperationResult = DispatchResult

public fun interface EditorSubscription {
    public fun close()
}

public typealias Subscription = EditorSubscription

/** Commands are values: applying one never mutates the input document. */
public sealed interface EditorCommand {
    public data class InsertText(
        public val text: String,
        public val position: TextPosition? = null,
        public val marks: List<Mark>? = null,
    ) : EditorCommand {
        public constructor(position: TextPosition, text: String) : this(text, position)
        public constructor(text: String, position: TextPosition?, marks: Set<Mark>) : this(text, position, marks.toList())
    }

    /** Replaces one resolved text range in one transaction. */
    public data class ReplaceText(
        public val text: String,
        public val from: TextPosition? = null,
        public val to: TextPosition? = null,
        public val marks: List<Mark>? = null,
    ) : EditorCommand {
        public constructor(from: TextPosition, to: TextPosition, text: String) : this(text, from, to)
    }

    /** Replaces a range while retaining the supplied inline marks. */
    public data class ReplaceInlineContent(
        public val content: List<RichTextNode>,
        public val from: TextPosition? = null,
        public val to: TextPosition? = null,
    ) : EditorCommand

    public data class DeleteText(
        public val from: TextPosition? = null,
        public val to: TextPosition? = null,
    ) : EditorCommand {
        public constructor(selection: EditorSelection.Text) : this(selection.anchor, selection.head)
        public constructor(parentId: NodeId, from: Int, to: Int) : this(
            TextPosition(parentId, from), TextPosition(parentId, to),
        )
    }

    public data class SplitBlock(
        public val blockId: NodeId,
        public val offset: Int? = null,
        public val newBlockId: NodeId = NodeId("${blockId.value}-split"),
    ) : EditorCommand {
        public constructor(position: TextPosition, newBlockId: NodeId = NodeId("${position.parentId.value}-split")) :
            this(position.parentId, position.offset, newBlockId)
    }

    public data class MergeBlock(
        public val blockId: NodeId,
        public val nextBlockId: NodeId? = null,
    ) : EditorCommand

    public data class InsertBlock(
        public val block: BlockNode,
        public val index: Int = Int.MAX_VALUE,
    ) : EditorCommand

    public data class DeleteBlock(public val blockId: NodeId) : EditorCommand

    public data class WrapList(
        public val blockIds: List<NodeId>,
        public val ordered: Boolean = false,
        public val listId: NodeId = NodeId("list-${blockIds.firstOrNull()?.value ?: "new"}"),
        public val itemIds: List<NodeId> = emptyList(),
    ) : EditorCommand {
        public constructor(blockId: NodeId, ordered: Boolean = false, listId: NodeId = NodeId("list-${blockId.value}")) :
            this(listOf(blockId), ordered, listId)
    }

    public data class LiftListItem(public val itemId: NodeId) : EditorCommand

    public data class ToggleMark(
        public val mark: Mark,
        public val selection: EditorSelection.Text? = null,
    ) : EditorCommand {
        public constructor(type: MarkType) : this(markForType(type) ?: markForTypeOrExtension(type))
    }

    public data class SetLink(
        public val href: String,
        public val title: String? = null,
        public val selection: EditorSelection.Text? = null,
    ) : EditorCommand

    public data class RemoveLink(public val selection: EditorSelection.Text? = null) : EditorCommand

    public data class SetHeadingLevel(
        public val blockId: NodeId,
        public val level: Int,
    ) : EditorCommand

    public data class SetBlockType(
        public val blockId: NodeId,
        public val type: TypeId,
        public val headingLevel: Int = 1,
        public val language: String? = null,
    ) : EditorCommand

    public data class SetSelection(public val selection: EditorSelection) : EditorCommand

    public data object Undo : EditorCommand
    public data object Redo : EditorCommand
}

public typealias EditorOperation = EditorCommand

public data class EditorCapabilities(
    public val editable: Boolean = true,
    public val canUndo: Boolean = true,
    public val canRedo: Boolean = true,
)

public class EditorSession private constructor(
    initial: EditorSnapshot,
    private val schema: CompiledSchema,
    private val constraints: EditorConstraints,
    private val policy: DocumentPolicy,
    private val capabilities: EditorCapabilities,
) {
    private var current: EditorSnapshot = initial
    private var closed: Boolean = false
    private val listeners = mutableListOf<(EditorChange) -> Unit>()
    private val undoStack = mutableListOf<HistoryEntry>()
    private val redoStack = mutableListOf<HistoryEntry>()
    private var historyGroup: HistoryGroup? = null

    public val snapshot: EditorSnapshot get() = current
    public val isClosed: Boolean get() = closed
    public val isEditable: Boolean get() = capabilities.editable
    public val canUndo: Boolean get() = capabilities.canUndo && undoStack.isNotEmpty()
    public val canRedo: Boolean get() = capabilities.canRedo && redoStack.isNotEmpty()

    public fun dispatch(command: EditorCommand): DispatchResult {
        return dispatch(command, TransactionOrigin.LOCAL)
    }

    /**
     * Applies a command with an explicit origin. Only LOCAL edits enter local
     * undo history; non-local edits clear the local stack to avoid restoring a
     * stale full-document snapshot over a remote/system change.
     */
    public fun dispatch(command: EditorCommand, origin: TransactionOrigin): DispatchResult {
        if (closed) return rejected(command, Diagnostic(DiagnosticCode.POLICY_REJECTED, "Editor session is closed."), origin)
        if (command !is EditorCommand.SetSelection && command !is EditorCommand.Undo && command !is EditorCommand.Redo && !capabilities.editable) {
            return rejected(command, Diagnostic(DiagnosticCode.POLICY_REJECTED, "Editor is read-only."), origin)
        }
        return when (command) {
            is EditorCommand.Undo -> undo(origin)
            is EditorCommand.Redo -> redo(origin)
            is EditorCommand.SetSelection -> setSelection(command, origin)
            else -> edit(command, origin)
        }
    }

    /** Ends a typing group without changing document or selection state. */
    public fun endHistoryGroup() {
        historyGroup = null
    }

    /**
     * Folds the most recent accepted transaction into the one before it.
     * Compose input rules use this when a committed keystroke is immediately
     * normalized into formatting or a structural block change.
     */
    public fun coalesceLastHistoryEntry() {
        if (undoStack.size < 2) return
        val last = undoStack.removeLast()
        val previous = undoStack.removeLast()
        undoStack += previous.copy(after = last.after)
        historyGroup = null
    }

    public fun subscribe(listener: (EditorChange) -> Unit): EditorSubscription {
        if (closed) return EditorSubscription { }
        listeners += listener
        var active = true
        return EditorSubscription {
            if (active) {
                active = false
                listeners.remove(listener)
            }
        }
    }

    public fun close() {
        if (closed) return
        closed = true
        listeners.clear()
    }

    private fun setSelection(command: EditorCommand.SetSelection, origin: TransactionOrigin): DispatchResult {
        val diagnostic = validateSelection(current.document, command.selection)
        if (diagnostic != null) return rejected(command, diagnostic, origin)
        if (selectionEquivalent(command.selection, current.selection)) return applied(
            command,
            current,
            emptySet(),
            false,
            false,
            EditorTransaction(command, current.revision, current.revision, origin = origin),
        )
        historyGroup = null
        val next = current.copy(
            selection = command.selection,
            activeMarks = (command.selection as? EditorSelection.Text)?.let {
                activeMarksForSelection(current.document, it, current.activeMarks)
            } ?: current.activeMarks,
            revision = current.revision + 1,
        )
        return commit(command, next, emptySet(), history = false, origin = origin)
    }

    private fun edit(command: EditorCommand, origin: TransactionOrigin): DispatchResult {
        val before = current
        when (command) {
            is EditorCommand.ToggleMark -> if (command.mark.type !in schema.marks) {
                return rejected(command, Diagnostic(DiagnosticCode.UNSUPPORTED_MARK, "Mark '${command.mark.type}' is not supported."), origin)
            }
            is EditorCommand.SetLink, is EditorCommand.RemoveLink -> if (BuiltInTypes.link !in schema.marks) {
                return rejected(command, Diagnostic(DiagnosticCode.UNSUPPORTED_MARK, "Links are not supported by the schema."), origin)
            }
            else -> Unit
        }
        val result = applyCommand(before, command)
        if (result is ApplyResult.Rejected) return rejected(command, result.diagnostic, origin)

        val fastTextEdit = canUseFastTextEditPath(command, result, before) &&
            schema === RichTextSchemas.compiled &&
            constraints == EditorConstraints() &&
            policy === AllowAllPolicy
        // The session invariant has already validated the previous snapshot. For a
        // default-schema single-host text edit, the command only changes that host;
        // constrained/custom-schema edits keep the full validation path below.
        val normalized = if (fastTextEdit) result.document else DocumentNormalizer.normalize(result.document, schema).document
        val validation = if (fastTextEdit) {
            ValidationResult(emptyList())
        } else {
            SchemaValidator.validate(normalized, schema, constraints, policy)
        }
        if (!validation.isValid) return rejected(command, validation.diagnostics, origin)
        val mapped = if (fastTextEdit) {
            SelectionMapping(result.selection)
        } else {
            mapSelection(result.selection, before.document, normalized)
        }
        val next = EditorSnapshot(
            document = normalized,
            selection = mapped.selection,
            activeMarks = result.activeMarks,
            revision = before.revision + 1,
        )
        val changed = if (fastTextEdit) result.changedNodeIds else changedNodeIds(before.document, normalized) + result.changedNodeIds
        return commit(command, next, changed, history = origin == TransactionOrigin.LOCAL, origin = origin, diagnostics = mapped.diagnostics)
    }

    private fun undo(origin: TransactionOrigin): DispatchResult {
        if (origin != TransactionOrigin.LOCAL) return rejected(EditorCommand.Undo, Diagnostic(DiagnosticCode.POLICY_REJECTED, "Undo is local-only."), origin)
        if (!capabilities.canUndo) return rejected(EditorCommand.Undo, Diagnostic(DiagnosticCode.POLICY_REJECTED, "Undo is disabled."))
        historyGroup = null
        val entry = undoStack.removeLastOrNull()
            ?: return rejected(EditorCommand.Undo, Diagnostic(DiagnosticCode.POLICY_REJECTED, "Nothing to undo."))
        redoStack += entry
        val before = current
        val restored = entry.before.copy(revision = before.revision + 1)
        return commit(EditorCommand.Undo, restored, changedNodeIds(before.document, restored.document), history = false, origin = origin)
    }

    private fun redo(origin: TransactionOrigin): DispatchResult {
        if (origin != TransactionOrigin.LOCAL) return rejected(EditorCommand.Redo, Diagnostic(DiagnosticCode.POLICY_REJECTED, "Redo is local-only."), origin)
        if (!capabilities.canRedo) return rejected(EditorCommand.Redo, Diagnostic(DiagnosticCode.POLICY_REJECTED, "Redo is disabled."))
        historyGroup = null
        val entry = redoStack.removeLastOrNull()
            ?: return rejected(EditorCommand.Redo, Diagnostic(DiagnosticCode.POLICY_REJECTED, "Nothing to redo."))
        undoStack += entry
        val before = current
        val restored = entry.after.copy(revision = before.revision + 1)
        return commit(EditorCommand.Redo, restored, changedNodeIds(before.document, restored.document), history = false, origin = origin)
    }

    private fun commit(
        command: EditorCommand,
        next: EditorSnapshot,
        changed: Set<NodeId>,
        history: Boolean,
        origin: TransactionOrigin = TransactionOrigin.LOCAL,
        diagnostics: List<Diagnostic> = emptyList(),
    ): DispatchResult {
        val before = current
        val transaction = EditorTransaction(command, before.revision, next.revision, origin = origin)
        current = next
        if (history) {
            val group = typingGroup(before, command, next)
            val beforeCaret = (before.selection as? EditorSelection.Text)
                ?.takeIf { it.anchor.sameLogicalPosition(it.head) }
                ?.anchor
            val joinsTyping = group != null && beforeCaret != null && historyGroup?.let {
                it.parentId == beforeCaret.parentId &&
                    it.caretOffset == beforeCaret.offset &&
                    it.marks == group.marks
            } == true
            if (joinsTyping && undoStack.isNotEmpty()) {
                undoStack[undoStack.lastIndex] = undoStack.last().copy(after = next)
            } else {
                undoStack += HistoryEntry(before, next)
            }
            historyGroup = group
            redoStack.clear()
        } else {
            historyGroup = null
            if (origin != TransactionOrigin.LOCAL) {
                val rebased = undoStack.map { rebaseHistoryEntry(it, command) }
                undoStack.clear()
                undoStack.addAll(rebased)
                redoStack.clear()
            }
        }
        return applied(command, next, changed, !selectionEquivalent(before.selection, next.selection), notify = true, transaction = transaction, diagnostics = diagnostics)
    }

    private fun applied(
        command: EditorCommand,
        snapshot: EditorSnapshot,
        changed: Set<NodeId>,
        selectionChanged: Boolean,
        notify: Boolean,
        transaction: EditorTransaction = EditorTransaction(command, snapshot.revision - 1, snapshot.revision),
        diagnostics: List<Diagnostic> = emptyList(),
    ): DispatchResult {
        val change = EditorChange(transaction, snapshot, changed, selectionChanged, diagnostics)
        if (notify) listeners.toList().forEach { it(change) }
        return DispatchResult.Applied(change)
    }

    private fun rebaseHistoryEntry(entry: HistoryEntry, remoteCommand: EditorCommand): HistoryEntry =
        HistoryEntry(
            before = rebaseHistorySnapshot(entry.before, remoteCommand),
            after = rebaseHistorySnapshot(entry.after, remoteCommand),
        )

    private fun rebaseHistorySnapshot(snapshot: EditorSnapshot, remoteCommand: EditorCommand): EditorSnapshot {
        if (remoteCommand is EditorCommand.SetSelection ||
            remoteCommand is EditorCommand.Undo ||
            remoteCommand is EditorCommand.Redo
        ) return snapshot
        val result = applyCommand(snapshot, remoteCommand)
        if (result is ApplyResult.Rejected) return snapshot
        val normalized = DocumentNormalizer.normalize(result.document, schema).document
        if (!SchemaValidator.validate(normalized, schema, constraints, policy).isValid) return snapshot
        val mapped = mapSelection(snapshot.selection, snapshot.document, normalized)
        return snapshot.copy(document = normalized, selection = mapped.selection)
    }

    private fun rejected(
        command: EditorCommand,
        diagnostic: Diagnostic,
        origin: TransactionOrigin = TransactionOrigin.LOCAL,
    ): DispatchResult = rejected(command, listOf(diagnostic), origin)

    private fun rejected(
        command: EditorCommand,
        diagnostics: List<Diagnostic>,
        origin: TransactionOrigin = TransactionOrigin.LOCAL,
    ): DispatchResult {
        val transaction = EditorTransaction(command, current.revision, current.revision, EditorTransactionState.REJECTED, origin)
        return DispatchResult.Rejected(Rejection(diagnostics, transaction))
    }

    public companion object {
        public fun create(
            document: RichTextDocument,
            schema: CompiledSchema = RichTextSchemas.compiled,
            constraints: EditorConstraints = EditorConstraints(),
            policy: DocumentPolicy = AllowAllPolicy,
            selection: EditorSelection = EditorSelection.All,
            activeMarks: Set<MarkType> = emptySet(),
            capabilities: EditorCapabilities = EditorCapabilities(),
        ): EditorSession {
            val normalized = DocumentNormalizer.normalize(document, schema).document
            val validation = SchemaValidator.validate(normalized, schema, constraints, policy)
            check(validation.isValid) { validation.diagnostics.joinToString { it.message } }
            check(validateSelection(normalized, selection) == null) { "Initial selection is invalid." }
            check(activeMarks.all { it in schema.marks }) { "Initial active marks are not supported by the schema." }
            return EditorSession(EditorSnapshot(normalized, selection, activeMarks.toSet(), 0L), schema, constraints, policy, capabilities)
        }

        public fun create(
            document: RichTextDocument,
            schema: RichTextSchema,
            constraints: EditorConstraints = EditorConstraints(),
            policy: DocumentPolicy = AllowAllPolicy,
            selection: EditorSelection = EditorSelection.All,
            activeMarks: Set<MarkType> = emptySet(),
            capabilities: EditorCapabilities = EditorCapabilities(),
        ): EditorSession = create(document, schema.compile().getOrThrow(), constraints, policy, selection, activeMarks, capabilities)
    }
}

private data class HistoryEntry(val before: EditorSnapshot, val after: EditorSnapshot)

private data class HistoryGroup(
    val parentId: NodeId,
    val caretOffset: Int,
    val marks: Set<MarkType>,
)

private fun typingGroup(
    before: EditorSnapshot,
    command: EditorCommand,
    after: EditorSnapshot,
): HistoryGroup? {
    val text = when (command) {
        is EditorCommand.InsertText -> command.text
        is EditorCommand.ReplaceText -> command.text
        else -> return null
    }
    if (text.isEmpty()) return null
    val oldCaret = (before.selection as? EditorSelection.Text)?.takeIf { it.anchor.sameLogicalPosition(it.head) }?.anchor ?: return null
    val requested = when (command) {
        is EditorCommand.InsertText -> command.position ?: oldCaret
        is EditorCommand.ReplaceText -> command.from ?: oldCaret
    }
    if (!requested.sameLogicalPosition(oldCaret)) return null
    val newCaret = (after.selection as? EditorSelection.Text)?.takeIf { it.anchor.sameLogicalPosition(it.head) }?.anchor ?: return null
    return HistoryGroup(newCaret.parentId, newCaret.offset, after.activeMarks)
}

/** Resolves offsets in logical document order; bidi layout does not change this order. */
public fun RichTextDocument.resolveTextSelection(selection: EditorSelection.Text): ResolvedTextSelection? {
    val range = resolveRange(this, selection) ?: return null
    val direction = when {
        selection.anchor.sameLogicalPosition(selection.head) -> SelectionDirection.COLLAPSED
        selection.anchor.sameLogicalPosition(range.start) -> SelectionDirection.FORWARD
        else -> SelectionDirection.BACKWARD
    }
    return ResolvedTextSelection(selection.anchor, selection.head, range.start, range.end, direction)
}

public fun RichTextDocument.selectionDirection(selection: EditorSelection.Text): SelectionDirection? =
    resolveTextSelection(selection)?.direction

private sealed interface ApplyResult {
    val document: RichTextDocument
    val selection: EditorSelection
    val activeMarks: Set<MarkType>
    val changedNodeIds: Set<NodeId>

    data class Success(
        override val document: RichTextDocument,
        override val selection: EditorSelection,
        override val activeMarks: Set<MarkType>,
        override val changedNodeIds: Set<NodeId> = emptySet(),
    ) : ApplyResult

    data class Rejected(val diagnostic: Diagnostic) : ApplyResult {
        override val document: RichTextDocument get() = error("Rejected operation has no document")
        override val selection: EditorSelection get() = error("Rejected operation has no selection")
        override val activeMarks: Set<MarkType> get() = error("Rejected operation has no marks")
        override val changedNodeIds: Set<NodeId> get() = emptySet()
    }
}

private fun applyCommand(snapshot: EditorSnapshot, command: EditorCommand): ApplyResult = when (command) {
    is EditorCommand.InsertText -> insertText(snapshot, command)
    is EditorCommand.ReplaceText -> replaceText(snapshot, command)
    is EditorCommand.ReplaceInlineContent -> replaceInlineContent(snapshot, command)
    is EditorCommand.DeleteText -> deleteText(snapshot, command)
    is EditorCommand.SplitBlock -> splitBlock(snapshot, command)
    is EditorCommand.MergeBlock -> mergeBlock(snapshot, command)
    is EditorCommand.InsertBlock -> insertBlock(snapshot, command)
    is EditorCommand.DeleteBlock -> deleteBlock(snapshot, command)
    is EditorCommand.WrapList -> wrapList(snapshot, command)
    is EditorCommand.LiftListItem -> liftListItem(snapshot, command)
    is EditorCommand.ToggleMark -> markCommand(snapshot, command.mark, command.selection, remove = null)
    is EditorCommand.SetLink -> markCommand(snapshot, Link(command.href, command.title), command.selection, remove = false)
    is EditorCommand.RemoveLink -> markCommand(snapshot, Link("removed"), command.selection, remove = true)
    is EditorCommand.SetHeadingLevel -> setHeadingLevel(snapshot, command)
    is EditorCommand.SetBlockType -> setBlockType(snapshot, command)
    is EditorCommand.Undo, is EditorCommand.Redo, is EditorCommand.SetSelection ->
        ApplyResult.Rejected(Diagnostic(DiagnosticCode.POLICY_REJECTED, "Command is handled by the session."))
}

private fun insertText(snapshot: EditorSnapshot, command: EditorCommand.InsertText): ApplyResult {
    if (command.text.isEmpty()) return ApplyResult.Success(snapshot.document, snapshot.selection, snapshot.activeMarks)
    val selection = command.position?.let { EditorSelection.Text(it, it) }
        ?: (snapshot.selection as? EditorSelection.Text)
        ?: return reject("Insert text requires a text selection.")
    validateSelection(snapshot.document, selection)?.let { return reject(it) }
    val range = resolveRange(snapshot.document, selection) ?: return reject("Text selection does not resolve.")
    val marks = command.marks ?: snapshot.activeMarks.mapNotNull(::markForType)
    val replaced = replaceRange(snapshot.document, range, command.text, marks)
    val caret = TextPosition(range.start.parentId, range.start.offset + command.text.length)
    return ApplyResult.Success(replaced, EditorSelection.Text(caret, caret), marks.map(Mark::type).toSet(), setOf(range.start.parentId, range.end.parentId))
}

private fun replaceText(snapshot: EditorSnapshot, command: EditorCommand.ReplaceText): ApplyResult {
    if ((command.from == null) != (command.to == null)) return reject("Replace range must contain both endpoints.")
    val selection = if (command.from != null && command.to != null) {
        EditorSelection.Text(command.from, command.to)
    } else snapshot.selection as? EditorSelection.Text
        ?: return reject("Replace text requires a text selection.")
    validateSelection(snapshot.document, selection)?.let { return reject(it) }
    val range = resolveRange(snapshot.document, selection) ?: return reject("Text selection does not resolve.")
    val marks = command.marks ?: snapshot.activeMarks.mapNotNull(::markForType)
    val document = replaceRange(snapshot.document, range, command.text, marks)
    val caret = TextPosition(range.start.parentId, range.start.offset + command.text.length)
    return ApplyResult.Success(
        document = document,
        selection = EditorSelection.Text(caret, caret),
        activeMarks = marks.map(Mark::type).toSet(),
        changedNodeIds = setOf(range.start.parentId, range.end.parentId),
    )
}

private fun replaceInlineContent(snapshot: EditorSnapshot, command: EditorCommand.ReplaceInlineContent): ApplyResult {
    if ((command.from == null) != (command.to == null)) return reject("Replace range must contain both endpoints.")
    if (command.content.any { it !is TextNode && it !is ChipNode }) return reject("Only supported inline content can be pasted.")
    val selection = if (command.from != null && command.to != null) {
        EditorSelection.Text(command.from, command.to)
    } else snapshot.selection as? EditorSelection.Text
        ?: return reject("Replace inline content requires a text selection.")
    validateSelection(snapshot.document, selection)?.let { return reject(it) }
    val range = resolveRange(snapshot.document, selection) ?: return reject("Text selection does not resolve.")
    val deleted = replaceRange(snapshot.document, range, "", emptyList())
    val merged = if (range.start.parentId != range.end.parentId) {
        mergeAdjacentTextBlocks(deleted, range.start.parentId, range.end.parentId) ?: deleted
    } else deleted
    val inserted = mapTextHosts(merged) { host ->
        if (host.id != range.start.parentId) host
        else host.copy(content = insertInlineNodes(host.content, range.start.offset, command.content))
    }
    val length = command.content.sumOf(::inlineLength)
    val caret = TextPosition(range.start.parentId, range.start.offset + length)
    return ApplyResult.Success(
        inserted,
        EditorSelection.Text(caret, caret),
        command.content.filterIsInstance<TextNode>().flatMap { it.marks }.map { it.type }.toSet(),
        setOf(range.start.parentId, range.end.parentId),
    )
}

private fun deleteText(snapshot: EditorSnapshot, command: EditorCommand.DeleteText): ApplyResult {
    if ((command.from == null) != (command.to == null)) return reject("Delete range must contain both endpoints.")
    val selection = if (command.from != null && command.to != null) {
        EditorSelection.Text(command.from, command.to)
    } else snapshot.selection as? EditorSelection.Text
    if (selection == null) return reject("Delete text requires a text selection.")
    validateSelection(snapshot.document, selection)?.let { return reject(it) }
    val range = resolveRange(snapshot.document, selection) ?: return reject("Text selection does not resolve.")
    if (range.start.sameLogicalPosition(range.end)) return ApplyResult.Success(snapshot.document, snapshot.selection, snapshot.activeMarks)
    val replaced = replaceRange(snapshot.document, range, "", emptyList())
    val document = if (range.start.parentId != range.end.parentId) {
        mergeAdjacentTextBlocks(replaced, range.start.parentId, range.end.parentId) ?: replaced
    } else replaced
    val caret = TextPosition(range.start.parentId, range.start.offset)
    return ApplyResult.Success(document, EditorSelection.Text(caret, caret), emptySet(), setOf(range.start.parentId, range.end.parentId))
}

private fun splitBlock(snapshot: EditorSnapshot, command: EditorCommand.SplitBlock): ApplyResult {
    val block = findNode(snapshot.document.root, command.blockId)
    val host = block as? ParagraphNode ?: block as? HeadingNode ?: block as? CodeBlockNode
        ?: return reject("Only editable text blocks can be split.", command.blockId)
    val offset = command.offset ?: (snapshot.selection as? EditorSelection.Text)?.let {
        if (it.anchor.parentId == command.blockId && it.anchor.sameLogicalPosition(it.head)) it.anchor.offset else null
    } ?: return reject("Split block requires a caret position.", command.blockId)
    val hostContent = inlineContent(host) ?: return reject("Only editable text blocks can be split.", command.blockId)
    val text = inlineText(hostContent)
    if (offset !in 0..text.length) return reject("Split offset is outside the block.", command.blockId)
    if (!isTextBoundary(text, offset)) return reject(Diagnostic(
        DiagnosticCode.INVALID_TEXT_BOUNDARY,
        "Split offset must not be inside a surrogate pair.",
        nodeId = command.blockId,
    ))
    if (findNode(snapshot.document.root, command.newBlockId) != null) return reject("New block ID already exists.", command.newBlockId)
    val (left, right) = splitInline(hostContent, offset)
    val newBlock: BlockNode = when (host) {
        is ParagraphNode -> ParagraphNode(command.newBlockId, right)
        is HeadingNode -> HeadingNode(command.newBlockId, host.level, right)
        is CodeBlockNode -> CodeBlockNode(command.newBlockId, right, host.language)
        else -> error("unreachable")
    }
    val document = insertAfter(snapshot.document, command.blockId, newBlock) { updated ->
        when (updated) {
            is ParagraphNode -> updated.copy(content = left)
            is HeadingNode -> updated.copy(content = left)
            is CodeBlockNode -> updated.copy(content = left)
            else -> updated
        }
    } ?: return reject("Block is not in an editable container.", command.blockId)
    val caret = TextPosition(command.newBlockId, 0)
    return ApplyResult.Success(document, EditorSelection.Text(caret, caret), emptySet(), setOf(command.blockId, command.newBlockId))
}

private fun mergeBlock(snapshot: EditorSnapshot, command: EditorCommand.MergeBlock): ApplyResult {
    val first = findNode(snapshot.document.root, command.blockId) as? BlockNode
        ?: return reject("Block was not found.", command.blockId)
    val firstContent = inlineContent(first) ?: return reject("Only text blocks can be merged.", first.id)
    val secondId = command.nextBlockId ?: adjacentTextBlockId(snapshot.document, first.id)
        ?: return reject("There is no following block.", command.blockId)
    val second = findNode(snapshot.document.root, secondId) as? BlockNode
        ?: return reject("Following block was not found.", secondId)
    val secondContent = inlineContent(second) ?: return reject("Only text blocks can be merged.", second.id)
    if (second.id == first.id) return reject("A block cannot be merged with itself.", second.id)
    val document = mergeAdjacentTextBlocks(snapshot.document, first.id, second.id)
        ?: return reject("Only adjacent blocks can be merged.", second.id)
    val caret = TextPosition(first.id, inlineText(firstContent).length)
    return ApplyResult.Success(document, EditorSelection.Text(caret, caret), emptySet(), setOf(first.id, second.id))
}

private fun insertBlock(snapshot: EditorSnapshot, command: EditorCommand.InsertBlock): ApplyResult {
    if (findNode(snapshot.document.root, command.block.id) != null) return reject("Block ID already exists.", command.block.id)
    val content = snapshot.document.root.content.toMutableList()
    val index = command.index.coerceIn(0, content.size)
    content.add(index, command.block)
    val host = firstTextHost(command.block)
    val selection = host?.let { TextPosition(it.id, 0) }?.let { EditorSelection.Text(it, it) } ?: EditorSelection.Node(command.block.id)
    return ApplyResult.Success(snapshot.document.copy(root = DocumentNode(content)), selection, emptySet(), setOf(command.block.id))
}

private fun deleteBlock(snapshot: EditorSnapshot, command: EditorCommand.DeleteBlock): ApplyResult {
    val index = snapshot.document.root.content.indexOfFirst { (it as? IdentifiedNode)?.id == command.blockId }
    if (index < 0) return reject("Block was not found.", command.blockId)
    val content = snapshot.document.root.content.toMutableList()
    content.removeAt(index)
    val document = snapshot.document.copy(root = DocumentNode(content))
    return ApplyResult.Success(document, snapshot.selection, snapshot.activeMarks, setOf(command.blockId))
}

private fun wrapList(snapshot: EditorSnapshot, command: EditorCommand.WrapList): ApplyResult {
    if (command.blockIds.isEmpty()) return reject("A list needs at least one block.")
    val content = snapshot.document.root.content.toMutableList()
    val indices = command.blockIds.map { id -> content.indexOfFirst { (it as? IdentifiedNode)?.id == id } }
    if (indices.any { it < 0 } || indices != (indices.minOrNull()!!..indices.maxOrNull()!!).toList()) return reject("List blocks must be adjacent.")
    if (findNode(snapshot.document.root, command.listId) != null) return reject("List ID already exists.", command.listId)
    val itemIds = if (command.itemIds.isEmpty()) command.blockIds.mapIndexed { index, id -> NodeId("${command.listId.value}-item-$index") } else command.itemIds
    if (itemIds.size != command.blockIds.size || itemIds.toSet().size != itemIds.size || itemIds.any { findNode(snapshot.document.root, it) != null }) return reject("List item IDs must be unique.")
    val blocks = indices.map { content[it] as? BlockNode ?: return reject("Only blocks can be wrapped.") }
    val items = blocks.mapIndexed { index, block -> ListItemNode(itemIds[index], listOf(block)) }
    val list: BlockNode = if (command.ordered) OrderedListNode(command.listId, items) else BulletListNode(command.listId, items)
    val first = indices.first()
    repeat(indices.size) { content.removeAt(first) }
    content.add(first, list)
    val firstHost = firstTextHost(blocks.first())
    val selection = firstHost?.let { TextPosition(it.id, 0) }?.let { EditorSelection.Text(it, it) } ?: EditorSelection.Node(command.listId)
    return ApplyResult.Success(snapshot.document.copy(root = DocumentNode(content)), selection, emptySet(), command.blockIds.toSet() + command.listId + itemIds)
}

private fun liftListItem(snapshot: EditorSnapshot, command: EditorCommand.LiftListItem): ApplyResult {
    val listIndex = snapshot.document.root.content.indexOfFirst { node ->
        when (node) {
            is BulletListNode -> node.items.any { it.id == command.itemId }
            is OrderedListNode -> node.items.any { it.id == command.itemId }
            else -> false
        }
    }
    if (listIndex < 0) return reject("List item was not found.", command.itemId)
    val list = snapshot.document.root.content[listIndex]
    val items = when (list) {
        is BulletListNode -> list.items
        is OrderedListNode -> list.items
        else -> emptyList()
    }
    val item = items.first { it.id == command.itemId }
    val remaining = items.filterNot { it.id == command.itemId }
    val content = snapshot.document.root.content.toMutableList()
    if (remaining.isEmpty()) content.removeAt(listIndex) else content[listIndex] = when (list) {
        is BulletListNode -> list.copy(items = remaining)
        is OrderedListNode -> list.copy(items = remaining)
        else -> list
    }
    content.addAll(listIndex, item.content)
    val host = item.content.asSequence().mapNotNull(::firstTextHost).firstOrNull()
    val selection = host?.let { TextPosition(it.id, 0) }?.let { EditorSelection.Text(it, it) } ?: EditorSelection.Node(item.id)
    return ApplyResult.Success(snapshot.document.copy(root = DocumentNode(content)), selection, emptySet(), setOf(command.itemId, (list as IdentifiedNode).id) + item.content.mapNotNull { (it as? IdentifiedNode)?.id })
}

private fun markCommand(
    snapshot: EditorSnapshot,
    mark: Mark,
    explicitSelection: EditorSelection.Text?,
    remove: Boolean?,
): ApplyResult {
    val selection = explicitSelection ?: (snapshot.selection as? EditorSelection.Text)
    if (selection == null) return reject("Mark command requires a text selection.")
    validateSelection(snapshot.document, selection)?.let { return reject(it) }
    val range = resolveRange(snapshot.document, selection) ?: return reject("Text selection does not resolve.")
    if (mark is Link && remove != true && (mark.href.isBlank() || mark.href.any { it.code < 0x20 })) return reject("Link href is invalid.")
    if (range.start.sameLogicalPosition(range.end)) {
        val type = mark.type
        val active = snapshot.activeMarks.toMutableSet()
        if (remove == true || (remove == null && type in active)) active.remove(type) else active.add(type)
        return ApplyResult.Success(snapshot.document, snapshot.selection, active)
    }
    val shouldRemove = remove ?: rangeHasMark(snapshot.document, range, mark.type)
    val document = mapTextHosts(snapshot.document) { host ->
        val bounds = range.localBounds(host.id) ?: return@mapTextHosts host
        host.copy(content = applyMark(host.content, bounds.first, bounds.second, mark, shouldRemove))
    }
        val nextActiveMarks = if (remove == true || shouldRemove) {
            activeMarksForSelection(document, selection, snapshot.activeMarks) - mark.type
        } else {
            activeMarksForSelection(document, selection, snapshot.activeMarks) + mark.type
        }
        return ApplyResult.Success(document, selection, nextActiveMarks)
}

private fun setHeadingLevel(snapshot: EditorSnapshot, command: EditorCommand.SetHeadingLevel): ApplyResult {
    val node = topLevelBlock(snapshot.document, command.blockId) as? HeadingNode
        ?: return reject("Heading was not found.", command.blockId)
    if (command.level !in 1..6) return reject("Heading level must be between 1 and 6.", command.blockId)
    val document = snapshot.document.copy(root = DocumentNode(snapshot.document.root.content.map {
        if ((it as? IdentifiedNode)?.id == node.id) node.copy(level = command.level) else it
    }))
    return ApplyResult.Success(document, snapshot.selection, snapshot.activeMarks, if (node.level == command.level) emptySet() else setOf(node.id))
}

private fun setBlockType(snapshot: EditorSnapshot, command: EditorCommand.SetBlockType): ApplyResult {
    val current = topLevelBlock(snapshot.document, command.blockId)
        ?: return reject("Block was not found.", command.blockId)
    val content = inlineContent(current) ?: return reject("Block does not contain editable text.", command.blockId)
    val replacement: BlockNode = when (command.type) {
        BuiltInTypes.paragraph -> ParagraphNode(current.id, content)
        BuiltInTypes.heading -> HeadingNode(current.id, command.headingLevel.coerceIn(1, 6), content)
        BuiltInTypes.codeBlock -> CodeBlockNode(current.id, content, command.language)
        else -> return reject("Unsupported built-in block type '${command.type}'.", command.blockId)
    }
    if (replacement.type == current.type && replacement == current) return ApplyResult.Success(snapshot.document, snapshot.selection, snapshot.activeMarks)
    val root = snapshot.document.root.content.map { node ->
        if ((node as? IdentifiedNode)?.id == current.id) replacement else node
    }
    return ApplyResult.Success(
        snapshot.document.copy(root = DocumentNode(root)),
        snapshot.selection,
        snapshot.activeMarks,
        setOf(command.blockId),
    )
}

private data class TextRange(val start: TextPosition, val end: TextPosition, val hosts: List<TextHost>) {
    fun localBounds(id: NodeId): Pair<Int, Int>? {
        val start = if (start.parentId == id) start.offset else if (hosts.indexOfFirst { it.id == start.parentId } < hosts.indexOfFirst { it.id == id }) 0 else null
        val end = if (end.parentId == id) end.offset else if (hosts.indexOfFirst { it.id == end.parentId } > hosts.indexOfFirst { it.id == id }) Int.MAX_VALUE else null
        return if (start != null && end != null) start to end else null
    }
}

/** A logical editable host inside a document, independent of any UI text field. */
public data class TextHost(
    public val id: NodeId,
    public val content: List<RichTextNode>,
)

private fun resolveRange(document: RichTextDocument, selection: EditorSelection.Text): TextRange? {
    val hosts = textHosts(document.root)
    if (hosts.none { it.id == selection.anchor.parentId } || hosts.none { it.id == selection.head.parentId }) return null
    if (listOf(selection.anchor, selection.head).any { position ->
            val text = inlineText(hosts.first { it.id == position.parentId }.content)
            position.offset !in 0..text.length || !isTextBoundary(text, position.offset)
        }) return null
    val anchorIndex = hosts.indexOfFirst { it.id == selection.anchor.parentId }
    val headIndex = hosts.indexOfFirst { it.id == selection.head.parentId }
    val anchor = selection.anchor
    val head = selection.head
    val ordered = anchorIndex < headIndex || anchorIndex == headIndex && anchor.offset <= head.offset
    val start = if (ordered) anchor else head
    val end = if (ordered) head else anchor
    return TextRange(start, end, hosts)
}

private fun replaceRange(document: RichTextDocument, range: TextRange, replacement: String, marks: List<Mark>): RichTextDocument {
    if (range.start.parentId == range.end.parentId) {
        val index = document.root.content.indexOfFirst { (it as? IdentifiedNode)?.id == range.start.parentId }
        val block = document.root.content.getOrNull(index) as? BlockNode
        val content = block?.let(::inlineContent)
        if (block != null && content != null) {
            val (from, to) = range.localBounds(block.id) ?: return document
            val nextContent = if (from == to && replacement.isNotEmpty()) {
                insertInline(content, from, replacement, marks)
            } else {
                deleteInline(content, from, to).let {
                    if (from == range.start.offset && replacement.isNotEmpty()) insertInline(it, from, replacement, marks) else it
                }
            }
            if (nextContent != content) {
                val nextRoot = document.root.content.toMutableList()
                nextRoot[index] = copyInlineBlock(block, nextContent)
                return document.copy(root = DocumentNode(nextRoot))
            }
            return document
        }
    }
    return mapTextHosts(document) { host ->
        val bounds = range.localBounds(host.id) ?: return@mapTextHosts host
        val (from, to) = bounds
        val content = if (from == to && replacement.isNotEmpty()) insertInline(host.content, from, replacement, marks)
        else deleteInline(host.content, from, to).let { if (host.id == range.start.parentId && from == range.start.offset && replacement.isNotEmpty()) insertInline(it, from, replacement, marks) else it }
        host.copy(content = content)
    }
}

private fun canUseFastTextEditPath(
    command: EditorCommand,
    result: ApplyResult,
    before: EditorSnapshot,
): Boolean {
    val success = result as? ApplyResult.Success ?: return false
    if (success.changedNodeIds.size != 1) return false
    val selection = success.selection as? EditorSelection.Text ?: return false
    if (selection.anchor.parentId != selection.head.parentId) return false
    return when (command) {
        is EditorCommand.InsertText -> {
            val insertion = command.position?.let { EditorSelection.Text(it, it) }
                ?: (before.selection as? EditorSelection.Text)
            command.text.isNotEmpty() && command.marks == null && before.activeMarks.isEmpty() &&
                insertion?.anchor == insertion?.head
        }
        is EditorCommand.ReplaceText -> false
        is EditorCommand.DeleteText -> false
        else -> false
    }
}

private fun mapTextHosts(document: RichTextDocument, update: (TextHost) -> TextHost): RichTextDocument =
    document.copy(root = mapNode(document.root) { node ->
        when (node) {
            is ParagraphNode -> update(TextHost(node.id, node.content)).let { copyInlineBlock(node, it.content) }
            is HeadingNode -> update(TextHost(node.id, node.content)).let { copyInlineBlock(node, it.content) }
            is CodeBlockNode -> update(TextHost(node.id, node.content)).let { copyInlineBlock(node, it.content) }
            else -> node
        }
    } as DocumentNode)

private fun mapNode(node: RichTextNode, transform: (RichTextNode) -> RichTextNode): RichTextNode {
    val children = when (node) {
        is DocumentNode -> node.copy(content = node.content.map { mapNode(it, transform) })
        is ParagraphNode -> node
        is HeadingNode -> node
        is CodeBlockNode -> node
        is BulletListNode -> node.copy(items = node.items.map { mapNode(it, transform) as ListItemNode })
        is OrderedListNode -> node.copy(items = node.items.map { mapNode(it, transform) as ListItemNode })
        is ListItemNode -> node.copy(content = node.content.map { mapNode(it, transform) })
        is TextNode, is UnknownNode -> node
        else -> node
    }
    return transform(children)
}

private fun insertAfter(
    document: RichTextDocument,
    id: NodeId,
    replacement: BlockNode,
    update: (BlockNode) -> BlockNode,
): RichTextDocument? {
    fun rewrite(content: List<RichTextNode>): List<RichTextNode>? {
        val result = mutableListOf<RichTextNode>()
        for ((index, node) in content.withIndex()) {
            if (node is BlockNode && node.id == id) {
                result += update(node)
                result += replacement
                return result + content.drop(result.size - 1)
            }
            val nested = when (node) {
                is ListItemNode -> rewrite(node.content)?.let { node.copy(content = it) }
                is BulletListNode -> node.items.mapNotNull { item ->
                    rewrite(item.content)?.let { item.copy(content = it) }
                }.firstOrNull()?.let { updated ->
                    node.copy(items = node.items.map { item -> if (item.id == updated.id) updated else item })
                }
                is OrderedListNode -> node.items.mapNotNull { item ->
                    rewrite(item.content)?.let { item.copy(content = it) }
                }.firstOrNull()?.let { updated ->
                    node.copy(items = node.items.map { item -> if (item.id == updated.id) updated else item })
                }
                else -> null
            }
            if (nested != null) return result + nested + content.drop(index + 1)
            result += node
        }
        return null
    }
    val root = rewrite(document.root.content) ?: return null
    return document.copy(root = DocumentNode(root))
}

private fun inlineContent(node: BlockNode): List<RichTextNode>? = when (node) {
    is ParagraphNode -> node.content
    is HeadingNode -> node.content
    is CodeBlockNode -> node.content
    else -> null
}

private fun copyInlineBlock(node: BlockNode, content: List<RichTextNode>): BlockNode = when (node) {
    is ParagraphNode -> node.copy(content = content)
    is HeadingNode -> node.copy(content = content)
    is CodeBlockNode -> node.copy(content = content)
    else -> node
}

private fun topLevelBlock(document: RichTextDocument, id: NodeId): BlockNode? = document.root.content.firstOrNull { (it as? BlockNode)?.id == id } as? BlockNode

private fun adjacentTextBlockId(document: RichTextDocument, id: NodeId): NodeId? {
    fun find(content: List<RichTextNode>): NodeId? {
        val index = content.indexOfFirst { (it as? IdentifiedNode)?.id == id }
        if (index >= 0) return content.getOrNull(index + 1)
            ?.let { node -> if (inlineContent(node as? BlockNode ?: return@let null) != null) (node as IdentifiedNode).id else null }
        content.forEach { node ->
            val nested = when (node) {
                is ListItemNode -> find(node.content)
                is BulletListNode -> node.items.firstNotNullOfOrNull { find(it.content) }
                is OrderedListNode -> node.items.firstNotNullOfOrNull { find(it.content) }
                else -> null
            }
            if (nested != null) return nested
        }
        return null
    }
    return find(document.root.content)
}

private fun mergeAdjacentTextBlocks(
    document: RichTextDocument,
    firstId: NodeId,
    secondId: NodeId,
): RichTextDocument? {
    fun rewrite(content: List<RichTextNode>): Pair<List<RichTextNode>, Boolean> {
        val firstIndex = content.indexOfFirst { (it as? IdentifiedNode)?.id == firstId }
        val secondIndex = content.indexOfFirst { (it as? IdentifiedNode)?.id == secondId }
        if (firstIndex >= 0 && secondIndex == firstIndex + 1) {
            val first = content[firstIndex] as? BlockNode
            val second = content[secondIndex] as? BlockNode
            val firstContent = first?.let(::inlineContent)
            val secondContent = second?.let(::inlineContent)
            if (first != null && second != null && firstContent != null && secondContent != null) {
                val result = content.toMutableList()
                result[firstIndex] = copyInlineBlock(first, firstContent + secondContent)
                result.removeAt(secondIndex)
                return result to true
            }
        }
        content.forEachIndexed { index, node ->
            val replacement: RichTextNode? = when (node) {
                is ListItemNode -> rewrite(node.content).let { (updated, changed) ->
                    if (changed) node.copy(content = updated) else null
                }
                is BulletListNode -> {
                    val itemIndex = node.items.indexOfFirst { item ->
                        rewrite(item.content).second
                    }
                    if (itemIndex < 0) null else {
                        val item = node.items[itemIndex]
                        val updated = rewrite(item.content).first
                        node.copy(items = node.items.toMutableList().also {
                            it[itemIndex] = item.copy(content = updated)
                        })
                    }
                }
                is OrderedListNode -> {
                    val itemIndex = node.items.indexOfFirst { item ->
                        rewrite(item.content).second
                    }
                    if (itemIndex < 0) null else {
                        val item = node.items[itemIndex]
                        val updated = rewrite(item.content).first
                        node.copy(items = node.items.toMutableList().also {
                            it[itemIndex] = item.copy(content = updated)
                        })
                    }
                }
                else -> null
            }
            if (replacement != null) {
                val result = content.toMutableList()
                result[index] = replacement
                return result to true
            }
        }
        return content to false
    }
    val (content, changed) = rewrite(document.root.content)
    return if (changed) document.copy(root = DocumentNode(content)) else null
}

private fun findNode(node: RichTextNode, id: NodeId): RichTextNode? {
    if ((node as? IdentifiedNode)?.id == id) return node
    return when (node) {
        is DocumentNode -> node.content.firstNotNullOfOrNull { findNode(it, id) }
        is BulletListNode -> node.items.firstNotNullOfOrNull { findNode(it, id) }
        is OrderedListNode -> node.items.firstNotNullOfOrNull { findNode(it, id) }
        is ListItemNode -> node.content.firstNotNullOfOrNull { findNode(it, id) }
        else -> null
    }
}

private fun firstTextHost(node: RichTextNode): IdentifiedNode? = when (node) {
    is ParagraphNode -> node
    is HeadingNode -> node
    is CodeBlockNode -> node
    is ListItemNode -> node.content.firstNotNullOfOrNull(::firstTextHost)
    else -> null
}

private fun textHosts(node: RichTextNode): List<TextHost> = when (node) {
    is DocumentNode -> node.content.flatMap(::textHosts)
    is ParagraphNode -> listOf(TextHost(node.id, node.content))
    is HeadingNode -> listOf(TextHost(node.id, node.content))
    is CodeBlockNode -> listOf(TextHost(node.id, node.content))
    is BulletListNode -> node.items.flatMap(::textHosts)
    is OrderedListNode -> node.items.flatMap(::textHosts)
    is ListItemNode -> node.content.flatMap(::textHosts)
    else -> emptyList()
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

private fun inlineLength(node: RichTextNode): Int = when (node) {
    is TextNode -> node.text.length
    is ChipNode -> 1
    else -> 0
}

private fun splitInline(content: List<RichTextNode>, offset: Int): Pair<List<RichTextNode>, List<RichTextNode>> {
    var cursor = 0
    val left = mutableListOf<RichTextNode>()
    val right = mutableListOf<RichTextNode>()
    content.forEach { node ->
        if (node !is TextNode) {
            if (offset <= cursor) right += node else left += node
            cursor += inlineLength(node)
            return@forEach
        }
        val next = cursor + node.text.length
        when {
            offset <= cursor -> right += node
            offset >= next -> left += node
            else -> {
                left += node.copy(text = node.text.substring(0, offset - cursor))
                right += node.copy(text = node.text.substring(offset - cursor))
            }
        }
        cursor = next
    }
    return left to right
}

private fun insertInline(content: List<RichTextNode>, offset: Int, text: String, marks: List<Mark>): List<RichTextNode> {
    val (left, right) = splitInline(content, offset)
    return left + TextNode(text, marks) + right
}

private fun insertInlineNodes(content: List<RichTextNode>, offset: Int, nodes: List<RichTextNode>): List<RichTextNode> {
    val (left, right) = splitInline(content, offset)
    return left + nodes + right
}

private fun deleteInline(content: List<RichTextNode>, from: Int, to: Int): List<RichTextNode> {
    if (to == Int.MAX_VALUE) return splitInline(content, from).first
    val (left, tail) = splitInline(content, from)
    val (_, right) = splitInline(tail, (to - from).coerceAtLeast(0))
    return left + right
}

private fun applyMark(content: List<RichTextNode>, from: Int, to: Int, mark: Mark, remove: Boolean): List<RichTextNode> {
    val effectiveTo = if (to == Int.MAX_VALUE) inlineText(content).length else to
    val result = mutableListOf<RichTextNode>()
    var cursor = 0
    content.forEach { node ->
        if (node !is TextNode) {
            result += node
            cursor += inlineLength(node)
            return@forEach
        }
        val end = cursor + node.text.length
        if (end <= from || cursor >= effectiveTo) result += node
        else {
            val pieces = listOf(
                node.text.substring(0, (from - cursor).coerceIn(0, node.text.length)),
                node.text.substring((from - cursor).coerceIn(0, node.text.length), (effectiveTo - cursor).coerceIn(0, node.text.length)),
                node.text.substring((effectiveTo - cursor).coerceIn(0, node.text.length)),
            )
            pieces.forEachIndexed { index, value ->
                if (value.isNotEmpty()) {
                    val marks = node.marks.toMutableList()
                    if (index == 1) {
                        if (remove) marks.removeAll { it.type == mark.type } else {
                            marks.removeAll { it.type == mark.type }
                            marks += mark
                        }
                    }
                    result += TextNode(value, marks)
                }
            }
        }
        cursor = end
    }
    return result
}

private fun activeMarksForSelection(
    document: RichTextDocument,
    selection: EditorSelection.Text,
    fallback: Set<MarkType>,
): Set<MarkType> {
    val range = resolveRange(document, selection) ?: return fallback
    if (range.start.sameLogicalPosition(range.end)) {
        val host = range.hosts.firstOrNull { it.id == range.start.parentId } ?: return fallback
        var cursor = 0
        var before: Set<MarkType>? = null
        var after: Set<MarkType>? = null
        host.content.forEach { node ->
            val length = inlineLength(node)
            val end = cursor + length
            if (node is TextNode) {
                val marks = node.marks.mapTo(linkedSetOf(), Mark::type)
                if (range.start.offset > cursor && range.start.offset <= end) before = marks
                if (range.start.offset == cursor && after == null) after = marks
            }
            cursor = end
        }
        return before ?: after ?: fallback
    }

    var common: Set<MarkType>? = null
    range.hosts.forEach { host ->
        val bounds = range.localBounds(host.id) ?: return@forEach
        var cursor = 0
        host.content.forEach { node ->
            val end = cursor + inlineLength(node)
            if (node is TextNode && end > bounds.first && cursor < bounds.second) {
                val marks = node.marks.mapTo(linkedSetOf(), Mark::type)
                common = common?.intersect(marks) ?: marks
            }
            cursor = end
        }
    }
    return common ?: fallback
}

private fun rangeHasMark(document: RichTextDocument, range: TextRange, type: MarkType): Boolean {
    var sawText = false
    var allMarked = true
    range.hosts.forEach { host ->
        val bounds = range.localBounds(host.id) ?: return@forEach
        var cursor = 0
        host.content.forEach { node ->
            val end = cursor + inlineLength(node)
            if (node is TextNode && end > bounds.first && cursor < bounds.second) {
                sawText = true
                if (node.marks.none { it.type == type }) allMarked = false
            }
            cursor = end
        }
    }
    return sawText && allMarked
}

private fun validateSelection(document: RichTextDocument, selection: EditorSelection): Diagnostic? = when (selection) {
    is EditorSelection.Text -> listOf(selection.anchor, selection.head)
        .firstNotNullOfOrNull { validatePosition(document, it) }
    is EditorSelection.Node -> when (val node = findNode(document.root, selection.nodeId)) {
        null -> Diagnostic(DiagnosticCode.INVALID_FIELD, "Selected node was not found.", nodeId = selection.nodeId)
        else -> null
    }
    is EditorSelection.Blocks -> selection.blockIds.firstNotNullOfOrNull { id ->
        when (val node = findNode(document.root, id)) {
            null -> Diagnostic(DiagnosticCode.INVALID_FIELD, "Selected block was not found.", nodeId = id)
            is BlockNode -> null
            else -> Diagnostic(DiagnosticCode.INVALID_FIELD, "Selected node is not a block.", nodeId = id)
        }
    }
    EditorSelection.All -> null
}

private fun validatePosition(document: RichTextDocument, position: TextPosition): Diagnostic? {
    val host = textHosts(document.root).firstOrNull { it.id == position.parentId }
        ?: return Diagnostic(DiagnosticCode.INVALID_FIELD, "Text selection parent was not found.", nodeId = position.parentId)
    val text = inlineText(host.content)
    if (position.offset !in 0..text.length) return Diagnostic(
        DiagnosticCode.INVALID_FIELD,
        "Text selection position is outside its block.",
        nodeId = position.parentId,
    )
    if (!isTextBoundary(text, position.offset)) return Diagnostic(
        DiagnosticCode.INVALID_TEXT_BOUNDARY,
        "Text selection position must not be inside a surrogate pair.",
        nodeId = position.parentId,
    )
    return null
}

private data class SelectionMapping(
    val selection: EditorSelection,
    val diagnostics: List<Diagnostic> = emptyList(),
)

private fun mapSelection(
    selection: EditorSelection,
    before: RichTextDocument,
    after: RichTextDocument,
): SelectionMapping {
    val oldHosts = textHosts(before.root)
    val newHosts = textHosts(after.root)
    val diagnostics = mutableListOf<Diagnostic>()
    fun fallbackDiagnostic(id: NodeId) = Diagnostic(
        DiagnosticCode.SELECTION_FALLBACK,
        "Selection anchor '$id' no longer resolves; moved to the nearest surviving text block.",
        severity = DiagnosticSeverity.WARNING,
        nodeId = id,
    )

    fun mapPosition(position: TextPosition): TextPosition {
        val direct = newHosts.firstOrNull { it.id == position.parentId }
        if (direct != null) {
            val text = inlineText(direct.content)
            return position.copy(offset = position.offset.coerceIn(0, text.length))
        }
        val oldIndex = oldHosts.indexOfFirst { it.id == position.parentId }
        val oldIdSet = oldHosts.mapTo(hashSetOf(), TextHost::id)
        val next = if (oldIndex >= 0) newHosts.firstOrNull { host ->
            host.id in oldIdSet && oldHosts.indexOfFirst { it.id == host.id } > oldIndex
        } else null
        val previous = if (oldIndex > 0) newHosts.lastOrNull { candidate ->
            candidate.id in oldIdSet && oldHosts.indexOfFirst { it.id == candidate.id } < oldIndex
        } else null
        val host = next ?: previous ?: newHosts.firstOrNull()
        if (host == null) return position
        diagnostics += fallbackDiagnostic(position.parentId)
        val offset = if (next != null) 0 else inlineText(host.content).length
        return TextPosition(host.id, offset)
    }

    fun fallback(): EditorSelection {
        val host = newHosts.firstOrNull() ?: return EditorSelection.All
        val position = TextPosition(host.id, 0)
        return EditorSelection.Text(position, position)
    }

    val mapped = when (selection) {
        is EditorSelection.Text -> if (newHosts.isEmpty()) {
            diagnostics += Diagnostic(
                DiagnosticCode.SELECTION_FALLBACK,
                "Text selection has no surviving text block; moved to document selection.",
                severity = DiagnosticSeverity.WARNING,
            )
            EditorSelection.All
        } else {
            EditorSelection.Text(mapPosition(selection.anchor), mapPosition(selection.head))
        }
        is EditorSelection.Node -> if (findNode(after.root, selection.nodeId) != null) {
            selection
        } else {
            diagnostics += fallbackDiagnostic(selection.nodeId)
            fallback()
        }
        is EditorSelection.Blocks -> {
            val ids = selection.blockIds.filter { id -> findNode(after.root, id) is BlockNode }
            if (ids.isEmpty() && selection.blockIds.isNotEmpty()) {
                selection.blockIds.forEach { id -> diagnostics += fallbackDiagnostic(id) }
                fallback()
            } else {
                if (ids.size != selection.blockIds.size) {
                    selection.blockIds.filterNot(ids::contains).forEach { id -> diagnostics += fallbackDiagnostic(id) }
                }
                EditorSelection.Blocks(ids)
            }
        }
        EditorSelection.All -> EditorSelection.All
    }
    return SelectionMapping(mapped, diagnostics.distinct())
}

private fun isTextBoundary(text: String, offset: Int): Boolean =
    offset == 0 || offset == text.length ||
        offset !in 1 until text.length ||
        !(text[offset - 1].isHighSurrogate() && text[offset].isLowSurrogate())

private fun TextPosition.sameLogicalPosition(other: TextPosition): Boolean =
    parentId == other.parentId && offset == other.offset

private fun selectionEquivalent(first: EditorSelection, second: EditorSelection): Boolean = when {
    first is EditorSelection.Text && second is EditorSelection.Text ->
        first.anchor.sameLogicalPosition(second.anchor) && first.head.sameLogicalPosition(second.head)
    else -> first == second
}

private fun changedNodeIds(before: RichTextDocument, after: RichTextDocument): Set<NodeId> {
    val old = identifiedNodes(before.root).associateBy { it.id }
    val new = identifiedNodes(after.root).associateBy { it.id }
    return (old.keys + new.keys).filterTo(linkedSetOf()) { old[it] != new[it] }
}

private fun identifiedNodes(node: RichTextNode): List<IdentifiedNode> = buildList {
    (node as? IdentifiedNode)?.let(::add)
    when (node) {
        is DocumentNode -> node.content.forEach { addAll(identifiedNodes(it)) }
        is BulletListNode -> node.items.forEach { addAll(identifiedNodes(it)) }
        is OrderedListNode -> node.items.forEach { addAll(identifiedNodes(it)) }
        is ListItemNode -> node.content.forEach { addAll(identifiedNodes(it)) }
        else -> Unit
    }
}

private fun reject(message: String, nodeId: NodeId? = null): ApplyResult.Rejected = ApplyResult.Rejected(
    Diagnostic(DiagnosticCode.INVALID_FIELD, message, nodeId = nodeId),
)

private fun reject(diagnostic: Diagnostic): ApplyResult.Rejected = ApplyResult.Rejected(diagnostic)

private fun markForType(type: MarkType): Mark? = when (type) {
    BuiltInTypes.bold -> Bold
    BuiltInTypes.italic -> Italic
    BuiltInTypes.inlineCode -> InlineCode
    else -> null
}

private fun markForTypeOrExtension(type: MarkType): Mark = markForType(type) ?: ExtensionMark(type)
