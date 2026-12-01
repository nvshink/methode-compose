package dev.methode.editor.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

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
    fun hostProjectionPreservesReverseLocalSelectionAndCrossHostBounds() {
        val first = NodeId("selection-first")
        val second = NodeId("selection-second")
        val localController = EditorTextController(EditorSession.create(
            document(first, "hello"),
            selection = EditorSelection.Text(TextPosition(first, 4), TextPosition(first, 1)),
        ))
        assertEquals(EditorTextRange(1, 4, backward = true), localController.host(first)?.selection)
        assertEquals(EditorTextRange(1, 4, backward = true), localController.hosts.single().selection)
        localController.dispose()

        val crossController = EditorTextController(EditorSession.create(
            document(first, "abcd", second, "efgh"),
            selection = EditorSelection.Text(TextPosition(second, 3), TextPosition(first, 1)),
        ))
        assertEquals(EditorTextRange(1, 4), crossController.host(first)?.selection)
        assertEquals(EditorTextRange(0, 3), crossController.host(second)?.selection)
        assertEquals(listOf(EditorTextRange(1, 4), EditorTextRange(0, 3)), crossController.hosts.map { it.selection })
        crossController.dispose()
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
        assertEquals("one", controller.snapshot.document.textHosts().first().text)
        assertEquals("oneに", controller.host(id)?.text)

        controller.applyTextChange(id, "oneに", EditorTextRange(4, 4), composing = false)
        assertEquals("oneに", controller.snapshot.document.textHosts().first().text)
        controller.dispose()
    }

    @Test
    fun blockInputWaitsForImeCommit() {
        val id = NodeId("heading")
        val controller = controller(document(id, ""), id)

        assertNull(controller.applyTextChange(id, "#", EditorTextRange(1, 1), composing = true))
        assertNull(controller.applyTextChange(id, "##", EditorTextRange(2, 2), composing = true))
        assertNull(controller.applyTextChange(id, "###", EditorTextRange(3, 3), composing = true))
        assertNull(controller.applyTextChange(id, "### ", EditorTextRange(4, 4), composing = true))
        assertTrue(controller.snapshot.document.contentBlocks.isEmpty())
        controller.applyTextChange(id, "### ", EditorTextRange(4, 4), composing = false)

        val heading = controller.snapshot.document.contentBlocks.single() as HeadingNode
        assertEquals(3, heading.level)
        assertEquals("", controller.host(id)?.text)
        controller.dispose()
    }

    @Test
    fun realtimeLinkRulePreservesMarkedText() {
        val id = NodeId("p")
        val controller = controller(document(id, ""), id)

        controller.applyTextChange(id, "[site](https://example.com)", EditorTextRange(27, 27), composing = false)

        val content = (controller.snapshot.document.contentBlocks.single() as ParagraphNode).content
        assertEquals(listOf(TextNode("site", listOf(Link("https://example.com")))), content)
        controller.dispose()
    }

    @Test
    fun blockInputRulesConvertHeadingsAndListsOnSpace() {
        (1..6).forEach { level ->
            val id = NodeId("heading-$level")
            val controller = controller(document(id, ""), id)
            val text = "#".repeat(level) + " "

            controller.applyTextChange(id, text, EditorTextRange(text.length, text.length), composing = false)

            val heading = controller.snapshot.document.contentBlocks.single() as HeadingNode
            assertEquals(level, heading.level)
            assertEquals("", controller.host(id)?.text)
            controller.dispose()
        }

        listOf("1. " to true, "* " to false).forEachIndexed { index, (text, ordered) ->
            val id = NodeId("list-$index")
            val controller = controller(document(id, ""), id)

            controller.applyTextChange(id, text, EditorTextRange(text.length, text.length), composing = false)

            val block = controller.snapshot.document.contentBlocks.single()
            assertEquals(if (ordered) OrderedListNode::class else BulletListNode::class, block::class)
            assertEquals("", controller.host(id)?.text)
            controller.dispose()
        }
    }

    @Test
    fun notionBlockRulesConvertEveryTextHostType() {
        val cases = listOf(
            Triple("[] item", TodoNode::class, "item"),
            Triple("> item", QuoteNode::class, "item"),
            Triple("\" item", QuoteNode::class, "item"),
        )
        cases.forEachIndexed { index, (input, expected, expectedText) ->
            val id = NodeId("notion-source-$index")
            val controller = controller(document(id, ""), id)
            controller.applyTextChange(id, input, EditorTextRange(input.length, input.length), composing = false)
            assertEquals(expected, controller.snapshot.document.contentBlocks.single()::class)
            val hostId = if (expected == QuoteNode::class) NodeId("${id.value}-content") else id
            assertEquals(expectedText, controller.host(hostId)?.text)
            controller.dispose()
        }

        val nestedId = NodeId("nested-input")
        val list = BulletListNode(
            NodeId("nested-list"),
            listOf(ListItemNode(NodeId("nested-item"), listOf(ParagraphNode(nestedId)))),
        )
        val nestedController = controller(RichTextDocument(DocumentId("nested"), listOf(list)), nestedId)
        nestedController.applyTextChange(nestedId, "### nested", EditorTextRange(10, 10), composing = false)
        val nestedBlock = (nestedController.snapshot.document.contentBlocks.single() as BulletListNode).items.single().content.single()
        assertTrue(nestedBlock is HeadingNode && nestedBlock.level == 3)
        nestedController.dispose()
    }

    @Test
    fun dividerRuleRequiresExactMarkerAndRemovesItsTextHost() {
        val id = NodeId("divider")
        val controller = controller(document(id, ""), id)
        controller.applyTextChange(id, "---", EditorTextRange(3, 3), composing = false)
        assertTrue(controller.snapshot.document.contentBlocks.single() is DividerNode)
        assertTrue(controller.snapshot.document.textHosts().none { it.id == id })
        controller.dispose()

        val nonMatchId = NodeId("not-divider")
        val nonMatch = controller(document(nonMatchId, ""), nonMatchId)
        nonMatch.applyTextChange(nonMatchId, "---x", EditorTextRange(4, 4), composing = false)
        assertTrue(nonMatch.snapshot.document.contentBlocks.single() is ParagraphNode)
        assertEquals("---x", nonMatch.host(nonMatchId)?.text)
        nonMatch.dispose()
    }

    @Test
    fun blockInputRemovesMarkerAndKeepsCaretRelativeToTheMarker() {
        listOf(
            "# Title" to 0,
            "* item" to 0,
            "1. item" to 0,
        ).forEachIndexed { index, (input, expectedCaret) ->
            val id = NodeId("marker-caret-$index")
            val initialText = if (input.startsWith("#")) "Title" else "item"
            val prefixLength = input.indexOf(' ') + 1
            val controller = EditorTextController(
                EditorSession.create(document(id, initialText), selection = caret(id, 0)),
            )

            controller.applyTextChange(
                id,
                input,
                EditorTextRange(prefixLength, prefixLength),
                composing = false,
            )

            assertEquals(input.substring(prefixLength), controller.host(id)?.text)
            assertEquals(EditorTextRange(expectedCaret, expectedCaret), controller.host(id)?.selection)
            controller.dispose()
        }
    }

    @Test
    fun blockInputConversionSharesUndoBoundaryWithInput() {
        val id = NodeId("heading")
        val controller = controller(document(id, ""), id)

        controller.applyTextChange(id, "# ", EditorTextRange(2, 2), composing = false)
        assertTrue(controller.snapshot.document.contentBlocks.single() is HeadingNode)

        controller.dispatch(EditorCommand.Undo)
        assertTrue(controller.snapshot.document.blocks.single() is ParagraphNode)
        assertEquals("", controller.host(id)?.text)
        controller.dispose()
    }

    @Test
    fun syntaxModeAndInlineMarkersPreserveSession() {
        val id = NodeId("inline")
        val controller = controller(document(id, "prefix **bold*"), id)
        controller.syntaxMode = EditorSyntaxMode.DISABLED
        controller.applyTextChange(id, "prefix **bold**", EditorTextRange(15, 15), composing = false)
        assertEquals("prefix **bold**", controller.host(id)?.text)
        controller.syntaxMode = EditorSyntaxMode.MARKDOWN
        controller.dispatch(EditorCommand.Undo)
        controller.applyTextChange(id, "prefix **bold**", EditorTextRange(15, 15), composing = false)
        assertEquals(listOf(TextNode("prefix "), TextNode("bold", listOf(Bold))),
            (controller.snapshot.document.blocks.single() as ParagraphNode).content)
        controller.dispatch(EditorCommand.Undo)
        assertEquals("prefix **bold*", controller.host(id)?.text)
        controller.dispose()
    }

    @Test
    fun taskMarkerWorksInOneCommitAndAfterListCreation() {
        for (incremental in listOf(false, true)) {
            val id = NodeId("task-$incremental")
            val controller = controller(document(id, ""), id)
            if (incremental) {
                controller.applyTextChange(id, "- ", EditorTextRange(2, 2), composing = false)
                controller.applyTextChange(id, "[x] ", EditorTextRange(4, 4), composing = false)
            } else {
                controller.applyTextChange(id, "- [x] ", EditorTextRange(6, 6), composing = false)
            }
            val todo = controller.snapshot.document.blocks.single() as TodoNode
            assertTrue(todo.checked)
            controller.dispose()
        }
    }

    @Test
    fun customBlockInputRuleUsesTheSameConversionPipeline() {
        val id = NodeId("custom")
        val customRule = EditorBlockInputRule { text, blockId ->
            if (text.startsWith(":: ")) EditorBlockInputMatch(
                prefix = ":: ",
                command = EditorCommand.SetBlockType(blockId, BuiltInTypes.heading, headingLevel = 3),
            ) else null
        }
        val controller = EditorTextController(
            EditorSession.create(document(id, ""), selection = caret(id, 0)),
            blockInputRules = defaultEditorBlockInputRules() + customRule,
        )

        controller.applyTextChange(id, ":: ", EditorTextRange(3, 3), composing = false)

        val heading = controller.snapshot.document.contentBlocks.single() as HeadingNode
        assertEquals(3, heading.level)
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

private val RichTextDocument.contentBlocks: List<BlockNode>
    get() = blocks.dropLastWhile { it is ParagraphNode && it.content.isEmpty() }
