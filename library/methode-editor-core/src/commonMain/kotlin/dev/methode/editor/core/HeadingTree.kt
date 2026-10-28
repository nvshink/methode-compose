package dev.methode.editor.core

/** A heading in the document outline. */
public data class HeadingTreeNode(
    /** Stable ID of the heading block. */
    public val id: NodeId,
    /** Heading level used to construct the outline. */
    public val level: Int,
    /** Plain-text projection of the heading. */
    public val title: String,
    /** Nested headings in document order. */
    public val children: List<HeadingTreeNode> = emptyList(),
)

/** Returns headings in document order, grouped by their H1-H6 levels. */
public fun RichTextDocument.headingTree(): List<HeadingTreeNode> {
    val roots = mutableListOf<MutableHeadingTreeNode>()
    val stack = mutableListOf<MutableHeadingTreeNode>()

    fun add(node: HeadingNode) {
        while (stack.lastOrNull()?.level ?: 0 >= node.level) stack.removeAt(stack.lastIndex)
        val treeNode = MutableHeadingTreeNode(node.id, node.level, inlineText(node.content))
        stack.lastOrNull()?.children?.add(treeNode) ?: roots.add(treeNode)
        stack.add(treeNode)
    }

    fun visit(node: RichTextNode) {
        when (node) {
            is DocumentNode -> node.content.forEach(::visit)
            is HeadingNode -> add(node)
            is ToggleNode -> node.children.forEach(::visit)
            is QuoteNode -> node.children.forEach(::visit)
            is TableNode -> node.rows.forEach(::visit)
            is TableRow -> node.cells.forEach(::visit)
            is TableCell -> node.blocks.forEach(::visit)
            is BulletListNode -> node.items.forEach(::visit)
            is OrderedListNode -> node.items.forEach(::visit)
            is ListItemNode -> node.content.forEach(::visit)
            else -> Unit
        }
    }

    visit(root)
    return roots.map(MutableHeadingTreeNode::immutable)
}

private class MutableHeadingTreeNode(
    val id: NodeId,
    val level: Int,
    val title: String,
    val children: MutableList<MutableHeadingTreeNode> = mutableListOf(),
) {
    fun immutable(): HeadingTreeNode = HeadingTreeNode(
        id = id,
        level = level,
        title = title,
        children = children.map(MutableHeadingTreeNode::immutable),
    )
}
