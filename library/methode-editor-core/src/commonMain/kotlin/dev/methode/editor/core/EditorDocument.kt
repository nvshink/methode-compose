package dev.methode.editor.core

public data class DocumentId(public val value: String)

public data class NodeId(public val value: String)

public data class EditorDocument(
    val id: DocumentId,
    val blocks: List<EditorBlock> = emptyList(),
)

public sealed interface EditorBlock {
    public val id: NodeId
}

public data class ParagraphBlock(
    override val id: NodeId,
    val text: String = "",
) : EditorBlock
