package dev.methode.editor.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.test.assertFalse

class EditorSessionTest {
    private val blockId = NodeId("p1")
    private val document = RichTextDocument(
        DocumentId("doc"),
        listOf(
            ParagraphNode(blockId, listOf(TextNode("Hello"))),
            ParagraphNode(NodeId("trailing")),
        ),
    )

    @Test
    fun insertChangesOnlyTheEditedBlockAndNotifiesSubscribers() {
        val position = TextPosition(blockId, 5)
        val session = EditorSession.create(document, selection = EditorSelection.Text(position, position))
        var notifications = 0
        val subscription = session.subscribe { notifications++ }

        val result = session.dispatch(EditorCommand.InsertText("!"))

        assertIs<DispatchResult.Applied>(result)
        assertEquals("Hello!", text(session.snapshot.document))
        assertEquals(setOf(blockId), result.change.changedNodeIds)
        assertEquals(EditorSelection.Text(TextPosition(blockId, 6), TextPosition(blockId, 6)), session.snapshot.selection)
        assertEquals(1, notifications)
        subscription.close()
        session.close()
    }

    @Test
    fun replaceTextIsOneMinimalTransaction() {
        val session = EditorSession.create(
            document,
            selection = EditorSelection.Text(TextPosition(blockId, 1), TextPosition(blockId, 4)),
        )

        val result = assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.ReplaceText("i", TextPosition(blockId, 1), TextPosition(blockId, 4))))

        assertEquals("Hio", text(session.snapshot.document))
        assertEquals(setOf(blockId), result.change.changedNodeIds)
        assertEquals(EditorSelection.Text(TextPosition(blockId, 2), TextPosition(blockId, 2)), session.snapshot.selection)
    }

    @Test
    fun rejectedTransactionIsAtomic() {
        val session = EditorSession.create(
            document,
            constraints = EditorConstraints(maxCharacters = 5),
            selection = EditorSelection.Text(TextPosition(blockId, 5), TextPosition(blockId, 5)),
        )
        val before = session.snapshot

        val result = session.dispatch(EditorCommand.InsertText("!"))

        assertIs<DispatchResult.Rejected>(result)
        assertEquals(before, session.snapshot)
        assertEquals(EditorTransactionState.REJECTED, result.reason.transaction?.state)
    }

    @Test
    fun undoAndRedoRestoreDocumentAndSelection() {
        val start = TextPosition(blockId, 2)
        val session = EditorSession.create(document, selection = EditorSelection.Text(start, start))
        session.dispatch(EditorCommand.InsertText("X"))
        val afterInsert = session.snapshot

        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.Undo))
        assertEquals(document, session.snapshot.document)
        assertEquals(EditorSelection.Text(start, start), session.snapshot.selection)
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.Redo))
        assertEquals(afterInsert.document, session.snapshot.document)
        assertEquals(afterInsert.selection, session.snapshot.selection)
    }

    @Test
    fun crossBlockDeleteMapsCaretToStartAndTouchesBothBlocks() {
        val secondId = NodeId("p2")
        val second = ParagraphNode(secondId, listOf(TextNode("World")))
        val start = TextPosition(blockId, 2)
        val end = TextPosition(secondId, 3)
        val session = EditorSession.create(
            RichTextDocument(DocumentId("doc"), listOf(document.blocks.first(), second)),
            selection = EditorSelection.Text(start, end),
        )

        val result = session.dispatch(EditorCommand.DeleteText())

        assertIs<DispatchResult.Applied>(result)
        assertEquals("Held", text(session.snapshot.document))
        assertEquals(setOf(blockId, secondId), result.change.changedNodeIds)
        assertEquals(EditorSelection.Text(TextPosition(blockId, 2), TextPosition(blockId, 2)), session.snapshot.selection)
        assertEquals(1, session.snapshot.document.contentBlocks.size)
    }

    @Test
    fun splitMergeAndListCommandsKeepTheDocumentValid() {
        val session = EditorSession.create(document, selection = EditorSelection.Text(TextPosition(blockId, 2), TextPosition(blockId, 2)))
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.SplitBlock(blockId, 2, NodeId("p2"))))
        assertTrue(session.snapshot.document.validate().isValid)
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.MergeBlock(blockId, NodeId("p2"))))
        assertEquals("Hello", text(session.snapshot.document))

        val listId = NodeId("list")
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.WrapList(blockId, listId = listId)))
        assertTrue(session.snapshot.document.validate().isValid)
        val itemId = (session.snapshot.document.contentBlocks.single() as BulletListNode).items.single().id
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.LiftListItem(itemId)))
        assertEquals("Hello", text(session.snapshot.document))
    }

    @Test
    fun marksAndLinksOnlyRewriteTheSelectedRange() {
        val selection = EditorSelection.Text(TextPosition(blockId, 1), TextPosition(blockId, 4))
        val session = EditorSession.create(document, selection = selection)

        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.ToggleMark(Bold)))
        assertTrue(Bold.type in session.snapshot.activeMarks)
        assertEquals(
            listOf(TextNode("H"), TextNode("ell", listOf(Bold)), TextNode("o")),
            (session.snapshot.document.contentBlocks.single() as ParagraphNode).content,
        )
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.SetSelection(EditorSelection.Text(
            TextPosition(blockId, 0), TextPosition(blockId, 1),
        ))))
        assertFalse(Bold.type in session.snapshot.activeMarks)
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.SetSelection(selection)))
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.SetLink("https://example.com")))
        val content = (session.snapshot.document.contentBlocks.single() as ParagraphNode).content
        assertTrue(content.filterIsInstance<TextNode>().single { it.text == "ell" }.marks.any { it is Link })
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.RemoveLink()))
        val unlinked = (session.snapshot.document.contentBlocks.single() as ParagraphNode).content
        assertTrue(unlinked.filterIsInstance<TextNode>().single { it.text == "ell" }.marks.none { it is Link })
        assertTrue(session.snapshot.document.validate().isValid)
    }

    @Test
    fun activeMarksFollowSelectedTextAndCaretContext() {
        val rich = RichTextDocument(
            DocumentId("marks"),
            listOf(ParagraphNode(blockId, listOf(TextNode("bold", listOf(Bold)), TextNode(" plain")))),
        )
        val session = EditorSession.create(rich)

        session.dispatch(EditorCommand.SetSelection(EditorSelection.Text(TextPosition(blockId, 1), TextPosition(blockId, 3))))
        assertTrue(Bold.type in session.snapshot.activeMarks)
        session.dispatch(EditorCommand.SetSelection(EditorSelection.Text(TextPosition(blockId, 5), TextPosition(blockId, 5))))
        assertFalse(Bold.type in session.snapshot.activeMarks)
        session.dispatch(EditorCommand.SetSelection(EditorSelection.Text(TextPosition(blockId, 4), TextPosition(blockId, 4))))
        assertTrue(Bold.type in session.snapshot.activeMarks)
    }

    @Test
    fun splitAndMergeWorkInsideAListItem() {
        val firstId = NodeId("list-text-1")
        val secondId = NodeId("list-text-2")
        val list = BulletListNode(
            NodeId("list"),
            listOf(ListItemNode(NodeId("item"), listOf(
                ParagraphNode(firstId, listOf(TextNode("abcd"))),
            ))),
        )
        val session = EditorSession.create(RichTextDocument(DocumentId("doc"), listOf(list)))

        val splitResult = session.dispatch(EditorCommand.SplitBlock(firstId, 2, secondId))
        assertIs<DispatchResult.Applied>(splitResult)
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.MergeBlock(firstId, secondId)))
        assertEquals("abcd", text(session.snapshot.document))
        assertTrue(session.snapshot.document.validate().isValid)
    }

    @Test
    fun splitCanCreateAParagraphAfterAHeading() {
        val headingId = NodeId("heading")
        val session = EditorSession.create(
            RichTextDocument(DocumentId("doc"), listOf(HeadingNode(headingId, 2, listOf(TextNode("title"))))),
            selection = EditorSelection.Text(TextPosition(headingId, 5), TextPosition(headingId, 5)),
        )

        val result = assertIs<DispatchResult.Applied>(session.dispatch(
            EditorCommand.SplitBlock(headingId, 5, NodeId("paragraph"), BuiltInTypes.paragraph),
        ))

        assertEquals(listOf(HeadingNode(headingId, 2, listOf(TextNode("title"))), ParagraphNode(NodeId("paragraph"))), session.snapshot.document.blocks)
        assertEquals(EditorSelection.Text(TextPosition(NodeId("paragraph"), 0), TextPosition(NodeId("paragraph"), 0)), result.change.snapshot.selection)
    }

    @Test
    fun splitListItemCreatesTheNextSiblingAndLiftPreservesLinearOrder() {
        val listId = NodeId("ordered")
        val firstTextId = NodeId("first-text")
        val secondTextId = NodeId("second-text")
        val thirdTextId = NodeId("third-text")
        val list = OrderedListNode(listId, listOf(
            ListItemNode(NodeId("first-item"), listOf(ParagraphNode(firstTextId, listOf(TextNode("one"))))),
            ListItemNode(NodeId("second-item"), listOf(ParagraphNode(secondTextId, listOf(TextNode("two"))))),
            ListItemNode(NodeId("third-item"), listOf(ParagraphNode(thirdTextId, listOf(TextNode("three"))))),
        ), start = 4)
        val session = EditorSession.create(
            RichTextDocument(DocumentId("doc"), listOf(list)),
            selection = EditorSelection.Text(TextPosition(secondTextId, 1), TextPosition(secondTextId, 1)),
        )

        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.SplitListItem(
            itemId = NodeId("second-item"),
            blockId = secondTextId,
            offset = 1,
            newItemId = NodeId("second-item-split"),
            newBlockId = NodeId("second-text-split"),
        )))
        val split = session.snapshot.document.contentBlocks.single() as OrderedListNode
        assertEquals(listOf("one", "t", "wo", "three"), split.items.map { item ->
            ((item.content.single() as ParagraphNode).content.single() as TextNode).text
        })
        assertEquals(4, split.start)

        val emptyItem = split.items[2]
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.ReplaceText(
            "",
            TextPosition(NodeId("second-text-split"), 0),
            TextPosition(NodeId("second-text-split"), 2),
        )))
        val lifted = assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.LiftListItem(emptyItem.id)))
        assertEquals(3, session.snapshot.document.contentBlocks.size)
        assertIs<OrderedListNode>(session.snapshot.document.contentBlocks[0])
        assertIs<ParagraphNode>(session.snapshot.document.contentBlocks[1])
        val tail = assertIs<OrderedListNode>(session.snapshot.document.contentBlocks[2])
        assertEquals(7, tail.start)
        assertEquals(
            (emptyItem.content.single() as ParagraphNode).id,
            (lifted.change.snapshot.selection as EditorSelection.Text).head.parentId,
        )
        assertTrue(session.snapshot.document.validate().isValid)
    }

    @Test
    fun splitListItemRejectsNestedOrMultiBlockItems() {
        val itemId = NodeId("item")
        val textId = NodeId("text")
        val session = EditorSession.create(RichTextDocument(DocumentId("doc"), listOf(
            BulletListNode(NodeId("list"), listOf(ListItemNode(itemId, listOf(
                ParagraphNode(textId, listOf(TextNode("one"))),
                ParagraphNode(NodeId("nested"), listOf(TextNode("two"))),
            )))),
        )))

        assertIs<DispatchResult.Rejected>(session.dispatch(EditorCommand.SplitListItem(itemId, textId, 1)))
        assertEquals(0L, session.snapshot.revision)
    }

    @Test
    fun tabIndentsAndShiftTabOutdentsAListItemByOneLevel() {
        val first = NodeId("first")
        val second = NodeId("second")
        val third = NodeId("third")
        val list = BulletListNode(NodeId("list"), listOf(
            ListItemNode(NodeId("item-1"), listOf(ParagraphNode(first, listOf(TextNode("one"))))),
            ListItemNode(NodeId("item-2"), listOf(ParagraphNode(second, listOf(TextNode("two"))))),
            ListItemNode(NodeId("item-3"), listOf(ParagraphNode(third, listOf(TextNode("three"))))),
        ))
        val session = EditorSession.create(
            RichTextDocument(DocumentId("doc"), listOf(list)),
            selection = EditorSelection.Text(TextPosition(second, 1), TextPosition(second, 1)),
        )

        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.IndentBlock(second)))
        val indented = session.snapshot.document.contentBlocks.single() as BulletListNode
        assertEquals(listOf("item-1", "item-3"), indented.items.map { it.id.value })
        assertIs<BulletListNode>(indented.items.first().content[1])
        assertEquals("item-2", (indented.items.first().content[1] as BulletListNode).items.single().id.value)
        assertTrue(session.snapshot.document.validate().isValid)

        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.OutdentBlock(second)))
        val outdented = session.snapshot.document.contentBlocks.single() as BulletListNode
        assertEquals(listOf("item-1", "item-2", "item-3"), outdented.items.map { it.id.value })
        assertTrue(session.snapshot.document.validate().isValid)
    }

    @Test
    fun tabMakesTheFollowingBlockAToggleChildAndShiftTabRestoresIt() {
        val toggleId = NodeId("toggle")
        val childId = NodeId("child")
        val session = EditorSession.create(
            RichTextDocument(DocumentId("toggle-doc"), listOf(
                ToggleNode(toggleId, listOf(TextNode("parent"))),
                ParagraphNode(childId, listOf(TextNode("child"))),
            )),
            selection = EditorSelection.Text(TextPosition(childId, 1), TextPosition(childId, 1)),
        )

        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.IndentBlock(childId)))
        val nested = assertIs<ToggleNode>(session.snapshot.document.contentBlocks.single())
        assertEquals(childId, (nested.children.single() as ParagraphNode).id)
        assertTrue(session.snapshot.document.validate().isValid)

        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.OutdentBlock(childId)))
        assertEquals(listOf(toggleId, childId), session.snapshot.document.blocks.map { it.id })
        assertTrue(session.snapshot.document.validate().isValid)
    }

    @Test
    fun deleteBlockRemovesNestedBlocks() {
        val toggleId = NodeId("toggle")
        val childId = NodeId("child")
        val session = EditorSession.create(
            RichTextDocument(DocumentId("delete-nested"), listOf(
                ToggleNode(toggleId, children = listOf(ParagraphNode(childId, listOf(TextNode("child"))))),
            )),
            selection = EditorSelection.Text(TextPosition(childId, 0), TextPosition(childId, 0)),
        )

        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.DeleteBlock(childId)))
        assertTrue((session.snapshot.document.contentBlocks.single() as ToggleNode).children.isEmpty())
        assertTrue(session.snapshot.document.validate().isValid)
    }

    @Test
    fun codeBlocksRemainEditableAndCanBeConvertedBackToParagraphs() {
        val codeId = NodeId("code")
        val session = EditorSession.create(
            RichTextDocument(DocumentId("doc"), listOf(CodeBlockNode(codeId, listOf(TextNode("val x = 1"))))),
            selection = EditorSelection.Text(TextPosition(codeId, 9), TextPosition(codeId, 9)),
        )

        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.InsertText("\nprintln(x)")))
        assertEquals("val x = 1\nprintln(x)", text(session.snapshot.document))
        assertIs<DispatchResult.Applied>(session.dispatch(
            EditorCommand.SetBlockType(codeId, BuiltInTypes.paragraph),
        ))
        assertIs<ParagraphNode>(session.snapshot.document.contentBlocks.single())
        assertTrue(session.snapshot.document.validate().isValid)
    }

    @Test
    fun chipsAreAtomicLogicalPositions() {
        val paragraphId = NodeId("p")
        val chip = ChipNode(NodeId("chip"), "@Ada", mapOf("userId" to "1"))
        val document = RichTextDocument(
            DocumentId("doc"),
            listOf(ParagraphNode(paragraphId, listOf(TextNode("A"), chip, TextNode("B")))),
        )
        val session = EditorSession.create(
            document,
            selection = EditorSelection.Text(TextPosition(paragraphId, 1), TextPosition(paragraphId, 2)),
        )

        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.DeleteText()))
        assertEquals("AB", text(session.snapshot.document))
        assertEquals(1, (session.snapshot.document.contentBlocks.single() as ParagraphNode).content.size)
        assertTrue(session.snapshot.document.validate().isValid)
    }

    @Test
    fun deterministicFuzzSequenceKeepsAcceptedDocumentsValid() {
        val session = EditorSession.create(document)
        var seed = 17
        repeat(64) {
            seed = seed * 1_103_515_245 + 12_345
            val currentText = text(session.snapshot.document)
            val from = (seed and Int.MAX_VALUE) % (currentText.length + 1)
            val to = (from + ((seed ushr 4) % 3)).coerceAtMost(currentText.length)
            val start = TextPosition(blockId, from)
            val end = TextPosition(blockId, to)
            val command = when (seed and 3) {
                0 -> EditorCommand.InsertText("x", start)
                1 -> EditorCommand.ToggleMark(Bold, EditorSelection.Text(start, end))
                2 -> EditorCommand.DeleteText(start, end)
                else -> EditorCommand.SetLink("https://example.com", selection = EditorSelection.Text(start, end))
            }
            val result = session.dispatch(command)
            if (result is DispatchResult.Applied) assertTrue(session.snapshot.document.validate().isValid)
        }
    }

    @Test
    fun backwardCrossBlockSelectionKeepsAnchorHeadAndResolvesInDocumentOrder() {
        val headingId = NodeId("heading")
        val itemId = NodeId("item")
        val itemTextId = NodeId("item-text")
        val richDocument = RichTextDocument(
            DocumentId("doc"),
            listOf(
                HeadingNode(headingId, 2, listOf(TextNode("שלום"))),
                BulletListNode(NodeId("list"), listOf(
                    ListItemNode(itemId, listOf(ParagraphNode(itemTextId, listOf(TextNode("😀 item"))))),
                )),
            ),
        )
        val selection = EditorSelection.Text(TextPosition(itemTextId, 3), TextPosition(headingId, 1))

        assertEquals(SelectionDirection.BACKWARD, richDocument.selectionDirection(selection))
        val resolved = richDocument.resolveTextSelection(selection)!!
        assertEquals(TextPosition(headingId, 1), resolved.start)
        assertEquals(TextPosition(itemTextId, 3), resolved.end)

        val session = EditorSession.create(richDocument, selection = selection)
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.DeleteText()))
        assertEquals(EditorSelection.Text(TextPosition(headingId, 1), TextPosition(headingId, 1)), session.snapshot.selection)
    }

    @Test
    fun selectionAndSplitRejectOffsetsInsideSurrogatePairs() {
        val emojiDocument = RichTextDocument(
            DocumentId("doc"),
            listOf(ParagraphNode(blockId, listOf(TextNode("a😀b")))),
        )
        val session = EditorSession.create(emojiDocument)

        val selectionResult = session.dispatch(
            EditorCommand.SetSelection(EditorSelection.Text(TextPosition(blockId, 2), TextPosition(blockId, 2))),
        )
        assertIs<DispatchResult.Rejected>(selectionResult)
        assertEquals(DiagnosticCode.INVALID_TEXT_BOUNDARY, selectionResult.reason.reason.code)

        val splitResult = session.dispatch(EditorCommand.SplitBlock(blockId, 2, NodeId("split")))
        assertIs<DispatchResult.Rejected>(splitResult)
        assertEquals(DiagnosticCode.INVALID_TEXT_BOUNDARY, splitResult.reason.reason.code)
        assertEquals(0L, session.snapshot.revision)
    }

    @Test
    fun removedOffscreenAnchorFallsBackToNearestSurvivingBlockWithDiagnostic() {
        val secondId = NodeId("p2")
        val thirdId = NodeId("p3")
        val session = EditorSession.create(
            RichTextDocument(
                DocumentId("doc"),
                listOf(
                    ParagraphNode(blockId, listOf(TextNode("one"))),
                    ParagraphNode(secondId, listOf(TextNode("two"))),
                    ParagraphNode(thirdId, listOf(TextNode("three"))),
                ),
            ),
            selection = EditorSelection.Text(TextPosition(thirdId, 2), TextPosition(thirdId, 2)),
        )

        val result = assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.DeleteBlock(thirdId)))

        assertEquals(EditorSelection.Text(TextPosition(secondId, 3), TextPosition(secondId, 3)), session.snapshot.selection)
        assertEquals(listOf(DiagnosticCode.SELECTION_FALLBACK), result.change.selectionDiagnostics.map(Diagnostic::code))
    }

    @Test
    fun consecutiveTypingIsOneUndoStepAndRemoteEditIsNotUndoable() {
        val session = EditorSession.create(document, selection = EditorSelection.Text(TextPosition(blockId, 0), TextPosition(blockId, 0)))
        session.dispatch(EditorCommand.InsertText("a"))
        session.dispatch(EditorCommand.InsertText("b"))

        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.Undo))
        assertEquals("Hello", text(session.snapshot.document))
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.Redo))
        assertEquals("abHello", text(session.snapshot.document))

        session.dispatch(EditorCommand.InsertText("!"), TransactionOrigin.REMOTE)
        assertEquals("ab!Hello", text(session.snapshot.document))
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.Undo))
        assertEquals("!Hello", text(session.snapshot.document))

        val remoteUndo = session.dispatch(EditorCommand.Undo, TransactionOrigin.REMOTE)
        assertIs<DispatchResult.Rejected>(remoteUndo)
        assertFalse(text(session.snapshot.document).isEmpty())
    }

    @Test
    fun historyBudgetFollowsUndoRedoBranchingAndCoalescing() {
        val position = TextPosition(blockId, 1)
        val source = RichTextDocument(DocumentId("history-budget"), listOf(
            ParagraphNode(blockId, listOf(TextNode("a"))),
        ))
        val session = EditorSession.create(
            source,
            selection = EditorSelection.Text(position, position),
            historyLimits = EditorHistoryLimits(maxEntries = 4, maxRetainedTextCharacters = 12),
        )

        for (letter in listOf("b", "c", "d")) {
            assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.InsertText(letter)))
            session.endHistoryGroup()
        }
        assertEquals(2, session.historyEntryCount)
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.Undo))
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.Undo))
        assertEquals("ab", text(session.snapshot.document))
        assertFalse(session.canUndo)
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.Redo))
        assertEquals("abc", text(session.snapshot.document))

        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.InsertText("!")))
        assertEquals(2, session.historyEntryCount)
        assertFalse(session.canRedo)
        session.coalesceLastHistoryEntry()
        assertEquals(1, session.historyEntryCount)
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.Undo))
        assertEquals("ab", text(session.snapshot.document))
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.Redo))
        assertEquals("abc!", text(session.snapshot.document))
        session.clearHistory()
        assertEquals(0, session.historyEntryCount)
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.InsertText("?")))
        assertEquals(1, session.historyEntryCount)
    }

    @Test
    fun remoteEditRecalculatesTheRetainedHistoryBudget() {
        val position = TextPosition(blockId, 1)
        val session = EditorSession.create(
            RichTextDocument(DocumentId("remote-history-budget"), listOf(
                ParagraphNode(blockId, listOf(TextNode("a"))),
            )),
            selection = EditorSelection.Text(position, position),
            historyLimits = EditorHistoryLimits(maxRetainedTextCharacters = 4),
        )

        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.InsertText("b")))
        assertTrue(session.canUndo)
        assertIs<DispatchResult.Applied>(session.dispatch(
            EditorCommand.InsertText("x", TextPosition(blockId, 0)),
            TransactionOrigin.REMOTE,
        ))
        assertEquals("xab", text(session.snapshot.document))
        assertEquals(0, session.historyEntryCount)
        assertFalse(session.canUndo)
    }

    @Test
    fun fastTextEditEnforcesCharacterLimitAfterUndoAndRedo() {
        val maxCharacters = EditorConstraints().maxCharacters
        val position = TextPosition(blockId, 0)
        val session = EditorSession.create(
            RichTextDocument(DocumentId("character-budget"), listOf(
                ParagraphNode(blockId, listOf(TextNode("a".repeat(maxCharacters - 1)))),
            )),
            selection = EditorSelection.Text(position, position),
        )

        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.InsertText("b")))
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.Undo))
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.Redo))
        val rejected = assertIs<DispatchResult.Rejected>(session.dispatch(EditorCommand.InsertText("c")))
        assertEquals(DiagnosticCode.MAX_CHARACTERS, rejected.reason.diagnostics.single().code)
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.Undo))
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.InsertText("c")))
        assertEquals(maxCharacters, text(session.snapshot.document).length)
    }

    @Test
    fun quoteSplitsMergesAndReusesDeletedLastBlockId() {
        val quoteId = NodeId("quote")
        val childId = NodeId("quote-child")
        val quote = QuoteNode(quoteId, listOf(ParagraphNode(childId, listOf(TextNode("abc")))))
        val session = EditorSession.create(
            RichTextDocument(
                DocumentId("quote-doc"),
                listOf(quote),
            ),
            selection = EditorSelection.Text(TextPosition(childId, 1), TextPosition(childId, 1)),
        )

        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.SplitBlock(childId, 1, NodeId("quote-split"))))
        assertEquals(2, (session.snapshot.document.contentBlocks.single() as QuoteNode).children.size)
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.MergeBlock(childId, NodeId("quote-split"))))
        assertEquals(1, (session.snapshot.document.contentBlocks.single() as QuoteNode).children.size)

        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.DeleteBlock(childId)))
        val replacement = (session.snapshot.document.contentBlocks.single() as QuoteNode).children.single()
        assertIs<ParagraphNode>(replacement)
        assertEquals(childId, replacement.id)
    }

    @Test
    fun wrapperInsertionRejectsUnsupportedTypesWithDiagnostic() {
        val childId = NodeId("quote-child")
        val session = EditorSession.create(
            RichTextDocument(
                DocumentId("wrapper-insertion"),
                listOf(QuoteNode(NodeId("quote"), listOf(ParagraphNode(childId, listOf(TextNode("abc")))))),
            ),
            selection = EditorSelection.Text(TextPosition(childId, 1), TextPosition(childId, 1)),
        )
        val before = session.snapshot

        val rejected = assertIs<DispatchResult.Rejected>(session.dispatch(
            EditorCommand.SplitBlock(childId, 1, NodeId("heading"), BuiltInTypes.heading),
        ))

        assertEquals(DiagnosticCode.INVALID_CHILD, rejected.reason.reason.code)
        assertTrue(rejected.reason.message.contains("core:heading"))
        assertEquals(before, session.snapshot)
    }

    @Test
    fun moveBlockIntoWrapperIsAtomicAndDuplicateKeepsNestedIdsUnique() {
        val quoteId = NodeId("quote")
        val quoteChildId = NodeId("quote-child")
        val sourceId = NodeId("source")
        val session = EditorSession.create(
            RichTextDocument(
                DocumentId("move-block"),
                listOf(
                    QuoteNode(quoteId, listOf(ParagraphNode(quoteChildId, listOf(TextNode("inside"))))),
                    ParagraphNode(sourceId, listOf(TextNode("move me"))),
                ),
            ),
            selection = EditorSelection.Text(TextPosition(sourceId, 0), TextPosition(sourceId, 0)),
        )

        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.MoveBlock(sourceId, quoteId)))
        val movedQuote = session.snapshot.document.contentBlocks.first { it.id == quoteId } as QuoteNode
        assertEquals(listOf(quoteChildId, sourceId), movedQuote.children.map { it.id })

        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.DuplicateBlock(quoteId)))
        val quotes = session.snapshot.document.contentBlocks.filterIsInstance<QuoteNode>()
        assertEquals(2, quotes.size)
        assertTrue(quotes[0].id != quotes[1].id)
        assertTrue(quotes[0].children.map { it.id } != quotes[1].children.map { it.id })
        assertTrue(session.snapshot.document.validate().isValid)
    }

    @Test
    fun moveBlockIntoUnsupportedWrapperLeavesDocumentUnchanged() {
        val quoteId = NodeId("quote")
        val codeId = NodeId("code")
        val session = EditorSession.create(
            RichTextDocument(
                DocumentId("move-reject"),
                listOf(
                    QuoteNode(quoteId, listOf(ParagraphNode(NodeId("quote-child")))),
                    CodeBlockNode(codeId, listOf(TextNode("val x = 1"))),
                ),
            ),
            selection = EditorSelection.Text(TextPosition(codeId, 0), TextPosition(codeId, 0)),
        )
        val before = session.snapshot

        val result = assertIs<DispatchResult.Rejected>(session.dispatch(EditorCommand.MoveBlock(codeId, quoteId)))

        assertEquals(DiagnosticCode.INVALID_CHILD, result.reason.reason.code)
        assertEquals(before, session.snapshot)
    }

    @Test
    fun moveBlockReordersWithinTheSameContainerWithoutIndexDrift() {
        val ids = listOf(NodeId("a"), NodeId("b"), NodeId("c"))
        val session = EditorSession.create(
            RichTextDocument(DocumentId("reorder"), ids.map { ParagraphNode(it, listOf(TextNode(it.value))) }),
        )

        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.MoveBlock(ids[1], index = 2)))
        assertEquals(listOf("a", "b", "c"), session.snapshot.document.contentBlocks.map { it.id.value })
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.MoveBlock(ids[1], index = 3)))
        assertEquals(listOf("a", "c", "b"), session.snapshot.document.contentBlocks.map { it.id.value })
    }

    @Test
    fun tableCommandsKeepOneByOneMinimumAndRejectCrossCellSelection() {
        val tableId = NodeId("table")
        val firstId = NodeId("cell-0-0")
        val initialTable = TableNode(tableId, listOf(TableRow(listOf(TableCell(listOf(ParagraphNode(firstId)))))))
        val session = EditorSession.create(
            RichTextDocument(
                DocumentId("table-doc"),
                listOf(initialTable),
            ),
            selection = EditorSelection.Text(TextPosition(firstId, 0), TextPosition(firstId, 0)),
        )

        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.InsertTableRow(tableId, blockIds = listOf(NodeId("cell-1-0")))))
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.InsertTableColumn(tableId, blockIds = listOf(NodeId("cell-0-1"), NodeId("cell-1-1")))))
        val updatedTable = session.snapshot.document.contentBlocks.single() as TableNode
        assertEquals(2, updatedTable.rows.size)
        assertEquals(2, updatedTable.rows[0].cells.size)
        assertIs<DispatchResult.Rejected>(session.dispatch(
            EditorCommand.SetSelection(EditorSelection.Text(TextPosition(firstId, 0), TextPosition(NodeId("cell-1-0"), 0))),
        ))

        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.DeleteTableRow(tableId, 1)))
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.DeleteTableColumn(tableId, 1)))
        assertIs<DispatchResult.Rejected>(session.dispatch(EditorCommand.DeleteTableRow(tableId, 0)))
        assertIs<DispatchResult.Rejected>(session.dispatch(EditorCommand.DeleteTableColumn(tableId, 0)))
        assertEquals(1, (session.snapshot.document.contentBlocks.single() as TableNode).rows.single().cells.size)
    }

    private fun text(document: RichTextDocument): String = document.root.content.joinToString("") { nodeText(it) }

    private fun nodeText(node: RichTextNode): String = when (node) {
        is TextNode -> node.text
        is ChipNode -> "\uFFFC"
        is CodeBlockNode -> node.content.joinToString("") { nodeText(it) }
        is DocumentNode -> node.content.joinToString("") { nodeText(it) }
        is ParagraphNode -> node.content.joinToString("") { nodeText(it) }
        is HeadingNode -> node.content.joinToString("") { nodeText(it) }
        is BulletListNode -> node.items.joinToString("") { nodeText(it) }
        is OrderedListNode -> node.items.joinToString("") { nodeText(it) }
        is ListItemNode -> node.content.joinToString("") { nodeText(it) }
        is UnknownNode -> ""
        else -> ""
    }
}

private val RichTextDocument.contentBlocks: List<BlockNode>
    get() = blocks.dropLastWhile { it is ParagraphNode && it.content.isEmpty() }
