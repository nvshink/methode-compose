package dev.methode.editor.format.text

import dev.methode.editor.core.BulletListNode
import dev.methode.editor.core.ChipNode
import dev.methode.editor.core.CodeBlockNode
import dev.methode.editor.core.DividerNode
import dev.methode.editor.core.HeadingNode
import dev.methode.editor.core.ListItemNode
import dev.methode.editor.core.OrderedListNode
import dev.methode.editor.core.ParagraphNode
import dev.methode.editor.core.QuoteNode
import dev.methode.editor.core.RichTextDocument
import dev.methode.editor.core.RichTextNode
import dev.methode.editor.core.TextNode
import dev.methode.editor.core.TodoNode
import dev.methode.editor.core.ToggleNode

/** Explicit, lossy plain-text projection. It is never used to decode editor input. */
public object PlainTextFormat {
    public const val id: String = "text/plain"

    /**
     * Rules: blocks use one LF, headings use a `#` prefix, lists use `-` or
     * `${start}.`, nested content is indented by two spaces, and marks are ignored.
     */
    public fun project(document: RichTextDocument): String = renderBlocks(document.root.content, "").joinToString("\n")

    public fun encode(document: RichTextDocument): String = project(document)

    private fun renderBlocks(nodes: List<RichTextNode>, indent: String): List<String> =
        nodes.flatMap { renderBlock(it, indent) }

    private fun renderBlock(node: RichTextNode, indent: String): List<String> = when (node) {
        is ParagraphNode -> listOf(indent + inlineText(node.content))
        is HeadingNode -> listOf(indent + "#".repeat(node.level.coerceIn(1, 6)) + " " + inlineText(node.content))
        is CodeBlockNode -> listOf(indent + inlineText(node.content))
        is TodoNode -> listOf(indent + (if (node.checked) "[x] " else "[] ") + inlineText(node.content))
        is ToggleNode -> listOf(indent + "> " + inlineText(node.content)) +
            if (node.expanded) renderBlocks(node.children, indent + "  ") else emptyList()
        is QuoteNode -> listOf(indent + "\" " + inlineText(node.content))
        is DividerNode -> listOf(indent + "---")
        is BulletListNode -> node.items.flatMap { renderListItem(it, indent, "- ") }
        is OrderedListNode -> node.items.flatMapIndexed { index, item ->
            renderListItem(item, indent, "${node.start + index}. ")
        }
        is ListItemNode -> renderBlocks(node.content, indent)
        else -> emptyList()
    }

    private fun renderListItem(item: ListItemNode, indent: String, marker: String): List<String> {
        val content = renderBlocks(item.content, indent + "  ")
        if (content.isEmpty()) return listOf(indent + marker.trimEnd())
        return content.mapIndexed { index, line ->
            if (index == 0) indent + marker + line.removePrefix(indent + "  ") else line
        }
    }

    private fun inlineText(nodes: List<RichTextNode>): String = nodes.joinToString(separator = "") {
        when (it) {
            is TextNode -> it.text
            is ChipNode -> it.label
            else -> ""
        }
    }
}
