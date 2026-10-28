package dev.methode.editor.compose

import dev.methode.editor.core.DocumentId
import dev.methode.editor.core.EditorCommand
import dev.methode.editor.core.EditorSelection
import dev.methode.editor.core.EditorSession
import dev.methode.editor.core.NodeId
import dev.methode.editor.core.ParagraphNode
import dev.methode.editor.core.RichTextDocument
import dev.methode.editor.core.TextNode
import dev.methode.editor.core.TextPosition
import kotlin.system.measureNanoTime
import kotlin.test.Test
import kotlin.test.assertTrue

class MethodeEditorAdapterPerformanceTest {
    @Test
    fun localTextInputThroughComposeStateP95StaysWithinTwentyMilliseconds() {
        val target = NodeId("adapter-block-500")
        val position = TextPosition(target, 0)
        val document = RichTextDocument(
            DocumentId("compose-adapter-performance"),
            List(1_000) { index ->
                ParagraphNode(NodeId("adapter-block-$index"), listOf(TextNode("a")))
            },
        )
        val session = EditorSession.create(
            document,
            selection = EditorSelection.Text(position, TextPosition(target, 1)),
        )
        val state = MethodeEditorState(session)

        repeat(20) { index ->
            state.dispatch(EditorCommand.ReplaceText(if (index % 2 == 0) "b" else "a", position, TextPosition(target, 1)))
        }
        val samples = LongArray(101) { index ->
            measureNanoTime {
                state.dispatch(EditorCommand.ReplaceText(if (index % 2 == 0) "b" else "a", position, TextPosition(target, 1)))
            }
        }.sorted()
        state.dispose()
        session.close()

        val p95 = samples[(samples.size * 95 + 99) / 100 - 1]
        assertTrue(
            p95 <= 20_000_000,
            "Compose adapter local text input p95 was ${p95 / 1_000_000.0} ms; budget is 20 ms",
        )
    }
}
