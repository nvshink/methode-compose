package dev.methode.editor.core

/** A logical editable host inside a document, independent of any UI text field. */
public data class TextHost(
    /** Stable ID of the editable host. */
    public val id: NodeId,
    /** Inline nodes belonging to the host. */
    public val content: List<RichTextNode>,
) {
    /** Text projection of the inline content; chips occupy U+FFFC. */
    public val text: String get() = inlineText(content)
    /** Length of the text projection in UTF-16 code units. */
    public val length: Int get() = text.length
}

/** Returns text hosts in the same logical order used by selection and editing. */
public fun RichTextDocument.textHosts(): List<TextHost> = textHosts(root)

internal fun textHosts(node: RichTextNode): List<TextHost> = when (node) {
    is DocumentNode -> node.content.flatMap(::textHosts)
    is ParagraphNode -> listOf(TextHost(node.id, node.content))
    is ExtensionTextNode -> listOf(TextHost(node.id, node.content))
    is HeadingNode -> listOf(TextHost(node.id, node.content))
    is CodeBlockNode -> listOf(TextHost(node.id, node.content))
    is TodoNode -> listOf(TextHost(node.id, node.content))
    is ToggleNode -> listOf(TextHost(node.id, node.content)) + node.children.flatMap(::textHosts)
    is QuoteNode -> node.children.flatMap(::textHosts)
    is TableNode -> node.rows.flatMap(::textHosts)
    is TableRow -> node.cells.flatMap(::textHosts)
    is TableCell -> node.blocks.flatMap(::textHosts)
    is BulletListNode -> node.items.flatMap(::textHosts)
    is OrderedListNode -> node.items.flatMap(::textHosts)
    is ListItemNode -> node.content.flatMap(::textHosts)
    else -> emptyList()
}

internal fun inlineText(content: List<RichTextNode>): String = buildString {
    content.forEach { node ->
        when (node) {
            is TextNode -> append(node.text)
            is ChipNode -> append('\uFFFC')
            else -> Unit
        }
    }
}

internal fun findRichTextNode(node: RichTextNode, id: NodeId): RichTextNode? {
    if ((node as? IdentifiedNode)?.id == id) return node
    return when (node) {
        is DocumentNode -> node.content.firstNotNullOfOrNull { findRichTextNode(it, id) }
        is BulletListNode -> node.items.firstNotNullOfOrNull { findRichTextNode(it, id) }
        is OrderedListNode -> node.items.firstNotNullOfOrNull { findRichTextNode(it, id) }
        is ListItemNode -> node.content.firstNotNullOfOrNull { findRichTextNode(it, id) }
        is ToggleNode -> node.children.firstNotNullOfOrNull { findRichTextNode(it, id) }
        is QuoteNode -> node.children.firstNotNullOfOrNull { findRichTextNode(it, id) }
        is TableNode -> node.rows.firstNotNullOfOrNull { findRichTextNode(it, id) }
        is TableRow -> node.cells.firstNotNullOfOrNull { findRichTextNode(it, id) }
        is TableCell -> node.blocks.firstNotNullOfOrNull { findRichTextNode(it, id) }
        else -> null
    }
}

internal fun listItemIdForTextHost(document: RichTextDocument, hostId: NodeId): NodeId? {
    fun visit(node: RichTextNode, itemId: NodeId? = null): NodeId? {
        if ((node as? IdentifiedNode)?.id == hostId) return itemId
        return when (node) {
            is DocumentNode -> node.content.firstNotNullOfOrNull { visit(it) }
            is BulletListNode -> node.items.firstNotNullOfOrNull { visit(it, it.id) }
            is OrderedListNode -> node.items.firstNotNullOfOrNull { visit(it, it.id) }
            is ListItemNode -> node.content.firstNotNullOfOrNull { visit(it, node.id) }
            is ToggleNode -> node.children.firstNotNullOfOrNull { visit(it, itemId) }
            is QuoteNode -> node.children.firstNotNullOfOrNull { visit(it, itemId) }
            is TableNode -> node.rows.firstNotNullOfOrNull { visit(it, itemId) }
            is TableRow -> node.cells.firstNotNullOfOrNull { visit(it, itemId) }
            is TableCell -> node.blocks.firstNotNullOfOrNull { visit(it, itemId) }
            else -> null
        }
    }
    return visit(document.root)
}
