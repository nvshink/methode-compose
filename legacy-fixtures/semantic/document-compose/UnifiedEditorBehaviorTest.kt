package dev.methode.document.compose

import dev.methode.document.core.CodeBlockNode
import dev.methode.document.core.DividerBlockNode
import dev.methode.document.core.DocumentEditorState
import dev.methode.document.core.DocumentId
import dev.methode.document.core.FileBlockNode
import dev.methode.document.core.HeadingNode
import dev.methode.document.core.ImageBlockNode
import dev.methode.document.core.NodeId
import dev.methode.document.core.ParagraphNode
import dev.methode.document.core.QuoteBlockNode
import dev.methode.document.core.RichTextDocument
import dev.methode.document.core.plainText
import dev.methode.document.core.textContent
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull

class UnifiedEditorBehaviorTest {
    private val mixedDocument = RichTextDocument(
        id = DocumentId("mixed"),
        blocks = listOf(
            HeadingNode(NodeId("h1"), 1, textContent("Title", NodeId("h1:text"))),
            ParagraphNode(NodeId("p1"), textContent("Body", NodeId("p1:text"))),
            DividerBlockNode(NodeId("divider")),
            QuoteBlockNode(NodeId("quote"), textContent("Quoted", NodeId("quote:text"))),
            ImageBlockNode(NodeId("image"), source = "https://example.com/image.png", caption = "Cover"),
            FileBlockNode(NodeId("file"), source = "https://example.com/file.pdf", fileName = "file.pdf", caption = "Attachment"),
            CodeBlockNode(NodeId("code"), language = "kotlin", text = "println()"),
        ),
    )

    @Test
    fun `projection preserves order and maps offsets for mixed document`() {
        val projection = UnifiedTextProjection.fromBlocks(mixedDocument.blocks)

        assertEquals(7, projection.segments.size)
        assertEquals(NodeId("divider"), projection.segmentAtOffset(projection.segments[2].start)?.block?.id)
        assertEquals(NodeId("image"), projection.segmentAtOffset(projection.segments[4].start)?.block?.id)
        assertEquals(NodeId("code"), projection.segments.last().block.id)
    }

    @Test
    fun `enter in heading creates paragraph below`() {
        val state = DocumentEditorState.fromDocument(mixedDocument)
            .select(NodeId("h1"), 5, 5)
        val projection = UnifiedTextProjection.fromBlocks(state.document.blocks)

        val next = assertNotNull(state.handleUnifiedEnter(projection))

        assertEquals(NodeId("h1:split:1"), next.document.blocks[1].id)
        assertIs<ParagraphNode>(next.document.blocks[1])
        assertEquals("", next.document.blocks[1].plainText())
    }

    @Test
    fun `backspace at paragraph start removes divider before it`() {
        val document = RichTextDocument(
            id = DocumentId("divider-delete"),
            blocks = listOf(
                ParagraphNode(NodeId("p1"), textContent("Above", NodeId("p1:text"))),
                DividerBlockNode(NodeId("divider")),
                ParagraphNode(NodeId("p2"), textContent("Below", NodeId("p2:text"))),
            ),
        )
        val state = DocumentEditorState.fromDocument(document)
            .select(NodeId("p2"), 0, 0)
        val projection = UnifiedTextProjection.fromBlocks(state.document.blocks)

        val next = assertNotNull(state.handleUnifiedBackspace(projection))

        assertEquals(listOf("p1", "p2"), next.document.blocks.map { it.id.value })
        assertEquals(NodeId("p2"), next.selection.blockId)
    }

    @Test
    fun `backspace on atomic image removes image block`() {
        val state = DocumentEditorState.fromDocument(mixedDocument)
            .select(NodeId("image"), 0, 0)
        val projection = UnifiedTextProjection.fromBlocks(state.document.blocks)

        val next = assertNotNull(state.handleUnifiedBackspace(projection))

        assertEquals(false, next.document.blocks.any { it.id == NodeId("image") })
    }

    @Test
    fun `multiline paste after heading creates paragraph lines`() {
        val document = RichTextDocument(
            id = DocumentId("paste"),
            blocks = listOf(HeadingNode(NodeId("h1"), 1, textContent("Title", NodeId("h1:text")))),
        )
        val state = DocumentEditorState.fromDocument(document).select(NodeId("h1"), 5, 5)
        val projection = UnifiedTextProjection.fromBlocks(document.blocks)

        val next = state.applyUnifiedTextEdit(
            TextFieldValue("Title\nOne\nTwo", TextRange(13)),
            projection,
        )

        assertIs<HeadingNode>(next.document.blocks[0])
        assertIs<ParagraphNode>(next.document.blocks[1])
        assertIs<ParagraphNode>(next.document.blocks[2])
        assertEquals(listOf("Title", "One", "Two"), next.document.blocks.map { it.plainText() })
    }

    @Test
    fun `cross block replacement removes divider and joins text`() {
        val document = RichTextDocument(
            id = DocumentId("range"),
            blocks = listOf(
                ParagraphNode(NodeId("p1"), textContent("Alpha", NodeId("p1:text"))),
                DividerBlockNode(NodeId("divider")),
                ParagraphNode(NodeId("p2"), textContent("Omega", NodeId("p2:text"))),
            ),
        )
        val state = DocumentEditorState.fromDocument(document)
            .select(NodeId("p1"), start = 2, endExclusive = 2, endBlockId = NodeId("p2"))
        val projection = UnifiedTextProjection.fromBlocks(document.blocks)

        val next = state.applyUnifiedTextEdit(
            TextFieldValue("Alega", TextRange(2)),
            projection,
        )

        assertEquals(1, next.document.blocks.size)
        assertEquals("Alega", next.document.blocks.single().plainText())
    }

    @Test
    fun `selection only update keeps both block endpoints`() {
        val projection = UnifiedTextProjection.fromBlocks(mixedDocument.blocks)
        val start = projection.segments[1].start + 1
        val end = projection.segments[3].start + 2
        val state = DocumentEditorState.fromDocument(mixedDocument)

        val next = state.applyUnifiedTextEdit(
            TextFieldValue(projection.text, TextRange(start, end)),
            projection,
        )

        assertEquals(NodeId("p1"), next.selection.blockId)
        assertEquals(NodeId("quote"), next.selection.endBlockId)
    }
}
