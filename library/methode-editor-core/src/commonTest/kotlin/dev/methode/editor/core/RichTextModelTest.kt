package dev.methode.editor.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class RichTextModelTest {
    @Test
    fun defaultSchemaCompiles() {
        val result = SchemaCompiler.compile(RichTextSchemas.richText)

        assertTrue(result is SchemaCompilationResult.Success)
        assertEquals(SchemaRef("methode:rich-text", 2), result.getOrThrow().ref)
    }

    @Test
    fun invalidSchemaReturnsTypedDiagnostics() {
        val schema = richTextSchema(SchemaId("not-namespaced"), 0) {
            nodes(NodeDefinition(TypeId("vendor:root"), NodeKind.BLOCK, setOf(TypeId("vendor:missing"))))
        }

        val result = SchemaCompiler.compile(schema)
        assertTrue(result is SchemaCompilationResult.Failure)
        assertTrue(result.diagnostics.any { it.code == DiagnosticCode.INVALID_TYPE_ID })
        assertTrue(result.diagnostics.any { it.code == DiagnosticCode.INVALID_VERSION })
        assertTrue(result.diagnostics.any { it.code == DiagnosticCode.MISSING_ROOT })
        assertTrue(result.diagnostics.any { it.code == DiagnosticCode.UNKNOWN_TYPE_REFERENCE })
    }

    @Test
    fun normalizationIsIdempotentAndPreservesIds() {
        val document = RichTextDocument(
            id = DocumentId("doc-1"),
            root = DocumentNode(listOf(
                HeadingNode(
                    id = NodeId("heading-1"),
                    level = 9,
                    content = listOf(
                        TextNode("a", listOf(Bold, Bold)),
                        TextNode("b", listOf(Bold)),
                        TextNode("", listOf(Italic)),
                    ),
                ),
            )),
        )

        val once = DocumentNormalizer.normalize(document).document
        val twice = DocumentNormalizer.normalize(once).document
        assertEquals(once, twice)
        assertEquals(NodeId("heading-1"), (once.blocks.first() as HeadingNode).id)
        assertEquals(6, (once.blocks.first() as HeadingNode).level)
        assertEquals("ab", ((once.blocks.first() as HeadingNode).content.single() as TextNode).text)
        assertTrue(once.blocks.last() is ParagraphNode)
        assertTrue((once.blocks.last() as ParagraphNode).content.isEmpty())
    }

    @Test
    fun normalizationAddsOnlyOneCollisionFreeTrailingParagraph() {
        val document = RichTextDocument(
            DocumentId("doc"),
            listOf(
                ParagraphNode(NodeId("doc-paragraph"), listOf(TextNode("content"))),
            ),
        )

        val normalized = document.normalize().document

        assertEquals(listOf(NodeId("doc-paragraph"), NodeId("doc-paragraph-1")), normalized.blocks.map { it.id })
        assertTrue((normalized.blocks.last() as ParagraphNode).content.isEmpty())
    }

    @Test
    fun wrappersNormalizeToNonEmptyBaseContent() {
        val quoteId = NodeId("quote")
        val tableId = NodeId("table")
        val document = RichTextDocument(
            DocumentId("wrappers"),
            listOf(
                QuoteNode(quoteId),
                TableNode(tableId, listOf(TableRow(listOf(TableCell(), TableCell())))),
            ),
        )

        val once = document.normalize().document
        val twice = once.normalize().document

        assertEquals(once, twice)
        val quote = once.blocks[0] as QuoteNode
        assertEquals(NodeId("quote-paragraph"), quote.children.single().id)
        val table = once.blocks[1] as TableNode
        assertEquals(1, table.rows.size)
        assertEquals(2, table.rows.single().cells.size)
        assertEquals(NodeId("table-r0-c0-paragraph"), table.rows.single().cells[0].blocks.single().id)
        assertEquals(NodeId("table-r0-c1-paragraph"), table.rows.single().cells[1].blocks.single().id)
    }

    @Test
    fun validatorRejectsEmptyAndNestedWrappers() {
        val empty = RichTextDocument(DocumentId("empty"), listOf(QuoteNode(NodeId("quote"))))
        assertFalse(empty.validate().isValid)

        val nestedTable = TableNode(
            NodeId("table"),
            listOf(TableRow(listOf(TableCell(listOf(ParagraphNode(NodeId("p"))))))),
        )
        val nested = RichTextDocument(
            DocumentId("nested"),
            listOf(QuoteNode(NodeId("quote"), listOf(nestedTable))),
        )
        assertTrue(nested.validate().diagnostics.any { it.code == DiagnosticCode.INVALID_CHILD })
    }

    @Test
    fun wrappersAcceptOnlyTheirConfiguredBlockTypes() {
        val quote = QuoteNode(
            NodeId("quote"),
            listOf(
                ParagraphNode(NodeId("quote-p")),
                OrderedListNode(NodeId("quote-ordered")),
                BulletListNode(NodeId("quote-bullet")),
            ),
        )
        val table = TableNode(
            NodeId("table"),
            listOf(TableRow(listOf(TableCell(listOf(
                ParagraphNode(NodeId("table-p")),
                OrderedListNode(NodeId("table-ordered")),
                BulletListNode(NodeId("table-bullet")),
                ToggleNode(NodeId("table-toggle")),
                TodoNode(NodeId("table-todo")),
            ))))),
        )

        assertTrue(RichTextDocument(DocumentId("valid-wrappers"), listOf(quote, table)).validate().isValid)
        assertTrue(
            RichTextDocument(
                DocumentId("invalid-quote"),
                listOf(QuoteNode(NodeId("quote"), listOf(HeadingNode(NodeId("heading"), 1)))),
            ).validate().diagnostics.any { it.code == DiagnosticCode.INVALID_CHILD },
        )
        assertTrue(
            RichTextDocument(
                DocumentId("invalid-table"),
                listOf(TableNode(NodeId("table"), listOf(TableRow(listOf(TableCell(listOf(
                    CodeBlockNode(NodeId("code")),
                ))))))),
            ).validate().diagnostics.any { it.code == DiagnosticCode.INVALID_CHILD },
        )
    }

    @Test
    fun validatorRejectsDuplicateIdsAndPreservesValidUnknownNode() {
        val unknown = UnknownNode(
            id = NodeId("extension-1"),
            type = TypeId("vendor:callout"),
            rawJson = "{\"type\":\"vendor:callout\",\"id\":\"extension-1\"}",
        )
        val document = RichTextDocument(
            id = DocumentId("doc-1"),
            root = DocumentNode(listOf(
                ParagraphNode(NodeId("same"), listOf(TextNode("one"))),
                ParagraphNode(NodeId("same"), listOf(unknown)),
            )),
        )

        val result = SchemaValidator.validate(document)
        assertFalse(result.isValid)
        assertTrue(result.diagnostics.any { it.code == DiagnosticCode.DUPLICATE_NODE_ID })
        assertFalse(result.diagnostics.any { it.code == DiagnosticCode.MALFORMED_UNKNOWN_EXTENSION })
        assertEquals(unknown.rawJson, (document.blocks[1] as ParagraphNode).content.single().let { (it as UnknownNode).rawJson })
    }

    @Test
    fun normalizerAdaptsLegacyBlockUnknownNodeWithoutLosingItsEnvelope() {
        val legacy = UnknownNode(
            NodeId("legacy-block"),
            TypeId("vendor:legacy-block"),
            "{\"id\":\"legacy-block\",\"type\":\"vendor:legacy-block\",\"opaque\":true}",
        )
        val source = RichTextDocument(
            id = DocumentId("legacy-unknown"),
            root = DocumentNode(listOf(legacy)),
        )

        val normalized = DocumentNormalizer.normalize(source, ensureTrailingParagraph = false).document
        val adapted = assertIs<UnknownBlockNode>(normalized.blocks.single())
        assertEquals(legacy.id, adapted.id)
        assertEquals(legacy.type, adapted.type)
        assertEquals(legacy.rawJson, adapted.rawJson)
    }

    @Test
    fun unknownNodeWithMalformedPayloadIsInvalidInsteadOfDropped() {
        val document = RichTextDocument(
            id = DocumentId("doc-1"),
            root = DocumentNode(listOf(
                UnknownNode(NodeId("extension-1"), TypeId("vendor:callout"), "not-json"),
            )),
        )

        val result = SchemaValidator.validate(document)
        assertTrue(result.diagnostics.any { it.code == DiagnosticCode.MALFORMED_UNKNOWN_EXTENSION })
        assertEquals("not-json", (DocumentNormalizer.normalize(document).document.root.content.first() as OpaqueNode).rawJson)
    }
}
