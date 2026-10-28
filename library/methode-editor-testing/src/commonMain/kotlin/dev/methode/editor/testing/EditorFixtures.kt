package dev.methode.editor.testing

import dev.methode.editor.core.DocumentId
import dev.methode.editor.core.NodeId
import dev.methode.editor.core.ParagraphNode
import dev.methode.editor.core.RichTextDocument
import dev.methode.editor.core.TextNode

/** Creates a single-paragraph document with deterministic IDs for tests. */
public fun testDocument(text: String = "Hello, Methode"): RichTextDocument = RichTextDocument(
    id = DocumentId("test-document"),
    blocks = listOf(ParagraphNode(NodeId("test-block"), listOf(TextNode(text)))),
)
