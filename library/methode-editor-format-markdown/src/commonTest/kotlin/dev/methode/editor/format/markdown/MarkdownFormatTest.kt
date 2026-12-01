package dev.methode.editor.format.markdown

import dev.methode.editor.core.BulletListNode
import dev.methode.editor.core.CodeBlockNode
import dev.methode.editor.core.DocumentId
import dev.methode.editor.core.Italic
import dev.methode.editor.core.Bold
import dev.methode.editor.core.OrderedListNode
import dev.methode.editor.core.ParagraphNode
import dev.methode.editor.core.RichTextDocument
import dev.methode.editor.core.QuoteNode
import dev.methode.editor.core.TableNode
import dev.methode.editor.core.TableColumnAlignment
import dev.methode.editor.core.TextNode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MarkdownFormatTest {
    @Test
    fun trailingAndInterParagraphLineEndingsAreNotLosses() {
        val trailing = MarkdownFormat.decode("Hello\n", DocumentId("trailing"))
        assertEquals(MarkdownFormatStatus.SUCCESS, trailing.status)
        assertEquals("Hello", (trailing.document!!.blocks.single() as ParagraphNode).content.filterIsInstance<TextNode>().single().text)

        val multiple = MarkdownFormat.decode("First\n\nSecond", DocumentId("multiple"))
        assertEquals(MarkdownFormatStatus.SUCCESS, multiple.status)
        assertEquals(2, multiple.document!!.blocks.size)
        assertTrue(multiple.document.blocks.all { it is ParagraphNode })
    }

    @Test
    fun whitespaceOnlyLinesSeparateParagraphs() {
        val decoded = MarkdownFormat.decode("First\n \t\nSecond", DocumentId("whitespace-line"))
        assertEquals(MarkdownFormatStatus.SUCCESS, decoded.status, decoded.diagnostics.toString())
        assertEquals(2, decoded.document!!.blocks.size)
        assertTrue(decoded.document.blocks.all { it is ParagraphNode })
    }

    @Test
    fun hardBreakMarkersNormalizeAndRoundTripInsideQuotes() {
        val sources = listOf(
            "left\\\nright",
            "left  \nright",
            "> left\\\n> right",
        )
        sources.forEachIndexed { index, source ->
            val decoded = MarkdownFormat.decode(source, DocumentId("hard-break-$index"))
            assertEquals(MarkdownFormatStatus.SUCCESS, decoded.status, decoded.diagnostics.toString())
            val paragraph = if (index == 2) {
                (decoded.document!!.blocks.single() as QuoteNode).children.single() as ParagraphNode
            } else {
                decoded.document!!.blocks.single() as ParagraphNode
            }
            assertEquals("left\nright", paragraph.content.filterIsInstance<TextNode>().single().text)

            val encoded = MarkdownFormat.encode(decoded.document!!)
            assertEquals(MarkdownFormatStatus.SUCCESS, encoded.status, encoded.diagnostics.toString())
            assertTrue(encoded.markdown!!.contains("left\\\n"), encoded.markdown)
            if (index == 2) assertTrue(encoded.markdown.contains("> right"), encoded.markdown)
        }
    }

    @Test
    fun softLineBreakIsSerializedAsOrdinaryWhitespace() {
        listOf("soft\nbreak", "left \n  right", "left\t\n\tright").forEachIndexed { index, source ->
            val decoded = MarkdownFormat.decode(source, DocumentId("soft-break-$index"))
            assertEquals(MarkdownFormatStatus.SUCCESS, decoded.status, decoded.diagnostics.toString())
            val paragraph = decoded.document!!.blocks.single() as ParagraphNode
            val expectedText = when (index) {
                0 -> "soft break"
                else -> "left right"
            }
            assertEquals(expectedText, paragraph.content.filterIsInstance<TextNode>().single().text)

            val encoded = MarkdownFormat.encode(decoded.document!!)
            assertEquals(MarkdownFormatStatus.SUCCESS, encoded.status, encoded.diagnostics.toString())
            assertEquals("$expectedText\n", encoded.markdown)
            assertTrue(!encoded.markdown!!.contains("\\\n"), encoded.markdown)
        }
    }

    @Test
    fun quoteExportPreservesBlankLinesBetweenParagraphs() {
        val decoded = MarkdownFormat.decode("> first\n>\n> second", DocumentId("quote-paragraphs"))
        assertEquals(MarkdownFormatStatus.SUCCESS, decoded.status, decoded.diagnostics.toString())
        val quote = decoded.document!!.blocks.single() as QuoteNode
        assertEquals(2, quote.children.size)

        val encoded = MarkdownFormat.encode(decoded.document!!)
        assertEquals(MarkdownFormatStatus.SUCCESS, encoded.status, encoded.diagnostics.toString())
        assertEquals("> first\n> \n> second\n", encoded.markdown)
    }

    @Test
    fun backslashRunsBeforeLfKeepOnlyLiteralEscapedBackslashes() {
        listOf(2, 3).forEach { count ->
            val source = "left" + "\\".repeat(count) + "\nright"
            val decoded = MarkdownFormat.decode(source, DocumentId("backslash-run-$count"))
            assertEquals(MarkdownFormatStatus.SUCCESS, decoded.status, decoded.diagnostics.toString())
            val paragraph = decoded.document!!.blocks.single() as ParagraphNode
            val expectedText = if (count % 2 == 1) "left\\\nright" else "left\\ right"
            assertEquals(expectedText, paragraph.content.filterIsInstance<TextNode>().single().text)

            val encoded = MarkdownFormat.encode(decoded.document!!)
            assertEquals(MarkdownFormatStatus.SUCCESS, encoded.status, encoded.diagnostics.toString())
            val expectedMarkdown = if (count % 2 == 1) {
                "left" + "\\".repeat(3) + "\nright"
            } else {
                "left\\\\ right"
            }
            assertTrue(encoded.markdown!!.contains(expectedMarkdown), encoded.markdown)
        }
    }

    @Test
    fun paragraphExportRoundTripsItsFinalLf() {
        val document = RichTextDocument(DocumentId("paragraph"), listOf(
            ParagraphNode(dev.methode.editor.core.NodeId("p1"), listOf(TextNode("Hello"))),
        ))
        val encoded = MarkdownFormat.encode(document)
        assertEquals(MarkdownFormatStatus.SUCCESS, encoded.status)
        assertEquals("Hello\n", encoded.markdown)
    }

    @Test
    fun orderedListKeepsMultipleParagraphsAndNestedLists() {
        val source = "10. parent\n\n    second paragraph\n\n    - nested\n      - deeper\n11. sibling"
        val decoded = MarkdownFormat.decode(source, DocumentId("nested-list"))
        assertEquals(MarkdownFormatStatus.SUCCESS, decoded.status, decoded.diagnostics.toString())
        val list = decoded.document!!.blocks.single() as OrderedListNode
        assertEquals(10, list.start)
        assertEquals(2, list.items.size)
        assertEquals(2, list.items.first().content.filterIsInstance<ParagraphNode>().size)
        val nestedLists = list.items.first().content.filterIsInstance<BulletListNode>()
        assertEquals(1, nestedLists.size, list.items.first().content.toString())
        val nested = nestedLists.single()
        val nestedItem = nested.items.single()
        assertEquals("nested", nestedItem.content.filterIsInstance<ParagraphNode>().single().content.filterIsInstance<TextNode>().single().text)
        assertTrue(nestedItem.content.any { it is BulletListNode })
        val encoded = MarkdownFormat.encode(decoded.document!!)
        assertEquals(MarkdownFormatStatus.SUCCESS, encoded.status, encoded.diagnostics.toString())
    }

    @Test
    fun escapedDelimitersStayLiteralAndTripleEmphasisKeepsBothMarks() {
        val decoded = MarkdownFormat.decode("\\*literal\\* ***both***", DocumentId("inline"))
        assertEquals(MarkdownFormatStatus.SUCCESS, decoded.status, decoded.diagnostics.toString())
        val text = decoded.document!!.blocks.single() as ParagraphNode
        val leaves = text.content.filterIsInstance<TextNode>()
        assertEquals("*literal* ", leaves.first().text)
        assertTrue(leaves.first().marks.isEmpty())
        assertEquals("both", leaves.last().text)
        assertTrue(Bold in leaves.last().marks)
        assertTrue(Italic in leaves.last().marks)
        val encoded = MarkdownFormat.encode(decoded.document!!)
        assertEquals(MarkdownFormatStatus.SUCCESS, encoded.status, encoded.diagnostics.toString())
    }

    @Test
    fun unclosedFenceDoesNotDropBacktickPrefixedLastLine() {
        val decoded = MarkdownFormat.decode("```kotlin\nfirst\n`unfinished\n", DocumentId("unclosed-code"))
        assertEquals(MarkdownFormatStatus.SUCCESS, decoded.status, decoded.diagnostics.toString())
        val code = decoded.document!!.blocks.single() as dev.methode.editor.core.CodeBlockNode
        assertEquals("kotlin", code.language)
        assertEquals("first\n`unfinished", code.content.filterIsInstance<TextNode>().single().text)
    }

    @Test
    fun oneColumnTableAndShortRowsAreNormalizedWithoutLosingCells() {
        val single = MarkdownFormat.decode("| a |\n| --- |\n| b |", DocumentId("single-column"))
        assertEquals(MarkdownFormatStatus.SUCCESS, single.status, single.diagnostics.toString())
        val singleTable = single.document!!.blocks.single() as TableNode
        assertEquals(2, singleTable.rows.size)
        assertEquals(1, singleTable.rows.first().cells.size)

        val short = MarkdownFormat.decode("| a | b |\n| --- | --- |\n| only |", DocumentId("short-row"))
        assertEquals(MarkdownFormatStatus.SUCCESS, short.status, short.diagnostics.toString())
        val shortTable = short.document!!.blocks.single() as TableNode
        assertEquals(2, shortTable.rows.last().cells.size)
        assertEquals("", shortTable.rows.last().cells.last().blocks.filterIsInstance<ParagraphNode>().single().content.filterIsInstance<TextNode>().single().text)
    }

    @Test
    fun tableAlignmentIsImportedAndPreserved() {
        val source = "| a | b |\n| :--- | ---: |\n| x | y |"
        val decoded = MarkdownFormat.decode(source, DocumentId("aligned-table"))
        assertEquals(MarkdownFormatStatus.SUCCESS, decoded.status, decoded.diagnostics.toString())
        val table = assertIs<TableNode>(decoded.document!!.blocks.single())
        assertTrue(table.hasHeader)
        assertEquals(listOf(TableColumnAlignment.LEFT, TableColumnAlignment.RIGHT), table.alignments)
        val encoded = MarkdownFormat.encode(decoded.document)
        assertEquals(MarkdownFormatStatus.SUCCESS, encoded.status, encoded.diagnostics.toString())
        assertEquals(source + "\n", encoded.markdown)
    }

    @Test
    fun setextHeadingInTaskListItemIsNotFlattenedIntoTodoText() {
        listOf(
            "- [x] header\n  ---" to "[x] header",
            "- [x] first\n  second\n  ---" to "[x] first second",
        ).forEachIndexed { index, (source, expectedHeading) ->
            val decoded = MarkdownFormat.decode(source, DocumentId("task-setext-$index"))
            assertEquals(MarkdownFormatStatus.SUCCESS, decoded.status, decoded.diagnostics.toString())
            val list = assertIs<BulletListNode>(decoded.document!!.blocks.single())
            assertEquals(1, list.items.single().content.size, list.items.single().content.toString())
            val heading = assertIs<dev.methode.editor.core.HeadingNode>(
                list.items.single().content.first(),
                "Expected the setext heading to remain a heading: ${list.items.single().content}",
            )
            assertEquals(2, heading.level)
            assertEquals(expectedHeading, heading.content.filterIsInstance<TextNode>().single().text)
        }
    }

    @Test
    fun setextDetectionDoesNotTreatFencedCodeAsAParagraph() {
        val decoded = MarkdownFormat.decode("- ```\n  ---\n  ```", DocumentId("list-code-setext"))
        assertEquals(MarkdownFormatStatus.SUCCESS, decoded.status, decoded.diagnostics.toString())
        val list = assertIs<BulletListNode>(decoded.document!!.blocks.single())
        val code = assertIs<CodeBlockNode>(list.items.single().content.single())
        assertEquals("---", code.content.filterIsInstance<TextNode>().single().text)

        val encoded = MarkdownFormat.encode(decoded.document)
        assertEquals(MarkdownFormatStatus.SUCCESS, encoded.status, encoded.diagnostics.toString())
    }

    @Test
    fun listContinuationCodeBlocksKeepTheirIndentationOnExport() {
        listOf(
            "- paragraph\n\n  ```\n  ---\n  ```",
            "- [x] task text\n\n  ```\n  ---\n  ```",
        ).forEachIndexed { index, source ->
            val decoded = MarkdownFormat.decode(source, DocumentId("list-continuation-code-$index"))
            assertEquals(MarkdownFormatStatus.SUCCESS, decoded.status, decoded.diagnostics.toString())
            val encoded = MarkdownFormat.encode(decoded.document!!)
            assertEquals(MarkdownFormatStatus.SUCCESS, encoded.status, encoded.diagnostics.toString())
        }
    }

    @Test
    fun imageLossInAtxHeadingPointsToTheImageOnly() {
        val source = "  # ![image](img.png)"
        val decoded = MarkdownFormat.decode(source, DocumentId("heading-image"))
        assertEquals(MarkdownFormatStatus.FAILURE, decoded.status)
        assertTrue(decoded.diagnostics.any {
            it.sourceRange == MarkdownSourceRange(source.indexOf("!["), source.length)
        }, decoded.diagnostics.toString())
    }
}
