package dev.methode.editor.compose

import dev.methode.editor.core.*
import kotlin.test.*

class ClipboardHtmlTest {
    @Test
    fun importsCommonInlineFontStyles() {
        val fragment = assertNotNull(ClipboardHtml.decode("<p><span style=\"font-weight:700; font-style:italic\">styled</span></p>"))
        val text = assertIs<TextNode>(assertIs<ParagraphNode>(fragment.blocks.single()).content.single())
        assertEquals(listOf(Bold, Italic), text.marks)
    }

    @Test
    fun basicCutLeavesContentIntactWhenClipboardWriteFails() {
        val host = NodeId("basic-text")
        val document = RichTextDocument(DocumentId("basic"), listOf(ParagraphNode(host, listOf(TextNode("hello")))))
        val session = EditorSession.create(document, selection = EditorSelection.Text(TextPosition(host, 0), TextPosition(host, 5)))
        val state = MethodeBasicTextFieldState(EditorTextController(session, singleHost = true))
        state.setClipboardAdapter(object : MethodeEditorClipboardAdapter {
            override fun write(content: MethodeEditorClipboardContent) { error("clipboard unavailable") }
            override fun read(): MethodeEditorClipboardContent? = null
        })
        assertFalse(state.performClipboardAction(NativeDocumentInputAction.Cut))
        assertEquals("hello", assertIs<TextNode>(assertIs<ParagraphNode>(state.content.blocks.single()).content.single()).text)
        state.dispose()
    }

    @Test
    fun importsNestedListsAndPreservesOrderedListStart() {
        val html = "<html><body><!--StartFragment--><ol start=\"4\"><li><p><strong>first</strong></p>" +
            "<ul><li>nested</li></ul></li><li>second</li></ol><!--EndFragment--></body></html>"
        val list = assertIs<OrderedListNode>(assertNotNull(ClipboardHtml.decode(html)).blocks.single())
        assertEquals(4, list.start)
        assertEquals(2, list.items.size)
        val paragraph = assertIs<ParagraphNode>(list.items.first().content.first())
        assertEquals(listOf(Bold), assertIs<TextNode>(paragraph.content.single()).marks)
        val nested = assertIs<BulletListNode>(list.items.first().content.last())
        assertEquals("nested", assertIs<TextNode>(assertIs<ParagraphNode>(nested.items.single().content.single()).content.single()).text)
    }

    @Test
    fun exportsListsThatCanBeImportedAgain() {
        val original = MethodeEditorFragment(listOf(BulletListNode(NodeId("list"), listOf(
            ListItemNode(NodeId("item"), listOf(ParagraphNode(NodeId("p"), listOf(TextNode("hello", listOf(Italic))))))
        ))))
        val restored = assertNotNull(ClipboardHtml.decode(assertNotNull(ClipboardHtml.encode(original))))
        val list = assertIs<BulletListNode>(restored.blocks.single())
        assertEquals(listOf(Italic), assertIs<TextNode>(assertIs<ParagraphNode>(list.items.single().content.single()).content.single()).marks)
    }

    @Test
    fun basicFieldRoundTripsChipPayloadFromSerializedClipboard() {
        val host = NodeId("basic-text")
        val chip = ChipNode(NodeId("original"), "@Mila", mapOf("id" to "42"))
        val document = RichTextDocument(DocumentId("basic"), listOf(ParagraphNode(host,
            listOf(TextNode("hi", listOf(Bold)), chip))))
        val session = EditorSession.create(document, selection = EditorSelection.Text(TextPosition(host, 0), TextPosition(host, 3)))
        val state = MethodeBasicTextFieldState(EditorTextController(session, singleHost = true))
        val copied = assertNotNull(state.copySelection())
        assertEquals("hi@Mila", copied.plainText)
        state.setSelection(EditorSelection.Text(TextPosition(host, 3), TextPosition(host, 3)))
        assertIs<DispatchResult.Applied>(state.paste(MethodeEditorClipboardContent(
            internalJson = assertNotNull(copied.internalJson), plainText = copied.plainText)))
        val result = (state.content.blocks.single() as ParagraphNode).content.filterIsInstance<ChipNode>()
        assertEquals(2, result.size)
        assertEquals(chip.payload, result.last().payload)
        assertNotEquals(chip.id, result.last().id)
        state.dispose()
    }

    @Test
    fun htmlPreservesSupportedMarksAndUsesChipLabel() {
        val fragment = MethodeEditorFragment(listOf(ParagraphNode(NodeId("p"), listOf(
            TextNode("<&", listOf(Bold, Italic, Link("https://example.com/a?x=1&y=2"))),
            ChipNode(NodeId("chip"), "@Mila", mapOf("secret" to "hidden")),
        ))))
        val html = assertNotNull(ClipboardHtml.encode(fragment))
        assertFalse(html.contains("hidden"))
        assertTrue(html.contains("@Mila"))
        val decoded = assertNotNull(ClipboardHtml.decode(html))
        val content = (decoded.blocks.single() as ParagraphNode).content
        assertEquals("<&", (content.first() as TextNode).text)
        assertEquals(listOf(Bold, Italic, Link("https://example.com/a?x=1&y=2")), (content.first() as TextNode).marks)
        assertEquals("@Mila", (content.last() as TextNode).text)
    }

    @Test
    fun rejectsUnsafeOrUnsupportedHtmlSoPlainTextCanBeUsed() {
        assertNull(ClipboardHtml.decode("<p>safe</p><script>alert(1)</script>"))
        assertNull(ClipboardHtml.decode("<p><b>unfinished</p>"))
        val decoded = assertNotNull(ClipboardHtml.decode("<p><a href=\"javascript:alert(1)\">x</a></p>"))
        assertEquals(emptyList(), ((decoded.blocks.single() as ParagraphNode).content.single() as TextNode).marks)
    }
}
