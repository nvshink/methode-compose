package dev.methode.release.consumer

import dev.methode.editor.compose.MethodeEditorState
import dev.methode.editor.core.DocumentId
import dev.methode.editor.core.EditorTextController
import dev.methode.editor.core.NodeId
import dev.methode.editor.core.ParagraphNode
import dev.methode.editor.core.RichTextDocument
import dev.methode.editor.core.TextNode
import dev.methode.editor.format.json.CanonicalJsonFormat
import dev.methode.editor.format.text.PlainTextFormat

/** Compiles against the public surface of every published editor artifact. */
public fun externalConsumerSmoke(): String {
    val document = RichTextDocument(
        DocumentId("consumer"),
        listOf(ParagraphNode(NodeId("p1"), listOf(TextNode("consumer")))),
    )
    val editor = MethodeEditorState(document)
    val controller = EditorTextController(editor.session)
    val result = CanonicalJsonFormat.encode(editor.document) + PlainTextFormat.encode(editor.document) + controller.host(NodeId("p1"))!!.text
    controller.dispose()
    editor.dispose()
    return result
}
