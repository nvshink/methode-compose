package dev.methode.document.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class DocumentEditorStateTest {
    private val baseDocument = RichTextDocument(
        id = DocumentId("test"),
        blocks = listOf(
            paragraph("p1", "One"),
            paragraph("p2", "Two"),
        ),
    )

    @Test
    fun `apply replace block transaction updates document and selection`() {
        val state = DocumentEditorState.fromDocument(baseDocument)

        val updated = state.apply(
            DocumentTransaction(
                changes = listOf(
                    DocumentChange.ReplaceBlockText(
                        blockId = NodeId("p1"),
                        text = "Updated",
                    ),
                ),
                selection = DocumentSelection(blockId = NodeId("p1"), start = 7, endExclusive = 7),
                description = "Update first paragraph",
            ),
        )

        assertEquals("Updated", updated.document.blocks[0].plainText())
        assertEquals(NodeId("p1"), updated.selection.blockId)
        assertTrue(updated.history.canUndo)
        assertFalse(updated.history.canRedo)
    }

    @Test
    fun `updateBlockText command updates block and selection`() {
        val updated = DocumentEditorState.fromDocument(baseDocument)
            .updateBlockText(blockId = NodeId("p2"), text = "Changed")

        assertEquals("Changed", updated.document.blocks[1].plainText())
        assertEquals(NodeId("p2"), updated.selection.blockId)
        assertEquals(7, updated.selection.start)
    }

    @Test
    fun `insert paragraph command preserves order`() {
        val updated = DocumentEditorState.fromDocument(baseDocument)
            .insertParagraph(index = 1, blockId = NodeId("p-inserted"), text = "Inserted")

        assertEquals(listOf("p1", "p-inserted", "p2"), updated.document.blocks.map { it.id.value })
    }

    @Test
    fun `append paragraph command adds to the end`() {
        val updated = DocumentEditorState.fromDocument(baseDocument)
            .appendParagraph(blockId = NodeId("p3"), text = "Three")

        assertEquals(listOf("p1", "p2", "p3"), updated.document.blocks.map { it.id.value })
    }

    @Test
    fun `removeBlock command removes block and retargets selection`() {
        val updated = DocumentEditorState.fromDocument(baseDocument)
            .select(blockId = NodeId("p2"))
            .removeBlock(blockId = NodeId("p2"))

        assertEquals(listOf("p1"), updated.document.blocks.map { it.id.value })
        assertEquals(NodeId("p1"), updated.selection.blockId)
    }

    @Test
    fun `undo and redo restore documents`() {
        val updated = DocumentEditorState.fromDocument(baseDocument)
            .removeBlock(blockId = NodeId("p2"))

        val undone = updated.undo()
        val redone = undone.redo()

        assertEquals(listOf("p1", "p2"), undone.document.blocks.map { it.id.value })
        assertTrue(undone.history.canRedo)
        assertEquals(listOf("p1"), redone.document.blocks.map { it.id.value })
        assertTrue(redone.history.canUndo)
    }

    @Test
    fun `replace inline range updates paragraph content`() {
        val updated = DocumentEditorState.fromDocument(baseDocument)
            .replaceInlineRange(
                blockId = NodeId("p1"),
                start = 1,
                endExclusive = 3,
                content = listOf(TextRunNode(NodeId("insert:text"), "ne")),
            )

        assertEquals("One", updated.document.blocks[0].plainText())
    }

    @Test
    fun `insert and remove inline token updates text projection`() {
        val state = DocumentEditorState.fromDocument(baseDocument)
            .insertInlineToken(
                blockId = NodeId("p1"),
                offset = 3,
                tokenId = NodeId("token-1"),
                tokenType = "issue",
                label = "#1",
            )

        assertEquals("One#1", state.document.blocks[0].plainText())

        val removed = state.apply(
            DocumentTransaction(
                changes = listOf(
                    DocumentChange.RemoveInlineNode(
                        blockId = NodeId("p1"),
                        inlineNodeId = NodeId("token-1"),
                    ),
                ),
            ),
        )

        assertEquals("One", removed.document.blocks[0].plainText())
    }

    @Test
    fun `add and remove mark splits text runs`() {
        val marked = DocumentEditorState.fromDocument(baseDocument)
            .addMark(
                blockId = NodeId("p1"),
                start = 0,
                endExclusive = 2,
                mark = TextMark.Bold,
            )

        val paragraph = marked.document.blocks[0] as ParagraphNode
        assertEquals(2, paragraph.content.size)
        assertIs<TextRunNode>(paragraph.content[0])
        assertEquals(setOf(TextMark.Bold), (paragraph.content[0] as TextRunNode).marks)

        val unmarked = marked.removeMark(
            blockId = NodeId("p1"),
            start = 0,
            endExclusive = 2,
            mark = TextMark.Bold,
        )
        val restored = unmarked.document.blocks[0] as ParagraphNode
        assertEquals("One", restored.plainText())
        assertTrue(restored.content.all { it is TextRunNode && it.marks.isEmpty() })
    }

    @Test
    fun `split and merge paragraph blocks preserve content`() {
        val split = DocumentEditorState.fromDocument(baseDocument)
            .splitBlock(
                blockId = NodeId("p1"),
                offset = 2,
                newBlockId = NodeId("p1b"),
            )

        assertEquals(listOf("On", "e", "Two"), split.document.blocks.map { it.plainText() })

        val merged = split.mergeBlocks(
            firstBlockId = NodeId("p1"),
            secondBlockId = NodeId("p1b"),
        )

        assertEquals(listOf("One", "Two"), merged.document.blocks.map { it.plainText() })
    }

    @Test
    fun `split and merge code blocks use plain text offsets`() {
        val codeDocument = RichTextDocument(
            id = DocumentId("code"),
            blocks = listOf(
                CodeBlockNode(
                    id = NodeId("code-1"),
                    language = "kotlin",
                    text = "println()",
                ),
            ),
        )

        val split = DocumentEditorState.fromDocument(codeDocument)
            .splitBlock(NodeId("code-1"), 7, NodeId("code-2"))

        assertEquals(listOf("println", "()"), split.document.blocks.map { it.plainText() })

        val merged = split.mergeBlocks(NodeId("code-1"), NodeId("code-2"))

        assertEquals(listOf("println()"), merged.document.blocks.map { it.plainText() })
    }

    @Test
    fun `editBlockText preserves inherited marks on inserted text`() {
        val marked = DocumentEditorState.fromDocument(baseDocument)
            .addMark(
                blockId = NodeId("p1"),
                start = 0,
                endExclusive = 3,
                mark = TextMark.Bold,
            )

        val edited = marked.editBlockText(
            blockId = NodeId("p1"),
            text = "One!",
            selectionStart = 4,
        )

        val paragraph = edited.document.blocks.first() as ParagraphNode
        assertEquals("One!", paragraph.plainText())
        assertTrue(paragraph.content.filterIsInstance<TextRunNode>().all { TextMark.Bold in it.marks })
    }

    @Test
    fun `quote divider image and file blocks can be inserted`() {
        val updated = DocumentEditorState.fromDocument(baseDocument)
            .insertQuoteBlock(index = 1, blockId = NodeId("quote-1"), text = "Quoted")
            .insertDivider(index = 2, blockId = NodeId("divider-1"))
            .insertImageBlock(index = 3, blockId = NodeId("image-1"), source = "https://example.com/image.png")
            .insertFileBlock(index = 4, blockId = NodeId("file-1"), source = "https://example.com/file.pdf", fileName = "file.pdf")

        assertTrue(updated.document.blocks[1] is QuoteBlockNode)
        assertTrue(updated.document.blocks[2] is DividerBlockNode)
        assertTrue(updated.document.blocks[3] is ImageBlockNode)
        assertTrue(updated.document.blocks[4] is FileBlockNode)
    }

    private fun paragraph(id: String, text: String): ParagraphNode =
        ParagraphNode(
            id = NodeId(id),
            content = textContent(text, NodeId("$id:text")),
        )
}
