package dev.methode.document.markdown

import dev.methode.document.core.DocumentId
import dev.methode.document.core.HeadingNode
import dev.methode.document.core.NodeId
import dev.methode.document.core.ParagraphNode
import dev.methode.document.core.RichTextDocument
import dev.methode.document.core.plainText
import dev.methode.document.core.textContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MarkdownMaterializerTest {
    @Test
    fun `blank markdown imports as empty document`() {
        assertTrue(MarkdownDocumentAdapter.fromMarkdown("").blocks.isEmpty())
    }

    @Test
    fun `paragraphs and headings decode to canonical nodes`() {
        val document = MarkdownDocumentAdapter.fromMarkdown("# One\r\n\r\nTwo\r\n")

        assertTrue(document.blocks[0] is HeadingNode)
        assertTrue(document.blocks[1] is ParagraphNode)
        assertEquals("One", document.blocks[0].plainText())
        assertEquals("Two", document.blocks[1].plainText())
    }

    @Test
    fun `materialize uses normalized lf with trailing newline`() {
        val markdown = MarkdownDocumentAdapter.toMarkdown(
            MarkdownDocumentAdapter.wrap(
                RichTextDocument(
                    id = DocumentId("test"),
                    blocks = listOf(
                        paragraph("p0", "One"),
                        paragraph("p1", "Two"),
                    ),
                ),
            ),
        )

        assertEquals("One\n\nTwo\n", markdown)
    }

    @Test
    fun `decode reuses stable block ids from previous document`() {
        val first = MarkdownDocumentAdapter.fromMarkdown("One\n\nTwo")
        val second = MarkdownDocumentAdapter.fromMarkdown("One\n\nChanged", previousDocument = first)

        assertEquals(first.blocks[0].id, second.blocks[0].id)
        assertEquals(NodeId("markdown-block-1"), second.blocks[1].id)
    }

    @Test
    fun `round trip equivalent after crlf normalization`() {
        assertTrue(
            MarkdownMaterializer.roundTripEquivalent(
                "One\r\n\r\nTwo",
                MarkdownMaterializationPolicy(lineEnding = MarkdownLineEnding.CrLf, ensureTrailingNewline = true),
            ),
        )
    }

    private fun paragraph(id: String, text: String): ParagraphNode =
        ParagraphNode(NodeId(id), textContent(text, NodeId("$id:text")))
}
