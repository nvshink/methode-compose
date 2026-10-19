package dev.methode.editor.format.text

import dev.methode.editor.core.BulletListNode
import dev.methode.editor.core.DocumentId
import dev.methode.editor.core.DocumentNode
import dev.methode.editor.core.ExtensionTextNode
import dev.methode.editor.core.HeadingNode
import dev.methode.editor.core.ListItemNode
import dev.methode.editor.core.NodeId
import dev.methode.editor.core.OrderedListNode
import dev.methode.editor.core.ParagraphNode
import dev.methode.editor.core.QuoteNode
import dev.methode.editor.core.RichTextDocument
import dev.methode.editor.core.TableCell
import dev.methode.editor.core.TableNode
import dev.methode.editor.core.TableRow
import dev.methode.editor.core.TextNode
import kotlin.test.Test
import kotlin.test.assertEquals

class PlainTextFormatTest {
    @Test
    fun exposesPlainTextIdentity() {
        assertEquals("text/plain", PlainTextFormat.id)
    }

    @Test
    fun projectsHeadingsListsAndBlockBoundariesDeterministically() {
        val document = RichTextDocument(
            id = DocumentId("doc"),
            root = DocumentNode(listOf(
                HeadingNode(NodeId("h"), 2, listOf(TextNode("Title"))),
                ParagraphNode(NodeId("p"), listOf(TextNode("Body"))),
                BulletListNode(NodeId("b"), listOf(
                    ListItemNode(NodeId("b1"), listOf(ParagraphNode(NodeId("b1p"), listOf(TextNode("one"))))),
                    ListItemNode(NodeId("b2"), listOf(ParagraphNode(NodeId("b2p"), listOf(TextNode("two"))))),
                )),
                OrderedListNode(NodeId("o"), listOf(
                    ListItemNode(NodeId("o1"), listOf(ParagraphNode(NodeId("o1p"), listOf(TextNode("first"))))),
                ), start = 3),
            )),
        )

        assertEquals("## Title\nBody\n- one\n- two\n3. first", PlainTextFormat.project(document))
    }

    @Test
    fun ignoresMarksAndDoesNotAddTrailingNewline() {
        val document = RichTextDocument(
            DocumentId("doc"),
            root = DocumentNode(listOf(ParagraphNode(NodeId("p"), listOf(TextNode("plain"))))),
        )

        assertEquals("plain", PlainTextFormat.encode(document))
    }

    @Test
    fun projectsQuoteAndEscapedTableCells() {
        val document = RichTextDocument(
            DocumentId("wrappers"),
            listOf(
                QuoteNode(NodeId("quote"), listOf(
                    ParagraphNode(NodeId("quote-p"), listOf(TextNode("one"))),
                    ParagraphNode(NodeId("quote-p2"), listOf(TextNode("two"))),
                )),
                TableNode(NodeId("table"), listOf(
                    TableRow(listOf(
                        TableCell(listOf(ParagraphNode(NodeId("a"), listOf(TextNode("a|b"))))),
                        TableCell(listOf(ParagraphNode(NodeId("c"), listOf(TextNode("c"))))),
                    )),
                )),
            ),
        )

        assertEquals("> one\n> two\n| a\\|b | c |", PlainTextFormat.project(document))
    }

    @Test
    fun projectsEditableExtensionTextContent() {
        val document = RichTextDocument(
            DocumentId("extension"),
            root = DocumentNode(listOf(
                ExtensionTextNode(
                    id = NodeId("callout"),
                    type = dev.methode.editor.core.TypeId("app:callout"),
                    content = listOf(TextNode("Important")),
                ),
            )),
        )

        assertEquals("Important", PlainTextFormat.project(document))
    }
}
