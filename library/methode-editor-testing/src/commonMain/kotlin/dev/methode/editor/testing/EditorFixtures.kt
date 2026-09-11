package dev.methode.editor.testing

import dev.methode.editor.core.DocumentId
import dev.methode.editor.core.EditorDocument
import dev.methode.editor.core.NodeId
import dev.methode.editor.core.ParagraphBlock

public fun testDocument(text: String = "Hello, Methode"): EditorDocument = EditorDocument(
    id = DocumentId("test-document"),
    blocks = listOf(ParagraphBlock(NodeId("test-block"), text)),
)
