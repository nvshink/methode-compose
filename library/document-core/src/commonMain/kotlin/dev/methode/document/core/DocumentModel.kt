package dev.methode.document.core

@JvmInline
value class DocumentId(val value: String)

@JvmInline
value class NodeId(val value: String)

@JvmInline
value class FieldKey(val value: String)

sealed interface DocumentValue {
    data object Null : DocumentValue
    data class BooleanValue(val value: Boolean) : DocumentValue
    data class NumberValue(val value: String) : DocumentValue
    data class StringValue(val value: String) : DocumentValue
    data class ArrayValue(val values: List<DocumentValue>) : DocumentValue
    data class ObjectValue(val values: Map<String, DocumentValue>) : DocumentValue
}

data class EditorDocument(
    val id: DocumentId,
    val schemaId: String,
    val schemaVersion: Int,
    val fields: Map<FieldKey, DocumentField>,
    val metadata: Map<String, DocumentValue> = emptyMap(),
)

sealed interface DocumentField {
    val key: FieldKey
}

data class RichTextField(
    override val key: FieldKey,
    val document: RichTextDocument,
) : DocumentField

data class PlainTextField(
    override val key: FieldKey,
    val value: String,
) : DocumentField

data class ScalarField(
    override val key: FieldKey,
    val value: DocumentValue,
) : DocumentField

data class CollectionField(
    override val key: FieldKey,
    val items: List<DocumentField>,
) : DocumentField

data class CustomField(
    override val key: FieldKey,
    val type: String,
    val payload: DocumentValue,
) : DocumentField

data class RichTextDocument(
    val id: DocumentId,
    val blocks: List<BlockNode> = emptyList(),
    val metadata: Map<String, DocumentValue> = emptyMap(),
) {
    companion object {
        fun empty(id: DocumentId = DocumentId("document")): RichTextDocument =
            RichTextDocument(id = id)
    }
}

sealed interface DocumentNode {
    val id: NodeId
}

sealed interface BlockNode : DocumentNode {
    val attributes: Map<String, DocumentValue>
}

data class ParagraphNode(
    override val id: NodeId,
    val content: List<InlineNode>,
    override val attributes: Map<String, DocumentValue> = emptyMap(),
) : BlockNode

data class HeadingNode(
    override val id: NodeId,
    val level: Int,
    val content: List<InlineNode>,
    override val attributes: Map<String, DocumentValue> = emptyMap(),
) : BlockNode {
    init {
        require(level in 1..6) { "heading level must be in 1..6" }
    }
}

data class QuoteBlockNode(
    override val id: NodeId,
    val content: List<InlineNode>,
    override val attributes: Map<String, DocumentValue> = emptyMap(),
) : BlockNode

data class DividerBlockNode(
    override val id: NodeId,
    override val attributes: Map<String, DocumentValue> = emptyMap(),
) : BlockNode

data class CodeBlockNode(
    override val id: NodeId,
    val language: String?,
    val text: String,
    override val attributes: Map<String, DocumentValue> = emptyMap(),
) : BlockNode

data class ImageBlockNode(
    override val id: NodeId,
    val source: String,
    val altText: String? = null,
    val caption: String? = null,
    val mimeType: String? = null,
    val previewSource: String? = null,
    override val attributes: Map<String, DocumentValue> = emptyMap(),
) : BlockNode

data class FileBlockNode(
    override val id: NodeId,
    val source: String,
    val fileName: String,
    val mimeType: String? = null,
    val sizeBytes: Long? = null,
    val caption: String? = null,
    override val attributes: Map<String, DocumentValue> = emptyMap(),
) : BlockNode

data class CustomBlockNode(
    override val id: NodeId,
    val type: String,
    val payload: DocumentValue,
    override val attributes: Map<String, DocumentValue> = emptyMap(),
) : BlockNode

data class UnknownBlockNode(
    override val id: NodeId,
    val originalType: String,
    val rawPayload: DocumentValue.ObjectValue,
    override val attributes: Map<String, DocumentValue> = emptyMap(),
) : BlockNode

sealed interface InlineNode : DocumentNode

data class TextRunNode(
    override val id: NodeId,
    val text: String,
    val marks: Set<TextMark> = emptySet(),
) : InlineNode

data class InlineTokenNode(
    override val id: NodeId,
    val tokenType: String,
    val label: String,
    val payload: DocumentValue = DocumentValue.Null,
) : InlineNode

data class InlineEmbedNode(
    override val id: NodeId,
    val type: String,
    val payload: DocumentValue,
) : InlineNode

data class UnknownInlineNode(
    override val id: NodeId,
    val originalType: String,
    val rawPayload: DocumentValue.ObjectValue,
) : InlineNode

sealed interface TextMark {
    data object Bold : TextMark
    data object Italic : TextMark
    data object Underline : TextMark
    data object StrikeThrough : TextMark
    data object Code : TextMark
    data object Quote : TextMark
    data class Link(val destination: String, val title: String? = null) : TextMark
    data class Custom(val type: String, val attributes: Map<String, DocumentValue> = emptyMap()) : TextMark
}

enum class DocumentSelectionKind {
    Text,
    Block,
    Node,
}

fun BlockNode.plainText(): String =
    when (this) {
        is ParagraphNode -> content.plainText()
        is HeadingNode -> content.plainText()
        is QuoteBlockNode -> content.plainText()
        is DividerBlockNode -> ""
        is CodeBlockNode -> text
        is ImageBlockNode -> caption ?: altText.orEmpty()
        is FileBlockNode -> caption ?: fileName
        is CustomBlockNode -> ""
        is UnknownBlockNode -> ""
    }

fun List<InlineNode>.plainText(): String =
    joinToString(separator = "") { node ->
        when (node) {
            is TextRunNode -> node.text
            is InlineTokenNode -> node.label
            is InlineEmbedNode -> ""
            is UnknownInlineNode -> ""
        }
    }

fun textContent(text: String, nodeId: NodeId, marks: Set<TextMark> = emptySet()): List<InlineNode> =
    listOf(TextRunNode(id = nodeId, text = text, marks = marks))

@Deprecated("Use RichTextDocument", ReplaceWith("RichTextDocument"))
typealias DocumentSnapshot = RichTextDocument

enum class DocumentEditorMode {
    Raw,
    Rendered,
}

data class DocumentSelection(
    val blockId: NodeId? = null,
    val start: Int = 0,
    val endExclusive: Int = start,
    val kind: DocumentSelectionKind = DocumentSelectionKind.Text,
    val nodeId: NodeId? = null,
) {
    val isCollapsed: Boolean get() = start == endExclusive
}

sealed interface DocumentChange {
    data class ReplaceBlockText(
        val blockId: NodeId,
        val text: String,
    ) : DocumentChange

    data class ReplaceInlineRange(
        val blockId: NodeId,
        val start: Int,
        val endExclusive: Int,
        val content: List<InlineNode>,
    ) : DocumentChange

    data class InsertInlineToken(
        val blockId: NodeId,
        val offset: Int,
        val token: InlineTokenNode,
    ) : DocumentChange

    data class RemoveInlineNode(
        val blockId: NodeId,
        val inlineNodeId: NodeId,
    ) : DocumentChange

    data class AddMark(
        val blockId: NodeId,
        val start: Int,
        val endExclusive: Int,
        val mark: TextMark,
    ) : DocumentChange

    data class RemoveMark(
        val blockId: NodeId,
        val start: Int,
        val endExclusive: Int,
        val mark: TextMark,
    ) : DocumentChange

    data class InsertBlock(
        val index: Int,
        val block: BlockNode,
    ) : DocumentChange

    data class ReplaceBlock(
        val blockId: NodeId,
        val block: BlockNode,
    ) : DocumentChange

    data class RemoveBlock(
        val blockId: NodeId,
    ) : DocumentChange

    data class UpdateBlockAttributes(
        val blockId: NodeId,
        val attributes: Map<String, DocumentValue>,
    ) : DocumentChange

    data class SplitBlock(
        val blockId: NodeId,
        val offset: Int,
        val newBlockId: NodeId,
    ) : DocumentChange

    data class MergeBlocks(
        val firstBlockId: NodeId,
        val secondBlockId: NodeId,
    ) : DocumentChange
}

data class DocumentTransaction(
    val changes: List<DocumentChange>,
    val selection: DocumentSelection? = null,
    val description: String = "Unnamed transaction",
)

data class DocumentHistory(
    val undoStack: List<RichTextDocument> = emptyList(),
    val redoStack: List<RichTextDocument> = emptyList(),
) {
    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()
}

data class DocumentEditorState(
    val document: RichTextDocument,
    val selection: DocumentSelection = DocumentSelection(),
    val history: DocumentHistory = DocumentHistory(),
) {
    @Deprecated("Use document", ReplaceWith("document"))
    val snapshot: RichTextDocument get() = document

    val selectionDescription: String
        get() = when (selection.kind) {
            DocumentSelectionKind.Text -> when (val blockId = selection.blockId) {
                null -> "No selection"
                else -> "Selection(block=${blockId.value}, start=${selection.start}, end=${selection.endExclusive})"
            }
            DocumentSelectionKind.Block -> "BlockSelection(block=${selection.blockId?.value ?: "none"})"
            DocumentSelectionKind.Node -> "NodeSelection(node=${selection.nodeId?.value ?: "none"}, block=${selection.blockId?.value ?: "none"})"
        }

    val canUndo: Boolean get() = history.canUndo
    val canRedo: Boolean get() = history.canRedo

    fun apply(transaction: DocumentTransaction): DocumentEditorState {
        val nextDocument = DocumentReducer.apply(document, transaction)
        return copy(
            document = nextDocument,
            selection = transaction.selection ?: selection,
            history = history.copy(
                undoStack = history.undoStack + document,
                redoStack = emptyList(),
            ),
        )
    }

    fun select(blockId: NodeId?, start: Int = 0, endExclusive: Int = start): DocumentEditorState =
        copy(
            selection = DocumentSelection(
                blockId = blockId,
                start = start,
                endExclusive = endExclusive,
                kind = DocumentSelectionKind.Text,
            ),
        )

    fun selectBlock(blockId: NodeId?): DocumentEditorState =
        copy(
            selection = DocumentSelection(
                blockId = blockId,
                kind = DocumentSelectionKind.Block,
            ),
        )

    fun selectNode(blockId: NodeId?, nodeId: NodeId): DocumentEditorState =
        copy(
            selection = DocumentSelection(
                blockId = blockId,
                kind = DocumentSelectionKind.Node,
                nodeId = nodeId,
            ),
        )

    fun updateBlockText(blockId: NodeId, text: String): DocumentEditorState =
        editBlockText(blockId, text, text.length, text.length)

    fun editBlockText(
        blockId: NodeId,
        text: String,
        selectionStart: Int,
        selectionEndExclusive: Int = selectionStart,
    ): DocumentEditorState {
        val block = document.blocks.firstOrNull { it.id == blockId } ?: return this
        if (block is CodeBlockNode) {
            return apply(
                DocumentTransaction(
                    changes = listOf(DocumentChange.ReplaceBlockText(blockId = blockId, text = text)),
                    selection = DocumentSelection(blockId = blockId, start = selectionStart, endExclusive = selectionEndExclusive),
                    description = "Edit code block ${blockId.value}",
                ),
            )
        }
        val inlineContent = block.editableInlineContent() ?: return this
        val oldText = inlineContent.plainText()
        if (oldText == text) {
            return select(blockId, selectionStart, selectionEndExclusive)
        }
        val patch = computeTextPatch(oldText, text)
        val inheritedMarks = inlineContent.inheritedMarks(
            replaceStart = patch.oldStart,
            replaceEndExclusive = patch.oldEndExclusive,
        )
        val replacement = if (patch.insertedText.isEmpty()) {
            emptyList()
        } else {
            textContent(
                text = patch.insertedText,
                nodeId = NodeId("${blockId.value}:text:${patch.oldStart}:${patch.newEndExclusive}"),
                marks = inheritedMarks,
            )
        }
        return apply(
            DocumentTransaction(
                changes = listOf(
                    DocumentChange.ReplaceInlineRange(
                        blockId = blockId,
                        start = patch.oldStart,
                        endExclusive = patch.oldEndExclusive,
                        content = replacement,
                    ),
                ),
                selection = DocumentSelection(
                    blockId = blockId,
                    start = selectionStart.coerceIn(0, text.length),
                    endExclusive = selectionEndExclusive.coerceIn(0, text.length),
                ),
                description = "Edit block ${blockId.value}",
            ),
        )
    }

    fun replaceInlineRange(
        blockId: NodeId,
        start: Int,
        endExclusive: Int,
        content: List<InlineNode>,
    ): DocumentEditorState =
        apply(
            DocumentTransaction(
                changes = listOf(
                    DocumentChange.ReplaceInlineRange(
                        blockId = blockId,
                        start = start,
                        endExclusive = endExclusive,
                        content = content,
                    ),
                ),
                description = "Replace inline range in ${blockId.value}",
            ),
        )

    fun insertInlineToken(
        blockId: NodeId,
        offset: Int,
        tokenId: NodeId,
        tokenType: String,
        label: String,
        payload: DocumentValue = DocumentValue.Null,
    ): DocumentEditorState =
        apply(
            DocumentTransaction(
                changes = listOf(
                    DocumentChange.InsertInlineToken(
                        blockId = blockId,
                        offset = offset,
                        token = InlineTokenNode(
                            id = tokenId,
                            tokenType = tokenType,
                            label = label,
                            payload = payload,
                        ),
                    ),
                ),
                selection = DocumentSelection(blockId = blockId, start = offset + label.length, endExclusive = offset + label.length),
                description = "Insert inline token in ${blockId.value}",
            ),
        )

    fun addMark(
        blockId: NodeId,
        start: Int,
        endExclusive: Int,
        mark: TextMark,
    ): DocumentEditorState =
        apply(
            DocumentTransaction(
                changes = listOf(DocumentChange.AddMark(blockId, start, endExclusive, mark)),
                selection = DocumentSelection(blockId = blockId, start = start, endExclusive = endExclusive),
                description = "Add mark in ${blockId.value}",
            ),
        )

    fun removeMark(
        blockId: NodeId,
        start: Int,
        endExclusive: Int,
        mark: TextMark,
    ): DocumentEditorState =
        apply(
            DocumentTransaction(
                changes = listOf(DocumentChange.RemoveMark(blockId, start, endExclusive, mark)),
                selection = DocumentSelection(blockId = blockId, start = start, endExclusive = endExclusive),
                description = "Remove mark in ${blockId.value}",
            ),
        )

    fun splitBlock(blockId: NodeId, offset: Int, newBlockId: NodeId): DocumentEditorState =
        apply(
            DocumentTransaction(
                changes = listOf(DocumentChange.SplitBlock(blockId, offset, newBlockId)),
                selection = DocumentSelection(blockId = newBlockId),
                description = "Split block ${blockId.value}",
            ),
        )

    fun mergeBlocks(firstBlockId: NodeId, secondBlockId: NodeId): DocumentEditorState =
        apply(
            DocumentTransaction(
                changes = listOf(DocumentChange.MergeBlocks(firstBlockId, secondBlockId)),
                selection = DocumentSelection(blockId = firstBlockId),
                description = "Merge blocks ${firstBlockId.value} and ${secondBlockId.value}",
            ),
        )

    fun insertBlock(index: Int, block: BlockNode): DocumentEditorState =
        apply(
            DocumentTransaction(
                changes = listOf(DocumentChange.InsertBlock(index = index, block = block)),
                selection = defaultSelectionFor(block),
                description = "Insert block ${block.id.value}",
            ),
        )

    fun replaceBlock(blockId: NodeId, block: BlockNode): DocumentEditorState =
        apply(
            DocumentTransaction(
                changes = listOf(DocumentChange.ReplaceBlock(blockId = blockId, block = block)),
                selection = defaultSelectionFor(block),
                description = "Replace block ${blockId.value}",
            ),
        )

    fun updateBlock(block: BlockNode): DocumentEditorState = replaceBlock(block.id, block)

    fun insertParagraph(index: Int, blockId: NodeId, text: String): DocumentEditorState =
        insertBlock(
            index = index,
            block = ParagraphNode(
                id = blockId,
                content = textContent(text, NodeId("${blockId.value}:text")),
            ),
        )

    fun insertHeading(index: Int, blockId: NodeId, level: Int, text: String): DocumentEditorState =
        insertBlock(
            index = index,
            block = HeadingNode(
                id = blockId,
                level = level,
                content = textContent(text, NodeId("${blockId.value}:text")),
            ),
        )

    fun insertQuoteBlock(index: Int, blockId: NodeId, text: String): DocumentEditorState =
        insertBlock(
            index = index,
            block = QuoteBlockNode(
                id = blockId,
                content = textContent(text, NodeId("${blockId.value}:text")),
            ),
        )

    fun insertDivider(index: Int, blockId: NodeId): DocumentEditorState =
        insertBlock(index = index, block = DividerBlockNode(id = blockId))

    fun insertCodeBlock(index: Int, blockId: NodeId, language: String? = null, text: String = ""): DocumentEditorState =
        insertBlock(index = index, block = CodeBlockNode(id = blockId, language = language, text = text))

    fun insertImageBlock(
        index: Int,
        blockId: NodeId,
        source: String,
        altText: String? = null,
        caption: String? = null,
        mimeType: String? = null,
        previewSource: String? = null,
    ): DocumentEditorState =
        insertBlock(
            index = index,
            block = ImageBlockNode(
                id = blockId,
                source = source,
                altText = altText,
                caption = caption,
                mimeType = mimeType,
                previewSource = previewSource,
            ),
        )

    fun insertFileBlock(
        index: Int,
        blockId: NodeId,
        source: String,
        fileName: String,
        mimeType: String? = null,
        sizeBytes: Long? = null,
        caption: String? = null,
    ): DocumentEditorState =
        insertBlock(
            index = index,
            block = FileBlockNode(
                id = blockId,
                source = source,
                fileName = fileName,
                mimeType = mimeType,
                sizeBytes = sizeBytes,
                caption = caption,
            ),
        )

    fun appendParagraph(blockId: NodeId, text: String): DocumentEditorState =
        insertParagraph(index = document.blocks.size, blockId = blockId, text = text)

    fun removeBlock(blockId: NodeId): DocumentEditorState {
        val nextSelectionBlockId = document.blocks.firstOrNull { it.id != blockId }?.id
        return apply(
            DocumentTransaction(
                changes = listOf(DocumentChange.RemoveBlock(blockId = blockId)),
                selection = DocumentSelection(blockId = nextSelectionBlockId),
                description = "Remove block ${blockId.value}",
            ),
        )
    }

    fun undo(): DocumentEditorState {
        if (!history.canUndo) return this
        val previous = history.undoStack.last()
        return copy(
            document = previous,
            history = DocumentHistory(
                undoStack = history.undoStack.dropLast(1),
                redoStack = history.redoStack + document,
            ),
        )
    }

    fun redo(): DocumentEditorState {
        if (!history.canRedo) return this
        val restored = history.redoStack.last()
        return copy(
            document = restored,
            history = DocumentHistory(
                undoStack = history.undoStack + document,
                redoStack = history.redoStack.dropLast(1),
            ),
        )
    }

    private fun defaultSelectionFor(block: BlockNode): DocumentSelection =
        when (block) {
            is ParagraphNode -> DocumentSelection(blockId = block.id, start = block.plainText().length, endExclusive = block.plainText().length)
            is HeadingNode -> DocumentSelection(blockId = block.id, start = block.plainText().length, endExclusive = block.plainText().length)
            is QuoteBlockNode -> DocumentSelection(blockId = block.id, start = block.plainText().length, endExclusive = block.plainText().length)
            is CodeBlockNode -> DocumentSelection(blockId = block.id, start = block.text.length, endExclusive = block.text.length)
            is DividerBlockNode -> DocumentSelection(blockId = block.id, kind = DocumentSelectionKind.Block)
            is ImageBlockNode -> DocumentSelection(blockId = block.id, kind = DocumentSelectionKind.Block)
            is FileBlockNode -> DocumentSelection(blockId = block.id, kind = DocumentSelectionKind.Block)
            is CustomBlockNode -> DocumentSelection(blockId = block.id, kind = DocumentSelectionKind.Block)
            is UnknownBlockNode -> DocumentSelection(blockId = block.id, kind = DocumentSelectionKind.Block)
        }

    companion object {
        fun fromDocument(document: RichTextDocument): DocumentEditorState =
            DocumentEditorState(document = document)

        @Deprecated("Use fromDocument", ReplaceWith("fromDocument(snapshot)"))
        fun fromSnapshot(snapshot: RichTextDocument): DocumentEditorState =
            fromDocument(snapshot)
    }
}

object DocumentReducer {
    fun apply(document: RichTextDocument, transaction: DocumentTransaction): RichTextDocument {
        var blocks = document.blocks
        for (change in transaction.changes) {
            blocks = when (change) {
                is DocumentChange.ReplaceBlockText -> blocks.map { block ->
                    if (block.id == change.blockId) block.withPlainText(change.text) else block
                }
                is DocumentChange.ReplaceInlineRange -> blocks.map { block ->
                    if (block.id == change.blockId) block.replaceInlineRange(change.start, change.endExclusive, change.content) else block
                }
                is DocumentChange.InsertInlineToken -> blocks.map { block ->
                    if (block.id == change.blockId) {
                        block.replaceInlineRange(
                            start = change.offset,
                            endExclusive = change.offset,
                            content = listOf(change.token),
                        )
                    } else {
                        block
                    }
                }
                is DocumentChange.RemoveInlineNode -> blocks.map { block ->
                    if (block.id == change.blockId) block.removeInlineNode(change.inlineNodeId) else block
                }
                is DocumentChange.AddMark -> blocks.map { block ->
                    if (block.id == change.blockId) block.updateMarks(change.start, change.endExclusive, change.mark, add = true) else block
                }
                is DocumentChange.RemoveMark -> blocks.map { block ->
                    if (block.id == change.blockId) block.updateMarks(change.start, change.endExclusive, change.mark, add = false) else block
                }
                is DocumentChange.InsertBlock -> {
                    require(change.index in 0..blocks.size) { "index out of bounds" }
                    blocks.toMutableList().apply { add(change.index, change.block) }
                }
                is DocumentChange.ReplaceBlock -> blocks.map { block ->
                    if (block.id == change.blockId) change.block else block
                }
                is DocumentChange.RemoveBlock -> blocks.filterNot { it.id == change.blockId }
                is DocumentChange.UpdateBlockAttributes -> blocks.map { block ->
                    if (block.id == change.blockId) block.withAttributes(change.attributes) else block
                }
                is DocumentChange.SplitBlock -> splitBlock(blocks, change.blockId, change.offset, change.newBlockId)
                is DocumentChange.MergeBlocks -> mergeBlocks(blocks, change.firstBlockId, change.secondBlockId)
            }
        }
        return document.copy(blocks = blocks)
    }

    private fun BlockNode.withPlainText(text: String): BlockNode =
        when (this) {
            is ParagraphNode -> copy(content = textContent(text, content.firstOrNull()?.id ?: NodeId("${id.value}:text")))
            is HeadingNode -> copy(content = textContent(text, content.firstOrNull()?.id ?: NodeId("${id.value}:text")))
            is QuoteBlockNode -> copy(content = textContent(text, content.firstOrNull()?.id ?: NodeId("${id.value}:text")))
            is DividerBlockNode -> this
            is CodeBlockNode -> copy(text = text)
            is ImageBlockNode -> copy(caption = text)
            is FileBlockNode -> copy(caption = text)
            is CustomBlockNode -> this
            is UnknownBlockNode -> this
        }

    private fun BlockNode.withAttributes(attributes: Map<String, DocumentValue>): BlockNode =
        when (this) {
            is ParagraphNode -> copy(attributes = attributes)
            is HeadingNode -> copy(attributes = attributes)
            is QuoteBlockNode -> copy(attributes = attributes)
            is DividerBlockNode -> copy(attributes = attributes)
            is CodeBlockNode -> copy(attributes = attributes)
            is ImageBlockNode -> copy(attributes = attributes)
            is FileBlockNode -> copy(attributes = attributes)
            is CustomBlockNode -> copy(attributes = attributes)
            is UnknownBlockNode -> copy(attributes = attributes)
        }

    private fun BlockNode.replaceInlineRange(
        start: Int,
        endExclusive: Int,
        content: List<InlineNode>,
    ): BlockNode {
        require(start >= 0) { "start must be >= 0" }
        require(endExclusive >= start) { "endExclusive must be >= start" }
        return when (this) {
            is ParagraphNode -> copy(content = this.content.replaceInlineRange(start, endExclusive, content))
            is HeadingNode -> copy(content = this.content.replaceInlineRange(start, endExclusive, content))
            is QuoteBlockNode -> copy(content = this.content.replaceInlineRange(start, endExclusive, content))
            is DividerBlockNode -> this
            is CodeBlockNode -> {
                require(endExclusive <= text.length) { "inline range exceeds text length" }
                copy(text = text.replaceRange(start, endExclusive, content.plainText()))
            }
            is ImageBlockNode -> this
            is FileBlockNode -> this
            is CustomBlockNode -> this
            is UnknownBlockNode -> this
        }
    }

    private fun BlockNode.removeInlineNode(inlineNodeId: NodeId): BlockNode =
        when (this) {
            is ParagraphNode -> copy(content = content.filterNot { it.id == inlineNodeId })
            is HeadingNode -> copy(content = content.filterNot { it.id == inlineNodeId })
            is QuoteBlockNode -> copy(content = content.filterNot { it.id == inlineNodeId })
            is DividerBlockNode -> this
            is CodeBlockNode -> this
            is ImageBlockNode -> this
            is FileBlockNode -> this
            is CustomBlockNode -> this
            is UnknownBlockNode -> this
        }

    private fun BlockNode.updateMarks(
        start: Int,
        endExclusive: Int,
        mark: TextMark,
        add: Boolean,
    ): BlockNode =
        when (this) {
            is ParagraphNode -> copy(content = content.updateMarks(start, endExclusive, mark, add))
            is HeadingNode -> copy(content = content.updateMarks(start, endExclusive, mark, add))
            is QuoteBlockNode -> copy(content = content.updateMarks(start, endExclusive, mark, add))
            is DividerBlockNode -> this
            is CodeBlockNode -> this
            is ImageBlockNode -> this
            is FileBlockNode -> this
            is CustomBlockNode -> this
            is UnknownBlockNode -> this
        }

    private fun List<InlineNode>.replaceInlineRange(
        start: Int,
        endExclusive: Int,
        replacement: List<InlineNode>,
    ): List<InlineNode> {
        val segments = toTextSegments()
        require(endExclusive <= segments.totalLength()) { "inline range exceeds content length" }
        return (segments.takePrefix(start) + replacement + segments.takeSuffix(endExclusive)).coalesceTextRuns()
    }

    private fun List<InlineNode>.updateMarks(
        start: Int,
        endExclusive: Int,
        mark: TextMark,
        add: Boolean,
    ): List<InlineNode> {
        val segments = toTextSegments()
        require(endExclusive <= segments.totalLength()) { "mark range exceeds content length" }
        return segments.mapMarks(start, endExclusive, mark, add).coalesceTextRuns()
    }

    private fun splitBlock(
        blocks: List<BlockNode>,
        blockId: NodeId,
        offset: Int,
        newBlockId: NodeId,
    ): List<BlockNode> {
        val index = blocks.indexOfFirst { it.id == blockId }
        require(index >= 0) { "Unknown block ${blockId.value}" }
        val block = blocks[index]
        val split = block.splitAt(offset, newBlockId)
        return blocks.toMutableList().apply {
            this[index] = split.first
            add(index + 1, split.second)
        }
    }

    private fun mergeBlocks(
        blocks: List<BlockNode>,
        firstBlockId: NodeId,
        secondBlockId: NodeId,
    ): List<BlockNode> {
        val firstIndex = blocks.indexOfFirst { it.id == firstBlockId }
        val secondIndex = blocks.indexOfFirst { it.id == secondBlockId }
        require(firstIndex >= 0) { "Unknown block ${firstBlockId.value}" }
        require(secondIndex == firstIndex + 1) { "Blocks must be adjacent to merge." }
        val merged = blocks[firstIndex].mergeWith(blocks[secondIndex])
        return blocks.toMutableList().apply {
            this[firstIndex] = merged
            removeAt(secondIndex)
        }
    }

    private fun BlockNode.splitAt(offset: Int, newBlockId: NodeId): Pair<BlockNode, BlockNode> =
        when (this) {
            is ParagraphNode -> {
                val (left, right) = content.splitInline(offset, id, newBlockId)
                copy(content = left) to ParagraphNode(newBlockId, right, attributes)
            }
            is HeadingNode -> {
                val (left, right) = content.splitInline(offset, id, newBlockId)
                copy(content = left) to HeadingNode(newBlockId, level, right, attributes)
            }
            is QuoteBlockNode -> {
                val (left, right) = content.splitInline(offset, id, newBlockId)
                copy(content = left) to QuoteBlockNode(newBlockId, right, attributes)
            }
            is DividerBlockNode -> error("Divider block cannot be split.")
            is CodeBlockNode -> {
                require(offset in 0..text.length) { "split offset exceeds text length" }
                copy(text = text.substring(0, offset)) to copy(id = newBlockId, text = text.substring(offset))
            }
            is ImageBlockNode -> error("Image block cannot be split.")
            is FileBlockNode -> error("File block cannot be split.")
            is CustomBlockNode -> error("Custom block cannot be split without a custom reducer.")
            is UnknownBlockNode -> error("Unknown block cannot be split.")
        }

    private fun BlockNode.mergeWith(other: BlockNode): BlockNode =
        when {
            this is ParagraphNode && other is ParagraphNode -> copy(content = (content + other.content).coalesceTextRuns())
            this is HeadingNode && other is HeadingNode && level == other.level -> copy(content = (content + other.content).coalesceTextRuns())
            this is QuoteBlockNode && other is QuoteBlockNode -> copy(content = (content + other.content).coalesceTextRuns())
            this is CodeBlockNode && other is CodeBlockNode && language == other.language -> copy(text = text + other.text)
            else -> error("Unsupported block merge between ${this::class.simpleName} and ${other::class.simpleName}")
        }

    private fun List<InlineNode>.splitInline(
        offset: Int,
        currentBlockId: NodeId,
        newBlockId: NodeId,
    ): Pair<List<InlineNode>, List<InlineNode>> {
        val segments = toTextSegments()
        require(offset in 0..segments.totalLength()) { "split offset exceeds content length" }
        return segments.takePrefix(offset).ifEmptyText(currentBlockId) to
            segments.takeSuffix(offset).ifEmptyText(newBlockId)
    }

    private data class TextSegment(
        val node: InlineNode,
        val start: Int,
        val endExclusive: Int,
    )

    private fun List<InlineNode>.toTextSegments(): List<TextSegment> {
        var cursor = 0
        return map { node ->
            val length = when (node) {
                is TextRunNode -> node.text.length
                is InlineTokenNode -> node.label.length
                is InlineEmbedNode -> 1
                is UnknownInlineNode -> 1
            }
            TextSegment(node, cursor, cursor + length).also { cursor += length }
        }
    }

    private fun List<TextSegment>.totalLength(): Int = lastOrNull()?.endExclusive ?: 0

    private fun List<TextSegment>.takePrefix(boundary: Int): List<InlineNode> =
        flatMap { segment -> segment.slice(0, boundary) }

    private fun List<TextSegment>.takeSuffix(boundary: Int): List<InlineNode> =
        flatMap { segment -> segment.slice(boundary, Int.MAX_VALUE) }

    private fun List<TextSegment>.mapMarks(
        start: Int,
        endExclusive: Int,
        mark: TextMark,
        add: Boolean,
    ): List<InlineNode> =
        flatMap { segment ->
            if (segment.node !is TextRunNode) return@flatMap listOf(segment.node)
            val overlapStart = maxOf(start, segment.start)
            val overlapEnd = minOf(endExclusive, segment.endExclusive)
            if (overlapStart >= overlapEnd) return@flatMap listOf(segment.node)
            val before = segment.slice(segment.start, overlapStart)
            val after = segment.slice(overlapEnd, segment.endExclusive)
            val middleText = segment.node.text.substring(overlapStart - segment.start, overlapEnd - segment.start)
            val middle = TextRunNode(
                id = segment.node.id,
                text = middleText,
                marks = if (add) segment.node.marks + mark else segment.node.marks - mark,
            )
            before + listOf(middle) + after
        }

    private fun TextSegment.slice(sliceStart: Int, sliceEndExclusive: Int): List<InlineNode> {
        val actualStart = maxOf(start, sliceStart)
        val actualEnd = minOf(endExclusive, sliceEndExclusive)
        if (actualStart >= actualEnd) return emptyList()
        return when (node) {
            is TextRunNode -> listOf(
                node.copy(
                    text = node.text.substring(actualStart - start, actualEnd - start),
                ),
            )
            is InlineTokenNode -> {
                if (actualStart == start && actualEnd == endExclusive) listOf(node)
                else listOf(TextRunNode(NodeId("${node.id.value}:slice"), node.label.substring(actualStart - start, actualEnd - start)))
            }
            is InlineEmbedNode -> if (actualStart == start && actualEnd == endExclusive) listOf(node) else emptyList()
            is UnknownInlineNode -> if (actualStart == start && actualEnd == endExclusive) listOf(node) else emptyList()
        }
    }

    private fun List<InlineNode>.coalesceTextRuns(): List<InlineNode> {
        if (isEmpty()) return emptyList()
        val result = mutableListOf<InlineNode>()
        for (node in this) {
            val last = result.lastOrNull()
            if (node is TextRunNode && last is TextRunNode && node.marks == last.marks) {
                result[result.lastIndex] = last.copy(text = last.text + node.text)
            } else {
                result += node
            }
        }
        return result
    }

    private fun List<InlineNode>.ifEmptyText(blockId: NodeId): List<InlineNode> =
        if (isEmpty()) listOf(TextRunNode(NodeId("${blockId.value}:text"), "")) else this
}

private data class TextPatch(
    val oldStart: Int,
    val oldEndExclusive: Int,
    val insertedText: String,
    val newEndExclusive: Int,
)

private fun computeTextPatch(oldText: String, newText: String): TextPatch {
    var prefix = 0
    val prefixLimit = minOf(oldText.length, newText.length)
    while (prefix < prefixLimit && oldText[prefix] == newText[prefix]) {
        prefix += 1
    }
    var suffix = 0
    val oldRemaining = oldText.length - prefix
    val newRemaining = newText.length - prefix
    while (
        suffix < oldRemaining &&
        suffix < newRemaining &&
        oldText[oldText.length - 1 - suffix] == newText[newText.length - 1 - suffix]
    ) {
        suffix += 1
    }
    val oldEnd = oldText.length - suffix
    val newEnd = newText.length - suffix
    return TextPatch(
        oldStart = prefix,
        oldEndExclusive = oldEnd,
        insertedText = newText.substring(prefix, newEnd),
        newEndExclusive = newEnd,
    )
}

private fun BlockNode.editableInlineContent(): List<InlineNode>? =
    when (this) {
        is ParagraphNode -> content
        is HeadingNode -> content
        is QuoteBlockNode -> content
        is DividerBlockNode -> null
        is CodeBlockNode -> null
        is ImageBlockNode -> null
        is FileBlockNode -> null
        is CustomBlockNode -> null
        is UnknownBlockNode -> null
    }

private fun List<InlineNode>.inheritedMarks(
    replaceStart: Int,
    replaceEndExclusive: Int,
): Set<TextMark> {
    val marksFromRange = commonMarksInRange(replaceStart, replaceEndExclusive)
    if (marksFromRange.isNotEmpty()) return marksFromRange
    marksAtOffset(replaceStart - 1)?.let { return it }
    marksAtOffset(replaceStart)?.let { return it }
    return emptySet()
}

private fun List<InlineNode>.commonMarksInRange(
    start: Int,
    endExclusive: Int,
): Set<TextMark> {
    if (start >= endExclusive) return emptySet()
    val segments = textSegments()
    var intersection: Set<TextMark>? = null
    segments.forEach { segment ->
        if (segment.node !is TextRunNode) return@forEach
        val overlapStart = maxOf(start, segment.start)
        val overlapEnd = minOf(endExclusive, segment.endExclusive)
        if (overlapStart < overlapEnd) {
            intersection = intersection?.intersect(segment.node.marks) ?: segment.node.marks
        }
    }
    return intersection.orEmpty()
}

private fun List<InlineNode>.marksAtOffset(offset: Int): Set<TextMark>? {
    if (offset < 0) return null
    return textSegments().firstOrNull { offset in it.start until it.endExclusive }
        ?.node
        ?.let { node -> if (node is TextRunNode) node.marks else emptySet() }
}

private data class StandaloneTextSegment(
    val node: InlineNode,
    val start: Int,
    val endExclusive: Int,
)

private fun List<InlineNode>.textSegments(): List<StandaloneTextSegment> {
    var cursor = 0
    return map { node ->
        val length = when (node) {
            is TextRunNode -> node.text.length
            is InlineTokenNode -> node.label.length
            is InlineEmbedNode -> 1
            is UnknownInlineNode -> 1
        }
        StandaloneTextSegment(node, cursor, cursor + length).also { cursor += length }
    }
}
