package dev.methode.editor.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DocumentEditingTest {
    private val first = NodeId("first")
    private val second = NodeId("second")
    private val divider = NodeId("divider")

    private fun document(): RichTextDocument = RichTextDocument(
        DocumentId("document"),
        listOf(
            ParagraphNode(first, listOf(TextNode("ab"))),
            DividerNode(divider),
            ParagraphNode(second, listOf(TextNode("cd"))),
        ),
    )

    @Test
    fun sessionOmitsSyntheticTrailingParagraphWhilePublicNormalizerKeepsIt() {
        val source = RichTextDocument(DocumentId("plain"), listOf(
            ParagraphNode(first, listOf(TextNode("hello"))),
        ))
        assertEquals(2, source.normalize().document.blocks.size)
        assertEquals(listOf(first), EditorSession.create(source).snapshot.document.blocks.map { it.id })
    }

    @Test
    fun indexAddressesTextSeparatorsAndAtomicEdges() {
        val index = DocumentTextIndex(document())
        assertEquals("ab\n\uFFFC\ncd", index.text)
        assertEquals(7L, index.length)
        assertEquals(DocumentPoint.Text(first, 2), index.pointAt(2))
        assertEquals(DocumentPoint.NodeBoundary(divider, DocumentPoint.Edge.BEFORE), index.pointAt(3))
        assertEquals(DocumentPoint.NodeBoundary(divider, DocumentPoint.Edge.AFTER), index.pointAt(4))
        assertEquals(DocumentPoint.Text(second, 0), index.pointAt(5))
        assertEquals(listOf(divider), index.atomsBetween(
            DocumentPoint.NodeBoundary(divider, DocumentPoint.Edge.BEFORE),
            DocumentPoint.NodeBoundary(divider, DocumentPoint.Edge.AFTER),
        ))
    }

    @Test
    fun indexNavigationSkipsSurrogateInteriorsAndPreservesEmptyHosts() {
        val last = NodeId("last")
        val source = RichTextDocument(DocumentId("index-navigation"), listOf(
            ParagraphNode(first, emptyList()),
            DividerNode(divider),
            ParagraphNode(second, listOf(TextNode("😀"))),
            ParagraphNode(last, emptyList()),
        ))
        val index = DocumentTextIndex(source)
        val firstPoint = DocumentPoint.Text(first, 0)
        val lastPoint = DocumentPoint.Text(last, 0)
        val points = listOf(
            firstPoint,
            DocumentPoint.NodeBoundary(divider, DocumentPoint.Edge.BEFORE),
            DocumentPoint.NodeBoundary(divider, DocumentPoint.Edge.AFTER),
            DocumentPoint.Text(second, 0),
            DocumentPoint.Text(second, 2),
            lastPoint,
        )
        assertEquals(points, (0L..index.length).mapNotNull(index::pointAt))
        assertNull(index.pointAt(4))
        assertNull(index.next(DocumentPoint.Text(second, 1)))
        assertEquals(points, generateSequence(points.first(), index::next).toList())
        assertEquals(points.asReversed(), generateSequence(points.last(), index::previous).toList())
        assertEquals(firstPoint, index.textPointAtOrBefore(4))
        assertEquals(lastPoint, index.textPointAtOrAfter(4))
        assertEquals(firstPoint, index.nearestTextPoint(-1))
        assertEquals(listOf(divider), index.atomsBetween(points[3], points[0]))
        assertEquals(emptyList(), index.atomsBetween(points[1], points[1]))
        assertEquals(listOf(divider, second), index.blocksBetween(points[4], points[2]))
    }

    @Test
    fun unknownBlockIsPreservedAndAddressableAsAnAtomicDocumentNode() {
        val unknown = UnknownBlockNode(
            NodeId("vendor-block"),
            TypeId("vendor:callout"),
            "{\"id\":\"vendor-block\",\"type\":\"vendor:callout\",\"payload\":{\"x\":1}}",
        )
        val source = RichTextDocument(DocumentId("opaque-block"), listOf(
            ParagraphNode(first, listOf(TextNode("a"))),
            unknown,
            ParagraphNode(second, listOf(TextNode("b"))),
        ))
        assertEquals(listOf(first, unknown.id, second), source.blocks.map { it.id })
        assertEquals("a\n\uFFFC\nb", DocumentTextIndex(source).text)

        val session = EditorSession.create(source)
        val result = session.dispatch(EditorCommand.DeleteDocumentRange(
            DocumentPoint.NodeBoundary(unknown.id, DocumentPoint.Edge.BEFORE),
            DocumentPoint.NodeBoundary(unknown.id, DocumentPoint.Edge.AFTER),
        ))
        assertIs<DispatchResult.Applied>(result)
        assertEquals(listOf(first, second), session.snapshot.document.blocks.map { it.id })
    }

    @Test
    fun rangeDeletionRemovesAnAtomWithoutJoiningNeighboringBlocks() {
        val session = EditorSession.create(document())
        val result = session.dispatch(EditorCommand.DeleteDocumentRange(
            DocumentPoint.NodeBoundary(divider, DocumentPoint.Edge.BEFORE),
            DocumentPoint.NodeBoundary(divider, DocumentPoint.Edge.AFTER),
        ))
        assertIs<DispatchResult.Applied>(result)
        assertEquals(listOf(first, second), session.snapshot.document.blocks.map { it.id })
        assertEquals("ab\ncd", DocumentTextIndex(session.snapshot.document).text)
    }

    @Test
    fun rangeReplacementCrossesTextAndAtomicBlocksInOneTransaction() {
        val session = EditorSession.create(document())
        val result = session.dispatch(EditorCommand.ReplaceDocumentRange(
            "X", DocumentPoint.Text(first, 1), DocumentPoint.Text(second, 1),
        ))
        assertIs<DispatchResult.Applied>(result)
        assertEquals(1L, session.snapshot.revision)
        assertEquals("aXd", DocumentTextIndex(session.snapshot.document).text)
        assertEquals(listOf(first), session.snapshot.document.blocks.map { it.id })
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.Undo))
        assertEquals(document().blocks, session.snapshot.document.blocks)
    }

    @Test
    fun atomOnlyDocumentInputReplacesTheCanonicalAtomicRange() {
        val session = EditorSession.create(
            RichTextDocument(DocumentId("atom-only-input"), listOf(DividerNode(divider))),
            selection = EditorSelection.Range(
                DocumentPoint.NodeBoundary(divider, DocumentPoint.Edge.BEFORE),
                DocumentPoint.NodeBoundary(divider, DocumentPoint.Edge.AFTER),
            ),
        )
        val controller = DocumentInputController(session)
        assertEquals(null, controller.activeBlockId)
        assertEquals("", controller.text)

        assertIs<DispatchResult.Applied>(controller.applyTextChange("typed", EditorTextRange(5, 5), composing = false))

        assertEquals("typed", DocumentTextIndex(session.snapshot.document).text)
        assertEquals(1, session.snapshot.document.blocks.size)
        assertIs<ParagraphNode>(session.snapshot.document.blocks.single())
        assertEquals(1L, session.snapshot.revision)
        controller.dispose()
    }

    @Test
    fun atomOnlyCompositionPreviewsCommitsOnceAndCanBeCancelled() {
        fun newSession(id: String): EditorSession = EditorSession.create(
            RichTextDocument(DocumentId(id), listOf(DividerNode(divider))),
            selection = EditorSelection.Range(
                DocumentPoint.NodeBoundary(divider, DocumentPoint.Edge.BEFORE),
                DocumentPoint.NodeBoundary(divider, DocumentPoint.Edge.AFTER),
            ),
        )

        val cancelledSession = newSession("atom-only-cancel")
        val cancelledController = DocumentInputController(cancelledSession)
        assertNull(cancelledController.applyTextChange(
            "に", EditorTextRange(1, 1), composing = true, compositionRange = EditorTextRange(0, 1),
        ))
        assertEquals("に", DocumentTextIndex(cancelledController.compositionPreviewDocument!!).text)
        assertEquals("\uFFFC", DocumentTextIndex(cancelledSession.snapshot.document).text)
        cancelledController.cancelComposition()
        assertEquals(null, cancelledController.compositionPreviewDocument)
        assertEquals("\uFFFC", DocumentTextIndex(cancelledSession.snapshot.document).text)
        assertEquals(0L, cancelledSession.snapshot.revision)
        cancelledController.dispose()

        val committedSession = newSession("atom-only-commit")
        val committedController = DocumentInputController(committedSession)
        assertNull(committedController.applyTextChange(
            "に", EditorTextRange(1, 1), composing = true, compositionRange = EditorTextRange(0, 1),
        ))
        assertIs<DispatchResult.Applied>(committedController.applyTextChange(
            "日本", EditorTextRange(2, 2), composing = false,
        ))
        assertEquals("日本", DocumentTextIndex(committedSession.snapshot.document).text)
        assertEquals(1L, committedSession.snapshot.revision)
        assertEquals(null, committedController.compositionTarget)
        committedController.dispose()
    }

    @Test
    fun collapsedAtomicCaretRoutesTypingAndCompositionAwayFromFallbackTextHost() {
        val afterDivider = EditorSelection.Range(
            DocumentPoint.NodeBoundary(divider, DocumentPoint.Edge.AFTER),
            DocumentPoint.NodeBoundary(divider, DocumentPoint.Edge.AFTER),
        )
        fun newSession(id: String): EditorSession = EditorSession.create(
            RichTextDocument(DocumentId(id), listOf(
                ParagraphNode(first, listOf(TextNode("before"))),
                DividerNode(divider),
            )),
            selection = afterDivider,
        )

        val typedSession = newSession("collapsed-atom-typing")
        val typedController = DocumentInputController(typedSession)
        assertEquals(first, typedController.activeBlockId)
        assertIs<DispatchResult.Applied>(typedController.applyTextChange(
            "beforeX", EditorTextRange(7, 7), composing = false,
        ))
        assertEquals("before\n\uFFFC\nX", DocumentTextIndex(typedSession.snapshot.document).text)
        assertEquals("before", (typedSession.snapshot.document.blocks.first() as ParagraphNode)
            .content.filterIsInstance<TextNode>().single().text)
        typedController.dispose()

        val compositionSession = newSession("collapsed-atom-composition")
        val compositionController = DocumentInputController(compositionSession)
        assertNull(compositionController.applyTextChange(
            "beforeに", EditorTextRange(7, 7), composing = true,
            compositionRange = EditorTextRange(6, 7),
        ))
        assertEquals("before\n\uFFFC\nに", DocumentTextIndex(compositionController.compositionPreviewDocument!!).text)
        assertEquals("before\n\uFFFC", DocumentTextIndex(compositionSession.snapshot.document).text)
        assertIs<DispatchResult.Applied>(compositionController.applyTextChange(
            "before日本", EditorTextRange(8, 8), composing = false,
        ))
        assertEquals("before\n\uFFFC\n日本", DocumentTextIndex(compositionSession.snapshot.document).text)
        assertEquals("before", (compositionSession.snapshot.document.blocks.first() as ParagraphNode)
            .content.filterIsInstance<TextNode>().single().text)
        assertEquals(1L, compositionSession.snapshot.revision)
        compositionController.dispose()
    }

    @Test
    fun localRangeFastPathStillRejectsUnsupportedMarksAndMalformedUtf16() {
        val source = RichTextDocument(DocumentId("local-validation"), listOf(
            ParagraphNode(first, listOf(TextNode("text"))),
        ))
        val session = EditorSession.create(source, selection = EditorSelection.Range(
            DocumentPoint.Text(first, 4), DocumentPoint.Text(first, 4),
        ))
        val before = session.snapshot

        assertIs<DispatchResult.Rejected>(session.dispatch(EditorCommand.ReplaceDocumentRange(
            "x", DocumentPoint.Text(first, 4), DocumentPoint.Text(first, 4),
            marks = listOf(ExtensionMark(TypeId("test:unsupported-mark"))),
        )))
        assertEquals(before.document, session.snapshot.document)
        assertEquals(before.revision, session.snapshot.revision)

        assertIs<DispatchResult.Rejected>(session.dispatch(EditorCommand.ReplaceDocumentRange(
            "\uD800", DocumentPoint.Text(first, 4), DocumentPoint.Text(first, 4),
        )))
        assertEquals("text", DocumentTextIndex(session.snapshot.document).text)
        assertEquals(before.revision, session.snapshot.revision)
    }

    @Test
    fun sameBlockNewlinesSplitParagraphButStayInlineInCodeBlock() {
        val paragraphSession = EditorSession.create(
            RichTextDocument(DocumentId("paragraph-newline"), listOf(
                ParagraphNode(first, listOf(TextNode("ab"))),
            )),
            selection = EditorSelection.Range(DocumentPoint.Text(first, 1), DocumentPoint.Text(first, 1)),
        )
        assertIs<DispatchResult.Applied>(paragraphSession.dispatch(EditorCommand.ReplaceDocumentRange(
            "x\ny", DocumentPoint.Text(first, 1), DocumentPoint.Text(first, 1),
        )))
        assertEquals("ax\nyb", DocumentTextIndex(paragraphSession.snapshot.document).text)
        assertEquals(2, paragraphSession.snapshot.document.blocks.size)

        val codeId = NodeId("code-newline")
        val codeSession = EditorSession.create(
            RichTextDocument(DocumentId("code-newline"), listOf(
                CodeBlockNode(codeId, listOf(TextNode("ab"))),
            )),
            selection = EditorSelection.Range(DocumentPoint.Text(codeId, 1), DocumentPoint.Text(codeId, 1)),
        )
        assertIs<DispatchResult.Applied>(codeSession.dispatch(EditorCommand.ReplaceDocumentRange(
            "x\ny", DocumentPoint.Text(codeId, 1), DocumentPoint.Text(codeId, 1),
        )))
        assertEquals("ax\nyb", DocumentTextIndex(codeSession.snapshot.document).text)
        assertEquals(1, codeSession.snapshot.document.blocks.size)
        assertIs<CodeBlockNode>(codeSession.snapshot.document.blocks.single())
    }

    @Test
    fun atomicCommandCommitsAllMutationsAsOneUndoStepAndRollsBackRejection() {
        val session = EditorSession.create(document())
        val result = session.dispatch(EditorCommand.Atomic(listOf(
            EditorCommand.ReplaceDocumentRange("", DocumentPoint.Text(first, 1), DocumentPoint.Text(second, 1)),
            EditorCommand.SplitBlock(first, 1, NodeId("atomic-split")),
        )))
        assertIs<DispatchResult.Applied>(result)
        assertEquals(1L, session.snapshot.revision)
        val committed = session.snapshot.document
        assertEquals("a\nd", DocumentTextIndex(committed).text)
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.Undo))
        assertEquals(document().blocks, session.snapshot.document.blocks)

        val beforeRejected = session.snapshot
        val rejected = session.dispatch(EditorCommand.Atomic(listOf(
            EditorCommand.ReplaceDocumentRange("X", DocumentPoint.Text(first, 1), DocumentPoint.Text(first, 2)),
            EditorCommand.SetSelection(EditorSelection.All),
        )))
        assertIs<DispatchResult.Rejected>(rejected)
        assertEquals(beforeRejected.document, session.snapshot.document)
        assertEquals(beforeRejected.revision, session.snapshot.revision)
    }

    @Test
    fun atomicFinalSelectionCommitsWithDocumentAndRejectsInvalidOffsetsWithoutMutation() {
        val initialCaret = DocumentPoint.Text(first, 1)
        val initialSelection = EditorSelection.Range(initialCaret, initialCaret)
        val session = EditorSession.create(document(), selection = initialSelection)
        val splitId = NodeId("atomic-selection-split")
        val caret = DocumentPoint.Text(splitId, 1)
        val finalSelection = EditorSelection.Range(caret, caret)

        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.Atomic(
            listOf(EditorCommand.SplitBlock(first, 1, splitId)), finalSelection,
        )))
        assertEquals(1L, session.snapshot.revision)
        assertEquals(finalSelection, session.snapshot.selection)
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.Undo))
        assertEquals(document(), session.snapshot.document)
        assertEquals(initialSelection, session.snapshot.selection)
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.Redo))
        assertEquals(finalSelection, session.snapshot.selection)

        val before = session.snapshot
        val invalid = DocumentPoint.Text(first, 999)
        assertIs<DispatchResult.Rejected>(session.dispatch(EditorCommand.Atomic(
            listOf(EditorCommand.InsertText("x", TextPosition(first, 0))),
            EditorSelection.Range(invalid, invalid),
        )))
        assertEquals(before, session.snapshot)
        session.close()
    }

    @Test
    fun separatorMergeRejectsExtensionDefaultPolicyWithoutPartialDeletion() {
        val extension = TypeId("test:atomic-extension")
        val schema = richTextSchema(SchemaRef("test:atomic-document", 1)) {
            nodes(
                NodeDefinition(BuiltInTypes.document, NodeKind.DOCUMENT, setOf(extension)),
                NodeDefinition(extension, NodeKind.BLOCK, setOf(BuiltInTypes.text)),
                NodeDefinition(BuiltInTypes.text, NodeKind.INLINE),
            )
        }.compile().getOrThrow()
        val start = NodeId("extension-a")
        val end = NodeId("extension-b")
        val source = RichTextDocument(DocumentId("atomic-extension"), schema.ref, DocumentNode(listOf(
            ExtensionTextNode(start, extension, listOf(TextNode("a"))),
            ExtensionTextNode(end, extension, listOf(TextNode("b"))),
        )))
        val session = EditorSession.create(source, schema)

        assertIs<DispatchResult.Rejected>(session.dispatch(EditorCommand.DeleteDocumentRange(
            DocumentPoint.Text(start, 1), DocumentPoint.Text(end, 0),
        )))
        assertEquals(source.blocks, session.snapshot.document.blocks)
        assertEquals(0L, session.snapshot.revision)
    }

    @Test
    fun nestedSiblingRangeDeletesMiddleBlockAndMergesEndpoints() {
        val quote = NodeId("nested-quote")
        val a = NodeId("nested-a")
        val b = NodeId("nested-b")
        val c = NodeId("nested-c")
        val session = EditorSession.create(RichTextDocument(DocumentId("nested-range"), listOf(
            QuoteNode(quote, listOf(
                ParagraphNode(a, listOf(TextNode("ab"))),
                ParagraphNode(b, listOf(TextNode("middle"))),
                ParagraphNode(c, listOf(TextNode("cd"))),
            )),
        )))

        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.ReplaceDocumentRange(
            "", DocumentPoint.Text(a, 1), DocumentPoint.Text(c, 1),
        )))
        val updated = session.snapshot.document.blocks.single() as QuoteNode
        assertEquals(listOf(a), updated.children.map { it.id })
        assertEquals("ad", (updated.children.single() as ParagraphNode).content.filterIsInstance<TextNode>().single().text)
    }

    @Test
    fun canonicalRangeSupportsMarkingAndMarkedCaretInsertion() {
        val session = EditorSession.create(
            RichTextDocument(DocumentId("range-mark"), listOf(ParagraphNode(first, listOf(TextNode("abc"))))),
            selection = EditorSelection.Range(DocumentPoint.Text(first, 1), DocumentPoint.Text(first, 1)),
        )

        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.ToggleMark(Bold)))
        assertEquals(EditorSelection.Range(DocumentPoint.Text(first, 1), DocumentPoint.Text(first, 1)), session.snapshot.selection)
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.InsertText("X")))
        val inserted = session.snapshot.document.textHosts().single().content
            .filterIsInstance<TextNode>().first { it.text.contains('X') }
        assertTrue(inserted.marks.any { it.type == BuiltInTypes.bold })
        assertIs<EditorSelection.Range>(session.snapshot.selection)

        val cross = EditorSession.create(document(), selection = EditorSelection.Range(
            DocumentPoint.Text(first, 1), DocumentPoint.Text(second, 1),
        ))
        assertIs<DispatchResult.Applied>(cross.dispatch(EditorCommand.ToggleMark(Bold)))
        assertIs<EditorSelection.Range>(cross.snapshot.selection)
        val firstMarked = cross.snapshot.document.textHosts().first { it.id == first }.content.filterIsInstance<TextNode>()
        val secondMarked = cross.snapshot.document.textHosts().first { it.id == second }.content.filterIsInstance<TextNode>()
        assertTrue(firstMarked.any { it.text == "b" && it.marks.any { mark -> mark.type == BuiltInTypes.bold } })
        assertTrue(secondMarked.any { it.text == "c" && it.marks.any { mark -> mark.type == BuiltInTypes.bold } })
    }

    @Test
    fun wrapAndSplitListPreserveCanonicalRangeSelection() {
        val textId = NodeId("range-list-text")
        val itemId = NodeId("range-list-item")
        val newItemId = NodeId("range-list-item-split")
        val newBlockId = NodeId("range-list-text-split")
        val session = EditorSession.create(
            RichTextDocument(DocumentId("range-list"), listOf(ParagraphNode(textId, listOf(TextNode("ab"))))),
            selection = EditorSelection.Range(DocumentPoint.Text(textId, 1), DocumentPoint.Text(textId, 1)),
        )

        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.WrapList(
            blockIds = listOf(textId), ordered = false, listId = NodeId("range-list"), itemIds = listOf(itemId),
        )))
        assertEquals(EditorSelection.Range(DocumentPoint.Text(textId, 1), DocumentPoint.Text(textId, 1)), session.snapshot.selection)
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.SplitListItem(
            itemId, textId, newItemId = newItemId, newBlockId = newBlockId,
        )))
        assertEquals(EditorSelection.Range(DocumentPoint.Text(newBlockId, 0), DocumentPoint.Text(newBlockId, 0)), session.snapshot.selection)
    }

    @Test
    fun tableIsAtomicOutsideAndRowMajorInside() {
        val tableId = NodeId("table")
        val left = NodeId("left")
        val right = NodeId("right")
        val table = TableNode(tableId, listOf(TableRow(listOf(
            TableCell(listOf(ParagraphNode(left, listOf(TextNode("A"))))),
            TableCell(listOf(ParagraphNode(right, listOf(TextNode("B"))))),
        ))))
        val session = EditorSession.create(RichTextDocument(DocumentId("table-doc"), listOf(table)))
        assertEquals("\uFFFC", DocumentTextIndex(session.snapshot.document).text)
        assertEquals("A\nB", DocumentTextIndex(session.snapshot.document, tableId).text)
        val result = session.dispatch(EditorCommand.ReplaceDocumentRange(
            "X", DocumentPoint.Text(left, 1), DocumentPoint.Text(right, 0),
        ))
        assertIs<DispatchResult.Applied>(result)
        assertEquals("AX\nB", DocumentTextIndex(session.snapshot.document, tableId).text)
    }

    @Test
    fun crossTableSelectionsNormalizeToAtomicEdgesAndKeepDirection() {
        val tableA = NodeId("table-a")
        val tableB = NodeId("table-b")
        val cellA = NodeId("cell-a-text")
        val cellB = NodeId("cell-b-text")
        fun table(id: NodeId, blockId: NodeId): TableNode = TableNode(id, listOf(TableRow(listOf(
            TableCell(listOf(ParagraphNode(blockId, listOf(TextNode("x"))))),
        ))))
        val session = EditorSession.create(RichTextDocument(
            DocumentId("cross-table"), listOf(table(tableA, cellA), table(tableB, cellB)),
        ))

        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.SetSelection(EditorSelection.Range(
            DocumentPoint.Text(cellA, 1), DocumentPoint.Text(cellB, 0),
        ))))
        val forward = EditorSelection.Range(
            DocumentPoint.Text(cellA, 1), DocumentPoint.Text(cellB, 0),
        )
        assertEquals(forward, session.snapshot.selection)
        assertEquals(EditorSelection.Range(
            DocumentPoint.NodeBoundary(tableA, DocumentPoint.Edge.BEFORE),
            DocumentPoint.NodeBoundary(tableB, DocumentPoint.Edge.AFTER),
        ), normalizeDocumentSelection(session.snapshot.document, forward))

        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.SetSelection(EditorSelection.Range(
            DocumentPoint.Text(cellB, 0), DocumentPoint.Text(cellA, 1),
        ))))
        val backward = EditorSelection.Range(
            DocumentPoint.Text(cellB, 0), DocumentPoint.Text(cellA, 1),
        )
        assertEquals(backward, session.snapshot.selection)
        assertEquals(EditorSelection.Range(
            DocumentPoint.NodeBoundary(tableB, DocumentPoint.Edge.AFTER),
            DocumentPoint.NodeBoundary(tableA, DocumentPoint.Edge.BEFORE),
        ), normalizeDocumentSelection(session.snapshot.document, backward))
    }

    @Test
    fun invalidCellOffsetCannotBeHiddenByCrossTableNormalization() {
        val tableId = NodeId("invalid-table")
        val cellText = NodeId("invalid-cell-text")
        val outside = NodeId("outside")
        val session = EditorSession.create(RichTextDocument(DocumentId("invalid-point"), listOf(
            TableNode(tableId, listOf(TableRow(listOf(TableCell(listOf(
                ParagraphNode(cellText, listOf(TextNode("x"))),
            )))))),
            ParagraphNode(outside, listOf(TextNode("y"))),
        )))

        assertIs<DispatchResult.Rejected>(session.dispatch(EditorCommand.SetSelection(EditorSelection.Range(
            DocumentPoint.Text(cellText, 8), DocumentPoint.Text(outside, 0),
        ))))
        assertEquals(EditorSelection.All, session.snapshot.selection)
    }

    @Test
    fun compositionWaitsForCommitAndStaysInOneBlock() {
        val session = EditorSession.create(RichTextDocument(
            DocumentId("ime"), listOf(ParagraphNode(first, listOf(TextNode("one")))),
        ))
        val controller = DocumentInputController(session)
        assertNull(controller.applyTextChange("oneに", EditorTextRange(4, 4), composing = true))
        assertEquals("one", DocumentTextIndex(session.snapshot.document).text)
        assertTrue(controller.isComposing)
        assertIs<DispatchResult.Applied>(controller.applyTextChange(
            "one日本", EditorTextRange(5, 5), composing = false,
        ))
        assertEquals("one日本", DocumentTextIndex(session.snapshot.document).text)
        controller.dispose()
    }

    @Test
    fun blockInputAdapterProjectsLocalCompositionIntoDocument() {
        val session = EditorSession.create(document())
        val controller = DocumentInputController(session)
        assertNull(controller.applyBlockTextChange(
            second, "c日", EditorTextRange(2, 2), composing = true,
        ))
        assertEquals("ab\n\uFFFC\ncd", DocumentTextIndex(session.snapshot.document).text)
        assertEquals("c日", controller.text)
        assertIs<DispatchResult.Applied>(controller.applyBlockTextChange(
            second, "c日本", EditorTextRange(3, 3), composing = false,
        ))
        assertEquals("ab\n\uFFFC\nc日本", DocumentTextIndex(session.snapshot.document).text)
        controller.dispose()
    }

    @Test
    fun rootInputControllerCanActivateTextInsideATable() {
        val tableId = NodeId("input-table")
        val cellText = NodeId("input-cell-text")
        val session = EditorSession.create(RichTextDocument(DocumentId("input-table-doc"), listOf(
            TableNode(tableId, listOf(TableRow(listOf(TableCell(listOf(
                ParagraphNode(cellText, listOf(TextNode("cell"))),
            )))))),
        )))
        val controller = DocumentInputController(session)

        assertEquals(cellText, controller.activeBlockId)
        assertTrue(controller.setActiveBlock(cellText))
        assertIs<DispatchResult.Applied>(controller.applyTextChange("cell!", EditorTextRange(5, 5), composing = false))
        assertEquals("cell!", DocumentTextIndex(session.snapshot.document, tableId).text)
        controller.dispose()
    }

    @Test
    fun collapsingToggleMovesInputWindowAwayFromHiddenChild() {
        val toggleId = NodeId("visible-toggle")
        val childId = NodeId("hidden-child")
        val session = EditorSession.create(
            RichTextDocument(DocumentId("toggle-input"), listOf(ToggleNode(
                toggleId,
                listOf(TextNode("title")),
                children = listOf(ParagraphNode(childId, listOf(TextNode("inside")))),
                expanded = true,
            ))),
            selection = EditorSelection.Range(DocumentPoint.Text(childId, 2), DocumentPoint.Text(childId, 2)),
        )
        val controller = DocumentInputController(session)
        assertEquals(childId, controller.activeBlockId)

        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.ToggleToggle(toggleId)))

        assertTrue(controller.activeBlockId != childId)
        assertTrue(controller.activeBlockId in session.snapshot.document.visibleTextHostIds())
        controller.dispose()
    }

    @Test
    fun backwardLocalSelectionRoundTripsThroughTheDocumentRange() {
        val session = EditorSession.create(
            RichTextDocument(DocumentId("reverse"), listOf(ParagraphNode(first, listOf(TextNode("abcd"))))),
            selection = EditorSelection.Range(DocumentPoint.Text(first, 3), DocumentPoint.Text(first, 1)),
        )
        val controller = DocumentInputController(session)
        assertEquals(EditorTextRange(1, 3, backward = true), controller.selection)
        assertIs<DispatchResult.Applied>(controller.setSelection(controller.selection))
        assertEquals(EditorSelection.Range(DocumentPoint.Text(first, 3), DocumentPoint.Text(first, 1)), session.snapshot.selection)
        controller.dispose()
    }

    @Test
    fun crossBlockTypingAndCompositionReplaceOneCanonicalRange() {
        val source = document()
        val selection = EditorSelection.Range(DocumentPoint.Text(first, 1), DocumentPoint.Text(second, 1))
        val session = EditorSession.create(source, selection = selection)
        val controller = DocumentInputController(session)
        assertTrue(controller.setActiveBlock(first))
        assertIs<DispatchResult.Applied>(controller.applyTextChange("aXb", EditorTextRange(2, 2), composing = false))
        assertEquals("aXd", DocumentTextIndex(session.snapshot.document).text)
        assertEquals(1L, session.snapshot.revision)
        controller.dispose()

        val compositionSession = EditorSession.create(source, selection = selection)
        val compositionController = DocumentInputController(compositionSession)
        assertTrue(compositionController.setActiveBlock(first))
        assertNull(compositionController.applyTextChange(
            "aXb", EditorTextRange(2, 2), composing = true,
            compositionRange = EditorTextRange(1, 2),
        ))
        assertEquals("ab\n\uFFFC\ncd", DocumentTextIndex(compositionSession.snapshot.document).text)
        assertEquals("aXb", compositionController.text)
        assertEquals(EditorTextRange(1, 2), compositionController.compositionRange)
        assertEquals(selection, compositionController.compositionTarget)
        assertEquals("aXd", compositionController.compositionPreviewDocument?.let(::DocumentTextIndex)?.text)
        assertEquals("ab\n\uFFFC\ncd", DocumentTextIndex(compositionSession.snapshot.document).text)
        assertIs<DispatchResult.Applied>(compositionController.applyTextChange(
            "aXb", EditorTextRange(2, 2), composing = false,
        ))
        assertEquals("aXd", DocumentTextIndex(compositionSession.snapshot.document).text)
        assertEquals(1L, compositionSession.snapshot.revision)
        compositionController.dispose()
    }

    @Test
    fun cancelCompositionRestoresCanonicalTextAndClearsTransientTarget() {
        val session = EditorSession.create(RichTextDocument(
            DocumentId("cancel-ime"), listOf(ParagraphNode(first, listOf(TextNode("hello")))),
        ))
        val controller = DocumentInputController(session)
        assertNull(controller.applyTextChange(
            "hello日", EditorTextRange(6, 6), composing = true,
            compositionRange = EditorTextRange(5, 6),
        ))

        controller.cancelComposition()

        assertEquals("hello", controller.text)
        assertEquals(null, controller.compositionRange)
        assertEquals(null, controller.compositionTarget)
        assertTrue(!controller.isComposing)
        assertEquals(0L, session.snapshot.revision)
        controller.dispose()
    }

    @Test
    fun externalDocumentEditCancelsCompositionBeforeStalePreviewCanCommit() {
        val session = EditorSession.create(
            document(),
            selection = EditorSelection.Range(DocumentPoint.Text(first, 1), DocumentPoint.Text(first, 1)),
        )
        val controller = DocumentInputController(session)
        assertNull(controller.applyTextChange("a日b", EditorTextRange(2, 2), composing = true))
        assertTrue(controller.isComposing)

        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.ReplaceDocumentRange(
            "X", DocumentPoint.Text(second, 1), DocumentPoint.Text(second, 1),
        )))

        assertFalse(controller.isComposing)
        assertNull(controller.compositionTarget)
        assertNull(controller.compositionPreviewDocument)
        assertEquals(second, controller.activeBlockId)
        assertEquals("cXd", controller.text)
        controller.dispose()
    }

    @Test
    fun externalPointerSelectionCancelsCompositionAndFollowsNewCanonicalHost() {
        val session = EditorSession.create(
            document(),
            selection = EditorSelection.Range(DocumentPoint.Text(first, 1), DocumentPoint.Text(first, 1)),
        )
        val controller = DocumentInputController(session)
        assertNull(controller.applyTextChange("a日b", EditorTextRange(2, 2), composing = true))

        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.SetSelection(EditorSelection.Range(
            DocumentPoint.Text(second, 2), DocumentPoint.Text(second, 1),
        ))))

        assertFalse(controller.isComposing)
        assertNull(controller.compositionPreviewDocument)
        assertEquals(second, controller.activeBlockId)
        assertEquals("cd", controller.text)
        assertEquals(EditorTextRange(1, 2, backward = true), controller.selection)
        controller.dispose()
    }

    @Test
    fun sameBlockCompositionCommitsItsExactReplacementDelta() {
        val block = NodeId("replace-composition")
        val session = EditorSession.create(
            RichTextDocument(DocumentId("replace-composition-doc"), listOf(ParagraphNode(block, listOf(TextNode("abc"))))),
            selection = EditorSelection.Range(DocumentPoint.Text(block, 1), DocumentPoint.Text(block, 1)),
        )
        val controller = DocumentInputController(session)

        assertNull(controller.applyTextChange(
            "a日c", EditorTextRange(2, 2), composing = true,
            compositionRange = EditorTextRange(1, 2),
        ))
        assertIs<DispatchResult.Applied>(controller.applyTextChange(
            "a日c", EditorTextRange(2, 2), composing = false,
        ))
        assertEquals("a日c", DocumentTextIndex(session.snapshot.document).text)
        assertEquals(EditorSelection.Range(DocumentPoint.Text(block, 2), DocumentPoint.Text(block, 2)), session.snapshot.selection)
        controller.dispose()
    }

    @Test
    fun documentInputRejectsUtf16InteriorBoundaries() {
        val block = NodeId("utf16")
        val session = EditorSession.create(RichTextDocument(
            DocumentId("utf16-doc"), listOf(ParagraphNode(block, listOf(TextNode("A😀B")))),
        ))
        val controller = DocumentInputController(session)

        assertIs<DispatchResult.Rejected>(controller.setSelection(EditorTextRange(2, 2)))
        assertIs<DispatchResult.Rejected>(controller.applyTextChange("A😁B", EditorTextRange(2, 2), composing = false))
        assertEquals("A😀B", controller.text)
        assertEquals("A😀B", DocumentTextIndex(session.snapshot.document).text)
        controller.dispose()
    }

    @Test
    fun documentInputReplacesWholeSurrogatePairsDespiteSharedCodeUnits() {
        val block = NodeId("emoji-edit")
        val session = EditorSession.create(RichTextDocument(
            DocumentId("emoji-edit-doc"), listOf(ParagraphNode(block, listOf(TextNode("A😀B")))),
        ))
        val controller = DocumentInputController(session)

        assertIs<DispatchResult.Applied>(controller.applyTextChange("A😁B", EditorTextRange(3, 3), composing = false))
        assertEquals("A😁B", DocumentTextIndex(session.snapshot.document).text)
        val sameLowUnitDifferentHighUnit = "A\uD83E\uDE01B"
        assertIs<DispatchResult.Applied>(controller.applyTextChange(
            sameLowUnitDifferentHighUnit, EditorTextRange(3, 3), composing = false,
        ))
        assertEquals(sameLowUnitDifferentHighUnit, DocumentTextIndex(session.snapshot.document).text)
        controller.dispose()
    }

    @Test
    fun extensionTextSplitsAndMergesAccordingToPolicy() {
        val extension = TypeId("test:editable")
        val schema = richTextSchema(SchemaRef("test:document", 1)) {
            nodes(
                NodeDefinition(BuiltInTypes.document, NodeKind.DOCUMENT, setOf(extension, BuiltInTypes.paragraph)),
                NodeDefinition(extension, NodeKind.BLOCK, setOf(BuiltInTypes.text)),
                NodeDefinition(BuiltInTypes.paragraph, NodeKind.BLOCK, setOf(BuiltInTypes.text)),
                NodeDefinition(BuiltInTypes.text, NodeKind.INLINE),
            )
        }.compile().getOrThrow()
        val source = RichTextDocument(
            DocumentId("extension"), schema.ref,
            DocumentNode(listOf(ExtensionTextNode(
                first, extension, listOf(TextNode("abcd")),
                splitPolicy = ExtensionSplitPolicy.SAME_TYPE,
                mergePolicy = ExtensionMergePolicy.SAME_TYPE,
            ))),
        )
        val session = EditorSession.create(source, schema)
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.SplitBlock(first, 2, second)))
        assertEquals(listOf("ab", "cd"), session.snapshot.document.textHosts().map { it.text })
        assertTrue(session.snapshot.document.blocks.all { it is ExtensionTextNode })
        assertIs<DispatchResult.Applied>(session.dispatch(EditorCommand.MergeBlock(first, second)))
        assertEquals("abcd", session.snapshot.document.textHosts().single().text)

        val rejecting = source.copy(root = DocumentNode(listOf(
            ExtensionTextNode(first, extension, listOf(TextNode("ab")), splitPolicy = ExtensionSplitPolicy.REJECT),
        )))
        val rejected = EditorSession.create(rejecting, schema).dispatch(EditorCommand.SplitBlock(first, 1, second))
        assertIs<DispatchResult.Rejected>(rejected)

        val defaultRejecting = source.copy(root = DocumentNode(listOf(
            ExtensionTextNode(first, extension, listOf(TextNode("ab"))),
            ExtensionTextNode(second, extension, listOf(TextNode("cd"))),
        )))
        val defaultSession = EditorSession.create(defaultRejecting, schema)
        assertIs<DispatchResult.Rejected>(defaultSession.dispatch(EditorCommand.SplitBlock(first, 1, NodeId("default-split"))))
        assertIs<DispatchResult.Rejected>(defaultSession.dispatch(EditorCommand.MergeBlock(first, second)))

        val paragraphSplit = source.copy(root = DocumentNode(listOf(
            ExtensionTextNode(first, extension, listOf(TextNode("ab")), splitPolicy = ExtensionSplitPolicy.PARAGRAPH),
        )))
        val paragraphSession = EditorSession.create(paragraphSplit, schema)
        assertIs<DispatchResult.Applied>(paragraphSession.dispatch(EditorCommand.SplitBlock(first, 1, second)))
        assertIs<ParagraphNode>(paragraphSession.snapshot.document.blocks[1])

        val noMerge = source.copy(root = DocumentNode(listOf(
            ExtensionTextNode(first, extension, listOf(TextNode("a")), mergePolicy = ExtensionMergePolicy.REJECT),
            ExtensionTextNode(second, extension, listOf(TextNode("b"))),
        )))
        assertIs<DispatchResult.Rejected>(EditorSession.create(noMerge, schema).dispatch(EditorCommand.MergeBlock(first, second)))
    }
}
