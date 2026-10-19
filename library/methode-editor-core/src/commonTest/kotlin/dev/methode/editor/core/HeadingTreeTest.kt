package dev.methode.editor.core

import kotlin.test.Test
import kotlin.test.assertEquals

class HeadingTreeTest {
    @Test
    fun emptyAndNonHeadingDocumentsHaveNoRoots() {
        assertEquals(emptyList(), RichTextDocument(DocumentId("empty")).headingTree())
        assertEquals(
            emptyList(),
            RichTextDocument(
                DocumentId("paragraph"),
                listOf(ParagraphNode(NodeId("p"), listOf(TextNode("Text")))),
            ).headingTree(),
        )
    }

    @Test
    fun buildsNestedRootsSiblingsAndSkippedLevels() {
        val document = RichTextDocument(
            DocumentId("hierarchy"),
            listOf(
                heading("h1", 1, "A"),
                heading("h3", 3, "B"),
                heading("h2", 2, "C"),
                heading("h2-sibling", 2, "D"),
                heading("h1-next", 1, "E"),
            ),
        )

        assertEquals(
            listOf(
                HeadingTreeNode(
                    NodeId("h1"),
                    1,
                    "A",
                    listOf(
                        HeadingTreeNode(NodeId("h3"), 3, "B"),
                        HeadingTreeNode(NodeId("h2"), 2, "C"),
                        HeadingTreeNode(NodeId("h2-sibling"), 2, "D"),
                    ),
                ),
                HeadingTreeNode(NodeId("h1-next"), 1, "E"),
            ),
            document.headingTree(),
        )
    }

    @Test
    fun startsAtAnyLevelAndKeepsEmptyTitles() {
        val document = RichTextDocument(
            DocumentId("titles"),
            listOf(
                heading("h2", 2, ""),
                heading("h4", 4, "  "),
            ),
        )

        assertEquals(
            listOf(
                HeadingTreeNode(NodeId("h2"), 2, "", listOf(
                    HeadingTreeNode(NodeId("h4"), 4, "  "),
                )),
            ),
            document.headingTree(),
        )
    }

    @Test
    fun visitsNestedContainersInLogicalOrder() {
        val document = RichTextDocument(
            DocumentId("nested"),
            listOf(
                ToggleNode(
                    NodeId("toggle"),
                    children = listOf(heading("toggle-heading", 1, "Toggle")),
                ),
                QuoteNode(
                    NodeId("quote"),
                    children = listOf(heading("quote-heading", 2, "Quote")),
                ),
                BulletListNode(
                    NodeId("bullet"),
                    items = listOf(ListItemNode(
                        NodeId("item"),
                        content = listOf(heading("list-heading", 2, "List")),
                    )),
                ),
                TableNode(
                    NodeId("table"),
                    rows = listOf(TableRow(listOf(TableCell(listOf(
                        heading("table-heading", 2, "Table"),
                    ))))),
                ),
            ),
        )

        assertEquals(
            listOf(
                HeadingTreeNode(
                    NodeId("toggle-heading"),
                    1,
                    "Toggle",
                    listOf(
                        HeadingTreeNode(NodeId("quote-heading"), 2, "Quote"),
                        HeadingTreeNode(NodeId("list-heading"), 2, "List"),
                        HeadingTreeNode(NodeId("table-heading"), 2, "Table"),
                    ),
                ),
            ),
            document.headingTree(),
        )
    }

    @Test
    fun projectsInlineTextAndDoesNotMutateDocument() {
        val document = RichTextDocument(
            DocumentId("inline"),
            listOf(
                HeadingNode(
                    NodeId("heading"),
                    1,
                    listOf(
                        TextNode("Title", listOf(Bold)),
                        ChipNode(NodeId("chip"), "ignored-label"),
                        TextNode(" tail"),
                    ),
                ),
            ),
        )

        val before = document
        assertEquals("Title\uFFFC tail", document.headingTree().single().title)
        assertEquals(before, document)
    }

    private fun heading(id: String, level: Int, title: String): HeadingNode =
        HeadingNode(NodeId(id), level, listOf(TextNode(title)))
}
