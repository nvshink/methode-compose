package dev.methode.document.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SchemaSupportTest {
    @Test
    fun `registry resolves latest schema by id`() {
        val first = RichTextDocumentSchema(schemaId = "article", currentVersion = 1)
        val replacement = RichTextDocumentSchema(schemaId = "article", currentVersion = 2)
        val registry = InMemoryDocumentSchemaRegistry(listOf(first))

        registry.register(replacement)

        assertEquals(replacement, registry.resolve("article"))
        assertEquals(1, registry.all().size)
    }

    @Test
    fun `schema normalizes missing root field and version`() {
        val schema = RichTextDocumentSchema(schemaId = "article", currentVersion = 3)
        val document = EditorDocument(
            id = DocumentId("doc-1"),
            schemaId = "legacy",
            schemaVersion = 99,
            fields = emptyMap(),
        )

        val normalized = schema.normalize(document)

        assertEquals("article", normalized.schemaId)
        assertEquals(3, normalized.schemaVersion)
        val body = normalized.fields[FieldKey("body")]
        assertNotNull(body)
        assertIs<RichTextField>(body)
        assertTrue(body.document.blocks.isEmpty())
    }

    @Test
    fun `schema validation rejects missing field and unknown block`() {
        val schema = RichTextDocumentSchema(schemaId = "article")
        val missingField = EditorDocument(
            id = DocumentId("doc-missing"),
            schemaId = "article",
            schemaVersion = 1,
            fields = emptyMap(),
        )
        val unknownBlockDocument = EditorDocument(
            id = DocumentId("doc-unknown"),
            schemaId = "article",
            schemaVersion = 1,
            fields = mapOf(
                FieldKey("body") to RichTextField(
                    FieldKey("body"),
                    RichTextDocument(
                        id = DocumentId("body"),
                        blocks = listOf(
                            UnknownBlockNode(
                                id = NodeId("u1"),
                                originalType = "diagram",
                                rawPayload = DocumentValue.ObjectValue(emptyMap()),
                            ),
                        ),
                    ),
                ),
            ),
        )

        val missingDiagnostics = schema.validate(missingField)
        val unknownDiagnostics = schema.validate(unknownBlockDocument)

        assertTrue(missingDiagnostics.any { it.fieldKey == FieldKey("body") })
        assertTrue(unknownDiagnostics.any { it.nodeId == NodeId("u1") })
    }

    @Test
    fun `available commands are filtered by format capabilities`() {
        val schema = RichTextDocumentSchema(schemaId = "article")
        val document = schema.normalize(
            EditorDocument(
                id = DocumentId("doc-commands"),
                schemaId = "article",
                schemaVersion = 1,
                fields = mapOf(
                    FieldKey("body") to RichTextField(
                        FieldKey("body"),
                        RichTextDocument(
                            id = DocumentId("body"),
                            blocks = listOf(
                                ParagraphNode(
                                    id = NodeId("p1"),
                                    content = textContent("Hello", NodeId("p1:text")),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        )

        val markdownLike = DocumentFormatCapabilities(
            hasRawSource = true,
            supportsSourceMap = true,
            supportsLosslessRoundTrip = false,
            supportsIncrementalDecode = false,
            supportsStructuredEditing = true,
            supportedNodeTypes = setOf("paragraph", "heading"),
        )
        val plainRaw = markdownLike.copy(
            supportsStructuredEditing = false,
            supportedNodeTypes = emptySet(),
        )

        val structuredCommands = schema.availableCommands(document, DocumentSelection(), markdownLike)
        val rawCommands = schema.availableCommands(document, DocumentSelection(), plainRaw)

        assertTrue(structuredCommands.any { it.id == EditorCommands.InsertParagraph.id })
        assertFalse(structuredCommands.any { it.id == EditorCommands.InsertCodeBlock.id })
        assertTrue(rawCommands.isEmpty())
    }
}
