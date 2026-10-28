package dev.methode.editor.core

/**
 * A logical UTF-16 position in the text content of a block. UTF-16 keeps the
 * contract compatible with Compose text fields, but positions inside a
 * surrogate pair are rejected. [pathHint] is never authoritative.
 */
public data class TextPosition(
    /** Stable ID of the containing node. */
    public val parentId: NodeId,
    /** UTF-16 offset within the text host. */
    public val offset: Int,
    /** Optional non-authoritative path hint. */
    public val pathHint: List<Int> = emptyList(),
)

/** Logical/document-order direction. It is independent of visual bidi direction. */
public enum class SelectionDirection {
    /** Anchor precedes head in document order. */
    FORWARD,
    /** Head precedes anchor in document order. */
    BACKWARD,
    /** Anchor and head resolve to the same position. */
    COLLAPSED,
}

/** A directed text selection resolved into document-order start and end positions. */
public data class ResolvedTextSelection(
    /** Selection anchor; preserves the direction of the selection. */
    public val anchor: TextPosition,
    /** Selection head; preserves the direction of the selection. */
    public val head: TextPosition,
    /** Earlier position in document order. */
    public val start: TextPosition,
    /** Later position in document order. */
    public val end: TextPosition,
    /** Logical direction of the selection. */
    public val direction: SelectionDirection,
)

/** Identifier of a mark type in a schema. */
public typealias MarkType = TypeId

/** A directed text range or a structural selection in an editor document. */
public sealed interface EditorSelection {
    /**
     * A directed text selection identified by anchor and head.
     * @property anchor Selection anchor.
     * @property head Selection head.
     */
    public data class Text(public val anchor: TextPosition, public val head: TextPosition) : EditorSelection
    /**
     * Selection in the unified document projection, including atomic blocks.
     * @property anchor Selection anchor.
     * @property head Selection head.
     */
    public data class Range(public val anchor: DocumentPoint, public val head: DocumentPoint) : EditorSelection
    /**
     * Selects one node by ID.
     * @property nodeId Stable ID of the selected node.
     */
    public data class Node(public val nodeId: NodeId) : EditorSelection
    /**
     * Selects a set of blocks by ID.
     * @property blockIds Stable IDs of the selected blocks.
     */
    public data class Blocks(public val blockIds: List<NodeId>) : EditorSelection
    /** Selects the entire document. */
    public data object All : EditorSelection
}

/** A text selection with anchor and head positions. */
public typealias TextSelection = EditorSelection.Text

/** Whether a transaction was applied or rejected. */
public enum class EditorTransactionState {
    /** Transaction was committed. */
    APPLIED,
    /** Transaction was rejected. */
    REJECTED,
}

/** Compatibility name for the transaction state. */
public typealias TransactionState = EditorTransactionState

/** Source of a transaction; only local edits enter local undo history. */
public enum class TransactionOrigin {
    /** Locally initiated change. */
    LOCAL,
    /** Change received from a remote source. */
    REMOTE,
    /** Change initiated by the host system. */
    SYSTEM,
}

/** Metadata describing an attempted command and its revisions. */
public data class EditorTransaction(
    /** Command associated with this transaction. */
    public val command: EditorCommand,
    /** Revision on which the transaction was based. */
    public val baseRevision: Long,
    /** Revision after the transaction. */
    public val revision: Long,
    /** Whether the attempted transaction was applied. */
    public val state: EditorTransactionState = EditorTransactionState.APPLIED,
    /** Origin used for transaction and history handling. */
    public val origin: TransactionOrigin = TransactionOrigin.LOCAL,
)

/** Diagnostics and optional transaction metadata for a rejected operation. */
public data class Rejection(
    /** Diagnostics associated with the result. */
    public val diagnostics: List<Diagnostic>,
    /** Transaction metadata, when available. */
    public val transaction: EditorTransaction? = null,
) {
    /** First diagnostic explaining the rejection. */
    public val reason: Diagnostic get() = diagnostics.first()
    /** Message of the first rejection diagnostic. */
    public val message: String get() = reason.message
}

/** Immutable view of a session's document, selection, active marks and revision. */
public data class EditorSnapshot(
    /** Canonical document in the snapshot. */
    public val document: RichTextDocument,
    /** Current or requested selection. */
    public val selection: EditorSelection = EditorSelection.All,
    /** Mark types active for subsequent text input. */
    public val activeMarks: Set<MarkType> = emptySet(),
    /** Revision after the transaction. */
    public val revision: Long = 0L,
)

/** An accepted transaction and its resulting snapshot and change diagnostics. */
public data class EditorChange(
    /** Transaction metadata, when available. */
    public val transaction: EditorTransaction,
    /** Current immutable editor snapshot. */
    public val snapshot: EditorSnapshot,
    /** IDs of nodes affected by the accepted transaction. */
    public val changedNodeIds: Set<NodeId>,
    /** Whether the transaction changed the selection. */
    public val selectionChanged: Boolean,
    /** Diagnostics associated with the result. */
    public val diagnostics: List<Diagnostic> = emptyList(),
)

/** Diagnostics indicating that selection mapping used a fallback position. */
public val EditorChange.selectionDiagnostics: List<Diagnostic>
    get() = diagnostics.filter { it.code == DiagnosticCode.SELECTION_FALLBACK }

/** Whether a command was applied or rejected without changing the session. */
public sealed interface DispatchResult {
    /**
     * An accepted command and the resulting change.
     * @property change Accepted transaction and resulting snapshot.
     */
    public data class Applied(public val change: EditorChange) : DispatchResult
    /**
     * A rejected command and its diagnostics.
     * @property reason Reason the command was rejected.
     */
    public data class Rejected(public val reason: Rejection) : DispatchResult
}

/** Compatibility name for a dispatch result. */
public typealias TransactionResult = DispatchResult
/** Compatibility name for a dispatch result. */
public typealias OperationResult = DispatchResult

/** Handle for removing a registered editor listener. */
public fun interface EditorSubscription {
    /** Removes the associated listener. */
    public fun close()
}

/** Compatibility name for an editor subscription. */
public typealias Subscription = EditorSubscription

/** Commands are values: applying one never mutates the input document. */
public sealed interface EditorCommand {
    /** Applies several document mutations as one validated transaction/history entry. */
    public data class Atomic(
        /** Commands to apply together. */
        public val commands: List<EditorCommand>,
        /** Optional directed selection in the resulting document, committed with its mutations. */
        public val finalSelection: EditorSelection? = null,
    ) : EditorCommand

    /** Inserts text at a position or at the current text selection. */
    public data class InsertText(
        /** Text to insert or use as replacement. */
        public val text: String,
        /** Insertion position, or null to use the current selection. */
        public val position: TextPosition? = null,
        /** Marks for inserted content, or null to use the active marks. */
        public val marks: List<Mark>? = null,
    ) : EditorCommand {
        /** Creates an insertion with an explicit position. */
        public constructor(position: TextPosition, text: String) : this(text, position)
        /** Creates an insertion using a set of marks. */
        public constructor(text: String, position: TextPosition?, marks: Set<Mark>) : this(text, position, marks.toList())
    }

    /** Replaces one resolved text range in one transaction. */
    public data class ReplaceText(
        /** Text to insert or use as replacement. */
        public val text: String,
        /** Start of the requested range, or null to use the current selection. */
        public val from: TextPosition? = null,
        /** End of the requested range, or null to use the current selection. */
        public val to: TextPosition? = null,
        /** Marks for inserted content, or null to use the active marks. */
        public val marks: List<Mark>? = null,
    ) : EditorCommand {
        /** Creates a replacement for an explicit directed text range. */
        public constructor(from: TextPosition, to: TextPosition, text: String) : this(text, from, to)
    }

    /** Replaces a range while retaining the supplied inline marks. */
    public data class ReplaceInlineContent(
        /** Inline content supplied to the operation. */
        public val content: List<RichTextNode>,
        /** Start of the requested range, or null to use the current selection. */
        public val from: TextPosition? = null,
        /** End of the requested range, or null to use the current selection. */
        public val to: TextPosition? = null,
    ) : EditorCommand

    /** Deletes a text range, using the current selection when no range is supplied. */
    public data class DeleteText(
        /** Start of the requested range, or null to use the current selection. */
        public val from: TextPosition? = null,
        /** End of the requested range, or null to use the current selection. */
        public val to: TextPosition? = null,
    ) : EditorCommand {
        /** Creates a deletion from a text selection. */
        public constructor(selection: EditorSelection.Text) : this(selection.anchor, selection.head)
        /** Creates a deletion from UTF-16 offsets within one text host. */
        public constructor(parentId: NodeId, from: Int, to: Int) : this(
            TextPosition(parentId, from), TextPosition(parentId, to),
        )
    }

    /** Replaces a document range, including atomic nodes. A newline splits blocks. */
    public data class ReplaceDocumentRange(
        /** Text to insert or use as replacement. */
        public val text: String,
        /** Start of the requested range, or null to use the current selection. */
        public val from: DocumentPoint? = null,
        /** End of the requested range, or null to use the current selection. */
        public val to: DocumentPoint? = null,
        /** Marks for inserted content, or null to use the active marks. */
        public val marks: List<Mark>? = null,
    ) : EditorCommand

    /** Deletes a document range that can include block boundaries and atomic nodes. */
    public data class DeleteDocumentRange(
        /** Start of the requested range, or null to use the current selection. */
        public val from: DocumentPoint? = null,
        /** End of the requested range, or null to use the current selection. */
        public val to: DocumentPoint? = null,
    ) : EditorCommand

    /** Splits a text block at an offset and assigns an ID to the new block. */
    public data class SplitBlock(
        /** Stable ID of the affected block. */
        public val blockId: NodeId,
        /** UTF-16 offset within the text host. */
        public val offset: Int? = null,
        /** Stable ID assigned to the resulting new block. */
        public val newBlockId: NodeId = NodeId("${blockId.value}-split"),
        /** Optional type for the newly created block. */
        public val newBlockType: TypeId? = null,
    ) : EditorCommand {
        /** Creates a split at an explicit text position. */
        public constructor(position: TextPosition, newBlockId: NodeId = NodeId("${position.parentId.value}-split")) :
            this(position.parentId, position.offset, newBlockId)
    }

    /** Merges a text block with a compatible following block. */
    public data class MergeBlock(
        /** Stable ID of the affected block. */
        public val blockId: NodeId,
        /** Optional ID of the block to merge with. */
        public val nextBlockId: NodeId? = null,
    ) : EditorCommand

    /** Inserts a block at an index in the document or a parent container. */
    public data class InsertBlock(
        /** Block to insert. */
        public val block: BlockNode,
        /** Insertion or removal index within the parent. */
        public val index: Int = Int.MAX_VALUE,
        /** Stable ID of the containing node. */
        public val parentId: NodeId? = null,
    ) : EditorCommand

    /** Moves one block into the document or into a block container. */
    public data class MoveBlock(
        /** Stable ID of the affected block. */
        public val blockId: NodeId,
        /** Stable ID of the containing node. */
        public val parentId: NodeId? = null,
        /** Insertion or removal index within the parent. */
        public val index: Int = Int.MAX_VALUE,
    ) : EditorCommand

    /**
     * Removes the block identified by its stable ID.
     * @property blockId Stable ID of the affected block.
     */
    public data class DeleteBlock(public val blockId: NodeId) : EditorCommand

    /** Duplicates one block next to its current location. */
    public data class DuplicateBlock(
        /** Stable ID of the affected block. */
        public val blockId: NodeId,
        /** Stable ID assigned to the resulting new block. */
        public val newBlockId: NodeId = NodeId("${blockId.value}-copy"),
    ) : EditorCommand

    /** Inserts a row in a table at the requested index. */
    public data class InsertTableRow(
        /** Stable ID of the affected table. */
        public val tableId: NodeId,
        /** Insertion or removal index within the parent. */
        public val index: Int = Int.MAX_VALUE,
        /** Stable IDs of the affected blocks. */
        public val blockIds: List<NodeId> = emptyList(),
    ) : EditorCommand

    /** Removes the row at an index from a table. */
    public data class DeleteTableRow(
        /** Stable ID of the affected table. */
        public val tableId: NodeId,
        /** Insertion or removal index within the parent. */
        public val index: Int,
    ) : EditorCommand

    /** Inserts a column in a table at the requested index. */
    public data class InsertTableColumn(
        /** Stable ID of the affected table. */
        public val tableId: NodeId,
        /** Insertion or removal index within the parent. */
        public val index: Int = Int.MAX_VALUE,
        /** Stable IDs of the affected blocks. */
        public val blockIds: List<NodeId> = emptyList(),
    ) : EditorCommand

    /** Removes the column at an index from a table. */
    public data class DeleteTableColumn(
        /** Stable ID of the affected table. */
        public val tableId: NodeId,
        /** Insertion or removal index within the parent. */
        public val index: Int,
    ) : EditorCommand

    /** Wraps the supplied blocks in an ordered or bullet list. */
    public data class WrapList(
        /** Stable IDs of the affected blocks. */
        public val blockIds: List<NodeId>,
        /** Whether to create an ordered list instead of a bullet list. */
        public val ordered: Boolean = false,
        /** Stable ID assigned to the created list. */
        public val listId: NodeId = NodeId("list-${blockIds.firstOrNull()?.value ?: "new"}"),
        /** IDs to assign to generated list items. */
        public val itemIds: List<NodeId> = emptyList(),
    ) : EditorCommand {
        /** Creates a list containing a single block. */
        public constructor(blockId: NodeId, ordered: Boolean = false, listId: NodeId = NodeId("list-${blockId.value}")) :
            this(listOf(blockId), ordered, listId)
    }

    /**
     * Lifts a list item out of its containing list.
     * @property itemId Stable ID of the affected list item.
     */
    public data class LiftListItem(public val itemId: NodeId) : EditorCommand

    /** Splits a list item and its text block into adjacent items. */
    public data class SplitListItem(
        /** Stable ID of the affected list item. */
        public val itemId: NodeId,
        /** Stable ID of the affected block. */
        public val blockId: NodeId,
        /** UTF-16 offset within the text host. */
        public val offset: Int? = null,
        /** Stable ID assigned to the new list item. */
        public val newItemId: NodeId = NodeId("${itemId.value}-split"),
        /** Stable ID assigned to the resulting new block. */
        public val newBlockId: NodeId = NodeId("${blockId.value}-split"),
    ) : EditorCommand

    /** Toggles a mark on the specified or current selection. */
    public data class ToggleMark(
        /** Mark to apply or toggle. */
        public val mark: Mark,
        /** Current or requested selection. */
        public val selection: EditorSelection? = null,
    ) : EditorCommand {
        /** Creates a toggle for a built-in or extension mark type. */
        public constructor(type: MarkType) : this(markForType(type) ?: markForTypeOrExtension(type))
    }

    /** Applies a link mark to the specified or current selection. */
    public data class SetLink(
        /** Link destination. */
        public val href: String,
        /** Optional link title. */
        public val title: String? = null,
        /** Current or requested selection. */
        public val selection: EditorSelection? = null,
    ) : EditorCommand

    /**
     * Removes link marks from the specified or current selection.
     * @property selection Selection to use; null uses the current selection.
     */
    public data class RemoveLink(public val selection: EditorSelection? = null) : EditorCommand

    /** Changes the level of a heading block. */
    public data class SetHeadingLevel(
        /** Stable ID of the affected block. */
        public val blockId: NodeId,
        /** Requested heading level. */
        public val level: Int,
    ) : EditorCommand

    /** Changes a text block to the requested supported block type. */
    public data class SetBlockType(
        /** Stable ID of the affected block. */
        public val blockId: NodeId,
        /** Requested block or mark type. */
        public val type: TypeId,
        /** Heading level used when converting to a heading. */
        public val headingLevel: Int = 1,
        /** Optional code-block language. */
        public val language: String? = null,
    ) : EditorCommand

    /** Applies marker removal and its structural conversion in one transaction. */
    public data class ApplyBlockInputRule(
        /** Stable ID of the affected block. */
        public val blockId: NodeId,
        /** Input prefix to remove before applying the conversion. */
        public val prefix: String,
        /** Structural command to apply after removing the prefix. */
        public val conversion: EditorCommand,
    ) : EditorCommand

    /**
     * Toggles the checked state of a todo block.
     * @property blockId Stable ID of the affected block.
     */
    public data class ToggleTodo(public val blockId: NodeId) : EditorCommand

    /**
     * Toggles the expanded state of a toggle block.
     * @property blockId Stable ID of the affected block.
     */
    public data class ToggleToggle(public val blockId: NodeId) : EditorCommand

    /**
     * Indents a block when its structure supports indentation.
     * @property blockId Stable ID of the affected block.
     */
    public data class IndentBlock(public val blockId: NodeId) : EditorCommand

    /**
     * Outdents a block when its structure supports outdentation.
     * @property blockId Stable ID of the affected block.
     */
    public data class OutdentBlock(public val blockId: NodeId) : EditorCommand

    /**
     * Changes the editor selection without editing document content.
     * @property selection The new editor selection.
     */
    public data class SetSelection(public val selection: EditorSelection) : EditorCommand

    /** Reverts the most recent available local history entry. */
    public data object Undo : EditorCommand
    /** Reapplies the most recently undone local history entry. */
    public data object Redo : EditorCommand
}

/** Compatibility name for an editor command. */
public typealias EditorOperation = EditorCommand

/** Controls whether editing, undo and redo are available in a session. */
public data class EditorCapabilities(
    /** Whether document-changing commands are allowed. */
    public val editable: Boolean = true,
    /** Whether undo is enabled or currently available. */
    public val canUndo: Boolean = true,
    /** Whether redo is enabled or currently available. */
    public val canRedo: Boolean = true,
)

/** Limits retained by a session's local undo and redo history. */
public data class EditorHistoryLimits(
    /** Maximum number of undo and redo entries retained together. */
    public val maxEntries: Int = 100,
    /** Maximum combined UTF-16 text characters retained across history snapshots. */
    public val maxRetainedTextCharacters: Long = 1_000_000L,
) {
    init {
        require(maxEntries >= 0) { "maxEntries must be non-negative." }
        require(maxRetainedTextCharacters >= 0L) { "maxRetainedTextCharacters must be non-negative." }
    }
}

/**
 * Owns the current editor snapshot, command history and change subscriptions.
 *
 * Dispatch commands to modify the session and close each subscription when it
 * is no longer needed. Closing the session removes listeners and rejects later
 * commands. Local and non-local transactions have different history behavior;
 * see [dispatch].
 */
public class EditorSession private constructor(
    initial: EditorSnapshot,
    private val schema: CompiledSchema,
    private val constraints: EditorConstraints,
    private val policy: DocumentPolicy,
    private val capabilities: EditorCapabilities,
    private val historyLimits: EditorHistoryLimits,
) {
    private var current: EditorSnapshot = initial
    private var closed: Boolean = false
    private val listeners = mutableListOf<(EditorChange) -> Unit>()
    private val undoStack = mutableListOf<HistoryEntry>()
    private val redoStack = mutableListOf<HistoryEntry>()
    private var historyGroup: HistoryGroup? = null

    /** Current immutable editor snapshot. */
    public val snapshot: EditorSnapshot get() = current
    /** Compiled schema used by this session. */
    public val compiledSchema: CompiledSchema get() = schema
    /** Whether the session has been closed. */
    public val isClosed: Boolean get() = closed
    /** Whether this session allows document changes. */
    public val isEditable: Boolean get() = capabilities.editable
    /** Whether undo is enabled or currently available. */
    public val canUndo: Boolean get() = capabilities.canUndo && undoStack.isNotEmpty()
    /** Whether redo is enabled or currently available. */
    public val canRedo: Boolean get() = capabilities.canRedo && redoStack.isNotEmpty()
    /** Number of undo and redo entries currently retained. */
    public val historyEntryCount: Int get() = undoStack.size + redoStack.size

    /** Applies a command as a local transaction and returns its result. */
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

    /** Clears undo and redo history and ends the current typing group. */
    public fun clearHistory() {
        undoStack.clear()
        redoStack.clear()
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
        trimHistory()
    }

    /** Registers a change listener and returns an idempotent subscription handle. */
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

    /** Closes this session and removes its listeners; repeated calls have no effect. */
    public fun close() {
        if (closed) return
        closed = true
        listeners.clear()
    }

    private fun setSelection(command: EditorCommand.SetSelection, origin: TransactionOrigin): DispatchResult {
        val diagnostic = validateSelection(current.document, command.selection)
        if (diagnostic != null) return rejected(command, diagnostic, origin)
        // Keep the user's directed anchor/head. Commands that need atomic table
        // semantics call normalizeDocumentSelection at the point of use.
        val selection = command.selection
        if (selectionEquivalent(selection, current.selection)) return applied(
            command,
            current,
            emptySet(),
            false,
            false,
            EditorTransaction(command, current.revision, current.revision, origin = origin),
        )
        historyGroup = null
        val next = current.copy(
            selection = selection,
            activeMarks = when (selection) {
                is EditorSelection.Text -> activeMarksForSelection(current.document, selection, current.activeMarks)
                is EditorSelection.Range -> resolveDocumentTextRange(current.document, selection)?.let {
                    activeMarksForTextRange(current.document, it, current.activeMarks)
                } ?: current.activeMarks
                else -> current.activeMarks
            },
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

        val fastTextEditCandidate = (canUseFastTextEditPath(command, result, before) ||
            canUseFastDocumentTextEditPath(command, result, before, schema)) &&
            schema === RichTextSchemas.compiled &&
            constraints == EditorConstraints() &&
            policy === AllowAllPolicy
        val fastTextEditDelta = if (fastTextEditCandidate) fastTextEditCharacterDelta(command, before) else null
        val fastTextEdit = fastTextEditDelta != null
        if (fastTextEditDelta != null) {
            val resultingCharacters = textLength(before.document.root).toLong() + fastTextEditDelta
            if (resultingCharacters > constraints.maxCharacters) return rejected(
                command,
                Diagnostic(
                    DiagnosticCode.MAX_CHARACTERS,
                    "Document exceeds the maximum character count.",
                    "root",
                ),
                origin,
            )
        }
        // The session invariant has already validated the previous snapshot. For a
        // default-schema single-host text edit, the command only changes that host;
        // constrained/custom-schema edits keep the full validation path below.
        val normalized = if (fastTextEdit) result.document else DocumentNormalizer.normalize(
            result.document, schema, ensureTrailingParagraph = false,
        ).document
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
            redoStack.clear()
            trimHistory()
            historyGroup = group.takeIf { undoStack.lastOrNull()?.after == next }
        } else {
            historyGroup = null
            if (origin != TransactionOrigin.LOCAL) {
                val rebased = undoStack.map { rebaseHistoryEntry(it, command) }
                undoStack.clear()
                undoStack.addAll(rebased)
                redoStack.clear()
                trimHistory()
            }
        }
        return applied(command, next, changed, !selectionEquivalent(before.selection, next.selection), notify = true, transaction = transaction, diagnostics = diagnostics)
    }

    /** Drops oldest entries until both configured history limits are satisfied. */
    private fun trimHistory() {
        fun retainedTextCharacters(): Long = (undoStack.asSequence() + redoStack.asSequence())
            .sumOf { entry -> textLength(entry.before.document.root).toLong() + textLength(entry.after.document.root).toLong() }

        var retainedCharacters = retainedTextCharacters()
        while (historyEntryCount > historyLimits.maxEntries || retainedCharacters > historyLimits.maxRetainedTextCharacters) {
            // Undo entries are chronological; discard the oldest first. In the
            // redo stack, index zero is the farthest redo and can be discarded
            // while preserving the next action to redo.
            val removed = when {
                undoStack.isNotEmpty() -> undoStack.removeAt(0)
                redoStack.isNotEmpty() -> redoStack.removeAt(0)
                else -> return
            }
            retainedCharacters -= textLength(removed.before.document.root).toLong() +
                textLength(removed.after.document.root).toLong()
        }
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
        val normalized = DocumentNormalizer.normalize(result.document, schema, ensureTrailingParagraph = false).document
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

    /** Factory methods for validated editor sessions. */
    public companion object {
        /**
         * Normalizes and validates the initial document and creates a session.
         *
         * @throws IllegalStateException if the document, initial selection or active marks are invalid.
         */
        public fun create(
            document: RichTextDocument,
            schema: CompiledSchema = RichTextSchemas.compiled,
            constraints: EditorConstraints = EditorConstraints(),
            policy: DocumentPolicy = AllowAllPolicy,
            selection: EditorSelection = EditorSelection.All,
            activeMarks: Set<MarkType> = emptySet(),
            capabilities: EditorCapabilities = EditorCapabilities(),
            historyLimits: EditorHistoryLimits = EditorHistoryLimits(),
        ): EditorSession {
            // Editor snapshots retain only author content; a synthetic trailing
            // paragraph is an optional normalization affordance, not document data.
            val normalized = DocumentNormalizer.normalize(document, schema, ensureTrailingParagraph = false).document
            val validation = SchemaValidator.validate(normalized, schema, constraints, policy)
            check(validation.isValid) { validation.diagnostics.joinToString { it.message } }
            check(validateSelection(normalized, selection) == null) { "Initial selection is invalid." }
            check(activeMarks.all { it in schema.marks }) { "Initial active marks are not supported by the schema." }
            return EditorSession(EditorSnapshot(normalized, selection, activeMarks.toSet(), 0L), schema, constraints, policy, capabilities, historyLimits)
        }

        /**
         * Compiles the supplied schema, then creates a validated session.
         *
         * @throws IllegalStateException if schema compilation or initial validation fails.
         */
        public fun create(
            document: RichTextDocument,
            schema: RichTextSchema,
            constraints: EditorConstraints = EditorConstraints(),
            policy: DocumentPolicy = AllowAllPolicy,
            selection: EditorSelection = EditorSelection.All,
            activeMarks: Set<MarkType> = emptySet(),
            capabilities: EditorCapabilities = EditorCapabilities(),
            historyLimits: EditorHistoryLimits = EditorHistoryLimits(),
        ): EditorSession = create(document, schema.compile().getOrThrow(), constraints, policy, selection, activeMarks, capabilities, historyLimits)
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

/** Returns the logical direction of a text selection, or null when it cannot be resolved. */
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
    is EditorCommand.Atomic -> applyAtomic(snapshot, command)
    is EditorCommand.InsertText -> insertText(snapshot, command)
    is EditorCommand.ReplaceText -> replaceText(snapshot, command)
    is EditorCommand.ReplaceInlineContent -> replaceInlineContent(snapshot, command)
    is EditorCommand.DeleteText -> deleteText(snapshot, command)
    is EditorCommand.ReplaceDocumentRange -> replaceDocumentRange(snapshot, command)
    is EditorCommand.DeleteDocumentRange -> replaceDocumentRange(
        snapshot, EditorCommand.ReplaceDocumentRange("", command.from, command.to),
    )
    is EditorCommand.SplitBlock -> splitBlock(snapshot, command)
    is EditorCommand.MergeBlock -> mergeBlock(snapshot, command)
    is EditorCommand.InsertBlock -> insertBlock(snapshot, command)
    is EditorCommand.MoveBlock -> moveBlock(snapshot, command)
    is EditorCommand.DeleteBlock -> deleteBlock(snapshot, command)
    is EditorCommand.DuplicateBlock -> duplicateBlock(snapshot, command)
    is EditorCommand.InsertTableRow -> insertTableRow(snapshot, command)
    is EditorCommand.DeleteTableRow -> deleteTableRow(snapshot, command)
    is EditorCommand.InsertTableColumn -> insertTableColumn(snapshot, command)
    is EditorCommand.DeleteTableColumn -> deleteTableColumn(snapshot, command)
    is EditorCommand.WrapList -> wrapList(snapshot, command)
    is EditorCommand.LiftListItem -> liftListItem(snapshot, command)
    is EditorCommand.SplitListItem -> splitListItem(snapshot, command)
    is EditorCommand.ToggleMark -> markCommand(snapshot, command.mark, command.selection, remove = null)
    is EditorCommand.SetLink -> markCommand(snapshot, Link(command.href, command.title), command.selection, remove = false)
    is EditorCommand.RemoveLink -> markCommand(snapshot, Link("removed"), command.selection, remove = true)
    is EditorCommand.SetHeadingLevel -> setHeadingLevel(snapshot, command)
    is EditorCommand.SetBlockType -> setBlockType(snapshot, command)
    is EditorCommand.ApplyBlockInputRule -> applyBlockInputRule(snapshot, command)
    is EditorCommand.ToggleTodo -> toggleTodo(snapshot, command)
    is EditorCommand.ToggleToggle -> toggleToggle(snapshot, command)
    is EditorCommand.IndentBlock -> indentBlock(snapshot, command)
    is EditorCommand.OutdentBlock -> outdentBlock(snapshot, command)
    is EditorCommand.Undo, is EditorCommand.Redo, is EditorCommand.SetSelection ->
        ApplyResult.Rejected(Diagnostic(DiagnosticCode.POLICY_REJECTED, "Command is handled by the session."))
}

private fun applyAtomic(snapshot: EditorSnapshot, command: EditorCommand.Atomic): ApplyResult {
    if (command.commands.isEmpty()) return reject("Atomic command batch cannot be empty.")
    var working = snapshot
    val changed = linkedSetOf<NodeId>()
    command.commands.forEach { nested ->
        when (nested) {
            is EditorCommand.Atomic,
            is EditorCommand.SetSelection,
            EditorCommand.Undo,
            EditorCommand.Redo,
            -> return reject("Atomic batches cannot contain nested, selection-only, undo, or redo commands.")
            else -> Unit
        }
        when (val result = applyCommand(working, nested)) {
            is ApplyResult.Rejected -> return result
            is ApplyResult.Success -> {
                working = working.copy(
                    document = result.document,
                    selection = result.selection,
                    activeMarks = result.activeMarks,
                )
                changed += result.changedNodeIds
            }
        }
    }
    command.finalSelection?.let { selection ->
        validateSelection(working.document, selection)?.let { return reject(it) }
        working = working.copy(
            selection = selection,
            activeMarks = when (selection) {
                is EditorSelection.Text -> activeMarksForSelection(working.document, selection, working.activeMarks)
                is EditorSelection.Range -> resolveDocumentTextRange(working.document, selection)?.let {
                    activeMarksForTextRange(working.document, it, working.activeMarks)
                } ?: working.activeMarks
                else -> working.activeMarks
            },
        )
    }
    return ApplyResult.Success(working.document, working.selection, working.activeMarks, changed)
}

private fun insertText(snapshot: EditorSnapshot, command: EditorCommand.InsertText): ApplyResult {
    if (command.text.isEmpty()) return ApplyResult.Success(snapshot.document, snapshot.selection, snapshot.activeMarks)
    if (!isWellFormedUtf16(command.text)) return reject("Inserted text contains an unpaired surrogate.")
    if (command.position == null && snapshot.selection is EditorSelection.Range) {
        val range = snapshot.selection
        return replaceDocumentRange(snapshot, EditorCommand.ReplaceDocumentRange(
            command.text, range.anchor, range.head, command.marks,
        ))
    }
    if ('\n' in command.text) {
        val localSelection = command.position?.let { EditorSelection.Text(it, it) }
            ?: snapshot.selection as? EditorSelection.Text
            ?: return reject("Insert text requires a text selection.")
        return replaceDocumentRange(snapshot, EditorCommand.ReplaceDocumentRange(
            command.text,
            DocumentPoint.Text(localSelection.anchor.parentId, localSelection.anchor.offset),
            DocumentPoint.Text(localSelection.head.parentId, localSelection.head.offset),
            command.marks,
        ))
    }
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
    if (command.from == null && snapshot.selection is EditorSelection.Range) {
        val range = snapshot.selection
        return replaceDocumentRange(snapshot, EditorCommand.ReplaceDocumentRange(
            command.text, range.anchor, range.head, command.marks,
        ))
    }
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
        selection = caretSelectionLike(snapshot.selection, caret),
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
    if (command.from == null && snapshot.selection is EditorSelection.Range) {
        val range = snapshot.selection
        return replaceDocumentRange(snapshot, EditorCommand.ReplaceDocumentRange("", range.anchor, range.head))
    }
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

private fun documentIndexForPoints(
    document: RichTextDocument,
    first: DocumentPoint,
    second: DocumentPoint,
): DocumentTextIndex {
    fun table(point: DocumentPoint): NodeId? = when (point) {
        is DocumentPoint.Text -> tableCellLocation(document.root, point.blockId)?.tableId
        is DocumentPoint.NodeBoundary -> null
    }
    val firstTable = table(first)
    val secondTable = table(second)
    return DocumentTextIndex(document, if (firstTable == secondTable) firstTable else null)
}

/** Projects table cell points onto table edges when a range crosses table boundaries. */
public fun normalizeDocumentSelection(
    document: RichTextDocument,
    selection: EditorSelection.Range,
): EditorSelection.Range? = normalizedDocumentRange(document, selection.anchor, selection.head)
    ?.let { EditorSelection.Range(it.first, it.second) }

/** Result of a pure document-range preview, including the canonical resulting caret. */
public data class DocumentReplacementPreview(
    /** Canonical document in the snapshot. */
    public val document: RichTextDocument,
    /** Current or requested selection. */
    public val selection: EditorSelection,
)

/**
 * Computes the document a transient IME replacement would produce without
 * changing a session, its selection, or its history.
 */
public fun previewReplaceDocumentRange(
    document: RichTextDocument,
    text: String,
    from: DocumentPoint,
    to: DocumentPoint,
    activeMarks: Set<MarkType> = emptySet(),
): RichTextDocument? = previewReplaceDocumentRangeState(document, text, from, to, activeMarks)?.document

/** Computes a pure range preview with its canonical resulting selection/caret. */
public fun previewReplaceDocumentRangeState(
    document: RichTextDocument,
    text: String,
    from: DocumentPoint,
    to: DocumentPoint,
    activeMarks: Set<MarkType> = emptySet(),
): DocumentReplacementPreview? {
    val selection = EditorSelection.Range(from, to)
    if (validateSelection(document, selection) != null) return null
    return when (val result = applyCommand(
        EditorSnapshot(document, selection, activeMarks),
        EditorCommand.ReplaceDocumentRange(text, from, to),
    )) {
        is ApplyResult.Success -> DocumentReplacementPreview(result.document, result.selection)
        is ApplyResult.Rejected -> null
    }
}

private fun documentIndexForPoint(document: RichTextDocument, point: DocumentPoint): DocumentTextIndex? {
    val tableId = (point as? DocumentPoint.Text)?.let { tableCellLocation(document.root, it.blockId)?.tableId }
    val index = DocumentTextIndex(document, tableId)
    return index.takeIf { it.contains(point) }
}

private fun normalizedDocumentRange(
    document: RichTextDocument,
    first: DocumentPoint,
    second: DocumentPoint,
): Pair<DocumentPoint, DocumentPoint>? {
    val index = documentIndexForPoints(document, first, second)
    if (index.insideTable != null || index.contains(first) && index.contains(second)) return first to second
    fun tableId(point: DocumentPoint): NodeId? = when (point) {
        is DocumentPoint.Text -> tableCellLocation(document.root, point.blockId)?.tableId
        is DocumentPoint.NodeBoundary -> null
    }
    val firstTable = tableId(first)
    val secondTable = tableId(second)
    val firstProxy = firstTable?.let { index.globalOffset(DocumentPoint.NodeBoundary(it, DocumentPoint.Edge.BEFORE)) }
        ?: index.globalOffset(first) ?: return null
    val secondProxy = secondTable?.let { index.globalOffset(DocumentPoint.NodeBoundary(it, DocumentPoint.Edge.BEFORE)) }
        ?: index.globalOffset(second) ?: return null
    val firstIsStart = firstProxy <= secondProxy
    fun project(point: DocumentPoint, table: NodeId?, isStart: Boolean): DocumentPoint =
        if (table == null) point else DocumentPoint.NodeBoundary(
            table, if (isStart) DocumentPoint.Edge.BEFORE else DocumentPoint.Edge.AFTER,
        )
    return project(first, firstTable, firstIsStart) to project(second, secondTable, !firstIsStart)
}

private fun replaceDocumentRange(
    snapshot: EditorSnapshot,
    command: EditorCommand.ReplaceDocumentRange,
): ApplyResult {
    if ((command.from == null) != (command.to == null)) return reject("Document range requires both endpoints.")
    if (!isWellFormedUtf16(command.text)) return reject("Inserted text contains an unpaired surrogate.")
    val requestedSelection = if (command.from != null && command.to != null) {
        EditorSelection.Range(command.from, command.to)
    } else snapshot.selection as? EditorSelection.Range
        ?: return reject("Document replacement requires a document range.")
    replaceRootTextHostRange(snapshot, command, requestedSelection)?.let { return it }
    validateSelection(snapshot.document, requestedSelection)?.let { return reject(it) }
    val normalizedPoints = normalizedDocumentRange(snapshot.document, requestedSelection.anchor, requestedSelection.head)
        ?: return reject("Document range does not resolve.")
    val selection = EditorSelection.Range(normalizedPoints.first, normalizedPoints.second)
    val index = documentIndexForPoints(snapshot.document, selection.anchor, selection.head)
    val anchorOffset = index.globalOffset(selection.anchor) ?: return reject("Range anchor was not found.")
    val headOffset = index.globalOffset(selection.head) ?: return reject("Range head was not found.")
    val start = if (anchorOffset <= headOffset) selection.anchor else selection.head
    val end = if (anchorOffset <= headOffset) selection.head else selection.anchor
    val startOffset = minOf(anchorOffset, headOffset)
    val endOffset = maxOf(anchorOffset, headOffset)
    val atomIds = index.atomsBetween(start, end)
    val startText = when (start) {
        is DocumentPoint.Text -> start
        is DocumentPoint.NodeBoundary -> index.textPointAtOrAfter(startOffset)
    }
    val endText = when (end) {
        is DocumentPoint.Text -> end
        is DocumentPoint.NodeBoundary -> index.textPointAtOrBefore(endOffset)
    }
    val textRange = if (startText != null && endText != null &&
        (index.compare(startText, endText) ?: 1) <= 0
    ) {
        val byId = snapshot.document.textHosts().associateBy(TextHost::id)
        TextRange(
            TextPosition(startText.blockId, startText.offset),
            TextPosition(endText.blockId, endText.offset),
            index.textPoints().mapNotNull { byId[it.blockId] },
        )
    } else null

    val codeBlockInlineNewline = textRange?.let { range ->
        range.start.parentId == range.end.parentId &&
            findNode(snapshot.document.root, range.start.parentId) is CodeBlockNode
    } == true
    val lines = if (codeBlockInlineNewline) listOf(command.text) else command.text.split('\n')
    var document = snapshot.document
    var caret: TextPosition? = null
    val changed = linkedSetOf<NodeId>()
    val insertionMarks = command.marks ?: snapshot.activeMarks.mapNotNull(::markForType)
    if (textRange != null) {
        document = replaceRange(document, textRange, lines.first(), insertionMarks)
        changed += textRange.start.parentId
        changed += textRange.end.parentId
        caret = TextPosition(textRange.start.parentId, textRange.start.offset + lines.first().length)
    }
    atomIds.forEach { id ->
        val deleted = deleteBlock(snapshot.copy(document = document), EditorCommand.DeleteBlock(id))
        if (deleted !is ApplyResult.Success) return reject("Selected atomic node could not be removed.", id)
        document = deleted.document
        changed += id
    }
    if (textRange == null && command.text.isNotEmpty()) {
        val rootInsertion = rootAtomicInsertionIndex(snapshot.document, requestedSelection, atomIds)
        if (rootInsertion != null) {
            val (insertionIndex, baseId) = rootInsertion
            val id = uniqueNodeId(document, NodeId("${baseId.value}-paragraph"))
            val paragraph = ParagraphNode(
                id,
                if (lines.first().isEmpty()) emptyList() else listOf(TextNode(lines.first(), insertionMarks)),
            )
            document = document.copy(root = DocumentNode(document.root.content.toMutableList().apply {
                add(insertionIndex.coerceIn(0, size), paragraph)
            }))
            caret = TextPosition(id, lines.first().length)
            changed += id
        } else {
            val point = index.textPointAtOrBefore(startOffset)
                ?: index.textPointAtOrAfter(endOffset)
            if (point == null) {
            val id = uniqueNodeId(document, NodeId("${document.id.value}-paragraph"))
            document = document.copy(root = DocumentNode(document.root.content + ParagraphNode(id, listOf(TextNode(lines.first())))))
            caret = TextPosition(id, lines.first().length)
            changed += id
            } else {
                val position = TextPosition(point.blockId, point.offset)
                val insertion = resolveRange(document, EditorSelection.Text(position, position))
                    ?: return reject("Insertion host was not found.")
                document = replaceRange(document, insertion, lines.first(), insertionMarks)
                caret = position.copy(offset = position.offset + lines.first().length)
                changed += point.blockId
            }
        }
    }
    // A selected separator between sibling text blocks joins those blocks.
    if (textRange != null && textRange.start.parentId != textRange.end.parentId && index.insideTable == null) {
        val middleIds = textRange.hosts.dropWhile { it.id != textRange.start.parentId }
            .drop(1).takeWhile { it.id != textRange.end.parentId }.map(TextHost::id)
        middleIds.forEach { id ->
            val deleted = deleteBlock(snapshot.copy(document = document), EditorCommand.DeleteBlock(id))
            if (deleted !is ApplyResult.Success) return reject("Selected text block could not be removed.", id)
            document = deleted.document
            changed += id
        }
        document = mergeAdjacentTextBlocks(document, textRange.start.parentId, textRange.end.parentId)
            ?: return reject("Selected blocks cannot be joined in their current container.")
    }
    if (lines.size > 1) {
        var currentCaret = caret ?: return reject("A newline requires an editable text block.")
        lines.drop(1).forEach { line ->
            val nextId = uniqueNodeId(document, NodeId("${currentCaret.parentId.value}-split"))
            val split = splitBlock(snapshot.copy(document = document), EditorCommand.SplitBlock(
                currentCaret.parentId, currentCaret.offset, nextId,
            )) as? ApplyResult.Success ?: return reject("Could not split the text block.")
            document = split.document
            changed += split.changedNodeIds
            currentCaret = TextPosition(nextId, 0)
            if (line.isNotEmpty()) {
                val range = resolveRange(document, EditorSelection.Text(currentCaret, currentCaret))
                    ?: return reject("New text block was not found.")
                document = replaceRange(document, range, line, emptyList())
                currentCaret = currentCaret.copy(offset = line.length)
            }
        }
        caret = currentCaret
    }
    val finalPoint = caret?.let { DocumentPoint.Text(it.parentId, it.offset) }
        ?: index.nearestTextPoint(startOffset)
        ?: index.firstTextPoint()
    val finalSelection = finalPoint?.let { EditorSelection.Range(it, it) } ?: EditorSelection.All
    return ApplyResult.Success(document, finalSelection, snapshot.activeMarks, changed)
}

private fun rootAtomicInsertionIndex(
    document: RichTextDocument,
    selection: EditorSelection.Range,
    atomIds: List<NodeId>,
): Pair<Int, NodeId>? {
    val children = document.root.content
    fun rootAtomIndex(id: NodeId): Int = children.indexOfFirst { node ->
        (node as? IdentifiedNode)?.id == id && when (node) {
            is DividerNode, is TableNode -> true
            is OpaqueNode -> node.kind == NodeKind.BLOCK
            else -> false
        }
    }
    val selectedAtom = atomIds.mapNotNull { id ->
        rootAtomIndex(id).takeIf { it >= 0 }?.let { it to id }
    }.minByOrNull { it.first }
    if (selectedAtom != null) return selectedAtom
    if (selection.anchor != selection.head) return null
    val point = selection.anchor as? DocumentPoint.NodeBoundary ?: return null
    val index = rootAtomIndex(point.nodeId)
    if (index < 0) return null
    return (index + if (point.edge == DocumentPoint.Edge.AFTER) 1 else 0) to point.nodeId
}

/** Fast local replacement for a visible top-level text host; full validation still runs in edit(). */
private fun replaceRootTextHostRange(
    snapshot: EditorSnapshot,
    command: EditorCommand.ReplaceDocumentRange,
    selection: EditorSelection.Range,
): ApplyResult? {
    val anchor = selection.anchor as? DocumentPoint.Text ?: return null
    val head = selection.head as? DocumentPoint.Text ?: return null
    if (anchor.blockId != head.blockId) return null
    val directIndex = snapshot.document.root.content.indexOfFirst {
        (it as? IdentifiedNode)?.id == anchor.blockId
    }
    val block = snapshot.document.root.content.getOrNull(directIndex) as? BlockNode ?: return null
    val content = inlineContent(block) ?: return null
    val value = inlineText(content)
    if (anchor.offset !in 0..value.length || head.offset !in 0..value.length ||
        !isTextBoundary(value, anchor.offset) || !isTextBoundary(value, head.offset)
    ) return null
    if ('\n' in command.text && block !is CodeBlockNode) return null
    val (start, end) = if (anchor.offset <= head.offset) anchor.offset to head.offset else head.offset to anchor.offset
    val range = TextRange(
        TextPosition(block.id, start), TextPosition(block.id, end),
        listOf(TextHost(block.id, content)),
    )
    val marks = command.marks ?: snapshot.activeMarks.mapNotNull(::markForType)
    val updated = replaceRange(snapshot.document, range, command.text, marks)
    val caret = DocumentPoint.Text(block.id, start + command.text.length)
    return ApplyResult.Success(
        updated,
        EditorSelection.Range(caret, caret),
        snapshot.activeMarks,
        setOf(block.id),
    )
}

private fun splitBlock(snapshot: EditorSnapshot, command: EditorCommand.SplitBlock): ApplyResult {
    val block = findNode(snapshot.document.root, command.blockId)
    val host = block as? BlockNode ?: return reject("Only editable text blocks can be split.", command.blockId)
    if (inlineContent(host) == null) return reject("Only editable text blocks can be split.", command.blockId)
    if (host is ExtensionTextNode && host.splitPolicy == ExtensionSplitPolicy.REJECT) {
        return reject("Extension block rejects splitting.", command.blockId)
    }
    val offset = command.offset ?: when (val selection = snapshot.selection) {
        is EditorSelection.Text -> if (selection.anchor.parentId == command.blockId &&
            selection.anchor.sameLogicalPosition(selection.head)) selection.anchor.offset else null
        is EditorSelection.Range -> {
            val anchor = selection.anchor as? DocumentPoint.Text
            val head = selection.head as? DocumentPoint.Text
            if (anchor?.blockId == command.blockId && head?.blockId == command.blockId && anchor.offset == head.offset) {
                anchor.offset
            } else null
        }
        else -> null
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
    val destinationType = command.newBlockType ?: when (host) {
        is ExtensionTextNode -> if (host.splitPolicy == ExtensionSplitPolicy.PARAGRAPH) BuiltInTypes.paragraph else host.type
        else -> host.type
    }
    val newBlock: BlockNode = when (destinationType) {
        BuiltInTypes.paragraph -> ParagraphNode(command.newBlockId, right)
        BuiltInTypes.heading -> HeadingNode(command.newBlockId, (host as? HeadingNode)?.level ?: 1, right)
        BuiltInTypes.codeBlock -> CodeBlockNode(command.newBlockId, right, (host as? CodeBlockNode)?.language)
        BuiltInTypes.todo -> TodoNode(command.newBlockId, right)
        BuiltInTypes.toggle -> ToggleNode(command.newBlockId, right)
        host.type -> if (host is ExtensionTextNode) host.copy(id = command.newBlockId, content = right)
            else return reject("Unsupported split destination block type.", command.newBlockId)
        else -> return reject("Unsupported split destination block type.", command.newBlockId)
    }
    val document = insertAfter(snapshot.document, command.blockId, newBlock) { updated ->
        when (updated) {
            is ParagraphNode -> updated.copy(content = left)
            is ExtensionTextNode -> updated.copy(content = left)
            is HeadingNode -> updated.copy(content = left)
            is CodeBlockNode -> updated.copy(content = left)
            is TodoNode -> updated.copy(content = left)
            is ToggleNode -> updated.copy(content = left)
            else -> updated
        }
    } ?: return reject("Block is not in an editable container.", command.blockId)
    val caret = TextPosition(command.newBlockId, 0)
    return ApplyResult.Success(document, caretSelectionLike(snapshot.selection, caret), emptySet(), setOf(command.blockId, command.newBlockId))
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
    return ApplyResult.Success(document, caretSelectionLike(snapshot.selection, caret), emptySet(), setOf(first.id, second.id))
}

private fun insertBlock(snapshot: EditorSnapshot, command: EditorCommand.InsertBlock): ApplyResult {
    if (findNode(snapshot.document.root, command.block.id) != null) return reject("Block ID already exists.", command.block.id)
    val parent = command.parentId?.let { findNode(snapshot.document.root, it) }
        ?: snapshot.document.root.takeIf { command.parentId == null }
        ?: return reject("Block insertion parent was not found.", command.parentId)
    if (parent is TableNode) return reject("Insert into a table cell by specifying its parent ID.", parent.id)
    if ((parent is BulletListNode || parent is OrderedListNode) && command.block !is ListItemNode) {
        return reject("List containers accept list items.", parent.id)
    }
    val updated = updateBlockContainer(snapshot.document, command.parentId) { current ->
        current.toMutableList().apply { add(command.index.coerceIn(0, current.size), command.block) }
    } ?: return reject("Block insertion parent does not accept children.", command.parentId)
    val host = firstTextHost(command.block)
    val selection = host?.let { TextPosition(it.id, 0) }?.let { caretSelectionLike(snapshot.selection, it) }
        ?: EditorSelection.Node(command.block.id)
    return ApplyResult.Success(updated, selection, emptySet(), setOf(command.block.id) + setOfNotNull(command.parentId))
}

private data class BlockLocation(
    val parentId: NodeId?,
    val parentType: TypeId,
    val index: Int,
)

private fun moveBlock(snapshot: EditorSnapshot, command: EditorCommand.MoveBlock): ApplyResult {
    val source = findNode(snapshot.document.root, command.blockId) as? BlockNode
        ?: return reject("Block was not found.", command.blockId)
    val sourceLocation = findBlockLocation(snapshot.document.root, command.blockId)
        ?: return reject("Block is not in a movable container.", command.blockId)
    val target = command.parentId?.let { findNode(snapshot.document.root, it) }
        ?: snapshot.document.root.takeIf { command.parentId == null }
        ?: return reject("Drop target was not found.", command.parentId)
    if (command.parentId == command.blockId || command.parentId?.let { findNode(source, it) != null } == true) {
        return reject("A block cannot be moved into itself or its descendants.", command.blockId)
    }
    blockContainerType(target)
        ?: return reject("Drop target does not accept blocks.", command.parentId)

    val updated = if (sourceLocation.parentId == command.parentId) {
        updateBlockContainer(snapshot.document, command.parentId) { children ->
            val result = children.toMutableList().apply { removeAt(sourceLocation.index) }
            val requested = normalizedInsertIndex(command.index, children.size)
            val index = (requested - if (sourceLocation.index < requested) 1 else 0).coerceIn(0, result.size)
            result.add(index, source)
            result
        }
    } else {
        val removed = updateBlockContainer(snapshot.document, sourceLocation.parentId) { children ->
            children.toMutableList().apply {
                removeAt(sourceLocation.index)
                if (isEmpty() && sourceLocation.parentType in setOf(BuiltInTypes.quote, BuiltInTypes.table, BuiltInTypes.tableCell)) {
                    add(ParagraphNode(uniqueNodeId(snapshot.document, NodeId("${sourceLocation.parentId?.value ?: "document"}-paragraph"))))
                }
            }
        } ?: return reject("Block could not be removed from its current container.", command.blockId)
        updateBlockContainer(removed, command.parentId) { children ->
            children.toMutableList().apply {
                add(normalizedInsertIndex(command.index, size), source)
            }
        }
    } ?: return reject("Block could not be inserted at the drop target.", command.parentId)

    return ApplyResult.Success(
        updated,
        snapshot.selection,
        snapshot.activeMarks,
        setOf(command.blockId) + setOfNotNull(sourceLocation.parentId, command.parentId),
    )
}

private fun duplicateBlock(snapshot: EditorSnapshot, command: EditorCommand.DuplicateBlock): ApplyResult {
    val source = findNode(snapshot.document.root, command.blockId) as? BlockNode
        ?: return reject("Block was not found.", command.blockId)
    val location = findBlockLocation(snapshot.document.root, command.blockId)
        ?: return reject("Block is not in a duplicable container.", command.blockId)
    val ids = snapshot.document.root.let(::identifiedNodes).mapTo(mutableSetOf(), IdentifiedNode::id)
    val clone = duplicateNode(source, command.newBlockId, ids)
    val document = updateBlockContainer(snapshot.document, location.parentId) { children ->
        children.toMutableList().apply { add(location.index + 1, clone) }
    } ?: return reject("Block could not be duplicated.", command.blockId)
    val host = firstTextHost(clone)
    val selection = host?.let { TextPosition(it.id, 0) }?.let { EditorSelection.Text(it, it) }
        ?: EditorSelection.Node(clone.id)
    return ApplyResult.Success(
        document,
        selection,
        snapshot.activeMarks,
        identifiedNodes(clone).mapTo(linkedSetOf(), IdentifiedNode::id) + location.parentId?.let(::setOf).orEmpty(),
    )
}

private fun findBlockLocation(node: RichTextNode, id: NodeId): BlockLocation? {
    val children = directBlockChildren(node)
    children.indexOfFirst { it.id == id }.takeIf { it >= 0 }?.let {
        return BlockLocation(
            parentId = (node as? IdentifiedNode)?.id,
            parentType = node.type,
            index = it,
        )
    }
    return allStructuralChildren(node).firstNotNullOfOrNull { findBlockLocation(it, id) }
}

private fun directBlockChildren(node: RichTextNode): List<BlockNode> = when (node) {
    is DocumentNode -> node.content.filterIsInstance<BlockNode>()
    is ToggleNode -> node.children.filterIsInstance<BlockNode>()
    is QuoteNode -> node.children
    is TableNode -> node.rows.firstOrNull()?.cells?.firstOrNull()?.blocks.orEmpty()
    is TableCell -> node.blocks
    is BulletListNode -> node.items
    is OrderedListNode -> node.items
    is ListItemNode -> node.content.filterIsInstance<BlockNode>()
    else -> emptyList()
}

private fun allStructuralChildren(node: RichTextNode): List<RichTextNode> = when (node) {
    is DocumentNode -> node.content
    is ToggleNode -> node.children
    is QuoteNode -> node.children
    is TableNode -> node.rows
    is TableRow -> node.cells
    is TableCell -> node.blocks
    is BulletListNode -> node.items
    is OrderedListNode -> node.items
    is ListItemNode -> node.content
    else -> emptyList()
}

private fun blockContainerType(node: RichTextNode): TypeId? = when (node) {
    is DocumentNode, is ToggleNode, is QuoteNode, is TableNode, is TableCell,
    is BulletListNode, is OrderedListNode, is ListItemNode -> node.type
    else -> null
}

private fun updateBlockContainer(
    document: RichTextDocument,
    parentId: NodeId?,
    transform: (List<BlockNode>) -> List<BlockNode>,
): RichTextDocument? {
    fun update(node: RichTextNode): RichTextNode? {
        if (parentId == null && node is DocumentNode) {
            return node.copy(content = transform(directBlockChildren(node)))
        }
        if ((node as? IdentifiedNode)?.id == parentId && blockContainerType(node) != null) {
            return replaceBlockChildren(node, transform(directBlockChildren(node)))
        }
        return when (node) {
            is DocumentNode -> node.copy(content = node.content.map { update(it) ?: it })
            is ToggleNode -> node.copy(children = node.children.map { update(it) ?: it })
            is QuoteNode -> node.copy(children = node.children.map { update(it) as? BlockNode ?: it })
            is TableNode -> node.copy(rows = node.rows.map { update(it) as? TableRow ?: it })
            is TableRow -> node.copy(cells = node.cells.map { update(it) as? TableCell ?: it })
            is TableCell -> node.copy(blocks = node.blocks.map { update(it) as? BlockNode ?: it })
            is BulletListNode -> node.copy(items = node.items.map { update(it) as? ListItemNode ?: it })
            is OrderedListNode -> node.copy(items = node.items.map { update(it) as? ListItemNode ?: it })
            is ListItemNode -> node.copy(content = node.content.map { update(it) ?: it })
            else -> node
        }
    }
    val updated = update(document.root) as? DocumentNode ?: return null
    return updated.takeIf { parentId == null || findNode(it, parentId) != null }
        ?.let { document.copy(root = it) }
}

private fun replaceBlockChildren(node: RichTextNode, children: List<BlockNode>): RichTextNode = when (node) {
    is DocumentNode -> node.copy(content = children)
    is ToggleNode -> node.copy(children = children)
    is QuoteNode -> node.copy(children = children)
    is TableNode -> {
        val firstRow = node.rows.firstOrNull()
        val firstCell = firstRow?.cells?.firstOrNull()
        if (firstRow == null || firstCell == null) node else node.copy(
            rows = node.rows.toMutableList().apply {
                this[0] = firstRow.copy(cells = firstRow.cells.toMutableList().apply {
                    this[0] = firstCell.copy(blocks = children)
                })
            },
        )
    }
    is TableCell -> node.copy(blocks = children)
    is BulletListNode -> node.copy(items = children.map { it as ListItemNode })
    is OrderedListNode -> node.copy(items = children.map { it as ListItemNode })
    is ListItemNode -> node.copy(content = children)
    else -> node
}

private fun normalizedInsertIndex(index: Int, size: Int): Int = index.coerceIn(0, size)

private fun uniqueNodeId(document: RichTextDocument, requested: NodeId): NodeId {
    val used = identifiedNodes(document.root).mapTo(mutableSetOf(), IdentifiedNode::id)
    if (requested !in used) return requested
    var suffix = 2
    var candidate = NodeId("${requested.value}-$suffix")
    while (!used.add(candidate)) {
        suffix++
        candidate = NodeId("${requested.value}-$suffix")
    }
    return candidate
}

private fun duplicateNode(node: RichTextNode, requestedId: NodeId, used: MutableSet<NodeId>): BlockNode {
    fun nextId(base: NodeId): NodeId {
        var candidate = base
        var suffix = 2
        while (!used.add(candidate)) {
            candidate = NodeId("${base.value}-$suffix")
            suffix++
        }
        return candidate
    }
    fun copy(node: RichTextNode, root: Boolean = false): RichTextNode = when (node) {
        is ParagraphNode -> ParagraphNode(nextId(if (root) requestedId else NodeId("${node.id.value}-copy")), node.content.map(::copy))
        is ExtensionTextNode -> node.copy(
            id = nextId(if (root) requestedId else NodeId("${node.id.value}-copy")),
            content = node.content.map(::copy),
        )
        is HeadingNode -> HeadingNode(nextId(if (root) requestedId else NodeId("${node.id.value}-copy")), node.level, node.content.map(::copy))
        is CodeBlockNode -> CodeBlockNode(nextId(if (root) requestedId else NodeId("${node.id.value}-copy")), node.content.map(::copy), node.language)
        is TodoNode -> TodoNode(nextId(if (root) requestedId else NodeId("${node.id.value}-copy")), node.content.map(::copy), node.checked)
        is ToggleNode -> ToggleNode(nextId(if (root) requestedId else NodeId("${node.id.value}-copy")), node.content.map(::copy), node.children.map(::copy), node.expanded)
        is QuoteNode -> QuoteNode(nextId(if (root) requestedId else NodeId("${node.id.value}-copy")), node.children.map { copy(it) as BlockNode })
        is TableNode -> TableNode(nextId(if (root) requestedId else NodeId("${node.id.value}-copy")), node.rows.map { copy(it) as TableRow })
        is TableRow -> TableRow(node.cells.map { copy(it) as TableCell })
        is TableCell -> TableCell(node.blocks.map { copy(it) as BlockNode })
        is BulletListNode -> BulletListNode(nextId(if (root) requestedId else NodeId("${node.id.value}-copy")), node.items.map { copy(it) as ListItemNode })
        is OrderedListNode -> OrderedListNode(nextId(if (root) requestedId else NodeId("${node.id.value}-copy")), node.items.map { copy(it) as ListItemNode }, node.start)
        is ListItemNode -> ListItemNode(nextId(if (root) requestedId else NodeId("${node.id.value}-copy")), node.content.map(::copy))
        is DividerNode -> DividerNode(nextId(if (root) requestedId else NodeId("${node.id.value}-copy")))
        is ChipNode -> ChipNode(nextId(NodeId("${node.id.value}-copy")), node.label, node.payload, node.chipType)
        is TextNode -> node.copy()
        is UnknownNode -> node.copy(id = nextId(if (root) requestedId else NodeId("${node.id.value}-copy")))
        is UnknownBlockNode -> node.copy(id = nextId(if (root) requestedId else NodeId("${node.id.value}-copy")))
        else -> node
    }
    return copy(node, root = true) as BlockNode
}

private fun deleteBlock(snapshot: EditorSnapshot, command: EditorCommand.DeleteBlock): ApplyResult {
    fun remove(nodes: List<RichTextNode>): Pair<List<RichTextNode>, Boolean> {
        val index = nodes.indexOfFirst { (it as? IdentifiedNode)?.id == command.blockId }
        if (index >= 0) return nodes.toMutableList().also { it.removeAt(index) } to true

        nodes.forEachIndexed { nodeIndex, node ->
            val nested: RichTextNode? = when (node) {
                is BulletListNode -> remove(node.items).let { (items, changed) ->
                    if (changed) node.copy(items = items.map { it as ListItemNode }) else null
                }
                is OrderedListNode -> remove(node.items).let { (items, changed) ->
                    if (changed) node.copy(items = items.map { it as ListItemNode }) else null
                }
                is ListItemNode -> remove(node.content).let { (content, changed) ->
                    if (changed) node.copy(content = content) else null
                }
                is ToggleNode -> remove(node.children).let { (children, changed) ->
                    if (changed) node.copy(children = children) else null
                }
                is QuoteNode -> remove(node.children).let { (children, changed) ->
                    if (!changed) null else node.copy(
                        children = children.ifEmpty { listOf(ParagraphNode(command.blockId)) }.map { it as BlockNode },
                    )
                }
                is TableNode -> {
                    var changed = false
                    val rows = node.rows.map { row ->
                        row.copy(cells = row.cells.map { cell ->
                            val result = remove(cell.blocks)
                            if (!result.second) cell else {
                                changed = true
                                cell.copy(blocks = result.first.ifEmpty { listOf(ParagraphNode(command.blockId)) }.map { it as BlockNode })
                            }
                        })
                    }
                    if (changed) node.copy(rows = rows) else null
                }
                else -> null
            }
            if (nested != null) {
                val result = nodes.toMutableList()
                result[nodeIndex] = nested
                return result to true
            }
        }
        return nodes to false
    }

    val (content, changed) = remove(snapshot.document.root.content)
    if (!changed) return reject("Block was not found.", command.blockId)
    return ApplyResult.Success(
        snapshot.document.copy(root = DocumentNode(content)),
        snapshot.selection,
        snapshot.activeMarks,
        setOf(command.blockId),
    )
}

private fun insertTableRow(snapshot: EditorSnapshot, command: EditorCommand.InsertTableRow): ApplyResult {
    val table = findNode(snapshot.document.root, command.tableId) as? TableNode
        ?: return reject("Table was not found.", command.tableId)
    val width = table.rows.firstOrNull()?.cells?.size ?: 0
    if (width < 1 || command.blockIds.size != width) return reject("A table row needs one block ID per cell.", command.tableId)
    if (command.blockIds.toSet().size != command.blockIds.size || command.blockIds.any { findNode(snapshot.document.root, it) != null }) {
        return reject("Table row block IDs must be unique.", command.tableId)
    }
    val row = TableRow(command.blockIds.map { id -> TableCell(listOf(ParagraphNode(id))) })
    val index = command.index.coerceIn(0, table.rows.size)
    val rows = table.rows.toMutableList().apply { add(index, row) }
    val document = replaceNode(snapshot.document, table.id, table.copy(rows = rows))
        ?: return reject("Table could not be updated.", command.tableId)
    val focus = command.blockIds.first()
    return ApplyResult.Success(
        document,
        EditorSelection.Text(TextPosition(focus, 0), TextPosition(focus, 0)),
        snapshot.activeMarks,
        setOf(table.id) + command.blockIds,
    )
}

private fun deleteTableRow(snapshot: EditorSnapshot, command: EditorCommand.DeleteTableRow): ApplyResult {
    val table = findNode(snapshot.document.root, command.tableId) as? TableNode
        ?: return reject("Table was not found.", command.tableId)
    if (table.rows.size <= 1) return reject("A table must contain at least one row.", command.tableId)
    if (command.index !in table.rows.indices) return reject("Table row index is outside the table.", command.tableId)
    val rows = table.rows.toMutableList().apply { removeAt(command.index) }
    val document = replaceNode(snapshot.document, table.id, table.copy(rows = rows))
        ?: return reject("Table could not be updated.", command.tableId)
    return ApplyResult.Success(document, snapshot.selection, snapshot.activeMarks, setOf(table.id))
}

private fun insertTableColumn(snapshot: EditorSnapshot, command: EditorCommand.InsertTableColumn): ApplyResult {
    val table = findNode(snapshot.document.root, command.tableId) as? TableNode
        ?: return reject("Table was not found.", command.tableId)
    val height = table.rows.size
    if (height < 1 || command.blockIds.size != height) return reject("A table column needs one block ID per row.", command.tableId)
    if (command.blockIds.toSet().size != command.blockIds.size || command.blockIds.any { findNode(snapshot.document.root, it) != null }) {
        return reject("Table column block IDs must be unique.", command.tableId)
    }
    val width = table.rows.first().cells.size
    val index = command.index.coerceIn(0, width)
    val rows = table.rows.mapIndexed { rowIndex, row ->
        val cells = row.cells.toMutableList()
        cells.add(index, TableCell(listOf(ParagraphNode(command.blockIds[rowIndex]))))
        TableRow(cells)
    }
    val document = replaceNode(snapshot.document, table.id, table.copy(rows = rows))
        ?: return reject("Table could not be updated.", command.tableId)
    val focus = command.blockIds.first()
    return ApplyResult.Success(
        document,
        EditorSelection.Text(TextPosition(focus, 0), TextPosition(focus, 0)),
        snapshot.activeMarks,
        setOf(table.id) + command.blockIds,
    )
}

private fun deleteTableColumn(snapshot: EditorSnapshot, command: EditorCommand.DeleteTableColumn): ApplyResult {
    val table = findNode(snapshot.document.root, command.tableId) as? TableNode
        ?: return reject("Table was not found.", command.tableId)
    val width = table.rows.firstOrNull()?.cells?.size ?: 0
    if (width <= 1) return reject("A table must contain at least one column.", command.tableId)
    if (command.index !in 0 until width) return reject("Table column index is outside the table.", command.tableId)
    val rows = table.rows.map { row -> TableRow(row.cells.toMutableList().apply { removeAt(command.index) }) }
    val document = replaceNode(snapshot.document, table.id, table.copy(rows = rows))
        ?: return reject("Table could not be updated.", command.tableId)
    return ApplyResult.Success(document, snapshot.selection, snapshot.activeMarks, setOf(table.id))
}

private fun wrapList(snapshot: EditorSnapshot, command: EditorCommand.WrapList): ApplyResult {
    if (command.blockIds.isEmpty()) return reject("A list needs at least one block.")
    val content = snapshot.document.root.content.toMutableList()
    val indices = command.blockIds.map { id -> content.indexOfFirst { (it as? IdentifiedNode)?.id == id } }
    if (indices.any { it < 0 }) {
        if (command.blockIds.size != 1) return reject("Nested list wrapping supports one block at a time.")
        val block = findNode(snapshot.document.root, command.blockIds.single()) as? BlockNode
            ?: return reject("Only blocks can be wrapped.")
        val list = makeSingleItemList(snapshot, command, block)
            ?: return reject("List ID or list item ID already exists.")
        val document = replaceNode(snapshot.document, block.id, list)
            ?: return reject("Block is not in a wrappable container.", block.id)
        val host = firstTextHost(block)
        val selection = snapshot.selection.takeIf { it is EditorSelection.Text || it is EditorSelection.Range }
            ?: host?.let { TextPosition(it.id, 0) }?.let { EditorSelection.Text(it, it) }
            ?: EditorSelection.Node(list.id)
        return ApplyResult.Success(
            document,
            selection,
            emptySet(),
            setOf(block.id, list.id, command.itemIds.firstOrNull() ?: NodeId("${command.listId.value}-item-0")),
        )
    }
    if (indices != (indices.minOrNull()!!..indices.maxOrNull()!!).toList()) return reject("List blocks must be adjacent.")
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
    val selection = snapshot.selection.takeIf { it is EditorSelection.Text || it is EditorSelection.Range }
        ?: firstHost?.let { TextPosition(it.id, 0) }?.let { EditorSelection.Text(it, it) }
        ?: EditorSelection.Node(command.listId)
    return ApplyResult.Success(snapshot.document.copy(root = DocumentNode(content)), selection, emptySet(), command.blockIds.toSet() + command.listId + itemIds)
}

private fun makeSingleItemList(
    snapshot: EditorSnapshot,
    command: EditorCommand.WrapList,
    block: BlockNode,
): BlockNode? {
    val itemId = command.itemIds.firstOrNull() ?: NodeId("${command.listId.value}-item-0")
    if (findNode(snapshot.document.root, command.listId) != null) return null
    if (findNode(snapshot.document.root, itemId) != null) return null
    val item = ListItemNode(itemId, listOf(block))
    return if (command.ordered) OrderedListNode(command.listId, listOf(item)) else BulletListNode(command.listId, listOf(item))
}

private fun splitListItem(snapshot: EditorSnapshot, command: EditorCommand.SplitListItem): ApplyResult {
    val list = findListContaining(snapshot.document.root, command.itemId)
        ?: return reject("List item was not found.", command.itemId)
    val items = when (list) {
        is BulletListNode -> list.items
        is OrderedListNode -> list.items
        else -> return reject("List item was not found.", command.itemId)
    }
    val itemIndex = items.indexOfFirst { it.id == command.itemId }
    val item = items.getOrNull(itemIndex) ?: return reject("List item was not found.", command.itemId)
    if (item.content.size != 1) return reject("Only flat list items can be split.", command.itemId)
    val host = item.content.single() as? BlockNode
        ?: return reject("Only text list items can be split.", command.blockId)
    if (host.id != command.blockId) return reject("List item text block was not found.", command.blockId)
    if (findNode(snapshot.document.root, command.newItemId) != null) return reject("New list item ID already exists.", command.newItemId)
    if (findNode(snapshot.document.root, command.newBlockId) != null) return reject("New block ID already exists.", command.newBlockId)

    val offset = command.offset ?: when (val selection = snapshot.selection) {
        is EditorSelection.Text -> if (selection.anchor.parentId == command.blockId &&
            selection.anchor.sameLogicalPosition(selection.head)) selection.anchor.offset else null
        is EditorSelection.Range -> {
            val anchor = selection.anchor as? DocumentPoint.Text
            val head = selection.head as? DocumentPoint.Text
            if (anchor?.blockId == command.blockId && head?.blockId == command.blockId && anchor.offset == head.offset) {
                anchor.offset
            } else null
        }
        else -> null
    } ?: return reject("List item split requires a caret position.", command.blockId)
    val hostContent = inlineContent(host) ?: return reject("Only text list items can be split.", command.blockId)
    val text = inlineText(hostContent)
    if (offset !in 0..text.length) return reject("Split offset is outside the list item.", command.blockId)
    if (!isTextBoundary(text, offset)) return reject(Diagnostic(
        DiagnosticCode.INVALID_TEXT_BOUNDARY,
        "Split offset must not be inside a surrogate pair.",
        nodeId = command.blockId,
    ))

    val (left, right) = splitInline(hostContent, offset)
    val leftBlock = copyInlineBlock(host, left)
    val rightBlock = copyInlineBlockWithId(host, command.newBlockId, right)
    val updatedItems = items.toMutableList().apply {
        set(itemIndex, item.copy(content = listOf(leftBlock)))
        add(itemIndex + 1, ListItemNode(command.newItemId, listOf(rightBlock)))
    }
    val updatedList: BlockNode = when (list) {
        is BulletListNode -> list.copy(items = updatedItems)
        is OrderedListNode -> list.copy(items = updatedItems)
        else -> error("unreachable")
    }
    val listId = list.id
    val document = replaceNode(snapshot.document, listId, updatedList)
        ?: return reject("List could not be updated.", command.itemId)
    val caret = TextPosition(command.newBlockId, 0)
    return ApplyResult.Success(
        document,
        caretSelectionLike(snapshot.selection, caret),
        emptySet(),
        setOf(listId, command.itemId, command.blockId, command.newItemId, command.newBlockId),
    )
}

private fun findListContaining(node: RichTextNode, itemId: NodeId): BlockNode? = when (node) {
    is DocumentNode -> node.content.firstNotNullOfOrNull { findListContaining(it, itemId) }
    is BulletListNode -> if (node.items.any { it.id == itemId }) node else node.items.firstNotNullOfOrNull { findListContaining(it, itemId) }
    is OrderedListNode -> if (node.items.any { it.id == itemId }) node else node.items.firstNotNullOfOrNull { findListContaining(it, itemId) }
    is ListItemNode -> node.content.firstNotNullOfOrNull { findListContaining(it, itemId) }
    is ToggleNode -> node.children.firstNotNullOfOrNull { findListContaining(it, itemId) }
    is QuoteNode -> node.children.firstNotNullOfOrNull { findListContaining(it, itemId) }
    is TableNode -> node.rows.firstNotNullOfOrNull { findListContaining(it, itemId) }
    is TableRow -> node.cells.firstNotNullOfOrNull { findListContaining(it, itemId) }
    is TableCell -> node.blocks.firstNotNullOfOrNull { findListContaining(it, itemId) }
    else -> null
}

private fun copyInlineBlockWithId(node: BlockNode, id: NodeId, content: List<RichTextNode>): BlockNode = when (node) {
    is ParagraphNode -> ParagraphNode(id, content)
    is ExtensionTextNode -> node.copy(id = id, content = content)
    is HeadingNode -> HeadingNode(id, node.level, content)
    is CodeBlockNode -> CodeBlockNode(id, content, node.language)
    is TodoNode -> TodoNode(id, content)
    is ToggleNode -> ToggleNode(id, content, node.children, node.expanded)
    else -> node
}

private fun liftListItem(snapshot: EditorSnapshot, command: EditorCommand.LiftListItem): ApplyResult {
    val context = findListContext(snapshot.document.root, command.itemId)
        ?: return reject("List item was not found.", command.itemId)
    if (context.parentListId != null && context.parentItemId != null) {
        val item = (findNode(snapshot.document.root, command.itemId) as? ListItemNode)
            ?: return reject("List item was not found.", command.itemId)
        val document = outdentListItem(snapshot.document, context, context.parentListId, context.parentItemId, item)
            ?: return reject("List item could not be lifted.", command.itemId)
        return ApplyResult.Success(
            document,
            snapshot.selection,
            snapshot.activeMarks,
            setOfNotNull(command.itemId, context.listId, context.parentListId, context.parentItemId),
        )
    }
    val list = findNode(snapshot.document.root, context.listId) as? BlockNode
        ?: return reject("List was not found.", command.itemId)
    val items = when (list) {
        is BulletListNode -> list.items
        is OrderedListNode -> list.items
        else -> emptyList()
    }
    val itemIndex = items.indexOfFirst { it.id == context.itemId }
    if (itemIndex < 0) return reject("List item was not found.", command.itemId)
    val item = items[itemIndex]
    if (item.content.size != 1 || item.content.single() !is ParagraphNode) {
        return reject("Only flat paragraph list items can leave a list.", command.itemId)
    }
    val before = items.take(itemIndex)
    val after = items.drop(itemIndex + 1)
    val listId = list.id
    val suffixId = NodeId("${listId.value}-tail-${snapshot.revision + 1}")
    if (before.isNotEmpty() && after.isNotEmpty() && findNode(snapshot.document.root, suffixId) != null) {
        return reject("List tail ID already exists.", suffixId)
    }
    fun makeList(id: NodeId, listItems: List<ListItemNode>, start: Int): BlockNode = when (list) {
        is BulletListNode -> BulletListNode(id, listItems)
        is OrderedListNode -> OrderedListNode(id, listItems, start)
        else -> error("unreachable")
    }
    val replacement = buildList<RichTextNode> {
        if (before.isNotEmpty()) add(makeList(listId, before, list.startValue()))
        addAll(item.content)
        if (after.isNotEmpty()) {
            val suffixListId = if (before.isEmpty()) listId else suffixId
            add(makeList(suffixListId, after, list.startValue() + itemIndex + 1))
        }
    }
    fun rewrite(nodes: List<RichTextNode>): Pair<List<RichTextNode>, Boolean> {
        nodes.forEachIndexed { index, node ->
            if ((node as? IdentifiedNode)?.id == listId) {
                return nodes.toMutableList().apply {
                    removeAt(index)
                    addAll(index, replacement)
                } to true
            }
        }
        nodes.forEachIndexed { index, node ->
            val nested: RichTextNode? = when (node) {
                is DocumentNode -> rewrite(node.content).let { (content, changed) -> if (changed) node.copy(content = content) else null }
                is BulletListNode -> rewrite(node.items).let { (items, changed) -> if (changed) node.copy(items = items.map { it as ListItemNode }) else null }
                is OrderedListNode -> rewrite(node.items).let { (items, changed) -> if (changed) node.copy(items = items.map { it as ListItemNode }) else null }
                is ListItemNode -> rewrite(node.content).let { (content, changed) -> if (changed) node.copy(content = content) else null }
                is ToggleNode -> rewrite(node.children).let { (children, changed) -> if (changed) node.copy(children = children) else null }
                is QuoteNode -> rewrite(node.children).let { (children, changed) -> if (changed) node.copy(children = children.map { it as BlockNode }) else null }
                is TableNode -> {
                    var changed = false
                    val rows = node.rows.map { row ->
                        row.copy(cells = row.cells.map { cell ->
                            val (blocks, cellChanged) = rewrite(cell.blocks)
                            if (cellChanged) {
                                changed = true
                                cell.copy(blocks = blocks.map { it as BlockNode })
                            } else cell
                        })
                    }
                    if (changed) node.copy(rows = rows) else null
                }
                else -> null
            }
            if (nested != null) {
                val result = nodes.toMutableList()
                result[index] = nested
                return result to true
            }
        }
        return nodes to false
    }
    val (content, changed) = rewrite(snapshot.document.root.content)
    if (!changed) return reject("List item could not be lifted.", command.itemId)
    val host = item.content.asSequence().mapNotNull(::firstTextHost).firstOrNull()
    val selection = host?.let { TextPosition(it.id, 0) }?.let { EditorSelection.Text(it, it) } ?: EditorSelection.Node(item.id)
    val changedNodeIds = setOf(command.itemId, listId) +
        (if (before.isNotEmpty() && after.isNotEmpty()) setOf(suffixId) else emptySet()) +
        item.content.mapNotNull { (it as? IdentifiedNode)?.id }
    return ApplyResult.Success(
        snapshot.document.copy(root = DocumentNode(content)),
        selection,
        emptySet(),
        changedNodeIds,
    )
}

private fun RichTextNode.startValue(): Int = (this as? OrderedListNode)?.start ?: 1

private fun markCommand(
    snapshot: EditorSnapshot,
    mark: Mark,
    explicitSelection: EditorSelection?,
    remove: Boolean?,
): ApplyResult {
    val selection = explicitSelection ?: snapshot.selection
    validateSelection(snapshot.document, selection)?.let { return reject(it) }
    val range = resolveDocumentTextRange(snapshot.document, selection) ?: return reject("Text selection does not resolve.")
    if (mark is Link && remove != true && (mark.href.isBlank() || mark.href.any { it.code < 0x20 })) return reject("Link href is invalid.")
    if (range.start.sameLogicalPosition(range.end)) {
        val type = mark.type
        val active = snapshot.activeMarks.toMutableSet()
        if (remove == true || (remove == null && type in active)) active.remove(type) else active.add(type)
        return ApplyResult.Success(snapshot.document, selection, active)
    }
    val shouldRemove = remove ?: rangeHasMark(snapshot.document, range, mark.type)
    val document = mapTextHosts(snapshot.document) { host ->
        val bounds = range.localBounds(host.id) ?: return@mapTextHosts host
        host.copy(content = applyMark(host.content, bounds.first, bounds.second, mark, shouldRemove))
    }
        val nextActiveMarks = if (remove == true || shouldRemove) {
            activeMarksForTextRange(document, range, snapshot.activeMarks) - mark.type
        } else {
            activeMarksForTextRange(document, range, snapshot.activeMarks) + mark.type
        }
        return ApplyResult.Success(document, selection, nextActiveMarks)
}

private fun setHeadingLevel(snapshot: EditorSnapshot, command: EditorCommand.SetHeadingLevel): ApplyResult {
    val node = findNode(snapshot.document.root, command.blockId) as? HeadingNode
        ?: return reject("Heading was not found.", command.blockId)
    if (command.level !in 1..6) return reject("Heading level must be between 1 and 6.", command.blockId)
    val document = replaceNode(snapshot.document, node.id, node.copy(level = command.level))
        ?: return reject("Heading is not editable.", command.blockId)
    return ApplyResult.Success(document, snapshot.selection, snapshot.activeMarks, if (node.level == command.level) emptySet() else setOf(node.id))
}

private fun setBlockType(snapshot: EditorSnapshot, command: EditorCommand.SetBlockType): ApplyResult {
    val current = findNode(snapshot.document.root, command.blockId) as? BlockNode
        ?: return reject("Block was not found.", command.blockId)
    val content = inlineContent(current)
    val quoteChildId = NodeId("${current.id.value}-content")
    val replacement: BlockNode = when (command.type) {
        BuiltInTypes.paragraph -> ParagraphNode(current.id, content ?: return reject("Block does not contain editable text.", command.blockId))
        BuiltInTypes.heading -> HeadingNode(current.id, command.headingLevel.coerceIn(1, 6), content ?: return reject("Block does not contain editable text.", command.blockId))
        BuiltInTypes.codeBlock -> CodeBlockNode(current.id, content ?: return reject("Block does not contain editable text.", command.blockId), command.language)
        BuiltInTypes.todo -> TodoNode(
            current.id,
            content ?: return reject("Block does not contain editable text.", command.blockId),
            checked = (current as? TodoNode)?.checked ?: false,
        )
        BuiltInTypes.toggle -> ToggleNode(
            current.id,
            content ?: return reject("Block does not contain editable text.", command.blockId),
            children = (current as? ToggleNode)?.children.orEmpty(),
            expanded = (current as? ToggleNode)?.expanded ?: true,
        )
        BuiltInTypes.quote -> {
            if (findNode(snapshot.document.root, quoteChildId) != null) return reject("Quote content ID already exists.", quoteChildId)
            val inline = content ?: return reject("Block does not contain editable text.", command.blockId)
            QuoteNode(current.id, listOf(copyInlineBlockWithId(current, quoteChildId, inline)))
        }
        BuiltInTypes.divider -> {
            if (content?.let(::inlineText).orEmpty().isNotEmpty()) return reject("Divider conversion requires an empty block.", command.blockId)
            DividerNode(current.id)
        }
        else -> return reject("Unsupported built-in block type '${command.type}'.", command.blockId)
    }
    if (replacement.type == current.type && replacement == current) return ApplyResult.Success(snapshot.document, snapshot.selection, snapshot.activeMarks)
    val document = replaceNode(snapshot.document, current.id, replacement)
        ?: return reject("Block is not in an editable container.", command.blockId)
    val selection = if (command.type == BuiltInTypes.quote) {
        snapshot.selection.replaceTextParent(current.id, quoteChildId)
    } else snapshot.selection
    return ApplyResult.Success(
        document,
        selection,
        snapshot.activeMarks,
        setOf(command.blockId, quoteChildId),
    )
}

private fun applyBlockInputRule(snapshot: EditorSnapshot, command: EditorCommand.ApplyBlockInputRule): ApplyResult {
    if (command.prefix.isEmpty()) return reject("Input rule prefix must not be empty.", command.blockId)
    val host = snapshot.document.textHosts().firstOrNull { it.id == command.blockId }
        ?: return reject("Input rule host was not found.", command.blockId)
    if (!host.text.startsWith(command.prefix)) return reject("Input rule prefix is no longer present.", command.blockId)
    val removed = replaceText(
        snapshot,
        EditorCommand.ReplaceText("", TextPosition(command.blockId, 0), TextPosition(command.blockId, command.prefix.length)),
    )
    if (removed is ApplyResult.Rejected) return removed
    val afterRemoval = EditorSnapshot(
        removed.document,
        snapshot.selection.removeTextPrefix(command.blockId, command.prefix.length),
        removed.activeMarks,
        snapshot.revision,
    )
    val converted = applyCommand(afterRemoval, command.conversion)
    if (converted is ApplyResult.Rejected) return converted
    return ApplyResult.Success(
        converted.document,
        converted.selection,
        converted.activeMarks,
        converted.changedNodeIds + removed.changedNodeIds,
    )
}

private fun toggleTodo(snapshot: EditorSnapshot, command: EditorCommand.ToggleTodo): ApplyResult {
    val node = findNode(snapshot.document.root, command.blockId) as? TodoNode
        ?: return reject("Todo block was not found.", command.blockId)
    val document = replaceNode(snapshot.document, node.id, node.copy(checked = !node.checked))
        ?: return reject("Todo block is not editable.", command.blockId)
    return ApplyResult.Success(document, snapshot.selection, snapshot.activeMarks, setOf(node.id))
}

private fun toggleToggle(snapshot: EditorSnapshot, command: EditorCommand.ToggleToggle): ApplyResult {
    val node = findNode(snapshot.document.root, command.blockId) as? ToggleNode
        ?: return reject("Toggle block was not found.", command.blockId)
    val document = replaceNode(snapshot.document, node.id, node.copy(expanded = !node.expanded))
        ?: return reject("Toggle block is not editable.", command.blockId)
    return ApplyResult.Success(document, snapshot.selection, snapshot.activeMarks, setOf(node.id))
}

private fun indentBlock(snapshot: EditorSnapshot, command: EditorCommand.IndentBlock): ApplyResult =
    indentOrOutdent(snapshot, command.blockId, indent = true)

private fun outdentBlock(snapshot: EditorSnapshot, command: EditorCommand.OutdentBlock): ApplyResult =
    indentOrOutdent(snapshot, command.blockId, indent = false)

private fun indentOrOutdent(snapshot: EditorSnapshot, blockId: NodeId, indent: Boolean): ApplyResult {
    val context = findListContext(snapshot.document.root, blockId)
    if (context == null) {
        val document = moveRelativeToToggle(snapshot.document, blockId, indent)
            ?: return reject(
                if (indent) "Block cannot be indented here." else "Block is not a toggle child.",
                blockId,
            )
        return ApplyResult.Success(document, snapshot.selection, snapshot.activeMarks, setOf(blockId))
    }
    val source = findNode(snapshot.document.root, context.listId) as? BlockNode
        ?: return reject("List was not found.", blockId)
    val sourceItems = when (source) {
        is BulletListNode -> source.items
        is OrderedListNode -> source.items
        else -> return reject("Unsupported list.", blockId)
    }
    val item = sourceItems.getOrNull(context.itemIndex)
        ?: return reject("List item was not found.", blockId)

    if (indent) {
        if (context.itemIndex == 0) return reject("Block cannot be indented here.", blockId)
        val previous = sourceItems[context.itemIndex - 1]
        val nestedId = NodeId("${previous.id.value}-nested-${snapshot.revision + 1}")
        val nested = appendNestedList(previous, source, item, nestedId)
        val updatedItems = sourceItems.toMutableList()
        updatedItems[context.itemIndex - 1] = nested
        updatedItems.removeAt(context.itemIndex)
        val document = rewriteList(snapshot.document, context.listId, updatedItems)
            ?: return reject("List could not be updated.", blockId)
        return ApplyResult.Success(
            document,
            snapshot.selection,
            snapshot.activeMarks,
            setOf(blockId, context.listId, previous.id, item.id),
        )
    }

    val parentListId = context.parentListId
        ?: return reject("Outdent is only available for nested list items.", blockId)
    val parentItemId = context.parentItemId
        ?: return reject("Outdent is only available for nested list items.", blockId)
    val document = outdentListItem(snapshot.document, context, parentListId, parentItemId, item)
        ?: return reject("List item could not be outdented.", blockId)
    return ApplyResult.Success(
        document,
        snapshot.selection,
        snapshot.activeMarks,
        setOf(blockId, context.listId, parentListId, parentItemId, item.id),
    )
}

/** Moves a block into the preceding toggle, or one level out of a toggle. */
private fun moveRelativeToToggle(
    document: RichTextDocument,
    blockId: NodeId,
    indent: Boolean,
): RichTextDocument? {
    fun rewrite(nodes: List<RichTextNode>): Pair<List<RichTextNode>, Boolean> {
        if (indent) {
            val index = nodes.indexOfFirst { (it as? IdentifiedNode)?.id == blockId }
            val previous = nodes.getOrNull(index - 1) as? ToggleNode
            if (index > 0 && previous != null) {
                val result = nodes.toMutableList()
                result[index - 1] = previous.copy(children = previous.children + nodes[index])
                result.removeAt(index)
                return result to true
            }
        } else {
            nodes.forEachIndexed { index, node ->
                if (node is ToggleNode) {
                    val childIndex = node.children.indexOfFirst { (it as? IdentifiedNode)?.id == blockId }
                    if (childIndex >= 0) {
                        val result = nodes.toMutableList()
                        val child = node.children[childIndex]
                        result[index] = node.copy(children = node.children.toMutableList().also { it.removeAt(childIndex) })
                        result.add(index + 1, child)
                        return result to true
                    }
                }
            }
        }

        nodes.forEachIndexed { index, node ->
            val nested: RichTextNode? = when (node) {
                is BulletListNode -> rewrite(node.items).let { (items, changed) ->
                    if (changed) node.copy(items = items.map { it as ListItemNode }) else null
                }
                is OrderedListNode -> rewrite(node.items).let { (items, changed) ->
                    if (changed) node.copy(items = items.map { it as ListItemNode }) else null
                }
                is ListItemNode -> rewrite(node.content).let { (content, changed) ->
                    if (changed) node.copy(content = content) else null
                }
                is ToggleNode -> rewrite(node.children).let { (children, changed) ->
                    if (changed) node.copy(children = children) else null
                }
                is QuoteNode -> rewrite(node.children).let { (children, changed) ->
                    if (changed) node.copy(children = children.map { it as BlockNode }) else null
                }
                is TableNode -> {
                    var changed = false
                    val rows = node.rows.map { row ->
                        row.copy(cells = row.cells.map { cell ->
                            val (blocks, cellChanged) = rewrite(cell.blocks)
                            if (cellChanged) {
                                changed = true
                                cell.copy(blocks = blocks.map { it as BlockNode })
                            } else cell
                        })
                    }
                    if (changed) node.copy(rows = rows) else null
                }
                else -> null
            }
            if (nested != null) {
                val result = nodes.toMutableList()
                result[index] = nested
                return result to true
            }
        }
        return nodes to false
    }

    val (content, changed) = rewrite(document.root.content)
    return if (changed) document.copy(root = DocumentNode(content)) else null
}

private data class ListContext(
    val listId: NodeId,
    val itemId: NodeId,
    val itemIndex: Int,
    val parentListId: NodeId?,
    val parentItemId: NodeId?,
)

private fun findListContext(root: DocumentNode, blockId: NodeId): ListContext? {
    lateinit var search: (RichTextNode, NodeId?, NodeId?) -> ListContext?
    fun searchList(list: BlockNode, parentListId: NodeId?, parentItemId: NodeId?): ListContext? {
        val items = when (list) {
            is BulletListNode -> list.items
            is OrderedListNode -> list.items
            else -> return null
        }
        items.forEachIndexed { index, item ->
            item.content.firstNotNullOfOrNull { search(it, list.id, item.id) }?.let { return it }
            if (findNode(item, blockId) != null) return ListContext(list.id, item.id, index, parentListId, parentItemId)
        }
        return null
    }

    search = { node, parentListId, parentItemId ->
        when (node) {
            is BulletListNode -> searchList(node, parentListId, parentItemId)
            is OrderedListNode -> searchList(node, parentListId, parentItemId)
            is ListItemNode -> node.content.firstNotNullOfOrNull { search(it, parentListId, node.id) }
            is ToggleNode -> node.children.firstNotNullOfOrNull { search(it, parentListId, parentItemId) }
            is QuoteNode -> node.children.firstNotNullOfOrNull { search(it, parentListId, parentItemId) }
            is TableNode -> node.rows.firstNotNullOfOrNull { search(it, parentListId, parentItemId) }
            is TableRow -> node.cells.firstNotNullOfOrNull { search(it, parentListId, parentItemId) }
            is TableCell -> node.blocks.firstNotNullOfOrNull { search(it, parentListId, parentItemId) }
            is DocumentNode -> node.content.firstNotNullOfOrNull { search(it, null, null) }
            else -> null
        }
    }
    return search(root, null, null)
}

private fun appendNestedList(
    previous: ListItemNode,
    source: BlockNode,
    item: ListItemNode,
    nestedId: NodeId,
): ListItemNode {
    val existingIndex = previous.content.indexOfLast { child ->
        when {
            source is BulletListNode -> child is BulletListNode
            source is OrderedListNode -> child is OrderedListNode
            else -> false
        }
    }
    val content = previous.content.toMutableList()
    if (existingIndex >= 0) {
        val existing = content[existingIndex]
        content[existingIndex] = when {
            existing is BulletListNode -> existing.copy(items = existing.items + item)
            existing is OrderedListNode -> existing.copy(items = existing.items + item)
            else -> existing
        }
    } else {
        content += when (source) {
            is BulletListNode -> BulletListNode(nestedId, listOf(item))
            is OrderedListNode -> OrderedListNode(nestedId, listOf(item), start = source.start)
            else -> error("Unsupported list")
        }
    }
    return previous.copy(content = content)
}

private fun rewriteList(document: RichTextDocument, listId: NodeId, items: List<ListItemNode>): RichTextDocument? {
    fun rewrite(node: RichTextNode): RichTextNode = when (node) {
        is DocumentNode -> node.copy(content = node.content.map { rewrite(it) })
        is BulletListNode -> if (node.id == listId) node.copy(items = items) else node.copy(items = node.items.map { rewrite(it) as ListItemNode })
        is OrderedListNode -> if (node.id == listId) node.copy(items = items) else node.copy(items = node.items.map { rewrite(it) as ListItemNode })
        is ListItemNode -> node.copy(content = node.content.map(::rewrite))
        is ToggleNode -> node.copy(children = node.children.map(::rewrite))
        is QuoteNode -> node.copy(children = node.children.map { rewrite(it) as BlockNode })
        is TableNode -> node.copy(rows = node.rows.map { row ->
            row.copy(cells = row.cells.map { cell ->
                cell.copy(blocks = cell.blocks.map { rewrite(it) as BlockNode })
            })
        })
        is TableRow -> node.copy(cells = node.cells.map { rewrite(it) as TableCell })
        is TableCell -> node.copy(blocks = node.blocks.map { rewrite(it) as BlockNode })
        else -> node
    }
    val result = rewrite(document.root) as DocumentNode
    val updated = document.copy(root = result)
    return updated.takeIf { findNode(it.root, listId) != null }
}

private fun outdentListItem(
    document: RichTextDocument,
    context: ListContext,
    parentListId: NodeId,
    parentItemId: NodeId,
    item: ListItemNode,
): RichTextDocument? {
    lateinit var rewrite: (RichTextNode) -> RichTextNode
    fun rewriteChild(node: RichTextNode): List<RichTextNode> = when (node) {
        is BulletListNode -> if (node.id == context.listId) {
            val remaining = node.items.filterNot { it.id == item.id }
            if (remaining.isEmpty()) emptyList() else listOf(node.copy(items = remaining))
        } else listOf(rewrite(node))
        is OrderedListNode -> if (node.id == context.listId) {
            val remaining = node.items.filterNot { it.id == item.id }
            if (remaining.isEmpty()) emptyList() else listOf(node.copy(items = remaining))
        } else listOf(rewrite(node))
        else -> listOf(rewrite(node))
    }

    rewrite = { node -> when (node) {
        is DocumentNode -> node.copy(content = node.content.map { rewrite(it) })
        is BulletListNode -> {
            val rewritten = node.items.map { rewrite(it) as ListItemNode }.toMutableList()
            if (node.id == parentListId) {
                val parentIndex = rewritten.indexOfFirst { it.id == parentItemId }
                if (parentIndex >= 0) rewritten.add(parentIndex + 1, item)
            }
            node.copy(items = rewritten)
        }
        is OrderedListNode -> {
            val rewritten = node.items.map { rewrite(it) as ListItemNode }.toMutableList()
            if (node.id == parentListId) {
                val parentIndex = rewritten.indexOfFirst { it.id == parentItemId }
                if (parentIndex >= 0) rewritten.add(parentIndex + 1, item)
            }
            node.copy(items = rewritten)
        }
        is ListItemNode -> node.copy(content = node.content.flatMap(::rewriteChild))
        is ToggleNode -> node.copy(children = node.children.flatMap(::rewriteChild))
        is QuoteNode -> node.copy(children = node.children.flatMap(::rewriteChild).map { it as BlockNode })
        is TableNode -> node.copy(rows = node.rows.map { row ->
            row.copy(cells = row.cells.map { cell ->
                cell.copy(blocks = cell.blocks.flatMap(::rewriteChild).map { it as BlockNode })
            })
        })
        is TableRow -> node.copy(cells = node.cells.map { rewrite(it) as TableCell })
        is TableCell -> node.copy(blocks = node.blocks.flatMap(::rewriteChild).map { it as BlockNode })
        else -> node
    } }

    val result = rewrite(document.root) as DocumentNode
    val updated = document.copy(root = result)
    return updated.takeIf {
        findNode(it.root, parentItemId) != null && findNode(it.root, item.id) != null
    }
}

private fun replaceNode(document: RichTextDocument, id: NodeId, replacement: RichTextNode): RichTextDocument? {
    fun rewrite(nodes: List<RichTextNode>): Pair<List<RichTextNode>, Boolean> {
        nodes.forEachIndexed { index, node ->
            if ((node as? IdentifiedNode)?.id == id) {
                val result = nodes.toMutableList()
                result[index] = replacement
                return result to true
            }
        }
        nodes.forEachIndexed { index, node ->
            val nested: RichTextNode? = when (node) {
                is BulletListNode -> rewrite(node.items).let { (items, changed) -> if (changed) node.copy(items = items.map { it as ListItemNode }) else null }
                is OrderedListNode -> rewrite(node.items).let { (items, changed) -> if (changed) node.copy(items = items.map { it as ListItemNode }) else null }
                is ListItemNode -> rewrite(node.content).let { (content, changed) -> if (changed) node.copy(content = content) else null }
                is ToggleNode -> rewrite(node.children).let { (children, changed) -> if (changed) node.copy(children = children) else null }
                is QuoteNode -> rewrite(node.children).let { (children, changed) ->
                    if (changed) node.copy(children = children.map { it as BlockNode }) else null
                }
                is TableNode -> {
                    var changed = false
                    val rows = node.rows.map { row ->
                        row.copy(cells = row.cells.map { cell ->
                            val (blocks, cellChanged) = rewrite(cell.blocks)
                            if (cellChanged) {
                                changed = true
                                cell.copy(blocks = blocks.map { it as BlockNode })
                            } else cell
                        })
                    }
                    if (changed) node.copy(rows = rows) else null
                }
                is TableRow -> rewrite(node.cells).let { (cells, changed) ->
                    if (changed) node.copy(cells = cells.map { it as TableCell }) else null
                }
                is TableCell -> rewrite(node.blocks).let { (blocks, changed) ->
                    if (changed) node.copy(blocks = blocks.map { it as BlockNode }) else null
                }
                else -> null
            }
            if (nested != null) {
                val result = nodes.toMutableList()
                result[index] = nested
                return result to true
            }
        }
        return nodes to false
    }
    val (content, changed) = rewrite(document.root.content)
    return document.takeIf { changed }?.copy(root = DocumentNode(content))
}

private data class TextRange(val start: TextPosition, val end: TextPosition, val hosts: List<TextHost>) {
    fun localBounds(id: NodeId): Pair<Int, Int>? {
        if (hosts.none { it.id == id }) return null
        val start = if (start.parentId == id) start.offset else if (hosts.indexOfFirst { it.id == start.parentId } < hosts.indexOfFirst { it.id == id }) 0 else null
        val end = if (end.parentId == id) end.offset else if (hosts.indexOfFirst { it.id == end.parentId } > hosts.indexOfFirst { it.id == id }) Int.MAX_VALUE else null
        return if (start != null && end != null) start to end else null
    }
}

private fun caretSelectionLike(selection: EditorSelection, caret: TextPosition): EditorSelection =
    if (selection is EditorSelection.Range) {
        val point = DocumentPoint.Text(caret.parentId, caret.offset)
        EditorSelection.Range(point, point)
    } else EditorSelection.Text(caret, caret)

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

private fun resolveDocumentTextRange(document: RichTextDocument, selection: EditorSelection): TextRange? {
    return when (selection) {
    is EditorSelection.Text -> resolveRange(document, selection)
    is EditorSelection.Range -> {
        val points = normalizedDocumentRange(document, selection.anchor, selection.head) ?: return null
        val index = documentIndexForPoints(document, points.first, points.second)
        val anchorOffset = index.globalOffset(points.first) ?: return null
        val headOffset = index.globalOffset(points.second) ?: return null
        val startOffset = minOf(anchorOffset, headOffset)
        val endOffset = maxOf(anchorOffset, headOffset)
        val startPoint = if (anchorOffset <= headOffset) points.first else points.second
        val endPoint = if (anchorOffset <= headOffset) points.second else points.first
        val startText = when (startPoint) {
            is DocumentPoint.Text -> startPoint
            is DocumentPoint.NodeBoundary -> index.textPointAtOrAfter(startOffset)
        } ?: return null
        val endText = when (endPoint) {
            is DocumentPoint.Text -> endPoint
            is DocumentPoint.NodeBoundary -> index.textPointAtOrBefore(endOffset)
        } ?: return null
        if ((index.compare(startText, endText) ?: 1) > 0) return null
        val byId = document.textHosts().associateBy(TextHost::id)
        TextRange(
            TextPosition(startText.blockId, startText.offset),
            TextPosition(endText.blockId, endText.offset),
            index.textPoints().mapNotNull { byId[it.blockId] },
        )
    }
    else -> null
    }
}

private fun replaceRange(document: RichTextDocument, range: TextRange, replacement: String, marks: List<Mark>): RichTextDocument {
    if (range.start.parentId == range.end.parentId) {
        val directIndex = document.root.content.indexOfFirst { (it as? IdentifiedNode)?.id == range.start.parentId }
        val block = (document.root.content.getOrNull(directIndex) as? BlockNode)
            ?: findNode(document.root, range.start.parentId) as? BlockNode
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
                val replacement = copyInlineBlock(block, nextContent)
                if (directIndex >= 0) {
                    val root = document.root.content.toMutableList()
                    root[directIndex] = replacement
                    return document.copy(root = DocumentNode(root))
                }
                return replaceNode(document, block.id, replacement) ?: document
            }
            return document
        }
    }
    return mapTextHosts(document) { host ->
        val bounds = range.localBounds(host.id) ?: return@mapTextHosts host
        val (from, to) = bounds
        val content = deleteInline(host.content, from, to).let {
            if (host.id == range.start.parentId && replacement.isNotEmpty()) insertInline(it, from, replacement, marks)
            else it
        }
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

private fun canUseFastDocumentTextEditPath(
    command: EditorCommand,
    result: ApplyResult,
    before: EditorSnapshot,
    schema: CompiledSchema,
): Boolean {
    if (command !is EditorCommand.ReplaceDocumentRange) return false
    val success = result as? ApplyResult.Success ?: return false
    if (success.changedNodeIds.size != 1) return false
    val selection = success.selection as? EditorSelection.Range ?: return false
    val caret = selection.anchor as? DocumentPoint.Text ?: return false
    if (selection.head != caret) return false
    val originalRange = if (command.from != null && command.to != null) {
        EditorSelection.Range(command.from, command.to)
    } else before.selection as? EditorSelection.Range ?: return false
    val from = originalRange.anchor as? DocumentPoint.Text ?: return false
    val to = originalRange.head as? DocumentPoint.Text ?: return false
    if (from.blockId != to.blockId || from.blockId != caret.blockId) return false
    val block = success.document.root.content.firstOrNull { (it as? IdentifiedNode)?.id == caret.blockId } as? BlockNode
        ?: return false
    val inline = inlineContent(block) ?: return false
    if (inline.any { node ->
            node is TextNode && !isWellFormedUtf16(node.text)
        }
    ) return false
    val localDocument = RichTextDocument(
        success.document.id,
        success.document.schema,
        DocumentNode(listOf(block)),
    )
    val normalized = DocumentNormalizer.normalize(localDocument, schema, ensureTrailingParagraph = false).document
    if (normalized.root.content.singleOrNull() != block) return false
    return SchemaValidator.validate(normalized, schema, EditorConstraints(), AllowAllPolicy).isValid
}

private fun fastTextEditCharacterDelta(command: EditorCommand, before: EditorSnapshot): Int? {
    return when (command) {
        is EditorCommand.InsertText -> command.text.length
        is EditorCommand.ReplaceDocumentRange -> {
            val range = if (command.from != null && command.to != null) {
                EditorSelection.Range(command.from, command.to)
            } else before.selection as? EditorSelection.Range ?: return null
            val from = range.anchor as? DocumentPoint.Text ?: return null
            val to = range.head as? DocumentPoint.Text ?: return null
            if (from.blockId != to.blockId) return null
            command.text.length - (maxOf(from.offset, to.offset) - minOf(from.offset, to.offset))
        }
        else -> null
    }
}

private fun isWellFormedUtf16(value: String): Boolean {
    var index = 0
    while (index < value.length) {
        val current = value[index]
        if (current.isHighSurrogate()) {
            if (index + 1 >= value.length || !value[index + 1].isLowSurrogate()) return false
            index += 2
        } else {
            if (current.isLowSurrogate()) return false
            index++
        }
    }
    return true
}

private fun mapTextHosts(document: RichTextDocument, update: (TextHost) -> TextHost): RichTextDocument =
    document.copy(root = mapNode(document.root) { node ->
        when (node) {
            is ParagraphNode -> update(TextHost(node.id, node.content)).let { copyInlineBlock(node, it.content) }
            is ExtensionTextNode -> update(TextHost(node.id, node.content)).let { copyInlineBlock(node, it.content) }
            is HeadingNode -> update(TextHost(node.id, node.content)).let { copyInlineBlock(node, it.content) }
            is CodeBlockNode -> update(TextHost(node.id, node.content)).let { copyInlineBlock(node, it.content) }
            is TodoNode -> update(TextHost(node.id, node.content)).let { copyInlineBlock(node, it.content) }
            is ToggleNode -> update(TextHost(node.id, node.content)).let { copyInlineBlock(node, it.content) }
            else -> node
        }
    } as DocumentNode)

private fun mapNode(node: RichTextNode, transform: (RichTextNode) -> RichTextNode): RichTextNode {
    val children = when (node) {
        is DocumentNode -> node.copy(content = node.content.map { mapNode(it, transform) })
        is ParagraphNode -> node
        is ExtensionTextNode -> node
        is HeadingNode -> node
        is CodeBlockNode -> node
        is TodoNode -> node
        is ToggleNode -> node.copy(children = node.children.map { mapNode(it, transform) })
        is QuoteNode -> node.copy(children = node.children.map { mapNode(it, transform) as BlockNode })
        is TableNode -> node.copy(rows = node.rows.map { mapNode(it, transform) as TableRow })
        is TableRow -> node.copy(cells = node.cells.map { mapNode(it, transform) as TableCell })
        is TableCell -> node.copy(blocks = node.blocks.map { mapNode(it, transform) as BlockNode })
        is DividerNode -> node
        is BulletListNode -> node.copy(items = node.items.map { mapNode(it, transform) as ListItemNode })
        is OrderedListNode -> node.copy(items = node.items.map { mapNode(it, transform) as ListItemNode })
        is ListItemNode -> node.copy(content = node.content.map { mapNode(it, transform) })
        is TextNode, is OpaqueNode -> node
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
                is ToggleNode -> rewrite(node.children)?.let { node.copy(children = it) }
                is QuoteNode -> rewrite(node.children)?.let { updated -> node.copy(children = updated.map { it as BlockNode }) }
                is TableNode -> {
                    var changed = false
                    val rows = node.rows.map { row ->
                        row.copy(cells = row.cells.map { cell ->
                            val updated = rewrite(cell.blocks)
                            if (updated == null) cell else {
                                changed = true
                                cell.copy(blocks = updated.map { it as BlockNode })
                            }
                        })
                    }
                    if (changed) node.copy(rows = rows) else null
                }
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
    is ExtensionTextNode -> node.content
    is HeadingNode -> node.content
    is CodeBlockNode -> node.content
    is TodoNode -> node.content
    is ToggleNode -> node.content
    else -> null
}

private fun copyInlineBlock(node: BlockNode, content: List<RichTextNode>): BlockNode = when (node) {
    is ParagraphNode -> node.copy(content = content)
    is ExtensionTextNode -> node.copy(content = content)
    is HeadingNode -> node.copy(content = content)
    is CodeBlockNode -> node.copy(content = content)
    is TodoNode -> node.copy(content = content)
    is ToggleNode -> node.copy(content = content)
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
                is ToggleNode -> find(node.children)
                is QuoteNode -> find(node.children)
                is TableNode -> node.rows.firstNotNullOfOrNull { find(it.cells.flatMap(TableCell::blocks)) }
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
            val extensionMergeAllowed = when {
                first is ExtensionTextNode && second is ExtensionTextNode ->
                    first.type == second.type && first.mergePolicy == ExtensionMergePolicy.SAME_TYPE &&
                        second.mergePolicy == ExtensionMergePolicy.SAME_TYPE
                first is ExtensionTextNode || second is ExtensionTextNode -> false
                else -> true
            }
            if (first != null && second != null && firstContent != null && secondContent != null && extensionMergeAllowed) {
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
                is QuoteNode -> rewrite(node.children).let { (updated, changed) ->
                    if (changed) node.copy(children = updated.map { it as BlockNode }) else null
                }
                is TableNode -> {
                    var changed = false
                    val rows = node.rows.map { row ->
                        row.copy(cells = row.cells.map { cell ->
                            val (updated, cellChanged) = rewrite(cell.blocks)
                            if (cellChanged) {
                                changed = true
                                cell.copy(blocks = updated.map { it as BlockNode })
                            } else cell
                        })
                    }
                    if (changed) node.copy(rows = rows) else null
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
        is ToggleNode -> node.children.firstNotNullOfOrNull { findNode(it, id) }
        is QuoteNode -> node.children.firstNotNullOfOrNull { findNode(it, id) }
        is TableNode -> node.rows.firstNotNullOfOrNull { findNode(it, id) }
        is TableRow -> node.cells.firstNotNullOfOrNull { findNode(it, id) }
        is TableCell -> node.blocks.firstNotNullOfOrNull { findNode(it, id) }
        else -> null
    }
}

private fun firstTextHost(node: RichTextNode): IdentifiedNode? = when (node) {
    is ParagraphNode -> node
    is ExtensionTextNode -> node
    is HeadingNode -> node
    is CodeBlockNode -> node
    is TodoNode -> node
    is ToggleNode -> node.children.firstNotNullOfOrNull(::firstTextHost) ?: node
    is QuoteNode -> node.children.firstNotNullOfOrNull(::firstTextHost)
    is TableNode -> node.rows.firstNotNullOfOrNull(::firstTextHost)
    is TableRow -> node.cells.firstNotNullOfOrNull(::firstTextHost)
    is TableCell -> node.blocks.firstNotNullOfOrNull(::firstTextHost)
    is DividerNode -> null
    is ListItemNode -> node.content.firstNotNullOfOrNull(::firstTextHost)
    else -> null
}

private fun inlineLength(node: RichTextNode): Int = when (node) {
    is TextNode -> node.text.length
    is ChipNode -> 1
    else -> 0
}

private fun EditorSelection.removeTextPrefix(id: NodeId, length: Int): EditorSelection = when (this) {
    is EditorSelection.Text -> copy(
        anchor = anchor.removeTextPrefix(id, length),
        head = head.removeTextPrefix(id, length),
    )
    else -> this
}

private fun EditorSelection.replaceTextParent(from: NodeId, to: NodeId): EditorSelection = when (this) {
    is EditorSelection.Text -> copy(
        anchor = anchor.copy(parentId = if (anchor.parentId == from) to else anchor.parentId),
        head = head.copy(parentId = if (head.parentId == from) to else head.parentId),
    )
    else -> this
}

private fun TextPosition.removeTextPrefix(id: NodeId, length: Int): TextPosition =
    if (parentId == id) copy(offset = (offset - length).coerceAtLeast(0)) else this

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
    return mergeAdjacentTextNodes(left + TextNode(text, marks) + right)
}

private fun mergeAdjacentTextNodes(content: List<RichTextNode>): List<RichTextNode> {
    val result = mutableListOf<RichTextNode>()
    content.forEach { node ->
        val previous = result.lastOrNull()
        if (previous is TextNode && node is TextNode && previous.marks == node.marks) {
            result[result.lastIndex] = previous.copy(text = previous.text + node.text)
        } else {
            result += node
        }
    }
    return result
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
    return activeMarksForTextRange(document, range, fallback)
}

private fun activeMarksForTextRange(
    document: RichTextDocument,
    range: TextRange,
    fallback: Set<MarkType>,
): Set<MarkType> {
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
    is EditorSelection.Range -> {
        listOf(selection.anchor, selection.head).firstNotNullOfOrNull { point ->
            if (documentIndexForPoint(document, point) != null) null else Diagnostic(
                DiagnosticCode.INVALID_FIELD,
                "Document selection point is invalid.",
                nodeId = when (point) {
                    is DocumentPoint.Text -> point.blockId
                    is DocumentPoint.NodeBoundary -> point.nodeId
                },
            )
        } ?: run {
        val points = normalizedDocumentRange(document, selection.anchor, selection.head)
            if (points == null) Diagnostic(DiagnosticCode.INVALID_FIELD, "Document selection does not resolve.")
            else null
        }
    }
    is EditorSelection.Text -> {
        listOf(selection.anchor, selection.head).firstNotNullOfOrNull { validatePosition(document, it) }
            ?: run {
                val anchorCell = tableCellLocation(document.root, selection.anchor.parentId)
                val headCell = tableCellLocation(document.root, selection.head.parentId)
                if ((anchorCell != null || headCell != null) && anchorCell != headCell) Diagnostic(
                    DiagnosticCode.POLICY_REJECTED,
                    "Text selection cannot cross table cells.",
                ) else null
            }
    }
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

private data class TableCellLocation(
    val tableId: NodeId,
    val row: Int,
    val column: Int,
)

private fun tableCellLocation(node: RichTextNode, hostId: NodeId): TableCellLocation? = when (node) {
    is DocumentNode -> node.content.firstNotNullOfOrNull { tableCellLocation(it, hostId) }
    is TableNode -> node.rows.mapIndexedNotNull { rowIndex, row ->
        row.cells.mapIndexedNotNull { columnIndex, cell ->
            if (cell.blocks.any { findNode(it, hostId) != null }) {
                TableCellLocation(node.id, rowIndex, columnIndex)
            } else null
        }.firstOrNull()
    }.firstOrNull()
    is QuoteNode -> node.children.firstNotNullOfOrNull { tableCellLocation(it, hostId) }
    is TableRow -> node.cells.firstNotNullOfOrNull { tableCellLocation(it, hostId) }
    is TableCell -> node.blocks.firstNotNullOfOrNull { tableCellLocation(it, hostId) }
    is BulletListNode -> node.items.firstNotNullOfOrNull { tableCellLocation(it, hostId) }
    is OrderedListNode -> node.items.firstNotNullOfOrNull { tableCellLocation(it, hostId) }
    is ListItemNode -> node.content.firstNotNullOfOrNull { tableCellLocation(it, hostId) }
    is ToggleNode -> node.children.firstNotNullOfOrNull { tableCellLocation(it, hostId) }
    else -> null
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
        is EditorSelection.Range -> {
            fun mapPoint(point: DocumentPoint): DocumentPoint? {
                val oldIndex = documentIndexForPoints(before, selection.anchor, selection.head)
                val newIndex = if (oldIndex.insideTable != null &&
                    findRichTextNode(after.root, oldIndex.insideTable) is TableNode
                ) DocumentTextIndex(after, oldIndex.insideTable) else DocumentTextIndex(after)
                if (newIndex.contains(point)) return point
                val offset = oldIndex.globalOffset(point) ?: return newIndex.firstTextPoint()
                val result = newIndex.pointAt(offset.coerceIn(0, newIndex.length))
                    ?: newIndex.firstTextPoint()
                if (result != null) diagnostics += fallbackDiagnostic(when (point) {
                    is DocumentPoint.Text -> point.blockId
                    is DocumentPoint.NodeBoundary -> point.nodeId
                })
                return result
            }
            val anchor = mapPoint(selection.anchor)
            val head = mapPoint(selection.head)
            if (anchor != null && head != null) EditorSelection.Range(anchor, head) else fallback()
        }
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
        is ToggleNode -> node.children.forEach { addAll(identifiedNodes(it)) }
        is QuoteNode -> node.children.forEach { addAll(identifiedNodes(it)) }
        is TableNode -> node.rows.forEach { addAll(identifiedNodes(it)) }
        is TableRow -> node.cells.forEach { addAll(identifiedNodes(it)) }
        is TableCell -> node.blocks.forEach { addAll(identifiedNodes(it)) }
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
