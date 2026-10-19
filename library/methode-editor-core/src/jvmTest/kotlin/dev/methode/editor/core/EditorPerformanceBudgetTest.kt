package dev.methode.editor.core

import kotlin.math.ceil
import kotlin.system.measureNanoTime
import kotlin.test.Test
import kotlin.test.assertTrue

class EditorPerformanceBudgetTest {
    @Test
    fun activeBlockEditP95StaysWithinFiveMilliseconds() {
        val blockId = NodeId("block-500")
        val document = RichTextDocument(
            DocumentId("performance-budget"),
            List(1_000) { index ->
                ParagraphNode(NodeId("block-$index"), listOf(TextNode("text")))
            },
        )
        val position = TextPosition(blockId, 4)
        val session = EditorSession.create(
            document,
            selection = EditorSelection.Text(position, position),
        )

        repeat(20) {
            session.dispatch(EditorCommand.InsertText("x", position))
            session.dispatch(EditorCommand.Undo)
        }
        val samples = LongArray(101) {
            val elapsed = measureNanoTime {
                session.dispatch(EditorCommand.InsertText("x", position))
            }
            session.dispatch(EditorCommand.Undo)
            elapsed
        }.sorted()
        session.close()

        val p95 = samples[(samples.size * 95 + 99) / 100 - 1]
        assertTrue(
            p95 <= 5_000_000,
            "active block edit p95 was ${p95 / 1_000_000.0} ms; budget is 5 ms",
        )
    }

    @Test
    fun canonicalRangeBlockInputEditP95StaysWithinFiveMilliseconds() {
        val blockId = NodeId("block-500")
        val document = RichTextDocument(
            DocumentId("range-performance-budget"),
            List(1_000) { index -> ParagraphNode(NodeId("block-$index"), listOf(TextNode("text"))) },
        )
        val session = EditorSession.create(
            document,
            selection = EditorSelection.Range(DocumentPoint.Text(blockId, 4), DocumentPoint.Text(blockId, 4)),
        )
        val controller = DocumentInputController(session)

        repeat(20) {
            controller.applyTextChange(controller.text + "x", EditorTextRange(5, 5), composing = false)
            session.dispatch(EditorCommand.Undo)
        }
        val samples = LongArray(101) {
            val next = controller.text + "x"
            val elapsed = measureNanoTime {
                controller.applyTextChange(next, EditorTextRange(next.length, next.length), composing = false)
            }
            session.dispatch(EditorCommand.Undo)
            elapsed
        }.sorted()
        controller.dispose()
        session.close()

        val p95 = samples[ceil(samples.size * 0.95).toInt() - 1]
        assertTrue(
            p95 <= 5_000_000,
            "canonical Range active-block edit p95 was ${p95 / 1_000_000.0} ms; budget is 5 ms",
        )
    }
}
