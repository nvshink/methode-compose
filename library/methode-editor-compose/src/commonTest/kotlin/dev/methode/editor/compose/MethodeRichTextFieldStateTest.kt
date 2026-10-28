@file:OptIn(ExperimentalMethodeRichTextApi::class)

package dev.methode.editor.compose

import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import dev.methode.editor.core.*
import kotlin.test.*

class MethodeRichTextFieldStateTest {
    private val chip = ChipNode(NodeId("person"), "@Mila", mapOf("user" to "42"))

    private fun state(content: List<RichTextNode>): MethodeRichTextFieldState {
        val session = EditorSession.create(
            RichTextDocument(DocumentId("test"), listOf(ParagraphNode(basicTextHostId, content))),
            selection = EditorSelection.Text(TextPosition(basicTextHostId, 0), TextPosition(basicTextHostId, 0)),
        )
        return MethodeRichTextFieldState(SingleHostTextFieldState(EditorTextController(session, singleHost = true)))
    }

    @Test fun imeBeforeChipProjectsTheChipAtItsShiftedOffsetAndCommitsOnce() {
        val state = state(listOf(TextNode("ab", listOf(Bold)), chip, TextNode("cd")))
        try {
            state.onInput(TextFieldValue("ab你\uFFFCcd", TextRange(3), TextRange(2, 3)))
            assertEquals("ab\uFFFCcd", editableMarkedText(state.content).text)
            assertFalse(state.canUndo)
            val projection = richTextProjection(state.content, state.inputValue, MethodeMarkStyles(), false)
            assertEquals("ab你\uFFFCcd", projection.text.text)
            assertEquals(3, projection.chips.single().offset)
            state.onInput(TextFieldValue("ab你好\uFFFCcd", TextRange(4), TextRange(2, 4)))
            state.onInput(TextFieldValue("ab你好\uFFFCcd", TextRange(4)))
            assertEquals("ab你好\uFFFCcd", editableMarkedText(state.content).text)
            assertEquals(chip, state.content.filterIsInstance<ChipNode>().single())
            state.undo()
            assertEquals("ab\uFFFCcd", editableMarkedText(state.content).text)
            assertFalse(state.canUndo)
        } finally { state.shared.dispose() }
    }

    @Test fun preeditReplacingChipDoesNotRenderAStalePlaceholder() {
        val state = state(listOf(TextNode("a"), chip, TextNode("b")))
        try {
            state.onInput(TextFieldValue("a你b", TextRange(2), TextRange(1, 2)))
            assertTrue(richTextProjection(state.content, state.inputValue, MethodeMarkStyles(), false).chips.isEmpty())
            state.finishComposition()
            assertTrue(state.content.none { it is ChipNode })
            state.undo()
            assertEquals(chip, state.content.filterIsInstance<ChipNode>().single())
        } finally { state.shared.dispose() }
    }

    @Test fun externalChangeInvalidatesPreedit() {
        val state = state(listOf(TextNode("a"), chip))
        try {
            state.onInput(TextFieldValue("a你\uFFFC", TextRange(2), TextRange(1, 2)))
            state.shared.setSelection(EditorSelection.Text(TextPosition(basicTextHostId, 2), TextPosition(basicTextHostId, 2)))
            assertNull(state.inputValue.composition)
            assertEquals("a\uFFFC", state.inputValue.text)
            state.finishComposition()
            assertEquals("a\uFFFC", state.inputValue.text)
        } finally { state.shared.dispose() }
    }

    @Test fun newlineAndChipDeletionStayInOneHostAndUndoRestoresChip() {
        val state = state(listOf(TextNode("a"), chip, TextNode("b")))
        try {
            state.setSelection(TextRange(1, 2))
            assertEquals("@Mila", state.copySelection()?.plainText)
            state.deleteRange(state.selection)
            assertEquals("ab", state.inputValue.text)
            state.undo()
            assertEquals(chip, state.content.filterIsInstance<ChipNode>().single())
            state.setSelection(TextRange(3))
            state.replaceSelection("\nnext")
            assertEquals("a\uFFFCb\nnext", state.inputValue.text)
            assertEquals(1, state.shared.content.blocks.size)
        } finally { state.shared.dispose() }
    }

    @Test fun backwardsSelectionCopiesStructuredChipAndPastesItsPayload() {
        val state = state(listOf(TextNode("a", listOf(Bold)), chip))
        try {
            state.setSelection(TextRange(2, 0))
            val copied = assertNotNull(state.copySelection())
            assertEquals("a@Mila", copied.plainText)
            state.setSelection(TextRange(2))
            assertIs<DispatchResult.Applied>(state.paste(copied.copy(fragment = null)))
            val pasted = state.content.filterIsInstance<ChipNode>()
            assertEquals(2, pasted.size)
            assertEquals(chip.payload, pasted.last().payload)
            assertNotEquals(chip.id, pasted.last().id)
        } finally { state.shared.dispose() }
    }

    @Test fun markStylesAndTypedRendererResolutionUseDeclaredContracts() {
        val styles = MethodeMarkStyles(bold = SpanStyle(fontWeight = FontWeight.Black))
        val projection = richTextProjection(listOf(TextNode("bold", listOf(Bold))), TextFieldValue("bold"), styles, false)
        assertEquals(FontWeight.Black, projection.text.spanStyles.single().item.fontWeight)
        val registry = richTextInlineContent {
            chip(MethodeInlineElementSize(40.sp, 20.sp)) { _, _ -> }
            chip(MethodeInlineElementSize(100.sp, 30.sp), chipType = TypeId("person")) { _, _ -> }
        }
        assertEquals(40.sp, registry.renderer(chip)!!.size(chip).width)
        val person = chip.copy(chipType = TypeId("person"))
        assertEquals(100.sp, registry.renderer(person)!!.size(person).width)
        assertFailsWith<IllegalArgumentException> { MethodeInlineElementSize(TextUnit.Unspecified, 20.sp) }
        assertFailsWith<IllegalArgumentException> { MethodeInlineElementSize((-1).sp, 20.sp) }
    }

    @Test fun singleLineProjectionPreservesOffsetsAcrossNewlines() {
        val content = listOf(TextNode("a\nb"), chip)
        val result = richTextProjection(content, TextFieldValue("a\nb\uFFFC"), MethodeMarkStyles(), true)
        assertEquals("a b\uFFFC", result.text.text)
        assertEquals(3, result.chips.single().offset)
        assertEquals("a\nbX", richSingleLineInput("a\nb", "a\nbX"))
        assertEquals("a\nb X", richSingleLineInput("a\nb", "a\nb\nX"))
    }

    @Test fun applyingAndRemovingFormattingAcrossMixedRunsIsIdempotentAndAtomic() {
        val state = state(listOf(TextNode("a", listOf(Bold)), chip, TextNode("bc")))
        try {
            state.setSelection(TextRange(4, 0))
            state.applyMark(Bold)
            assertTrue(state.content.filterIsInstance<TextNode>().all { Bold in it.marks })
            assertEquals(TextRange(4, 0), state.selection)
            val revision = state.shared.snapshot.revision
            state.applyMark(Bold)
            assertEquals(revision, state.shared.snapshot.revision)
            state.removeMark(Bold)
            assertTrue(state.content.filterIsInstance<TextNode>().all { Bold !in it.marks })
            state.undo()
            assertTrue(state.content.filterIsInstance<TextNode>().all { Bold in it.marks })
            state.undo()
            assertEquals(listOf(TextNode("a", listOf(Bold)), chip, TextNode("bc")), state.content)
        } finally { state.shared.dispose() }
    }
}
