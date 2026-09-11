package dev.methode.collaboration.core

import dev.methode.document.core.DocumentId as CoreDocumentId
import dev.methode.document.core.NodeId
import dev.methode.document.core.ParagraphNode
import dev.methode.document.core.RichTextDocument
import dev.methode.document.core.textContent
import kotlin.test.Test
import kotlin.test.assertEquals

class WorkspaceSyncReducerTest {
    @Test
    fun `document delta carries canonical document mutation`() {
        val document = RichTextDocument(
            id = CoreDocumentId("doc_test"),
            blocks = listOf(
                ParagraphNode(
                    id = NodeId("p1"),
                    content = textContent("One two", NodeId("p1:text")),
                ),
            ),
        )
        val delta = WorkspaceSyncReducer.replaceDocumentDelta(
            workspaceId = WorkspaceId("ws_test"),
            documentId = DocumentId("doc_test"),
            deviceId = DeviceId("dev_test"),
            baseVersion = 0,
            committedAtEpochMs = 1,
            document = document,
            operationId = OperationId("op_test"),
        )

        assertEquals(document, (delta.mutation as DocumentMutation.ReplaceDocument).document)
    }
}
