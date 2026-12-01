package dev.methode.release.consumer

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.methode.editor.compose.MethodeEditor
import dev.methode.editor.compose.MethodeEditorState
import dev.methode.editor.core.DocumentId
import dev.methode.editor.core.EditorTextController
import dev.methode.editor.core.NodeId
import dev.methode.editor.core.ParagraphNode
import dev.methode.editor.core.RichTextDocument
import dev.methode.editor.core.TextNode
import dev.methode.editor.format.json.CanonicalJsonFormat
import dev.methode.editor.format.text.PlainTextFormat
import dev.methode.editor.format.markdown.MarkdownFormat
import dev.methode.editor.format.markdown.MarkdownPolicy

/** Compiles the editor composable using the dependencies exported by its artifact. */
@Composable
public fun ConsumerEditor(state: MethodeEditorState, modifier: Modifier = Modifier) {
    MethodeEditor(state, modifier = modifier, contentPadding = PaddingValues(8.dp))
}

/** Compiles against the public surface of every published editor artifact. */
public fun externalConsumerSmoke(): String {
    val document = RichTextDocument(
        DocumentId("consumer"),
        listOf(ParagraphNode(NodeId("p1"), listOf(TextNode("consumer")))),
    )
    val editor = MethodeEditorState(document)
    val controller = EditorTextController(editor.session)
    val markdown = MarkdownFormat.encode(editor.document, policy = MarkdownPolicy()).markdown.orEmpty()
    val result = CanonicalJsonFormat.encode(editor.document) + PlainTextFormat.encode(editor.document) + markdown + controller.host(NodeId("p1"))!!.text
    controller.dispose()
    editor.dispose()
    return result
}
