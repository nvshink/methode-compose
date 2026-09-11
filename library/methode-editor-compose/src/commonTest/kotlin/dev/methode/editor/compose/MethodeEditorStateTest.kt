package dev.methode.editor.compose

import dev.methode.editor.core.DocumentId
import dev.methode.editor.core.EditorCommand
import dev.methode.editor.core.EditorSelection
import dev.methode.editor.core.EditorSession
import dev.methode.editor.core.ParagraphNode
import dev.methode.editor.core.RichTextDocument
import dev.methode.editor.core.TextNode
import dev.methode.editor.core.TextPosition
import dev.methode.editor.core.NodeId
import androidx.compose.ui.text.TextRange
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertNotEquals

class MethodeEditorStateTest {
    @Test
    fun unchangedBlocksKeepTheirHolders() {
        val first = NodeId("p1")
        val second = NodeId("p2")
        val session = EditorSession.create(
            document(first, second),
            selection = caret(first, 0),
        )
        val state = MethodeEditorState(session)
        val firstHolder = assertNotNull(state.blockState(first))
        val secondHolder = assertNotNull(state.blockState(second))

        assertSame(firstHolder, state.blockState(first))
        assertSame(secondHolder, state.blockState(second))
        session.dispatch(EditorCommand.InsertText("x"))

        assertSame(firstHolder, state.blockState(first))
        assertSame(secondHolder, state.blockState(second))
        assertEquals("xone", (firstHolder.block as ParagraphNode).content.single().let { (it as TextNode).text })
    }

    @Test
    fun crossBlockSelectionIsProjectedToTextHosts() {
        val first = NodeId("p1")
        val second = NodeId("p2")
        val session = EditorSession.create(
            document(first, second),
            selection = EditorSelection.Text(TextPosition(first, 1), TextPosition(second, 1)),
        )
        val state = MethodeEditorState(session)

        assertEquals(MethodeEditorTextRange(1, 3), assertNotNull(state.blockState(first)).selection.rangeFor(first))
        assertEquals(MethodeEditorTextRange(0, 1), assertNotNull(state.blockState(second)).selection.rangeFor(second))
    }

    @Test
    fun disposeStopsTheSingleSessionSubscription() {
        val first = NodeId("p1")
        val session = EditorSession.create(document(first), selection = caret(first, 0))
        val state = MethodeEditorState(session)
        val oldSnapshot = state.snapshot

        state.dispose()
        session.dispatch(EditorCommand.InsertText("x"))

        assertEquals(oldSnapshot, state.snapshot)
        assertNull(state.blockState(first))
    }

    @Test
    fun committedTextDeltaUsesOneCoreReplacement() {
        val first = NodeId("p1")
        val session = EditorSession.create(document(first), selection = caret(first, 3))
        val state = MethodeEditorState(session)
        val field = assertNotNull(state.textBlockState(first))

        field.textFieldState.edit {
            replace(0, length, "one!")
            selection = TextRange(4)
        }
        state.onTextFieldChange(first, "one!", TextRange(4), composing = false)

        assertEquals("one!", (state.document.blocks.single() as ParagraphNode).content.single().let { (it as TextNode).text })
        assertEquals(1L, state.snapshot.revision)
        assertEquals(TextRange(4), field.selection)
    }

    @Test
    fun textBuffersAreCreatedOnlyWhenAHostNeedsEditing() {
        val first = NodeId("p1")
        val document = RichTextDocument(
            DocumentId("large"),
            List(10_000) { index ->
                ParagraphNode(NodeId("p$index"), listOf(TextNode("text")))
            },
        )
        val state = MethodeEditorState(
            EditorSession.create(document, selection = caret(first, 0)),
        )

        assertEquals(0, state.retainedTextBufferCount)
        assertNotNull(state.textBlockState(first))
        assertEquals(1, state.retainedTextBufferCount)
        assertNotEquals(null, state.blockState(first)?.textFieldState)
        state.dispose()
    }

    @Test
    fun compositionDoesNotRewriteTheCanonicalDocumentUntilCommit() {
        val first = NodeId("p1")
        val state = MethodeEditorState(
            EditorSession.create(document(first), selection = caret(first, 3)),
        )
        val field = assertNotNull(state.textBlockState(first))

        field.textFieldState.edit { replace(0, length, "oneに") }
        state.onTextFieldChange(first, "oneに", TextRange(4), composing = true)
        assertEquals("one", text(state.document))

        state.onTextFieldChange(first, "oneに", TextRange(4), composing = false)
        assertEquals("oneに", text(state.document))
        state.dispose()
    }

    @Test
    fun clipboardCarriesPlainTextAndPastesItBack() {
        val first = NodeId("p1")
        val state = MethodeEditorState(
            EditorSession.create(document(first), selection = caret(first, 0)),
        )

        state.setSelection(EditorSelection.Text(TextPosition(first, 0), TextPosition(first, 3)))
        val copied = assertNotNull(state.copySelection())
        assertEquals("one", copied.plainText)
        assertNotNull(copied.internalJson)

        state.setSelection(EditorSelection.Text(TextPosition(first, 3), TextPosition(first, 3)))
        state.paste(MethodeEditorClipboardContent(plainText = "!"))
        assertEquals("one!", text(state.document))
        state.dispose()
    }

    private fun document(vararg ids: NodeId): RichTextDocument = RichTextDocument(
        DocumentId("doc"),
        ids.map { ParagraphNode(it, listOf(TextNode(if (it.value == "p1") "one" else "two"))) },
    )

    private fun caret(id: NodeId, offset: Int): EditorSelection =
        EditorSelection.Text(TextPosition(id, offset), TextPosition(id, offset))

    private fun text(document: RichTextDocument): String = document.blocks.joinToString("") { block ->
        (block as ParagraphNode).content.filterIsInstance<TextNode>().joinToString("") { it.text }
    }
}
