package dev.methode.editor.core

import kotlin.test.Test
import kotlin.test.assertEquals

class EditorDocumentTest {
    @Test
    fun documentKeepsStableBlockIds() {
        val document = EditorDocument(
            id = DocumentId("doc-1"),
            blocks = listOf(ParagraphBlock(NodeId("block-1"), "Hello")),
        )

        assertEquals(NodeId("block-1"), document.blocks.single().id)
    }
}
