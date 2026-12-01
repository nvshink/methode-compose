package dev.methode.editor.compose

import dev.methode.editor.core.DocumentId
import dev.methode.editor.core.BuiltInTypes
import dev.methode.editor.core.ChipDefinition
import dev.methode.editor.core.ChipNode
import dev.methode.editor.core.CodeBlockNode
import dev.methode.editor.core.EditorCommand
import dev.methode.editor.core.DispatchResult
import dev.methode.editor.core.DocumentPoint
import dev.methode.editor.core.DividerNode
import dev.methode.editor.core.TableCell
import dev.methode.editor.core.TableNode
import dev.methode.editor.core.TableRow
import dev.methode.editor.core.EditorSelection
import dev.methode.editor.core.EditorSession
import dev.methode.editor.core.BulletListNode
import dev.methode.editor.core.BlockNode
import dev.methode.editor.core.ListItemNode
import dev.methode.editor.core.OrderedListNode
import dev.methode.editor.core.ParagraphNode
import dev.methode.editor.core.QuoteNode
import dev.methode.editor.core.RichTextDocument
import dev.methode.editor.core.RichTextNode
import dev.methode.editor.core.EditorTextRange
import dev.methode.editor.core.TextNode
import dev.methode.editor.core.TextPosition
import dev.methode.editor.core.TodoNode
import dev.methode.editor.core.ToggleNode
import dev.methode.editor.core.TypeId
import dev.methode.editor.core.textHosts
import dev.methode.editor.core.NodeId
import dev.methode.editor.core.HeadingNode
import dev.methode.editor.core.Link
import androidx.compose.ui.text.TextRange
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class MethodeEditorStateTest {
    @Test
    fun pastingSingleParagraphWithChipCreatesFreshIdsForEachInsertion() {
        for (documentSelection in listOf(false, true)) {
            val source = NodeId("inline-copy")
            val target = NodeId("inline-paste")
            val chip = ChipNode(NodeId("inline-chip"), "@Mila", mapOf("user" to "42"))
            val document = RichTextDocument(DocumentId("inline-test"), listOf(
                ParagraphNode(source, listOf(TextNode("Hi "), chip)),
                ParagraphNode(target, listOf(TextNode("target"))),
            ))
            val state = MethodeEditorState(EditorSession.create(document, selection = EditorSelection.Text(
                TextPosition(source, 0), TextPosition(source, 4))))
            val copied = assertNotNull(state.copySelection())
            val clipboard = MethodeEditorClipboardContent(internalJson = assertNotNull(copied.internalJson), plainText = copied.plainText)
            repeat(2) {
                val position = state.document.textHosts().single { host -> host.id == target }.length
                val selection = if (documentSelection) EditorSelection.Range(DocumentPoint.Text(target, position), DocumentPoint.Text(target, position))
                    else EditorSelection.Text(TextPosition(target, position), TextPosition(target, position))
                state.setSelection(selection)
                assertIs<DispatchResult.Applied>(state.paste(if (it == 0) copied else clipboard))
            }
            val chips = state.document.textHosts().flatMap { it.content.filterIsInstance<ChipNode>() }
            assertEquals(3, chips.size)
            assertEquals(3, chips.map { it.id }.toSet().size)
            assertTrue(chips.all { it.payload == chip.payload })
            state.dispose()
        }
    }

    @Test
    fun richPasteCaretUsesLogicalChipLengthInsideFinalQuote() {
        val first = NodeId("quote-copy-first")
        val quote = NodeId("quote-copy-wrapper")
        val quoteText = NodeId("quote-copy-inner")
        val target = NodeId("quote-paste-target")
        val chip = ChipNode(NodeId("quote-chip"), "@Mila", mapOf("user" to "42"))
        val document = RichTextDocument(DocumentId("quote-clipboard"), listOf(
            ParagraphNode(first, listOf(TextNode("First"))),
            QuoteNode(quote, listOf(ParagraphNode(quoteText, listOf(TextNode("Hi "), chip)))),
            ParagraphNode(target, listOf(TextNode("target"))),
        ))
        val state = MethodeEditorState(EditorSession.create(document, selection = EditorSelection.Range(
            DocumentPoint.Text(first, 0), DocumentPoint.Text(quoteText, 4))))
        val copied = assertNotNull(state.copySelection())
        state.setSelection(EditorSelection.Range(DocumentPoint.Text(target, 6), DocumentPoint.Text(target, 6)))
        assertIs<DispatchResult.Applied>(state.paste(MethodeEditorClipboardContent(
            internalJson = assertNotNull(copied.internalJson), plainText = copied.plainText)))
        val caret = assertIs<EditorSelection.Range>(state.selection).head as DocumentPoint.Text
        val host = state.document.textHosts().single { it.id == caret.blockId }
        assertEquals(4, caret.offset)
        assertEquals(4, host.length)
        assertEquals(chip.payload, assertIs<ChipNode>(host.content.last()).payload)
        assertEquals(2, state.document.blocks.filterIsInstance<QuoteNode>().size)
        state.dispose()
    }

    @Test
    fun richPasteEndsAfterChipInFinalParagraph() {
        val first = NodeId("copy-first")
        val last = NodeId("copy-last")
        val target = NodeId("paste-after-chip")
        val chip = ChipNode(NodeId("last-chip"), "@Mila", mapOf("user" to "42"))
        val document = RichTextDocument(DocumentId("clipboard-chip-end"), listOf(
            ParagraphNode(first, listOf(TextNode("First"))),
            ParagraphNode(last, listOf(TextNode("Hi "), chip)),
            ParagraphNode(target, listOf(TextNode("target"))),
        ))
        val state = MethodeEditorState(EditorSession.create(document, selection = EditorSelection.Range(
            DocumentPoint.Text(first, 0), DocumentPoint.Text(last, 4))))
        val copied = assertNotNull(state.copySelection())
        state.setSelection(EditorSelection.Range(DocumentPoint.Text(target, 6), DocumentPoint.Text(target, 6)))
        assertIs<DispatchResult.Applied>(state.paste(MethodeEditorClipboardContent(
            internalJson = assertNotNull(copied.internalJson), plainText = copied.plainText)))
        val caret = assertIs<EditorSelection.Range>(state.selection).head as DocumentPoint.Text
        val host = state.document.textHosts().single { it.id == caret.blockId }
        assertEquals(4, caret.offset)
        assertEquals(4, host.length)
        assertEquals(chip.payload, assertIs<ChipNode>(host.content.last()).payload)
        state.dispose()
    }

    @Test
    fun serializedClipboardRestoresParagraphChipAndQuote() {
        val first = NodeId("copy-paragraph")
        val quote = NodeId("copy-quote")
        val quoteText = NodeId("copy-quote-text")
        val target = NodeId("paste-target")
        val chip = ChipNode(NodeId("copy-chip"), "@Mila", mapOf("user" to "42"))
        val document = RichTextDocument(DocumentId("clipboard-quote"), listOf(
            ParagraphNode(first, listOf(TextNode("Hello "), chip)),
            QuoteNode(quote, listOf(ParagraphNode(quoteText, listOf(TextNode("Quoted text"))))),
            ParagraphNode(target, listOf(TextNode("target"))),
        ))
        val state = MethodeEditorState(EditorSession.create(document, selection = EditorSelection.Range(
            DocumentPoint.Text(first, 0), DocumentPoint.Text(quoteText, 11))))
        val copied = assertNotNull(state.copySelection())
        assertNotNull(copied.internalJson)
        state.setSelection(EditorSelection.Range(DocumentPoint.Text(target, 6), DocumentPoint.Text(target, 6)))
        val result = state.paste(MethodeEditorClipboardContent(internalJson = copied.internalJson, plainText = copied.plainText))
        assertIs<DispatchResult.Applied>(result)
        val paragraphs = state.document.blocks.filterIsInstance<ParagraphNode>()
        assertTrue(paragraphs.any { it.id == target && it.content.filterIsInstance<ChipNode>().any { node -> node.payload == chip.payload } })
        assertEquals(2, state.document.blocks.filterIsInstance<QuoteNode>().size)
        state.dispose()
    }

    @Test
    fun clipboardCutCommitsOnlyForThePreparedSelection() {
        val id = NodeId("p1")
        val state = MethodeEditorState(EditorSession.create(document(id), selection = caret(id, 0)))
        val selected = EditorSelection.Text(TextPosition(id, 0), TextPosition(id, 3))
        state.setSelection(selected)
        state.prepareClipboardCut()
        assertEquals("one", text(state.document))
        state.setSelection(caret(id, 1))
        state.commitClipboardCut()
        assertEquals("one", text(state.document))
        state.setSelection(selected)
        state.prepareClipboardCut()
        state.commitClipboardCut()
        assertEquals("", text(state.document))
        state.dispose()
    }

    @Test
    fun copiedChipUsesItsLabelInPlainText() {
        val id = NodeId("chip-copy")
        val document = RichTextDocument(DocumentId("chip-doc"), listOf(ParagraphNode(id,
            listOf(TextNode("hi "), ChipNode(NodeId("chip"), "@Mila")))))
        val state = MethodeEditorState(EditorSession.create(document, selection =
            EditorSelection.Text(TextPosition(id, 0), TextPosition(id, 4))))
        assertEquals("hi @Mila", assertNotNull(state.copySelection()).plainText)
        state.dispose()
    }

    @Test
    fun secondaryClickPreservesForwardAndBackwardDocumentRanges() {
        val first = NodeId("menu-first")
        val second = NodeId("menu-second")
        val from = DocumentPoint.Text(first, 1)
        val to = DocumentPoint.Text(second, 2)
        for (range in listOf(EditorSelection.Range(from, to), EditorSelection.Range(to, from))) {
            val state = MethodeEditorState(EditorSession.create(document(first, second), selection = range))
            state.prepareContextMenuSelection(TextPosition(first, 2))
            assertEquals(range, state.selection)
            assertEquals("wo\ntw", state.copySelection()?.plainText)
            state.dispose()
        }
    }

    @Test
    fun secondaryClickOutsideSelectionMovesOnlyTheCaret() {
        val first = NodeId("menu-first")
        val second = NodeId("menu-second")
        val initial = document(first, second)
        val state = MethodeEditorState(EditorSession.create(initial,
            selection = EditorSelection.Range(DocumentPoint.Text(first, 1), DocumentPoint.Text(first, 2))))
        state.prepareContextMenuSelection(TextPosition(second, 1))
        assertEquals(EditorSelection.Range(DocumentPoint.Text(second, 1), DocumentPoint.Text(second, 1)), state.selection)
        assertEquals(initial, state.document)
        state.dispose()
    }

    @Test
    fun placeholderIsShownOnlyForAnEmptyBlockCaret() {
        val headingId = NodeId("placeholder-heading")
        val otherId = NodeId("placeholder-other")
        val heading = HeadingNode(headingId, level = 1)

        assertEquals(
            "Heading 1",
            placeholderText(headingId, "", caret(headingId, 0), "Heading 1"),
        )
        assertNull(
            placeholderText(
                headingId,
                "",
                EditorSelection.Text(TextPosition(headingId, 0), TextPosition(headingId, 1)),
                "Heading 1",
            ),
        )
        assertNull(placeholderText(headingId, "text", caret(headingId, 0), "Heading 1"))
        assertNull(placeholderText(headingId, "", caret(otherId, 0), "Heading 1"))
    }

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
    fun documentArrowKeysCrossHostBoundaries() {
        val first = NodeId("software-first")
        val second = NodeId("software-second")
        val state = MethodeEditorState(EditorSession.create(document(first, second), selection = caret(first, 3)))

        state.handleDocumentInputKey(NativeDocumentInputKey.ArrowRight)
        assertEquals(EditorSelection.Range(DocumentPoint.Text(second, 0), DocumentPoint.Text(second, 0)), state.selection)
        assertEquals(second, state.focusRequest?.id)

        state.focusBlock(second, 0)
        state.handleDocumentInputKey(NativeDocumentInputKey.ArrowLeft)
        assertEquals(EditorSelection.Range(DocumentPoint.Text(first, 3), DocumentPoint.Text(first, 3)), state.selection)
        assertEquals(first, state.focusRequest?.id)
        state.dispose()
    }

    @Test
    fun staleNativeCallbacksAfterEnterCannotRestoreThePreviousActiveHost() {
        val first = NodeId("stale-enter-first")
        val second = NodeId("stale-enter-second")
        val state = MethodeEditorState(EditorSession.create(
            document(first, second),
            selection = EditorSelection.Range(DocumentPoint.Text(first, 3), DocumentPoint.Text(first, 3)),
        ))

        state.handleDocumentInputKey(NativeDocumentInputKey.Enter)
        val newCaret = assertIs<EditorSelection.Range>(state.selection).head as DocumentPoint.Text
        val activeId = state.documentInputController.activeBlockId
        assertEquals(newCaret.blockId, activeId)
        assertTrue(activeId != first)

        state.onDocumentSelectionChange(first, TextRange(0))
        state.onDocumentTextChange(first, "oneNEXT", TextRange(7), composition = null)

        assertEquals(activeId, state.documentInputController.activeBlockId)
        assertEquals(newCaret.blockId, (state.selection as EditorSelection.Range).head.let { (it as DocumentPoint.Text).blockId })
        assertEquals(listOf("two", "", "two"), state.document.blocks.map(::textOf))
        state.dispose()
    }

    @Test
    fun nativeSelectionEchoDoesNotCollapseCanonicalCrossHostRange() {
        val first = NodeId("selection-echo-first")
        val second = NodeId("selection-echo-second")
        val selection = EditorSelection.Range(DocumentPoint.Text(first, 1), DocumentPoint.Text(second, 1))
        val state = MethodeEditorState(EditorSession.create(document(first, second), selection = selection))

        state.onDocumentSelectionChange(second, TextRange(0))

        assertEquals(selection, state.selection)
        state.dispose()
    }

    @Test
    fun typingOverCrossBlockSelectionReplacesTheRangeAndKeepsBlockKinds() {
        val paragraphId = NodeId("cross-start")
        val headingId = NodeId("cross-middle")
        val endId = NodeId("cross-end")
        val initial = RichTextDocument(
            DocumentId("cross-edit-document"),
            listOf(
                ParagraphNode(paragraphId, listOf(TextNode("alpha"))),
                HeadingNode(headingId, 2, listOf(TextNode("middle"))),
                ParagraphNode(endId, listOf(TextNode("omega"))),
            ),
        )

        listOf(false, true).forEach { backward ->
            val start = TextPosition(paragraphId, 1)
            val end = TextPosition(endId, 2)
            val selection = if (backward) EditorSelection.Text(end, start) else EditorSelection.Text(start, end)
            val state = MethodeEditorState(EditorSession.create(initial, selection = selection))
            val inputId = if (backward) paragraphId else endId
            val nextText = if (backward) "aX" else "Xega"
            val nextCaret = if (backward) TextRange(2) else TextRange(1)
            state.onFocusChanged(inputId, focused = true)

            assertTrue(state.onTextFieldChange(inputId, nextText, nextCaret, composing = false))

            assertEquals("aX", textOf(state.document.blocks[0]))
            assertEquals(HeadingNode(headingId, 2), state.document.blocks[1])
            assertEquals("ega", textOf(state.document.blocks[2]))
            assertEquals(caret(paragraphId, 2), state.selection)
            assertEquals(paragraphId, state.focusRequest?.id)
            state.dispose()
        }
    }

    @Test
    fun clipboardPasteReplacesACrossBlockSelection() {
        val firstId = NodeId("paste-first")
        val middleId = NodeId("paste-middle")
        val lastId = NodeId("paste-last")
        val state = MethodeEditorState(
            EditorSession.create(
                RichTextDocument(
                    DocumentId("cross-paste-document"),
                    listOf(
                        ParagraphNode(firstId, listOf(TextNode("alpha"))),
                        HeadingNode(middleId, 2, listOf(TextNode("middle"))),
                        ParagraphNode(lastId, listOf(TextNode("omega"))),
                    ),
                ),
                selection = EditorSelection.Text(TextPosition(firstId, 1), TextPosition(lastId, 2)),
            ),
        )

        assertIs<DispatchResult.Applied>(state.paste(MethodeEditorClipboardContent(plainText = "X")))

        assertEquals("aX", textOf(state.document.blocks[0]))
        assertEquals("", textOf(state.document.blocks[1]))
        assertEquals("ega", textOf(state.document.blocks[2]))
        assertEquals(caret(firstId, 2), state.selection)
        state.dispose()
    }

    @Test
    fun focusBlockSelectsTheTargetAndPublishesAFocusRequest() {
        val paragraphId = NodeId("focus-paragraph")
        val headingId = NodeId("focus-heading")
        val state = MethodeEditorState(
            EditorSession.create(
                RichTextDocument(
                    DocumentId("focus-document"),
                    listOf(
                        ParagraphNode(paragraphId, listOf(TextNode("before"))),
                        HeadingNode(headingId, 2, listOf(TextNode("Target"))),
                    ),
                ),
                selection = caret(paragraphId, 0),
            ),
        )

        assertIs<DispatchResult.Applied>(state.focusBlock(headingId))
        assertEquals(EditorSelection.Range(DocumentPoint.Text(headingId, 0), DocumentPoint.Text(headingId, 0)), state.selection)
        assertEquals(headingId, state.focusRequest?.id)
        state.dispose()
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

    @Test
    fun backwardDocumentRangeClipboardPasteSplicesBothParagraphEdgesAndUndoesOnce() {
        val first = NodeId("splice-first")
        val second = NodeId("splice-second")
        val firstSelected = ", edit, select, format and export this document."
        val secondSelected = "First block"
        val original = RichTextDocument(DocumentId("splice-doc"), listOf(
            ParagraphNode(first, listOf(
                TextNode("Open"),
                TextNode(firstSelected, listOf(dev.methode.editor.core.Bold)),
            )),
            ParagraphNode(second, listOf(
                TextNode(secondSelected, listOf(dev.methode.editor.core.Italic)),
                TextNode(" for the list scenario."),
            )),
        ))
        val state = MethodeEditorState(EditorSession.create(original, selection = EditorSelection.Range(
            DocumentPoint.Text(second, secondSelected.length),
            DocumentPoint.Text(first, 4),
        )))

        val copied = assertNotNull(state.copySelection())
        assertEquals("$firstSelected\n$secondSelected", copied.plainText)
        assertEquals(DispatchResult.Applied::class, state.deleteSelection()::class)
        assertEquals("Open for the list scenario.", text(state.document))

        val beforePasteRevision = state.snapshot.revision
        assertEquals(DispatchResult.Applied::class, state.paste(copied)::class)
        assertEquals(beforePasteRevision + 1, state.snapshot.revision)
        assertEquals(2, state.document.blocks.size)
        val restoredFirst = assertIs<ParagraphNode>(state.document.blocks[0])
        val restoredSecond = assertIs<ParagraphNode>(state.document.blocks[1])
        assertEquals("Open$firstSelected", textOf(restoredFirst))
        assertEquals("$secondSelected for the list scenario.", textOf(restoredSecond))
        assertEquals(listOf(dev.methode.editor.core.Bold), (restoredFirst.content[1] as TextNode).marks)
        assertEquals(listOf(dev.methode.editor.core.Italic), (restoredSecond.content[0] as TextNode).marks)
        val caret = assertIs<EditorSelection.Range>(state.selection)
        assertEquals(caret.anchor, caret.head)
        assertEquals(DocumentPoint.Text(restoredSecond.id, secondSelected.length), caret.head)

        assertEquals(DispatchResult.Applied::class, state.undo()::class)
        assertEquals(1, state.document.blocks.size)
        assertEquals("Open for the list scenario.", text(state.document))
        state.dispose()
    }

    @Test
    fun richPasteKeepsToggleChildrenBetweenTheRetainedParagraphEdges() {
        val target = NodeId("toggle-paste-target")
        val child = NodeId("toggle-paste-child")
        val state = MethodeEditorState(EditorSession.create(
            RichTextDocument(DocumentId("toggle-paste-doc"), listOf(ParagraphNode(target, listOf(TextNode("ab"))))),
            selection = EditorSelection.Range(DocumentPoint.Text(target, 1), DocumentPoint.Text(target, 1)),
        ))
        val toggle = ToggleNode(NodeId("toggle-paste-source"), listOf(TextNode("Header")),
            listOf(ParagraphNode(child, listOf(TextNode("Child")))))

        assertIs<DispatchResult.Applied>(state.paste(MethodeEditorClipboardContent(
            fragment = MethodeEditorFragment(listOf(toggle)), plainText = "Header\nChild",
        )))

        assertEquals(3, state.document.blocks.size)
        assertEquals("a", textOf(state.document.blocks.first()))
        val pasted = assertIs<ToggleNode>(state.document.blocks[1])
        assertEquals("Header", pasted.content.joinToString("") { textOf(it) })
        val pastedChild = assertIs<ParagraphNode>(pasted.children.single())
        assertEquals("Child", textOf(pastedChild))
        assertNotEquals(child, pastedChild.id)
        assertEquals("b", textOf(state.document.blocks.last()))
        assertEquals(1L, state.snapshot.revision)
        assertIs<DispatchResult.Applied>(state.undo())
        assertEquals("ab", textOf(state.document.blocks.single()))
        state.dispose()
    }

    @Test
    fun richPasteAtAtomicAfterBoundaryInsertsAfterTheAtom() {
        val atom = NodeId("paste-after-divider")
        val boundary = DocumentPoint.NodeBoundary(atom, DocumentPoint.Edge.AFTER)
        val state = MethodeEditorState(EditorSession.create(
            RichTextDocument(DocumentId("paste-after-doc"), listOf(DividerNode(atom))),
            selection = EditorSelection.Range(boundary, boundary),
        ))

        assertIs<DispatchResult.Applied>(state.paste(MethodeEditorClipboardContent(
            fragment = MethodeEditorFragment(listOf(ParagraphNode(NodeId("paste-after-source"), listOf(TextNode("after"))))),
            plainText = "after",
        )))

        assertIs<DividerNode>(state.document.blocks.first())
        assertEquals("after", textOf(state.document.blocks.last()))
        assertEquals(1L, state.snapshot.revision)
        state.dispose()
    }

    @Test
    fun backwardCrossWrapperClipboardKeepsListAndQuoteStructure() {
        val paragraphId = NodeId("clip-list-paragraph")
        val outsideId = NodeId("clip-outside-paragraph")
        val document = RichTextDocument(DocumentId("clip-wrapper-doc"), listOf(
            QuoteNode(NodeId("clip-quote"), listOf(
                BulletListNode(NodeId("clip-list"), listOf(
                    ListItemNode(NodeId("clip-item"), listOf(
                        ParagraphNode(paragraphId, listOf(TextNode("alpha", listOf(dev.methode.editor.core.Bold)))),
                    )),
                )),
            )),
            ParagraphNode(outsideId, listOf(TextNode("after"))),
        ))
        val state = MethodeEditorState(EditorSession.create(document, selection = EditorSelection.Range(
            DocumentPoint.Text(outsideId, 2),
            DocumentPoint.Text(paragraphId, 2),
        )))

        val fragment = assertNotNull(state.copySelection()).fragment
        val quote = assertIs<QuoteNode>(assertNotNull(fragment).blocks.first())
        val list = assertIs<BulletListNode>(quote.children.first())
        val item = list.items.single()
        assertEquals("pha", textOf(item.content.single()))
        val selectedText = ((item.content.single() as ParagraphNode).content.single() as TextNode)
        assertEquals(listOf(dev.methode.editor.core.Bold), selectedText.marks)
        assertEquals("af", textOf(assertNotNull(fragment.blocks.getOrNull(1))))
        state.dispose()
    }

    @Test
    fun clipboardSlicesNestedTableCellsAndPreservesTheGrid() {
        val first = NodeId("clip-cell-first")
        val second = NodeId("clip-cell-second")
        val table = TableNode(NodeId("clip-inner-table"), listOf(TableRow(listOf(
            TableCell(listOf(ParagraphNode(first, listOf(TextNode("abc"))))),
            TableCell(listOf(ParagraphNode(second, listOf(TextNode("def"))))),
        ))))
        val state = MethodeEditorState(EditorSession.create(
            RichTextDocument(DocumentId("clip-table-doc"), listOf(table)),
            selection = EditorSelection.Range(DocumentPoint.Text(second, 2), DocumentPoint.Text(first, 1)),
        ))

        val copied = assertNotNull(state.copySelection())
        val fragmentTable = assertIs<TableNode>(assertNotNull(copied.fragment).blocks.single())
        assertEquals("bc", textOf(fragmentTable.rows.single().cells[0].blocks.single()))
        assertEquals("de", textOf(fragmentTable.rows.single().cells[1].blocks.single()))
        assertEquals("bc\tde", copied.plainText)
        state.dispose()
    }

    @Test
    fun basicSurfaceRejectsIndependentBlocksAndCrossHostDeletion() {
        val first = NodeId("p1")
        val second = NodeId("p2")
        val session = EditorSession.create(document(first, second), selection = caret(first, 0))
        val state = MethodeEditorState(session, singleHost = true)

        val blockResult = state.dispatch(EditorCommand.SetBlockType(first, BuiltInTypes.codeBlock))
        assertEquals(DispatchResult.Rejected::class, blockResult::class)
        assertEquals(dev.methode.editor.core.DiagnosticCode.POLICY_REJECTED, (blockResult as DispatchResult.Rejected).reason.reason.code)

        val deleteResult = state.dispatch(EditorCommand.DeleteText(TextPosition(first, 1), TextPosition(second, 1)))
        assertEquals(DispatchResult.Rejected::class, deleteResult::class)
        state.dispose()
    }

    @Test
    fun committedMarkdownRulesAndChipInsertionUpdateTheCanonicalSnapshot() {
        val id = NodeId("p")
        val state = MethodeEditorState(
            EditorSession.create(
                RichTextDocument(DocumentId("doc"), listOf(ParagraphNode(id))),
                selection = caret(id, 0),
            ),
        )
        val field = assertNotNull(state.textBlockState(id))
        field.textFieldState.edit {
            replace(0, length, "**bold**")
            selection = TextRange(8)
        }
        state.onTextFieldChange(id, "**bold**", TextRange(8), composing = false)
        val formatted = (state.document.blocks.single() as ParagraphNode).content
        assertEquals(listOf(TextNode("bold", listOf(dev.methode.editor.core.Bold))), formatted)

        assertEquals(caret(id, 4), state.selection)
        state.insertChip(ChipDefinition(TypeId("app:user"), "42", "Ada"))
        val withChip = (state.document.blocks.single() as ParagraphNode).content
        assertTrue(withChip.any { it is ChipNode })
        state.dispose()
    }

    @Test
    fun documentInputMarkdownAndCompositionUseTheSharedRangeController() {
        val id = NodeId("doc-input")
        val state = MethodeEditorState(EditorSession.create(
            RichTextDocument(DocumentId("doc-input-document"), listOf(ParagraphNode(id))),
            selection = EditorSelection.Range(DocumentPoint.Text(id, 0), DocumentPoint.Text(id, 0)),
        ))
        state.onDocumentTextChange(id, "**bold**", TextRange(8), null)
        assertEquals(listOf(TextNode("bold", listOf(dev.methode.editor.core.Bold))),
            (state.document.blocks.single() as ParagraphNode).content)
        assertEquals(0, state.retainedTextBufferCount)

        state.focusBlock(id, 4)
        state.onDocumentTextChange(id, "bold!", TextRange(5), TextRange(4, 5))
        val projection = assertNotNull(state.blockState(id)?.composition)
        assertEquals(id, projection.blockId)
        assertEquals("bold!", projection.text)
        assertEquals(MethodeEditorTextRange(4, 5), projection.range)
        assertEquals("bold", text(state.document))
        state.dispose()
    }

    @Test
    fun enterConvertsCodeFenceWithLanguageAndUndoRestoresIt() {
        val id = NodeId("fence")
        val state = MethodeEditorState(EditorSession.create(
            RichTextDocument(DocumentId("fence-document"), listOf(ParagraphNode(id, listOf(TextNode("```kotlin"))))),
            selection = caret(id, 9),
        ))
        state.handleEnter(id, TextRange(9))
        val code = state.document.blocks.single() as dev.methode.editor.core.CodeBlockNode
        assertEquals("kotlin", code.language)
        state.undo()
        assertEquals("```kotlin", text(state.document))
        state.dispose()
    }

    @Test
    fun crossBlockCompositionPreviewProjectsTransientUnderlineAndCaret() {
        val first = NodeId("composition-first")
        val second = NodeId("composition-second")
        val state = MethodeEditorState(EditorSession.create(
            RichTextDocument(DocumentId("composition-preview-doc"), listOf(
                ParagraphNode(first, listOf(TextNode("abc"))),
                ParagraphNode(second, listOf(TextNode("def"))),
            )),
            selection = EditorSelection.Range(DocumentPoint.Text(first, 1), DocumentPoint.Text(second, 2)),
        ))

        state.onDocumentTextChange(second, "dXf", TextRange(2), TextRange(1, 2))

        val projection = state.compositionProjection()
        assertNotNull(projection)
        assertEquals(first, projection.blockId)
        assertEquals(MethodeEditorTextRange(1, 2), projection.range)
        assertEquals(2, projection.caretOffset)
        assertEquals("abc", textOf(state.document.blocks.first()))
        assertEquals("aXf", textOf((state.documentInputController.compositionPreviewDocument
            ?: error("missing preview")).blocks.first()))
        state.dispose()
    }

    @Test
    fun documentSoftImeEnterReplacesRangeAndSplitsInOneUndoStep() {
        val id = NodeId("soft-enter")
        val start = DocumentPoint.Text(id, 1)
        val end = DocumentPoint.Text(id, 3)
        val state = MethodeEditorState(EditorSession.create(
            RichTextDocument(DocumentId("soft-enter-doc"), listOf(ParagraphNode(id, listOf(TextNode("abcd"))))),
            selection = EditorSelection.Range(start, end),
        ))

        state.onDocumentTextChange(id, "ad\n", TextRange(2), null)

        assertEquals(1L, state.snapshot.revision)
        assertEquals(listOf("ad", ""), state.document.blocks.map(::textOf))
        assertEquals(0, state.retainedTextBufferCount)
        assertIs<DispatchResult.Applied>(state.undo())
        assertEquals(listOf("abcd"), state.document.blocks.map(::textOf))
        state.dispose()
    }

    @Test
    fun documentArrowAndDeletionKeepEmojiAndAtomicBoundariesAddressable() {
        val first = NodeId("keys-first")
        val divider = NodeId("keys-divider")
        val last = NodeId("keys-last")
        val initial = RichTextDocument(DocumentId("keys-doc"), listOf(
            ParagraphNode(first, listOf(TextNode("A😀B"))),
            DividerNode(divider),
            ParagraphNode(last, listOf(TextNode("tail"))),
        ))
        val state = MethodeEditorState(EditorSession.create(initial, selection = EditorSelection.Range(
            DocumentPoint.Text(first, 3), DocumentPoint.Text(first, 3),
        )))

        state.handleDocumentInputKey(NativeDocumentInputKey.ArrowLeft)
        assertEquals(EditorSelection.Range(DocumentPoint.Text(first, 1), DocumentPoint.Text(first, 1)), state.selection)
        state.handleDocumentInputKey(NativeDocumentInputKey.Backspace)
        assertEquals("😀B", textOf(state.document.blocks.first()))

        state.setDocumentSelection(DocumentPoint.NodeBoundary(divider, DocumentPoint.Edge.BEFORE),
            DocumentPoint.NodeBoundary(divider, DocumentPoint.Edge.BEFORE))
        state.handleDocumentInputKey(NativeDocumentInputKey.ArrowRight, NativeDocumentInputModifiers(shift = true))
        assertEquals(EditorSelection.Range(
            DocumentPoint.NodeBoundary(divider, DocumentPoint.Edge.BEFORE),
            DocumentPoint.NodeBoundary(divider, DocumentPoint.Edge.AFTER),
        ), state.selection)
        state.dispose()
    }

    @Test
    fun documentEnterAtAtomicBoundaryCreatesParagraphInOneUndoStep() {
        val divider = NodeId("enter-divider")
        val document = RichTextDocument(DocumentId("enter-atomic-doc"), listOf(DividerNode(divider)))
        val state = MethodeEditorState(EditorSession.create(document, selection = EditorSelection.Range(
            DocumentPoint.NodeBoundary(divider, DocumentPoint.Edge.AFTER),
            DocumentPoint.NodeBoundary(divider, DocumentPoint.Edge.AFTER),
        )))

        state.handleDocumentInputKey(NativeDocumentInputKey.Enter)

        assertTrue(state.document.blocks.any { it is ParagraphNode })
        assertIs<DispatchResult.Applied>(state.undo())
        assertEquals(listOf(divider), state.document.blocks.map { it.id })
        state.dispose()
    }

    @Test
    fun crossTableRangeProjectsTheTableAsOneSelectedAtomicBlock() {
        val before = NodeId("range-before")
        val tableId = NodeId("range-table")
        val cellA = NodeId("range-cell-a")
        val cellB = NodeId("range-cell-b")
        val after = NodeId("range-after")
        val session = EditorSession.create(
            RichTextDocument(DocumentId("range-table-doc"), listOf(
                ParagraphNode(before, listOf(TextNode("before"))),
                TableNode(tableId, listOf(TableRow(listOf(
                    TableCell(listOf(ParagraphNode(cellA, listOf(TextNode("a"))))),
                    TableCell(listOf(ParagraphNode(cellB, listOf(TextNode("b"))))),
                )))),
                ParagraphNode(after, listOf(TextNode("after"))),
            )),
            selection = EditorSelection.Range(DocumentPoint.Text(before, 2), DocumentPoint.Text(after, 3)),
        )
        val state = MethodeEditorState(session)
        assertEquals(MethodeEditorTextRange(2, 6), state.blockState(before)?.selection?.rangeFor(before))
        assertTrue(state.blockState(tableId)?.selection?.isSelected == true)
        assertEquals(MethodeEditorTextRange(0, 3), state.blockState(after)?.selection?.rangeFor(after))

        val copied = assertNotNull(state.copySelection())
        assertTrue(copied.plainText.contains("a\tb"))
        assertTrue(copied.fragment?.blocks?.any { it is TableNode } == true)
        assertIs<DispatchResult.Applied>(state.paste(copied))
        assertTrue(state.document.blocks.any { it is TableNode })
        state.dispose()
    }

    @Test
    fun fullSurfaceKeepsCodeBlockAsATextHost() {
        val code = NodeId("code")
        val state = MethodeEditorState(
            EditorSession.create(
                RichTextDocument(DocumentId("doc"), listOf(CodeBlockNode(code, listOf(TextNode("x"))))),
                selection = caret(code, 1),
            ),
        )
        assertEquals("x", assertNotNull(state.textBlockState(code)).text)
        state.dispose()
    }

    @Test
    fun sequentialSurfaceRejectsCreatingANestedBlock() {
        val nestedId = NodeId("nested-text")
        val state = MethodeEditorState(
            EditorSession.create(
                RichTextDocument(
                    DocumentId("sequential-doc"),
                    listOf(BulletListNode(
                        NodeId("list"),
                        listOf(ListItemNode(NodeId("item"), listOf(
                            ParagraphNode(nestedId, listOf(TextNode("one"))),
                        ))),
                    )),
                ),
                selection = caret(nestedId, 1),
            ),
            singleHost = false,
            sequentialBlocksOnly = true,
        )
        val before = state.snapshot

        val result = state.dispatch(EditorCommand.SplitBlock(nestedId, 1, NodeId("nested-split")))

        assertIs<DispatchResult.Rejected>(result)
        assertEquals(before, state.snapshot)
        state.dispose()
    }

    @Test
    fun realtimeHeadingRulesSupportNotionLevelsAndKeepTheCommittedCaret() {
        (1..6).forEach { level ->
            val headingId = NodeId("heading-$level")
            val headingState = MethodeEditorState(
                EditorSession.create(
                    RichTextDocument(DocumentId("heading-doc-$level"), listOf(ParagraphNode(headingId))),
                    selection = caret(headingId, 0),
                ),
            )
            val markdown = "#".repeat(level) + " Title"
            val headingField = assertNotNull(headingState.textBlockState(headingId))
            headingField.textFieldState.edit { replace(0, 0, markdown) }
            headingState.onTextFieldChange(headingId, markdown, TextRange(markdown.length), composing = false)
            val heading = assertNotNull(headingState.document.blocks.single() as? HeadingNode)
            assertEquals(level, heading.level)
            assertEquals(listOf(TextNode("Title")), heading.content)
            assertEquals(caret(headingId, 5), headingState.selection)
            headingState.dispose()
        }
    }

    @Test
    fun markdownPrefixCanChangeAnExistingHeadingLevel() {
        val headingId = NodeId("heading")
        val headingState = MethodeEditorState(
            EditorSession.create(
                RichTextDocument(DocumentId("heading-doc"), listOf(HeadingNode(headingId, 2))),
                selection = caret(headingId, 0),
            ),
        )
        val markdown = "### Title"
        val headingField = assertNotNull(headingState.textBlockState(headingId))
        headingField.textFieldState.edit { replace(0, 0, markdown) }
        headingState.onTextFieldChange(headingId, markdown, TextRange(markdown.length), composing = false)

        val heading = assertNotNull(headingState.document.blocks.single() as? HeadingNode)
        assertEquals(3, heading.level)
        assertEquals(listOf(TextNode("Title")), heading.content)
        assertEquals(caret(headingId, 5), headingState.selection)
        headingState.dispose()
    }

    @Test
    fun invalidMarkdownHeadingPrefixesRemainParagraphText() {
        listOf("#Title", "####### Title").forEachIndexed { index, text ->
            val paragraphId = NodeId("paragraph-$index")
            val state = MethodeEditorState(
                EditorSession.create(
                    RichTextDocument(DocumentId("paragraph-doc-$index"), listOf(ParagraphNode(paragraphId))),
                    selection = caret(paragraphId, 0),
                ),
            )
            val field = assertNotNull(state.textBlockState(paragraphId))
            field.textFieldState.edit { replace(0, 0, text) }
            state.onTextFieldChange(paragraphId, text, TextRange(text.length), composing = false)

            val paragraph = assertNotNull(state.document.blocks.single() as? ParagraphNode)
            assertEquals(listOf(TextNode(text)), paragraph.content)
            state.dispose()
        }
    }

    @Test
    fun textFieldStateExposesCanonicalContent() {
        val blockId = NodeId("content-block")
        val document = RichTextDocument(DocumentId("content-doc"), listOf(ParagraphNode(blockId, listOf(TextNode("one")))))
        val editor = MethodeEditorState(EditorSession.create(document, selection = caret(blockId, 3)))
        val state = MethodeTextFieldState(editor)

        assertEquals(document, state.content)
        val field = assertNotNull(editor.textBlockState(blockId))
        field.textFieldState.edit {
            replace(0, length, "one!")
            selection = TextRange(4)
        }
        editor.onTextFieldChange(blockId, "one!", TextRange(4), composing = false)

        assertEquals(editor.document, state.content)
        assertEquals("one!", (state.content.blocks.single() as ParagraphNode).content.single().let { (it as TextNode).text })
        editor.dispose()
    }

    @Test
    fun realtimeLinkRuleKeepsTheCommittedCaret() {
        val linkId = NodeId("link")
        val linkState = MethodeEditorState(
            EditorSession.create(
                RichTextDocument(DocumentId("link-doc"), listOf(ParagraphNode(linkId))),
                selection = caret(linkId, 0),
            ),
        )
        val linkField = assertNotNull(linkState.textBlockState(linkId))
        linkField.textFieldState.edit { replace(0, 0, "[site](https://example.com)") }
        linkState.onTextFieldChange(linkId, "[site](https://example.com)", TextRange(27), composing = false)
        val linkContent = (linkState.document.blocks.single() as ParagraphNode).content.single() as TextNode
        assertEquals(listOf(Link("https://example.com")), linkContent.marks)
        linkState.dispose()
    }

    @Test
    fun enterCreatesParagraphAfterEveryHeadingLevel() {
        (1..6).forEach { level ->
            val headingId = NodeId("enter-heading-$level")
            val state = MethodeEditorState(
                EditorSession.create(
                    RichTextDocument(DocumentId("enter-heading-doc-$level"), listOf(
                        HeadingNode(headingId, level, listOf(TextNode("title"))),
                    )),
                    selection = caret(headingId, 5),
                ),
            )
            state.textBlockState(headingId)

            assertTrue(state.handleEnter(headingId))
            assertEquals(level, (state.document.blocks[0] as HeadingNode).level)
            assertIs<ParagraphNode>(state.document.blocks[1])
            assertEquals(NodeId("enter-heading-$level-split-1"), state.focusRequest?.id)
            state.dispose()
        }
    }

    @Test
    fun headingLevelDoesNotDependOnThePreviousHeadingLevel() {
        val firstId = NodeId("first-heading")
        val secondId = NodeId("second-heading")
        val thirdId = NodeId("third-heading")
        val document = RichTextDocument(DocumentId("heading-order"), listOf(
            HeadingNode(firstId, 1, listOf(TextNode("one"))),
            HeadingNode(secondId, 6, listOf(TextNode("six"))),
            ParagraphNode(thirdId),
        ))
        val state = MethodeEditorState(EditorSession.create(document, selection = caret(thirdId, 0)))

        state.onTextFieldChange(thirdId, "### three", TextRange(9), composing = false)

        assertEquals(1, (state.document.blocks[0] as HeadingNode).level)
        assertEquals(6, (state.document.blocks[1] as HeadingNode).level)
        assertEquals(3, (state.document.blocks[2] as HeadingNode).level)
        state.dispose()
    }

    @Test
    fun blockInputRestoresFocusAfterRendererChanges() {
        listOf("# Title", "* item", "1. item").forEachIndexed { index, input ->
            val id = NodeId("focus-marker-$index")
            val initialText = if (input.startsWith("#")) "Title" else "item"
            val markerLength = input.indexOf(' ') + 1
            val state = MethodeEditorState(
                EditorSession.create(
                    RichTextDocument(DocumentId("focus-marker-doc-$index"), listOf(ParagraphNode(id, listOf(TextNode(initialText))))),
                    selection = caret(id, 0),
                ),
            )
            val field = assertNotNull(state.textBlockState(id))
            state.onFocusChanged(id, focused = true)
            field.textFieldState.edit {
                replace(0, 0, input.substring(0, markerLength))
                selection = TextRange(markerLength)
            }

            state.onTextFieldChange(id, input, TextRange(markerLength), composing = false)

            assertEquals(id, state.focusRequest?.id)
            assertEquals(0, state.focusRequest?.offset)
            state.dispose()
        }
    }

    @Test
    fun deferredBlockInputCommitsMarkerBeforeApplyingConversion() = runTest {
        listOf("### Title" to "Title", "* item" to "item", "1. item" to "item").forEachIndexed { index, (input, expectedText) ->
            val id = NodeId("deferred-marker-$index")
            val scope = CoroutineScope(StandardTestDispatcher(testScheduler))
            val state = MethodeEditorState(
                EditorSession.create(
                    RichTextDocument(DocumentId("deferred-marker-doc-$index"), listOf(ParagraphNode(id))),
                    selection = caret(id, 0),
                ),
            )
            state.attachRecognitionScope(scope)

            assertTrue(state.onTextFieldChange(id, input, TextRange(input.length), composing = false))

            assertIs<ParagraphNode>(state.document.blocks.single())
            assertEquals("", textOf(state.document.blocks.single()))

            testScheduler.advanceUntilIdle()

            assertEquals(expectedText, state.textBlockState(id)?.text)
            assertEquals(expectedText, textOf(state.document.blocks.single()))
            state.dispose()
            scope.cancel()
        }
    }

    @Test
    fun repeatedAsyncListMarkerCallbackDoesNotReplayConversion() = runTest {
        val id = NodeId("repeated-list-marker")
        val scope = CoroutineScope(StandardTestDispatcher(testScheduler))
        val state = MethodeEditorState(
            EditorSession.create(
                RichTextDocument(DocumentId("repeated-list-marker-doc"), listOf(ParagraphNode(id))),
                selection = caret(id, 0),
            ),
        )
        state.textBlockState(id)
        state.attachRecognitionScope(scope)

        assertTrue(state.onTextFieldChange(id, "* ", TextRange(2), composing = false))
        testScheduler.advanceUntilIdle()
        assertIs<BulletListNode>(state.document.blocks.single())

        // Compose may deliver the pre-conversion value again after the list renderer is mounted.
        assertTrue(state.onTextFieldChange(id, "* ", TextRange(2), composing = false))
        testScheduler.advanceUntilIdle()

        val list = assertIs<BulletListNode>(state.document.blocks.single())
        assertEquals(1, list.items.size)
        assertEquals("", textOf(list.items.single().content.single()))
        state.dispose()
        scope.cancel()
    }

    @Test
    fun consecutiveHeadingMarkersCanSkipLevelsAfterEnter() {
        val firstId = NodeId("sequence-first")
        val state = MethodeEditorState(
            EditorSession.create(
                RichTextDocument(DocumentId("heading-sequence"), listOf(ParagraphNode(firstId))),
                selection = caret(firstId, 0),
            ),
        )
        state.textBlockState(firstId)

        state.onTextFieldChange(firstId, "# one", TextRange(5), composing = false)
        assertEquals(1, (state.document.blocks[0] as HeadingNode).level)
        assertTrue(state.handleEnter(firstId))
        val secondId = state.focusRequest!!.id
        state.textBlockState(secondId)

        state.onTextFieldChange(secondId, "## six", TextRange(6), composing = false)
        assertEquals(2, (state.document.blocks[1] as HeadingNode).level)
        assertTrue(state.handleEnter(secondId))
        val thirdId = state.focusRequest!!.id

        state.onTextFieldChange(thirdId, "### three", TextRange(9), composing = false)
        assertEquals(3, (state.document.blocks[2] as HeadingNode).level)
        state.dispose()
    }

    @Test
    fun enterSplitsParagraphAndReplacesSelectionBeforeSplitting() {
        val id = NodeId("enter-paragraph")
        val state = MethodeEditorState(
            EditorSession.create(
                RichTextDocument(DocumentId("enter-paragraph-doc"), listOf(ParagraphNode(id, listOf(TextNode("abcd"))))),
                selection = caret(id, 0),
            ),
        )
        state.textBlockState(id)
        state.setSelection(EditorSelection.Text(TextPosition(id, 1), TextPosition(id, 3)))

        assertTrue(state.handleEnter(id))
        assertEquals("a", textOf(state.document.blocks[0]))
        assertEquals("d", textOf(state.document.blocks[1]))
        assertEquals(0, state.focusRequest?.offset)
        state.dispose()
    }

    @Test
    fun enterCreatesParagraphAfterEmptyParagraphAndHeading() {
        fun assertCreatesParagraph(
            documentId: String,
            id: NodeId,
            block: BlockNode,
            assertCurrent: (BlockNode) -> Unit,
        ) {
            val state = MethodeEditorState(
                EditorSession.create(
                    RichTextDocument(DocumentId(documentId), listOf(block)),
                    selection = caret(id, 0),
                ),
            )
            state.textBlockState(id)

            state.handleDocumentInputKey(NativeDocumentInputKey.Enter)
            assertEquals(2, state.document.blocks.size)
            assertCurrent(state.document.blocks[0])
            assertIs<ParagraphNode>(state.document.blocks[1])
            assertEquals(NodeId("${id.value}-split-1"), state.focusRequest?.id)
            state.dispose()
        }

        val paragraphId = NodeId("enter-empty-paragraph")
        assertCreatesParagraph(
            "enter-empty-paragraph-doc",
            paragraphId,
            ParagraphNode(paragraphId),
        ) { assertIs<ParagraphNode>(it) }

        val headingId = NodeId("enter-empty-heading")
        assertCreatesParagraph(
            "enter-empty-heading-doc",
            headingId,
            HeadingNode(headingId, level = 3),
        ) { assertIs<HeadingNode>(it) }
    }

    @Test
    fun enterUsesParagraphForEmptyBlocksAndContinuesNonEmptySpecialBlocks() {
        data class Case(
            val name: String,
            val make: (NodeId, List<RichTextNode>) -> BlockNode,
            val assertType: (BlockNode) -> Unit,
        )
        val cases = listOf(
            Case("todo", { id, content -> TodoNode(id, content) }, { assertIs<TodoNode>(it) }),
            Case("toggle", { id, content -> ToggleNode(id, content) }, { assertIs<ToggleNode>(it) }),
        )

        cases.forEach { case ->
            val emptyId = NodeId("enter-empty-${case.name}")
            val emptyState = MethodeEditorState(
                EditorSession.create(
                    RichTextDocument(DocumentId("enter-empty-doc-${case.name}"), listOf(case.make(emptyId, emptyList()))),
                    selection = caret(emptyId, 0),
                ),
            )
            emptyState.textBlockState(emptyId)

            assertTrue(emptyState.handleEnter(emptyId))
            assertEquals(2, emptyState.document.blocks.size)
            assertIs<ParagraphNode>(emptyState.document.blocks[1])
            assertEquals(NodeId("${emptyId.value}-split-1"), emptyState.focusRequest?.id)
            emptyState.dispose()

            val contentId = NodeId("enter-content-${case.name}")
            val contentState = MethodeEditorState(
                EditorSession.create(
                    RichTextDocument(DocumentId("enter-content-doc-${case.name}"), listOf(
                        case.make(contentId, listOf(TextNode("content"))),
                    )),
                    selection = caret(contentId, 7),
                ),
            )
            contentState.textBlockState(contentId)

            assertTrue(contentState.handleEnter(contentId))
            assertEquals(2, contentState.document.blocks.size)
            case.assertType(contentState.document.blocks[1])
            assertEquals(NodeId("${contentId.value}-split-1"), contentState.focusRequest?.id)
            contentState.dispose()
        }
    }

    @Test
    fun enterCreatesSiblingInsideQuote() {
        val quoteId = NodeId("enter-quote")
        val childId = NodeId("enter-quote-child")
        val state = MethodeEditorState(
            EditorSession.create(
                RichTextDocument(
                    DocumentId("enter-quote-doc"),
                    listOf(QuoteNode(quoteId, listOf(ParagraphNode(childId, listOf(TextNode("content")))))) ,
                ),
                selection = caret(childId, 7),
            ),
        )
        state.textBlockState(childId)

        assertTrue(state.handleEnter(childId))
        val quote = assertIs<QuoteNode>(state.document.blocks.single())
        assertEquals(2, quote.children.size)
        assertIs<ParagraphNode>(quote.children[1])
        assertEquals(NodeId("${childId.value}-split-1"), state.focusRequest?.id)
        state.dispose()
    }

    @Test
    fun emptyToggleWithChildrenContinuesToggleInsteadOfCreatingParagraph() {
        val toggleId = NodeId("enter-toggle-with-children")
        val childId = NodeId("enter-toggle-child")
        val state = MethodeEditorState(
            EditorSession.create(
                RichTextDocument(DocumentId("enter-toggle-with-children-doc"), listOf(
                    ToggleNode(
                        toggleId,
                        children = listOf(ParagraphNode(childId, listOf(TextNode("child")))),
                    ),
                )),
                selection = caret(toggleId, 0),
            ),
        )
        state.textBlockState(toggleId)

        assertTrue(state.handleEnter(toggleId))
        val next = assertIs<ToggleNode>(state.document.blocks[1])
        assertIs<ParagraphNode>(assertIs<ToggleNode>(state.document.blocks[0]).children.single())
        assertTrue(next.children.isEmpty())
        assertEquals(NodeId("${toggleId.value}-split-1"), state.focusRequest?.id)
        state.dispose()
    }

    @Test
    fun enterContinuesBothListKindsAndExitsEmptyItems() {
        listOf(true, false).forEach { ordered ->
            val listId = NodeId("enter-list-$ordered")
            val firstTextId = NodeId("enter-first-text-$ordered")
            val currentTextId = NodeId("enter-current-text-$ordered")
            val thirdTextId = NodeId("enter-third-text-$ordered")
            val items = listOf(
                ListItemNode(NodeId("enter-first-item-$ordered"), listOf(ParagraphNode(firstTextId, listOf(TextNode("one"))))),
                ListItemNode(NodeId("enter-current-item-$ordered"), listOf(ParagraphNode(currentTextId, listOf(TextNode("two"))))),
                ListItemNode(NodeId("enter-third-item-$ordered"), listOf(ParagraphNode(thirdTextId, listOf(TextNode("three"))))),
            )
            val list: dev.methode.editor.core.BlockNode = if (ordered) {
                OrderedListNode(listId, items, start = 4)
            } else {
                BulletListNode(listId, items)
            }
            val state = MethodeEditorState(
                EditorSession.create(
                    RichTextDocument(DocumentId("enter-list-doc-$ordered"), listOf(list)),
                    selection = caret(currentTextId, 1),
                ),
            )
            state.textBlockState(currentTextId)

            assertTrue(state.handleEnter(currentTextId))
            val continued = state.document.blocks.single()
            val continuedItems = when (continued) {
                is OrderedListNode -> continued.items
                is BulletListNode -> continued.items
                else -> error("Expected a list")
            }
            assertEquals(listOf("one", "t", "wo", "three"), continuedItems.map { item ->
                textOf(item.content.single())
            })
            assertEquals(NodeId("enter-current-text-$ordered-split-1"), state.focusRequest?.id)
            state.dispose()

            val emptyTextId = NodeId("enter-empty-text-$ordered")
            val exitItems = listOf(
                ListItemNode(NodeId("enter-exit-first-$ordered"), listOf(ParagraphNode(NodeId("enter-exit-first-text-$ordered"), listOf(TextNode("one"))))),
                ListItemNode(NodeId("enter-exit-empty-$ordered"), listOf(ParagraphNode(emptyTextId))),
                ListItemNode(NodeId("enter-exit-third-$ordered"), listOf(ParagraphNode(NodeId("enter-exit-third-text-$ordered"), listOf(TextNode("three"))))),
            )
            val exitList: dev.methode.editor.core.BlockNode = if (ordered) {
                OrderedListNode(NodeId("enter-exit-list-$ordered"), exitItems, start = 4)
            } else {
                BulletListNode(NodeId("enter-exit-list-$ordered"), exitItems)
            }
            val exitState = MethodeEditorState(
                EditorSession.create(
                    RichTextDocument(DocumentId("enter-exit-doc-$ordered"), listOf(exitList)),
                    selection = caret(emptyTextId, 0),
                ),
            )
            exitState.textBlockState(emptyTextId)

            assertTrue(exitState.handleEnter(emptyTextId))
            assertEquals(3, exitState.document.blocks.size)
            assertIs<ParagraphNode>(exitState.document.blocks[1])
            if (ordered) assertEquals(6, (exitState.document.blocks[2] as OrderedListNode).start)
            exitState.dispose()

            val lastEmptyId = NodeId("enter-last-empty-text-$ordered")
            val lastList: dev.methode.editor.core.BlockNode = if (ordered) {
                OrderedListNode(NodeId("enter-last-list-$ordered"), listOf(
                    ListItemNode(NodeId("enter-last-first-$ordered"), listOf(
                        ParagraphNode(NodeId("enter-last-first-text-$ordered"), listOf(TextNode("one"))),
                    )),
                    ListItemNode(NodeId("enter-last-empty-item-$ordered"), listOf(ParagraphNode(lastEmptyId))),
                ), start = 4)
            } else {
                BulletListNode(NodeId("enter-last-list-$ordered"), listOf(
                    ListItemNode(NodeId("enter-last-first-$ordered"), listOf(
                        ParagraphNode(NodeId("enter-last-first-text-$ordered"), listOf(TextNode("one"))),
                    )),
                    ListItemNode(NodeId("enter-last-empty-item-$ordered"), listOf(ParagraphNode(lastEmptyId))),
                ))
            }
            val lastState = MethodeEditorState(
                EditorSession.create(
                    RichTextDocument(DocumentId("enter-last-doc-$ordered"), listOf(lastList)),
                    selection = caret(lastEmptyId, 0),
                ),
            )
            lastState.textBlockState(lastEmptyId)

            assertTrue(lastState.handleEnter(lastEmptyId))
            assertEquals(2, lastState.document.blocks.size)
            assertIs<ParagraphNode>(lastState.document.blocks[1])
            if (ordered) assertEquals(4, (lastState.document.blocks[0] as OrderedListNode).start)
            assertEquals(lastEmptyId, lastState.focusRequest?.id)
            lastState.dispose()
        }
    }

    @Test
    fun enterKeepsCodeBlockAndAddsNewlineAtEveryPosition() {
        listOf(0, 1, 3).forEach { offset ->
            val id = NodeId("enter-code-$offset")
            val state = MethodeEditorState(
                EditorSession.create(
                    RichTextDocument(DocumentId("enter-code-doc-$offset"), listOf(CodeBlockNode(id, listOf(TextNode("abc"))))),
                    selection = caret(id, offset),
                ),
            )
            state.textBlockState(id)

            assertTrue(state.handleEnter(id))
            assertEquals(if (offset == 0) "\nabc" else if (offset == 1) "a\nbc" else "abc\n", state.textBlockState(id)?.text)
            assertEquals(id, state.focusRequest?.id)
            state.dispose()
        }
    }

    @Test
    fun committedImeNewlineUsesTheSameTransitionRulesAsPhysicalEnter() {
        val paragraphId = NodeId("ime-paragraph")
        val paragraphState = MethodeEditorState(
            EditorSession.create(
                RichTextDocument(DocumentId("ime-paragraph-doc"), listOf(ParagraphNode(paragraphId, listOf(TextNode("abcd"))))),
                selection = caret(paragraphId, 2),
            ),
        )
        paragraphState.textBlockState(paragraphId)

        assertTrue(paragraphState.onTextFieldChange(paragraphId, "ab\ncd", TextRange(3), composing = false))
        assertEquals(listOf("ab", "cd"), paragraphState.document.blocks.map(::textOf))
        assertEquals(NodeId("ime-paragraph-split-1"), paragraphState.focusRequest?.id)
        paragraphState.dispose()

        val listId = NodeId("ime-list")
        val listTextId = NodeId("ime-list-text")
        val listState = MethodeEditorState(
            EditorSession.create(
                RichTextDocument(DocumentId("ime-list-doc"), listOf(
                    OrderedListNode(listId, listOf(
                        ListItemNode(NodeId("ime-list-item"), listOf(ParagraphNode(listTextId, listOf(TextNode("item"))))),
                    )),
                )),
                selection = caret(listTextId, 4),
            ),
        )
        listState.textBlockState(listTextId)

        assertTrue(listState.onTextFieldChange(listTextId, "item\n", TextRange(5), composing = false))
        assertEquals(2, (listState.document.blocks.single() as OrderedListNode).items.size)
        listState.dispose()

        val codeId = NodeId("ime-code")
        val codeState = MethodeEditorState(
            EditorSession.create(
                RichTextDocument(DocumentId("ime-code-doc"), listOf(CodeBlockNode(codeId, listOf(TextNode("ab"))))),
                selection = caret(codeId, 1),
            ),
        )
        codeState.textBlockState(codeId)

        assertTrue(codeState.onTextFieldChange(codeId, "a\nb", TextRange(2), composing = false))
        assertEquals("a\nb", codeState.textBlockState(codeId)?.text)
        assertEquals(1, codeState.document.blocks.size)
        codeState.dispose()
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

    private fun textOf(node: dev.methode.editor.core.RichTextNode): String = when (node) {
        is TextNode -> node.text
        is ParagraphNode -> node.content.joinToString("") { textOf(it) }
        is HeadingNode -> node.content.joinToString("") { textOf(it) }
        is CodeBlockNode -> node.content.joinToString("") { textOf(it) }
        is BulletListNode -> node.items.joinToString("") { textOf(it) }
        is OrderedListNode -> node.items.joinToString("") { textOf(it) }
        is ListItemNode -> node.content.joinToString("") { textOf(it) }
        else -> ""
    }
}
