package dev.methode.editor.format.json

import dev.methode.editor.core.Bold
import dev.methode.editor.core.ChipNode
import dev.methode.editor.core.CodeBlockNode
import dev.methode.editor.core.DividerNode
import dev.methode.editor.core.DocumentId
import dev.methode.editor.core.DocumentNode
import dev.methode.editor.core.DiagnosticCode
import dev.methode.editor.core.HeadingNode
import dev.methode.editor.core.Link
import dev.methode.editor.core.NodeId
import dev.methode.editor.core.ParagraphNode
import dev.methode.editor.core.QuoteNode
import dev.methode.editor.core.RichTextDocument
import dev.methode.editor.core.TextNode
import dev.methode.editor.core.TableCell
import dev.methode.editor.core.TableNode
import dev.methode.editor.core.TableRow
import dev.methode.editor.core.TodoNode
import dev.methode.editor.core.ToggleNode
import dev.methode.editor.core.TypeId
import dev.methode.editor.core.UnknownNode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CanonicalJsonFormatTest {
    @Test
    fun exposesVersionedFormatIdentity() {
        assertEquals("methode:canonical-json", CanonicalJsonFormat.id)
        assertEquals(1, CanonicalJsonFormat.version)
    }

    @Test
    fun rejectsUnsupportedCanonicalVersion() {
        val result = CanonicalJsonFormat.decode(
            "{" +
                "\"format\":\"methode-compose-editor\",\"formatVersion\":2," +
                "\"schema\":\"methode:rich-text\",\"schemaVersion\":2,\"documentId\":\"doc\"," +
                "\"root\":{\"type\":\"core:doc\",\"content\":[]}}",
        )

        assertFalse(result.isSuccess)
        assertEquals(DiagnosticCode.INVALID_VERSION, result.diagnostics.single().code)
    }

    @Test
    fun goldenFixtureIsCanonicalAndRoundTrips() {
        val document = RichTextDocument(
            id = DocumentId("doc-1"),
            root = DocumentNode(listOf(
                HeadingNode(NodeId("heading-1"), 2, listOf(TextNode("Title"))),
                ParagraphNode(NodeId("paragraph-1"), listOf(
                    TextNode("Hello ", listOf(Bold)),
                    TextNode("world", listOf(Link("https://example.test", "Example"))),
                )),
            )),
        )
        val expected = "{" +
            "\"format\":\"methode-compose-editor\"," +
            "\"formatVersion\":1," +
            "\"schema\":\"methode:rich-text\"," +
            "\"schemaVersion\":2," +
            "\"documentId\":\"doc-1\"," +
            "\"root\":{" +
            "\"type\":\"core:doc\",\"content\":[" +
            "{\"type\":\"core:heading\",\"id\":\"heading-1\",\"level\":2,\"content\":[{\"type\":\"core:text\",\"text\":\"Title\"}]}" +
            "," +
            "{\"type\":\"core:paragraph\",\"id\":\"paragraph-1\",\"content\":[" +
            "{\"type\":\"core:text\",\"text\":\"Hello \",\"marks\":[{\"type\":\"core:bold\"}]}" +
            "," +
            "{\"type\":\"core:text\",\"text\":\"world\",\"marks\":[{\"type\":\"core:link\",\"href\":\"https://example.test\",\"title\":\"Example\"}]}" +
            "]}" +
            "]}}"

        assertEquals(expected, CanonicalJsonFormat.encode(document))
        val decoded = CanonicalJsonFormat.decode(expected)
        assertTrue(decoded.isSuccess, decoded.diagnostics.joinToString())
        assertEquals(expected, CanonicalJsonFormat.encode(decoded.getOrThrow()))
    }

    @Test
    fun preservesUnknownNodeEnvelope() {
        val source = "{" +
            "\"format\":\"methode-compose-editor\",\"formatVersion\":1," +
            "\"schema\":\"methode:rich-text\",\"schemaVersion\":2,\"documentId\":\"doc\"," +
            "\"root\":{\"type\":\"core:doc\",\"content\":[" +
            "{\"type\":\"vendor:callout\",\"id\":\"callout-1\",\"payload\":{\"tone\":\"info\"}}]}}"

        val decoded = CanonicalJsonFormat.decode(source)
        assertTrue(decoded.isSuccess, decoded.diagnostics.joinToString())
        assertEquals(source, CanonicalJsonFormat.encode(decoded.getOrThrow()))
    }

    @Test
    fun roundTripsCodeBlocksAndChips() {
        val document = RichTextDocument(
            DocumentId("doc"),
            listOf(
                CodeBlockNode(NodeId("code"), listOf(TextNode("println(1)")), language = "kotlin"),
                ParagraphNode(NodeId("p"), listOf(
                    TextNode("Hello "),
                    ChipNode(NodeId("chip"), "@Ada", mapOf("id" to "42"), chipType = TypeId("app:user")),
                )),
            ),
        )

        val encoded = CanonicalJsonFormat.encode(document)
        val decoded = CanonicalJsonFormat.decode(encoded)
        assertTrue(decoded.isSuccess, decoded.diagnostics.joinToString())
        assertEquals(document, decoded.getOrThrow())
    }

    @Test
    fun roundTripsNotionBlocks() {
        val document = RichTextDocument(
            DocumentId("notion"),
            listOf(
                TodoNode(NodeId("todo"), listOf(TextNode("ship")), checked = true),
                ToggleNode(
                    NodeId("toggle"),
                    listOf(TextNode("details")),
                    expanded = false,
                ),
                QuoteNode(
                    NodeId("quote"),
                    listOf(ParagraphNode(NodeId("quoted"), listOf(TextNode("quoted")))),
                ),
                DividerNode(NodeId("divider")),
            ),
        )
        val encoded = CanonicalJsonFormat.encode(document)
        val decoded = CanonicalJsonFormat.decode(encoded)
        assertTrue(decoded.isSuccess, decoded.diagnostics.joinToString())
        assertEquals(document, decoded.getOrThrow())
    }

    @Test
    fun roundTripsQuoteAndTableWrappers() {
        val document = RichTextDocument(
            DocumentId("wrappers"),
            listOf(
                QuoteNode(
                    NodeId("quote"),
                    listOf(
                        ParagraphNode(NodeId("quote-p"), listOf(TextNode("quoted"))),
                        HeadingNode(NodeId("quote-h"), 2, listOf(TextNode("heading"))),
                    ),
                ),
                TableNode(
                    NodeId("table"),
                    listOf(
                        TableRow(listOf(
                            TableCell(listOf(ParagraphNode(NodeId("a"), listOf(TextNode("A"))))),
                            TableCell(listOf(ParagraphNode(NodeId("b"), listOf(TextNode("B"))))),
                        )),
                        TableRow(listOf(
                            TableCell(listOf(ParagraphNode(NodeId("c"), listOf(TextNode("C"))))),
                            TableCell(listOf(ParagraphNode(NodeId("d"), listOf(TextNode("D"))))),
                        )),
                    ),
                ),
            ),
        )

        val encoded = CanonicalJsonFormat.encode(document)
        assertTrue(encoded.contains("\"children\""))
        assertTrue(encoded.contains("\"rows\""))
        assertTrue(encoded.contains("\"blocks\""))
        val decoded = CanonicalJsonFormat.decode(encoded)
        assertTrue(decoded.isSuccess, decoded.diagnostics.joinToString())
        assertEquals(document, decoded.getOrThrow())
    }

    @Test
    fun rejectsLegacyQuoteContentField() {
        val source = "{" +
            "\"format\":\"methode-compose-editor\",\"formatVersion\":1," +
            "\"schema\":\"methode:rich-text\",\"schemaVersion\":2,\"documentId\":\"doc\"," +
            "\"root\":{\"type\":\"core:doc\",\"content\":[" +
            "{\"type\":\"core:quote\",\"id\":\"quote\",\"content\":[]}]}}"

        val result = CanonicalJsonFormat.decode(source)
        assertFalse(result.isSuccess)
        assertEquals(DiagnosticCode.MISSING_FIELD, result.diagnostics.single().code)
    }

    @Test
    fun reportsMalformedAndSecurityFailures() {
        val malformed = CanonicalJsonFormat.decode("{")
        assertFalse(malformed.isSuccess)
        assertEquals(DiagnosticCode.MALFORMED_JSON, malformed.diagnostics.single().code)

        val missingFormat = CanonicalJsonFormat.decode("{}")
        assertEquals(DiagnosticCode.MISSING_FIELD, missingFormat.diagnostics.single().code)

        val tooLarge = CanonicalJsonFormat.decode(
            "{" + "\"format\":\"methode-compose-editor\"" + "}",
            JsonFormatLimits(maxInputCharacters = 10),
        )
        assertEquals(DiagnosticCode.MAX_CHARACTERS, tooLarge.diagnostics.single().code)

        val tooDeep = CanonicalJsonFormat.decode(
            "{" +
                "\"format\":\"methode-compose-editor\",\"formatVersion\":1," +
                "\"schema\":\"methode:rich-text\",\"schemaVersion\":2,\"documentId\":\"doc\"," +
                "\"root\":{\"type\":\"core:doc\",\"content\":[" +
                "{\"type\":\"core:bullet-list\",\"id\":\"l1\",\"items\":[" +
                "{\"type\":\"core:list-item\",\"id\":\"i1\",\"content\":[" +
                "{\"type\":\"core:bullet-list\",\"id\":\"l2\",\"items\":[]}" +
                "]}]}]}}",
            JsonFormatLimits(maxDocumentDepth = 2),
        )
        assertEquals(DiagnosticCode.MAX_DEPTH, tooDeep.diagnostics.first { it.code == DiagnosticCode.MAX_DEPTH }.code)

        val malformedUnknown = CanonicalJsonFormat.encodeResult(
            RichTextDocument(
                DocumentId("doc"),
                root = DocumentNode(listOf(UnknownNode(NodeId("u"), TypeId("vendor:raw"), "{"))),
            ),
        )
        assertTrue(malformedUnknown.diagnostics.any { it.code == DiagnosticCode.MALFORMED_UNKNOWN_EXTENSION })
    }
}
