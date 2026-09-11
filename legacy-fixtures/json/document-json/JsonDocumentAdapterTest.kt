package dev.methode.document.json

import dev.methode.document.core.CollectionField
import dev.methode.document.core.CustomBlockNode
import dev.methode.document.core.CustomField
import dev.methode.document.core.DocumentId
import dev.methode.document.core.DocumentValue
import dev.methode.document.core.EditorDocument
import dev.methode.document.core.FieldKey
import dev.methode.document.core.InlineTokenNode
import dev.methode.document.core.NodeId
import dev.methode.document.core.ParagraphNode
import dev.methode.document.core.PlainTextField
import dev.methode.document.core.RichTextDocument
import dev.methode.document.core.RichTextField
import dev.methode.document.core.ScalarField
import dev.methode.document.core.TextMark
import dev.methode.document.core.TextRunNode
import dev.methode.document.core.UnknownBlockNode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class JsonDocumentAdapterTest {
    private val adapter = JsonDocumentAdapter()
    private val prettyJson = Json { prettyPrint = true }

    @Test
    fun `semantic round trip preserves canonical document`() {
        val source = EditorDocument(
            id = DocumentId("doc-1"),
            schemaId = "article",
            schemaVersion = 3,
            fields = mapOf(
                FieldKey("body") to RichTextField(
                    FieldKey("body"),
                    RichTextDocument(
                        id = DocumentId("body-1"),
                        blocks = listOf(
                            ParagraphNode(
                                id = NodeId("p1"),
                                content = listOf(
                                    TextRunNode(
                                        id = NodeId("t1"),
                                        text = "Hello ",
                                        marks = setOf(TextMark.Bold),
                                    ),
                                    InlineTokenNode(
                                        id = NodeId("token-1"),
                                        tokenType = "issue",
                                        label = "DEV-142",
                                        payload = DocumentValue.StringValue("issue://DEV-142"),
                                    ),
                                ),
                            ),
                            CustomBlockNode(
                                id = NodeId("callout-1"),
                                type = "callout",
                                payload = DocumentValue.ObjectValue(
                                    mapOf("style" to DocumentValue.StringValue("warning")),
                                ),
                            ),
                        ),
                    ),
                ),
                FieldKey("title") to PlainTextField(FieldKey("title"), "Article"),
                FieldKey("status") to ScalarField(FieldKey("status"), DocumentValue.StringValue("draft")),
                FieldKey("tags") to CollectionField(
                    FieldKey("tags"),
                    listOf(
                        PlainTextField(FieldKey("tag-1"), "android"),
                        PlainTextField(FieldKey("tag-2"), "compose"),
                    ),
                ),
                FieldKey("extra") to CustomField(
                    FieldKey("extra"),
                    "audit",
                    DocumentValue.ObjectValue(mapOf("reviewed" to DocumentValue.BooleanValue(true))),
                ),
            ),
            metadata = mapOf("owner" to DocumentValue.StringValue("team-docs")),
        )

        val encoded = requireNotNull(adapter.encode(source).source)
        val decoded = requireNotNull(adapter.decode(encoded).document)

        assertEquals(source, decoded)
    }

    @Test
    fun `unknown block node payload survives decode and encode`() {
        val json = buildJsonObject {
            put("schemaId", "article")
            put("schemaVersion", 1)
            put("documentId", "doc-unknown")
            putJsonObject("fields") {
                putJsonObject("body") {
                    put("kind", "rich-text")
                    putJsonObject("document") {
                        put("documentId", "body-unknown")
                        putJsonArray("blocks") {
                            add(
                                buildJsonObject {
                                    put("type", "diagram")
                                    put("version", 2)
                                    put("id", "diag-1")
                                    putJsonObject("attributes") {
                                        put("theme", "light")
                                    }
                                    put("source", "graph TD; A-->B")
                                },
                            )
                        }
                    }
                }
            }
        }

        val decoded = requireNotNull(adapter.decode(json).document)
        val body = (decoded.fields.getValue(FieldKey("body")) as RichTextField).document
        val unknown = assertIs<UnknownBlockNode>(body.blocks.single())
        assertEquals("diagram", unknown.originalType)

        val reencoded = requireNotNull(adapter.encode(decoded).source)
        assertEquals(
            prettyJson.encodeToString(reencoded),
            prettyJson.encodeToString(json),
        )
    }

    @Test
    fun `invalid document returns diagnostics`() {
        val invalid = buildJsonObject {
            put("schemaId", "article")
            put("documentId", "doc-invalid")
        }

        val result = adapter.decode(invalid)

        assertTrue(result.document == null)
        assertTrue(result.diagnostics.isNotEmpty())
    }
}
