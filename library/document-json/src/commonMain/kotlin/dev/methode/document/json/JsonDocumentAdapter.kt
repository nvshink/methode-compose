package dev.methode.document.json

import dev.methode.document.core.BlockNode
import dev.methode.document.core.CodeBlockNode
import dev.methode.document.core.CollectionField
import dev.methode.document.core.CustomBlockNode
import dev.methode.document.core.CustomField
import dev.methode.document.core.DecodeResult
import dev.methode.document.core.DecodeStatus
import dev.methode.document.core.DividerBlockNode
import dev.methode.document.core.DiagnosticSeverity
import dev.methode.document.core.DocumentDiagnostic
import dev.methode.document.core.DocumentField
import dev.methode.document.core.DocumentFormatAdapter
import dev.methode.document.core.DocumentFormatCapabilities
import dev.methode.document.core.DocumentId
import dev.methode.document.core.DocumentValue
import dev.methode.document.core.EditorDocument
import dev.methode.document.core.EncodeOptions
import dev.methode.document.core.EncodeResult
import dev.methode.document.core.EncodeStatus
import dev.methode.document.core.FieldKey
import dev.methode.document.core.FileBlockNode
import dev.methode.document.core.HeadingNode
import dev.methode.document.core.ImageBlockNode
import dev.methode.document.core.InlineEmbedNode
import dev.methode.document.core.InlineNode
import dev.methode.document.core.InlineTokenNode
import dev.methode.document.core.NodeId
import dev.methode.document.core.ParagraphNode
import dev.methode.document.core.PlainTextField
import dev.methode.document.core.QuoteBlockNode
import dev.methode.document.core.RichTextDocument
import dev.methode.document.core.RichTextField
import dev.methode.document.core.ScalarField
import dev.methode.document.core.TextMark
import dev.methode.document.core.TextRunNode
import dev.methode.document.core.UnknownBlockNode
import dev.methode.document.core.UnknownInlineNode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

interface JsonBlockNodeCodec<T : BlockNode> {
    val type: String
    val version: Int

    fun decode(json: JsonObject): T

    fun encode(node: T): JsonObject

    fun migrate(fromVersion: Int, json: JsonObject): JsonObject = json
}

interface JsonInlineNodeCodec<T : InlineNode> {
    val type: String
    val version: Int

    fun decode(json: JsonObject): T

    fun encode(node: T): JsonObject

    fun migrate(fromVersion: Int, json: JsonObject): JsonObject = json
}

class JsonNodeCodecRegistry(
    blockCodecs: List<JsonBlockNodeCodec<*>> = defaultBlockCodecs(),
    inlineCodecs: List<JsonInlineNodeCodec<*>> = defaultInlineCodecs(),
) {
    private val blockCodecsByType = blockCodecs.associateBy { it.type }
    private val inlineCodecsByType = inlineCodecs.associateBy { it.type }

    fun decodeBlock(json: JsonObject): BlockNode {
        val type = json.requireString("type")
        val version = json["version"]?.jsonPrimitive?.intOrNull ?: 1
        val codec = blockCodecsByType[type] ?: return UnknownBlockNode(
            id = NodeId(json.requireString("id")),
            originalType = type,
            rawPayload = json.toDocumentValueObject(),
            attributes = json.decodeAttributes(),
        )
        val migrated = codec.migrate(version, json)
        @Suppress("UNCHECKED_CAST")
        return (codec as JsonBlockNodeCodec<BlockNode>).decode(migrated)
    }

    fun encodeBlock(node: BlockNode): JsonObject =
        when (node) {
            is UnknownBlockNode -> node.rawPayload.toJsonObject()
            else -> {
                val codec = blockCodecFor(node)
                @Suppress("UNCHECKED_CAST")
                (codec as JsonBlockNodeCodec<BlockNode>).encode(node)
            }
        }

    fun decodeInline(json: JsonObject): InlineNode {
        val type = json.requireString("type")
        val version = json["version"]?.jsonPrimitive?.intOrNull ?: 1
        val codec = inlineCodecsByType[type] ?: return UnknownInlineNode(
            id = NodeId(json.requireString("id")),
            originalType = type,
            rawPayload = json.toDocumentValueObject(),
        )
        val migrated = codec.migrate(version, json)
        @Suppress("UNCHECKED_CAST")
        return (codec as JsonInlineNodeCodec<InlineNode>).decode(migrated)
    }

    fun encodeInline(node: InlineNode): JsonObject =
        when (node) {
            is UnknownInlineNode -> node.rawPayload.toJsonObject()
            else -> {
                val codec = inlineCodecFor(node)
                @Suppress("UNCHECKED_CAST")
                (codec as JsonInlineNodeCodec<InlineNode>).encode(node)
            }
        }

    private fun blockCodecFor(node: BlockNode): JsonBlockNodeCodec<*> =
        when (node) {
            is ParagraphNode -> requireNotNull(blockCodecsByType["paragraph"])
            is HeadingNode -> requireNotNull(blockCodecsByType["heading"])
            is QuoteBlockNode -> requireNotNull(blockCodecsByType["quote-block"])
            is DividerBlockNode -> requireNotNull(blockCodecsByType["divider"])
            is CodeBlockNode -> requireNotNull(blockCodecsByType["code-block"])
            is ImageBlockNode -> requireNotNull(blockCodecsByType["image"])
            is FileBlockNode -> requireNotNull(blockCodecsByType["file"])
            is CustomBlockNode -> requireNotNull(blockCodecsByType["custom-block"])
            is UnknownBlockNode -> error("unknown block handled separately")
        }

    private fun inlineCodecFor(node: InlineNode): JsonInlineNodeCodec<*> =
        when (node) {
            is TextRunNode -> requireNotNull(inlineCodecsByType["text"])
            is InlineTokenNode -> requireNotNull(inlineCodecsByType["inline-token"])
            is InlineEmbedNode -> requireNotNull(inlineCodecsByType["inline-embed"])
            is UnknownInlineNode -> error("unknown inline handled separately")
        }
}

class JsonDocumentAdapter(
    private val nodeCodecs: JsonNodeCodecRegistry = JsonNodeCodecRegistry(),
    private val json: Json = Json { prettyPrint = false },
) : DocumentFormatAdapter<JsonElement> {
    override val formatId: String = "json"

    override val capabilities: DocumentFormatCapabilities = DocumentFormatCapabilities(
        hasRawSource = true,
        supportsSourceMap = false,
        supportsLosslessRoundTrip = true,
        supportsIncrementalDecode = false,
        supportsStructuredEditing = true,
        supportedNodeTypes = setOf(
            "paragraph",
            "heading",
            "quote-block",
            "divider",
            "code-block",
            "image",
            "file",
            "custom-block",
            "text",
            "inline-token",
            "inline-embed",
        ),
    )

    override fun decode(source: JsonElement, previousDocument: EditorDocument?): DecodeResult =
        runCatching {
            val root = source.jsonObject
            DecodeResult(
                document = EditorDocument(
                    id = DocumentId(root.requireString("documentId")),
                    schemaId = root.requireString("schemaId"),
                    schemaVersion = root.requireInt("schemaVersion"),
                    fields = root.requireObject("fields").entries.associate { (key, value) ->
                        FieldKey(key) to decodeField(FieldKey(key), value.jsonObject)
                    },
                    metadata = root["metadata"]?.jsonObject?.toDocumentValueObject()?.values.orEmpty(),
                ),
                diagnostics = emptyList(),
                status = DecodeStatus.Success,
            )
        }.getOrElse { error ->
            DecodeResult(
                document = previousDocument,
                diagnostics = listOf(
                    DocumentDiagnostic(
                        severity = DiagnosticSeverity.Error,
                        message = error.message ?: "Invalid JSON document.",
                    ),
                ),
                status = DecodeStatus.InvalidSource,
            )
        }

    override fun encode(document: EditorDocument, options: EncodeOptions): EncodeResult<JsonElement> =
        EncodeResult(
            source = buildJsonObject {
                put("schemaId", document.schemaId)
                put("schemaVersion", document.schemaVersion)
                put("documentId", document.id.value)
                putJsonObject("fields") {
                    document.fields.forEach { (key, field) ->
                        put(key.value, encodeField(field))
                    }
                }
                if (document.metadata.isNotEmpty()) {
                    put("metadata", DocumentValue.ObjectValue(document.metadata).toJsonObject())
                }
            },
            diagnostics = emptyList(),
            status = EncodeStatus.Success,
        )

    fun stringify(document: EditorDocument): String =
        json.encodeToString(JsonElement.serializer(), requireNotNull(encode(document).source))

    private fun decodeField(key: FieldKey, json: JsonObject): DocumentField =
        when (json.requireString("kind")) {
            "rich-text" -> RichTextField(key, decodeRichTextDocument(json.requireObject("document")))
            "plain-text" -> PlainTextField(key, json.requireString("value"))
            "scalar" -> ScalarField(key, json.require("value").toDocumentValue())
            "collection" -> CollectionField(
                key,
                json.requireArray("items").mapIndexed { index, item ->
                    val itemJson = item.jsonObject
                    val itemKey = FieldKey(itemJson["key"]?.jsonPrimitive?.contentOrNull ?: "${key.value}:$index")
                    decodeField(itemKey, itemJson)
                },
            )
            "custom" -> CustomField(
                key,
                type = json.requireString("type"),
                payload = json.require("payload").toDocumentValue(),
            )
            else -> error("Unsupported field kind '${json.requireString("kind")}'")
        }

    private fun encodeField(field: DocumentField): JsonObject =
        when (field) {
            is RichTextField -> buildJsonObject {
                put("kind", "rich-text")
                put("document", encodeRichTextDocument(field.document))
            }
            is PlainTextField -> buildJsonObject {
                put("kind", "plain-text")
                put("value", field.value)
            }
            is ScalarField -> buildJsonObject {
                put("kind", "scalar")
                put("value", field.value.toJsonElement())
            }
            is CollectionField -> buildJsonObject {
                put("kind", "collection")
                putJsonArray("items") {
                    field.items.forEach { item ->
                        add(
                            buildJsonObject {
                                put("key", item.key.value)
                                encodeField(item).forEach { (key, value) ->
                                    if (key != "key") put(key, value)
                                }
                            },
                        )
                    }
                }
            }
            is CustomField -> buildJsonObject {
                put("kind", "custom")
                put("type", field.type)
                put("payload", field.payload.toJsonElement())
            }
        }

    private fun decodeRichTextDocument(json: JsonObject): RichTextDocument =
        RichTextDocument(
            id = DocumentId(json.requireString("documentId")),
            blocks = json.requireArray("blocks").map { nodeCodecs.decodeBlock(it.jsonObject) },
            metadata = json["metadata"]?.jsonObject?.toDocumentValueObject()?.values.orEmpty(),
        )

    private fun encodeRichTextDocument(document: RichTextDocument): JsonObject =
        buildJsonObject {
            put("documentId", document.id.value)
            putJsonArray("blocks") {
                document.blocks.forEach { add(nodeCodecs.encodeBlock(it)) }
            }
            if (document.metadata.isNotEmpty()) {
                put("metadata", DocumentValue.ObjectValue(document.metadata).toJsonObject())
            }
        }
}

private class ParagraphNodeCodec : JsonBlockNodeCodec<ParagraphNode> {
    override val type: String = "paragraph"
    override val version: Int = 1

    override fun decode(json: JsonObject): ParagraphNode =
        ParagraphNode(
            id = NodeId(json.requireString("id")),
            content = json.requireArray("content").map { DefaultInlineCodecs.decode(it.jsonObject) },
            attributes = json.decodeAttributes(),
        )

    override fun encode(node: ParagraphNode): JsonObject = buildJsonObject {
        put("type", type)
        put("version", version)
        put("id", node.id.value)
        putAttributes(node.attributes)
        putJsonArray("content") { node.content.forEach { add(DefaultInlineCodecs.encode(it)) } }
    }
}

private class HeadingNodeCodec : JsonBlockNodeCodec<HeadingNode> {
    override val type: String = "heading"
    override val version: Int = 1

    override fun decode(json: JsonObject): HeadingNode =
        HeadingNode(
            id = NodeId(json.requireString("id")),
            level = json.requireInt("level"),
            content = json.requireArray("content").map { DefaultInlineCodecs.decode(it.jsonObject) },
            attributes = json.decodeAttributes(),
        )

    override fun encode(node: HeadingNode): JsonObject = buildJsonObject {
        put("type", type)
        put("version", version)
        put("id", node.id.value)
        put("level", node.level)
        putAttributes(node.attributes)
        putJsonArray("content") { node.content.forEach { add(DefaultInlineCodecs.encode(it)) } }
    }
}

private class QuoteBlockNodeCodec : JsonBlockNodeCodec<QuoteBlockNode> {
    override val type: String = "quote-block"
    override val version: Int = 1

    override fun decode(json: JsonObject): QuoteBlockNode =
        QuoteBlockNode(
            id = NodeId(json.requireString("id")),
            content = json.requireArray("content").map { DefaultInlineCodecs.decode(it.jsonObject) },
            attributes = json.decodeAttributes(),
        )

    override fun encode(node: QuoteBlockNode): JsonObject = buildJsonObject {
        put("type", type)
        put("version", version)
        put("id", node.id.value)
        putAttributes(node.attributes)
        putJsonArray("content") { node.content.forEach { add(DefaultInlineCodecs.encode(it)) } }
    }
}

private class DividerBlockNodeCodec : JsonBlockNodeCodec<DividerBlockNode> {
    override val type: String = "divider"
    override val version: Int = 1

    override fun decode(json: JsonObject): DividerBlockNode =
        DividerBlockNode(
            id = NodeId(json.requireString("id")),
            attributes = json.decodeAttributes(),
        )

    override fun encode(node: DividerBlockNode): JsonObject = buildJsonObject {
        put("type", type)
        put("version", version)
        put("id", node.id.value)
        putAttributes(node.attributes)
    }
}

private class CodeBlockNodeCodec : JsonBlockNodeCodec<CodeBlockNode> {
    override val type: String = "code-block"
    override val version: Int = 1

    override fun decode(json: JsonObject): CodeBlockNode =
        CodeBlockNode(
            id = NodeId(json.requireString("id")),
            language = json["language"]?.jsonPrimitive?.contentOrNull,
            text = json.requireString("text"),
            attributes = json.decodeAttributes(),
        )

    override fun encode(node: CodeBlockNode): JsonObject = buildJsonObject {
        put("type", type)
        put("version", version)
        put("id", node.id.value)
        if (node.language != null) put("language", node.language)
        put("text", node.text)
        putAttributes(node.attributes)
    }
}

private class ImageBlockNodeCodec : JsonBlockNodeCodec<ImageBlockNode> {
    override val type: String = "image"
    override val version: Int = 1

    override fun decode(json: JsonObject): ImageBlockNode =
        ImageBlockNode(
            id = NodeId(json.requireString("id")),
            source = json.requireString("source"),
            altText = json["altText"]?.jsonPrimitive?.contentOrNull,
            caption = json["caption"]?.jsonPrimitive?.contentOrNull,
            mimeType = json["mimeType"]?.jsonPrimitive?.contentOrNull,
            previewSource = json["previewSource"]?.jsonPrimitive?.contentOrNull,
            attributes = json.decodeAttributes(),
        )

    override fun encode(node: ImageBlockNode): JsonObject = buildJsonObject {
        put("type", type)
        put("version", version)
        put("id", node.id.value)
        put("source", node.source)
        node.altText?.let { put("altText", it) }
        node.caption?.let { put("caption", it) }
        node.mimeType?.let { put("mimeType", it) }
        node.previewSource?.let { put("previewSource", it) }
        putAttributes(node.attributes)
    }
}

private class FileBlockNodeCodec : JsonBlockNodeCodec<FileBlockNode> {
    override val type: String = "file"
    override val version: Int = 1

    override fun decode(json: JsonObject): FileBlockNode =
        FileBlockNode(
            id = NodeId(json.requireString("id")),
            source = json.requireString("source"),
            fileName = json.requireString("fileName"),
            mimeType = json["mimeType"]?.jsonPrimitive?.contentOrNull,
            sizeBytes = json["sizeBytes"]?.jsonPrimitive?.contentOrNull?.toLongOrNull(),
            caption = json["caption"]?.jsonPrimitive?.contentOrNull,
            attributes = json.decodeAttributes(),
        )

    override fun encode(node: FileBlockNode): JsonObject = buildJsonObject {
        put("type", type)
        put("version", version)
        put("id", node.id.value)
        put("source", node.source)
        put("fileName", node.fileName)
        node.mimeType?.let { put("mimeType", it) }
        node.sizeBytes?.let { put("sizeBytes", it.toString()) }
        node.caption?.let { put("caption", it) }
        putAttributes(node.attributes)
    }
}

private class CustomBlockNodeCodec : JsonBlockNodeCodec<CustomBlockNode> {
    override val type: String = "custom-block"
    override val version: Int = 1

    override fun decode(json: JsonObject): CustomBlockNode =
        CustomBlockNode(
            id = NodeId(json.requireString("id")),
            type = json.requireString("customType"),
            payload = json.require("payload").toDocumentValue(),
            attributes = json.decodeAttributes(),
        )

    override fun encode(node: CustomBlockNode): JsonObject = buildJsonObject {
        put("type", type)
        put("version", version)
        put("id", node.id.value)
        put("customType", node.type)
        put("payload", node.payload.toJsonElement())
        putAttributes(node.attributes)
    }
}

private object DefaultInlineCodecs {
    private val registry = JsonNodeCodecRegistry(inlineCodecs = defaultInlineCodecs())

    fun decode(json: JsonObject): InlineNode = registry.decodeInline(json)

    fun encode(node: InlineNode): JsonObject = registry.encodeInline(node)
}

private class TextRunNodeCodec : JsonInlineNodeCodec<TextRunNode> {
    override val type: String = "text"
    override val version: Int = 1

    override fun decode(json: JsonObject): TextRunNode =
        TextRunNode(
            id = NodeId(json.requireString("id")),
            text = json.requireString("text"),
            marks = json["marks"]?.jsonArray?.map { it.toTextMark() }?.toSet().orEmpty(),
        )

    override fun encode(node: TextRunNode): JsonObject = buildJsonObject {
        put("type", type)
        put("version", version)
        put("id", node.id.value)
        put("text", node.text)
        if (node.marks.isNotEmpty()) {
            putJsonArray("marks") { node.marks.forEach { add(it.toJsonObject()) } }
        }
    }
}

private class InlineTokenNodeCodec : JsonInlineNodeCodec<InlineTokenNode> {
    override val type: String = "inline-token"
    override val version: Int = 1

    override fun decode(json: JsonObject): InlineTokenNode =
        InlineTokenNode(
            id = NodeId(json.requireString("id")),
            tokenType = json.requireString("tokenType"),
            label = json.requireString("label"),
            payload = json["payload"]?.toDocumentValue() ?: DocumentValue.Null,
        )

    override fun encode(node: InlineTokenNode): JsonObject = buildJsonObject {
        put("type", type)
        put("version", version)
        put("id", node.id.value)
        put("tokenType", node.tokenType)
        put("label", node.label)
        put("payload", node.payload.toJsonElement())
    }
}

private class InlineEmbedNodeCodec : JsonInlineNodeCodec<InlineEmbedNode> {
    override val type: String = "inline-embed"
    override val version: Int = 1

    override fun decode(json: JsonObject): InlineEmbedNode =
        InlineEmbedNode(
            id = NodeId(json.requireString("id")),
            type = json.requireString("embedType"),
            payload = json.require("payload").toDocumentValue(),
        )

    override fun encode(node: InlineEmbedNode): JsonObject = buildJsonObject {
        put("type", type)
        put("version", version)
        put("id", node.id.value)
        put("embedType", node.type)
        put("payload", node.payload.toJsonElement())
    }
}

private fun defaultBlockCodecs(): List<JsonBlockNodeCodec<*>> = listOf(
    ParagraphNodeCodec(),
    HeadingNodeCodec(),
    QuoteBlockNodeCodec(),
    DividerBlockNodeCodec(),
    CodeBlockNodeCodec(),
    ImageBlockNodeCodec(),
    FileBlockNodeCodec(),
    CustomBlockNodeCodec(),
)

private fun defaultInlineCodecs(): List<JsonInlineNodeCodec<*>> = listOf(
    TextRunNodeCodec(),
    InlineTokenNodeCodec(),
    InlineEmbedNodeCodec(),
)

private fun JsonObject.require(name: String): JsonElement =
    requireNotNull(this[name]) { "Missing '$name'" }

private fun JsonObject.requireObject(name: String): JsonObject = require(name).jsonObject

private fun JsonObject.requireArray(name: String): JsonArray = require(name).jsonArray

private fun JsonObject.requireString(name: String): String =
    require(name).jsonPrimitive.content

private fun JsonObject.requireInt(name: String): Int =
    require(name).jsonPrimitive.intOrNull ?: error("Field '$name' must be an integer.")

private fun JsonObject.decodeAttributes(): Map<String, DocumentValue> =
    this["attributes"]?.jsonObject?.toDocumentValueObject()?.values.orEmpty()

private fun kotlinx.serialization.json.JsonObjectBuilder.putAttributes(attributes: Map<String, DocumentValue>) {
    if (attributes.isEmpty()) return
    put("attributes", DocumentValue.ObjectValue(attributes).toJsonObject())
}

private fun JsonElement.toDocumentValue(): DocumentValue =
    when (this) {
        JsonNull -> DocumentValue.Null
        is JsonObject -> toDocumentValueObject()
        is JsonArray -> DocumentValue.ArrayValue(map { it.toDocumentValue() })
        is JsonPrimitive -> when {
            isString -> DocumentValue.StringValue(content)
            booleanOrNull != null -> DocumentValue.BooleanValue(requireNotNull(booleanOrNull))
            else -> DocumentValue.NumberValue(content)
        }
    }

private fun JsonObject.toDocumentValueObject(): DocumentValue.ObjectValue =
    DocumentValue.ObjectValue(mapValues { (_, value) -> value.toDocumentValue() })

@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
private fun DocumentValue.toJsonElement(): JsonElement =
    when (this) {
        DocumentValue.Null -> JsonNull
        is DocumentValue.BooleanValue -> JsonPrimitive(value)
        is DocumentValue.NumberValue -> JsonUnquotedLiteral(value)
        is DocumentValue.StringValue -> JsonPrimitive(value)
        is DocumentValue.ArrayValue -> JsonArray(values.map { it.toJsonElement() })
        is DocumentValue.ObjectValue -> toJsonObject()
    }

private fun DocumentValue.ObjectValue.toJsonObject(): JsonObject =
    buildJsonObject {
        values.forEach { (key, value) -> put(key, value.toJsonElement()) }
    }

private fun JsonElement.toTextMark(): TextMark {
    val mark = jsonObject
    return when (mark.requireString("type")) {
        "bold" -> TextMark.Bold
        "italic" -> TextMark.Italic
        "underline" -> TextMark.Underline
        "strike-through" -> TextMark.StrikeThrough
        "code" -> TextMark.Code
        "quote" -> TextMark.Quote
        "link" -> TextMark.Link(
            destination = mark.requireString("destination"),
            title = mark["title"]?.jsonPrimitive?.contentOrNull,
        )
        else -> TextMark.Custom(
            type = mark.requireString("type"),
            attributes = mark["attributes"]?.jsonObject?.toDocumentValueObject()?.values.orEmpty(),
        )
    }
}

private fun TextMark.toJsonObject(): JsonObject =
    buildJsonObject {
        when (this@toJsonObject) {
            TextMark.Bold -> put("type", "bold")
            TextMark.Italic -> put("type", "italic")
            TextMark.Underline -> put("type", "underline")
            TextMark.StrikeThrough -> put("type", "strike-through")
            TextMark.Code -> put("type", "code")
            TextMark.Quote -> put("type", "quote")
            is TextMark.Link -> {
                put("type", "link")
                put("destination", destination)
                if (title != null) put("title", title)
            }
            is TextMark.Custom -> {
                put("type", type)
                if (attributes.isNotEmpty()) {
                    putJsonObject("attributes") {
                        attributes.forEach { (key, value) -> put(key, value.toJsonElement()) }
                    }
                }
            }
        }
    }
