package dev.methode.editor.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame

class EditorTextControllerTest {
    @Test
    fun hostsFollowDocumentOrderThroughNestedLists() {
        val list = NodeId("list")
        val first = NodeId("first")
        val second = NodeId("second")
        val tail = NodeId("tail")
        val controller = controller(
            RichTextDocument(
                DocumentId("doc"),
                listOf(
                    BulletListNode(
                        list,
                        listOf(
                            ListItemNode(NodeId("item-1"), listOf(ParagraphNode(first, listOf(TextNode("one"))))),
                            ListItemNode(NodeId("item-2"), listOf(ParagraphNode(second, listOf(TextNode("two"))))),
                        ),
                    ),
                    ParagraphNode(tail, listOf(TextNode("tail"))),
                ),
            ),
        )

        assertEquals(listOf(first, second, tail), controller.hosts.map { it.id })
        assertEquals(listOf("one", "two", "tail"), controller.hosts.map { it.text })
        assertEquals(listOf(first, second), controller.snapshot.document.textHosts().take(2).map { it.id })
        controller.dispose()
    }

    @Test
    fun committedChangeUsesOneMinimalReplacementAndRequestedSelection() {
        val id = NodeId("p")
        val controller = controller(document(id, "one"), id)
        val result = controller.applyTextChange(id, "one!", EditorTextRange(4, 4), composing = false)

        assertEquals(DispatchResult.Applied::class, result!!::class)
        assertEquals("one!", controller.host(id)?.text)
        assertEquals(1L, controller.snapshot.revision)
        assertEquals(EditorTextRange(4, 4), controller.host(id)?.selection)
        controller.dispose()
    }

    @Test
    fun compositionDoesNotTouchCanonicalDocumentUntilCommit() {
        val id = NodeId("p")
        val controller = controller(document(id, "one"), id)

        assertNull(controller.applyTextChange(id, "oneに", EditorTextRange(4, 4), composing = true))
        assertEquals("one", controller.snapshot.document.textHosts().single().text)
        assertEquals("oneに", controller.host(id)?.text)

        controller.applyTextChange(id, "oneに", EditorTextRange(4, 4), composing = false)
        assertEquals("oneに", controller.snapshot.document.textHosts().single().text)
        controller.dispose()
    }

    @Test
    fun realtimeLinkRulePreservesMarkedText() {
        val id = NodeId("p")
        val controller = controller(document(id, ""), id)

        controller.applyTextChange(id, "[site](https://example.com)", EditorTextRange(27, 27), composing = false)

        val content = (controller.snapshot.document.blocks.single() as ParagraphNode).content
        assertEquals(listOf(TextNode("site", listOf(Link("https://example.com")))), content)
        controller.dispose()
    }

    @Test
    fun externalSessionChangeReconcilesControllerState() {
        val id = NodeId("p")
        val session = EditorSession.create(document(id, "one"), selection = caret(id, 0))
        val controller = EditorTextController(session)
        val oldSnapshot = controller.snapshot

        session.dispatch(EditorCommand.ReplaceText("updated", TextPosition(id, 0), TextPosition(id, 3)))

        assertEquals("updated", controller.host(id)?.text)
        assertEquals(1L, controller.snapshot.revision)
        assertNotSame(oldSnapshot, controller.snapshot)
        controller.dispose()
    }

    @Test
    fun basicSurfaceRejectsCrossHostAndStructuralCommands() {
        val first = NodeId("first")
        val second = NodeId("second")
        val controller = EditorTextController(
            EditorSession.create(
                document(first, "one", second, "two"),
                selection = EditorSelection.Text(TextPosition(first, 1), TextPosition(second, 1)),
            ),
            singleHost = true,
        )

        val crossDelete = controller.dispatch(EditorCommand.DeleteText(TextPosition(first, 1), TextPosition(second, 1)))
        val structural = controller.dispatch(EditorCommand.SetBlockType(first, BuiltInTypes.codeBlock))

        assertEquals(DispatchResult.Rejected::class, crossDelete::class)
        assertEquals(DispatchResult.Rejected::class, structural::class)
        assertEquals(listOf("one", "two"), controller.hosts.map { it.text })
        controller.dispose()
    }

    @Test
    fun invalidTextChangeDoesNotMutateDocument() {
        val id = NodeId("p")
        val controller = controller(document(id, "one"), id)

        val result = controller.applyTextChange(id, "changed", EditorTextRange(-1, -1), composing = false)

        assertEquals(DispatchResult.Rejected::class, result!!::class)
        assertEquals("one", controller.host(id)?.text)
        assertEquals(0L, controller.snapshot.revision)
        controller.dispose()
    }

    @Test
    fun disposeStopsSessionUpdatesWithoutClosingSession() {
        val id = NodeId("p")
        val session = EditorSession.create(document(id, "one"), selection = caret(id, 0))
        val controller = EditorTextController(session)
        val snapshot = controller.snapshot

        controller.dispose()
        session.dispatch(EditorCommand.InsertText("x"))

        assertSame(snapshot, controller.snapshot)
        assertEquals("one", controller.host(id)?.text)
        session.close()
    }

    private fun controller(document: RichTextDocument, id: NodeId = document.textHosts().first().id): EditorTextController =
        EditorTextController(EditorSession.create(document, selection = caret(id, 0)))

    private fun document(vararg values: Any): RichTextDocument {
        val blocks = values.toList().chunked(2).map { (id, text) ->
            ParagraphNode(id as NodeId, listOf(TextNode(text as String)))
        }
        return RichTextDocument(DocumentId("doc"), blocks)
    }

    private fun caret(id: NodeId, offset: Int): EditorSelection =
        EditorSelection.Text(TextPosition(id, offset), TextPosition(id, offset))
}
