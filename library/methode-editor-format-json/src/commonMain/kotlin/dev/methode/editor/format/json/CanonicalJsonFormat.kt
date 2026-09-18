package dev.methode.editor.format.json

import dev.methode.editor.core.AllowAllPolicy
import dev.methode.editor.core.Bold
import dev.methode.editor.core.BulletListNode
import dev.methode.editor.core.ChipNode
import dev.methode.editor.core.CodeBlockNode
import dev.methode.editor.core.DividerNode
import dev.methode.editor.core.Diagnostic
import dev.methode.editor.core.DiagnosticCode
import dev.methode.editor.core.DiagnosticSeverity
import dev.methode.editor.core.DocumentConstraints
import dev.methode.editor.core.DocumentId
import dev.methode.editor.core.DocumentNode
import dev.methode.editor.core.DocumentNormalizer
import dev.methode.editor.core.DocumentPolicy
import dev.methode.editor.core.ExtensionMark
import dev.methode.editor.core.HeadingNode
import dev.methode.editor.core.InlineCode
import dev.methode.editor.core.Italic
import dev.methode.editor.core.Link
import dev.methode.editor.core.ListItemNode
import dev.methode.editor.core.Mark
import dev.methode.editor.core.NodeId
import dev.methode.editor.core.NodeKind
import dev.methode.editor.core.OrderedListNode
import dev.methode.editor.core.ParagraphNode
import dev.methode.editor.core.QuoteNode
import dev.methode.editor.core.RichTextDocument
import dev.methode.editor.core.RichTextNode
import dev.methode.editor.core.RichTextSchemas
import dev.methode.editor.core.SchemaRef
import dev.methode.editor.core.TextNode
import dev.methode.editor.core.TableCell
import dev.methode.editor.core.TableNode
import dev.methode.editor.core.TableRow
import dev.methode.editor.core.TodoNode
import dev.methode.editor.core.ToggleNode
import dev.methode.editor.core.TypeId
import dev.methode.editor.core.UnknownNode
import dev.methode.editor.core.validate
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

public object CanonicalJsonFormat {
    public const val id: String = "methode:canonical-json"
    public const val format: String = "methode-compose-editor"
    public const val version: Int = 1

    private val json = Json { prettyPrint = false; explicitNulls = false }

    @OptIn(ExperimentalSerializationApi::class)
    public fun encode(
        document: RichTextDocument,
        constraints: DocumentConstraints = DocumentConstraints(),
        policy: DocumentPolicy = AllowAllPolicy,
    ): String = encodeResult(document, constraints, policy).getOrThrow()

    @OptIn(ExperimentalSerializationApi::class)
    public fun encodeResult(
        document: RichTextDocument,
        constraints: DocumentConstraints = DocumentConstraints(),
        policy: DocumentPolicy = AllowAllPolicy,
    ): CanonicalJsonEncodeResult {
        val normalized = DocumentNormalizer.normalize(document).document
        val validation = normalized.validate(RichTextSchemas.compiled, constraints, policy)
        val rawDiagnostics = unknownRawDiagnostics(normalized.root)
        if (!validation.isValid || rawDiagnostics.isNotEmpty()) {
            return CanonicalJsonEncodeResult(null, validation.diagnostics + rawDiagnostics)
        }

        val source = buildJsonObject {
            put("format", format)
            put("formatVersion", version)
            put("schema", normalized.schema.id.value)
            put("schemaVersion", normalized.schema.version)
            put("documentId", normalized.id.value)
            put("root", nodeElement(normalized.root))
        }
        return CanonicalJsonEncodeResult(json.encodeToString(JsonElement.serializer(), source))
    }

    public fun decode(
        source: String,
        limits: JsonFormatLimits = JsonFormatLimits(),
        policy: DocumentPolicy = AllowAllPolicy,
    ): CanonicalJsonDecodeResult {
        if (source.length > limits.maxInputCharacters) return failure(
            DiagnosticCode.MAX_CHARACTERS,
            "JSON input exceeds the maximum character count.",
        )
        if (source.maxNestingDepth() > limits.maxJsonDepth) return failure(
            DiagnosticCode.MAX_DEPTH,
            "JSON input exceeds the maximum nesting depth.",
        )

        val root = try {
            json.parseToJsonElement(source).asObject("$")
        } catch (error: JsonFormatException) {
            return failure(error.code, error.message, error.path)
        } catch (error: Exception) {
            return failure(DiagnosticCode.MALFORMED_JSON, error.message ?: "Invalid JSON input.")
        }

        return try {
            val formatName = root.requiredString("format", "$")
            if (formatName != format) fail(
                DiagnosticCode.INVALID_FORMAT,
                "Unsupported document format '$formatName'.",
                "$.format",
            )
            val formatVersion = root.requiredInt("formatVersion", "$")
            if (formatVersion != version) fail(
                DiagnosticCode.INVALID_VERSION,
                "Unsupported canonical JSON version $formatVersion.",
                "$.formatVersion",
            )
            val schemaId = root.requiredString("schema", "$").asTypeId("$.schema")
            val schemaVersion = root.requiredInt("schemaVersion", "$")
            if (schemaVersion <= 0) fail(DiagnosticCode.INVALID_VERSION, "Schema version must be positive.", "$.schemaVersion")
            val documentId = root.requiredString("documentId", "$")
            if (documentId.isBlank()) fail(DiagnosticCode.EMPTY_DOCUMENT_ID, "Document IDs must not be blank.", "$.documentId")
            val document = RichTextDocument(
                id = DocumentId(documentId),
                schema = SchemaRef(schemaId, schemaVersion),
                root = decodeRoot(root.required("root", "$").asObject("$.root")),
            )
            val validation = document.validate(
                schema = RichTextSchemas.compiled,
                constraints = limits.toConstraints(),
                policy = policy,
            )
            if (!validation.isValid) CanonicalJsonDecodeResult(null, validation.diagnostics)
            else CanonicalJsonDecodeResult(document)
        } catch (error: JsonFormatException) {
            failure(error.code, error.message, error.path)
        } catch (error: Exception) {
            failure(DiagnosticCode.MALFORMED_JSON, error.message ?: "Invalid canonical JSON.")
        }
    }

    public fun decodeOrThrow(
        source: String,
        limits: JsonFormatLimits = JsonFormatLimits(),
        policy: DocumentPolicy = AllowAllPolicy,
    ): RichTextDocument = decode(source, limits, policy).getOrThrow()

    private fun decodeRoot(json: JsonObject): DocumentNode {
        if (json.requiredString("type", "$.root") != "core:doc") fail(
            DiagnosticCode.INVALID_ROOT_TYPE,
            "Root must be a core:doc node.",
            "$.root.type",
        )
        return DocumentNode(json.requiredArray("content", "$.root").mapIndexed { index, element ->
            decodeBlock(element.asObject("$.root.content[$index]"), "$.root.content[$index]")
        })
    }

    private fun decodeBlock(json: JsonObject, path: String): RichTextNode {
        return when (val type = json.requiredString("type", path)) {
            "core:paragraph" -> ParagraphNode(
                json.requiredNodeId(path),
                decodeInlineContent(json.requiredArray("content", path), "$path.content"),
            )
            "core:heading" -> HeadingNode(
                json.requiredNodeId(path),
                json.requiredInt("level", path),
                decodeInlineContent(json.requiredArray("content", path), "$path.content"),
            )
            "core:code-block" -> CodeBlockNode(
                json.requiredNodeId(path),
                decodeInlineContent(json.requiredArray("content", path), "$path.content"),
                json.optionalString("language", path),
            )
            "core:todo" -> TodoNode(
                json.requiredNodeId(path),
                decodeInlineContent(json.requiredArray("content", path), "$path.content"),
                json.optionalBoolean("checked", path) ?: false,
            )
            "core:toggle" -> ToggleNode(
                json.requiredNodeId(path),
                decodeInlineContent(json.requiredArray("content", path), "$path.content"),
                json["children"]?.asArray("$path.children")?.mapIndexed { index, child ->
                    decodeBlock(child.asObject("$path.children[$index]"), "$path.children[$index]")
                }.orEmpty(),
                json.optionalBoolean("expanded", path) ?: true,
            )
            "core:quote" -> QuoteNode(
                json.requiredNodeId(path),
                json.requiredArray("children", path).mapIndexed { index, child ->
                    decodeBlock(child.asObject("$path.children[$index]"), "$path.children[$index]") as dev.methode.editor.core.BlockNode
                },
            )
            "core:table" -> TableNode(
                json.requiredNodeId(path),
                json.requiredArray("rows", path).mapIndexed { index, row ->
                    decodeTableRow(row.asObject("$path.rows[$index]"), "$path.rows[$index]")
                },
            )
            "core:divider" -> DividerNode(json.requiredNodeId(path))
            "core:bullet-list" -> BulletListNode(
                json.requiredNodeId(path),
                json.requiredArray("items", path).mapIndexed { index, item -> decodeListItem(item.asObject("$path.items[$index]"), "$path.items[$index]") },
            )
            "core:ordered-list" -> OrderedListNode(
                json.requiredNodeId(path),
                json.requiredArray("items", path).mapIndexed { index, item -> decodeListItem(item.asObject("$path.items[$index]"), "$path.items[$index]") },
                json.optionalInt("start", path) ?: 1,
            )
            else -> decodeUnknown(json, path, NodeKind.BLOCK)
        }
    }

    private fun decodeListItem(json: JsonObject, path: String): ListItemNode {
        if (json.requiredString("type", path) != "core:list-item") fail(
            DiagnosticCode.INVALID_FIELD,
            "List item must have type core:list-item.",
            "$path.type",
        )
        return ListItemNode(
            json.requiredNodeId(path),
            json.requiredArray("content", path).mapIndexed { index, element ->
                decodeBlock(element.asObject("$path.content[$index]"), "$path.content[$index]")
            },
        )
    }

    private fun decodeTableRow(json: JsonObject, path: String): TableRow {
        return TableRow(
            json.requiredArray("cells", path).mapIndexed { index, cell ->
                decodeTableCell(cell.asObject("$path.cells[$index]"), "$path.cells[$index]")
            },
        )
    }

    private fun decodeTableCell(json: JsonObject, path: String): TableCell {
        return TableCell(
            json.requiredArray("blocks", path).mapIndexed { index, block ->
                decodeBlock(block.asObject("$path.blocks[$index]"), "$path.blocks[$index]") as dev.methode.editor.core.BlockNode
            },
        )
    }

    private fun decodeInlineContent(array: JsonArray, path: String): List<RichTextNode> =
        array.mapIndexed { index, element -> decodeInline(element.asObject("$path[$index]"), "$path[$index]") }

    private fun decodeInline(json: JsonObject, path: String): RichTextNode = when (json.requiredString("type", path)) {
        "core:text" -> TextNode(
            json.requiredString("text", path),
            json["marks"]?.let { marks ->
                marks.asArray("$path.marks").mapIndexed { index, mark -> decodeMark(mark.asObject("$path.marks[$index]"), "$path.marks[$index]") }
            }.orEmpty(),
        )
        "core:chip" -> ChipNode(
            id = json.requiredNodeId(path),
            label = json.requiredString("label", path),
            payload = json["payload"]?.asObject("$path.payload")?.mapValues { (_, value) ->
                value.asPrimitive("$path.payload").content
            }.orEmpty(),
            chipType = json.optionalString("chipType", path)?.asTypeId("$path.chipType")
                ?: dev.methode.editor.core.BuiltInTypes.chip,
        )
        else -> decodeUnknown(json, path, NodeKind.INLINE)
    }

    private fun decodeMark(json: JsonObject, path: String): Mark = when (json.requiredString("type", path)) {
        "core:bold" -> Bold
        "core:italic" -> Italic
        "core:inline-code" -> InlineCode
        "core:link" -> Link(json.requiredString("href", path), json.optionalString("title", path))
        else -> fail(DiagnosticCode.UNSUPPORTED_MARK, "Unsupported mark.", path)
    }

    private fun decodeUnknown(json: JsonObject, path: String, kind: NodeKind): UnknownNode {
        val type = json.requiredString("type", path).asTypeId("$path.type")
        if (type.value.startsWith("core:")) fail(
            DiagnosticCode.UNKNOWN_NODE_TYPE,
            "Unknown built-in node '${type.value}'.",
            "$path.type",
        )
        return UnknownNode(json.requiredNodeId(path), type, json.toString(), kind)
    }

    @OptIn(ExperimentalSerializationApi::class)
    private fun nodeElement(node: RichTextNode): JsonElement = when (node) {
        is UnknownNode -> JsonUnquotedLiteral(node.rawJson)
        is DocumentNode -> buildJsonObject {
            put("type", "core:doc")
            putJsonArray("content") { node.content.forEach { add(nodeElement(it)) } }
        }
        is ParagraphNode -> buildJsonObject {
            put("type", "core:paragraph")
            put("id", node.id.value)
            putJsonArray("content") { node.content.forEach { add(nodeElement(it)) } }
        }
        is HeadingNode -> buildJsonObject {
            put("type", "core:heading")
            put("id", node.id.value)
            put("level", node.level)
            putJsonArray("content") { node.content.forEach { add(nodeElement(it)) } }
        }
        is CodeBlockNode -> buildJsonObject {
            put("type", "core:code-block")
            put("id", node.id.value)
            node.language?.let { put("language", it) }
            putJsonArray("content") { node.content.forEach { add(nodeElement(it)) } }
        }
        is TodoNode -> buildJsonObject {
            put("type", "core:todo")
            put("id", node.id.value)
            put("checked", node.checked)
            putJsonArray("content") { node.content.forEach { add(nodeElement(it)) } }
        }
        is ToggleNode -> buildJsonObject {
            put("type", "core:toggle")
            put("id", node.id.value)
            put("expanded", node.expanded)
            putJsonArray("content") { node.content.forEach { add(nodeElement(it)) } }
            putJsonArray("children") { node.children.forEach { add(nodeElement(it)) } }
        }
        is QuoteNode -> buildJsonObject {
            put("type", "core:quote")
            put("id", node.id.value)
            putJsonArray("children") { node.children.forEach { add(nodeElement(it)) } }
        }
        is TableNode -> buildJsonObject {
            put("type", "core:table")
            put("id", node.id.value)
            putJsonArray("rows") { node.rows.forEach { add(nodeElement(it)) } }
        }
        is TableRow -> buildJsonObject {
            put("type", "core:table-row")
            putJsonArray("cells") { node.cells.forEach { add(nodeElement(it)) } }
        }
        is TableCell -> buildJsonObject {
            put("type", "core:table-cell")
            putJsonArray("blocks") { node.blocks.forEach { add(nodeElement(it)) } }
        }
        is DividerNode -> buildJsonObject {
            put("type", "core:divider")
            put("id", node.id.value)
        }
        is BulletListNode -> buildJsonObject {
            put("type", "core:bullet-list")
            put("id", node.id.value)
            putJsonArray("items") { node.items.forEach { add(nodeElement(it)) } }
        }
        is OrderedListNode -> buildJsonObject {
            put("type", "core:ordered-list")
            put("id", node.id.value)
            put("start", node.start)
            putJsonArray("items") { node.items.forEach { add(nodeElement(it)) } }
        }
        is ListItemNode -> buildJsonObject {
            put("type", "core:list-item")
            put("id", node.id.value)
            putJsonArray("content") { node.content.forEach { add(nodeElement(it)) } }
        }
        is TextNode -> buildJsonObject {
            put("type", "core:text")
            put("text", node.text)
            if (node.marks.isNotEmpty()) putJsonArray("marks") { node.marks.forEach { add(markElement(it)) } }
        }
        is ChipNode -> buildJsonObject {
            put("type", "core:chip")
            put("id", node.id.value)
            put("label", node.label)
            if (node.chipType != dev.methode.editor.core.BuiltInTypes.chip) put("chipType", node.chipType.value)
            if (node.payload.isNotEmpty()) {
                putJsonObject("payload") { node.payload.forEach { (key, value) -> put(key, value) } }
            }
        }
        else -> error("Unsupported rich-text node: ${node.type}")
    }

    private fun markElement(mark: Mark): JsonElement = buildJsonObject {
        when (mark) {
            Bold -> put("type", "core:bold")
            Italic -> put("type", "core:italic")
            InlineCode -> put("type", "core:inline-code")
            is Link -> {
                put("type", "core:link")
                put("href", mark.href)
                mark.title?.let { put("title", it) }
            }
            is ExtensionMark -> {
                put("type", mark.type.value)
                mark.attributes.forEach { (key, value) -> put(key, value) }
            }
        }
    }

    private fun unknownRawDiagnostics(node: RichTextNode): List<Diagnostic> = when (node) {
        is UnknownNode -> try {
            json.parseToJsonElement(node.rawJson).asObject("unknown").let { emptyList() }
        } catch (error: Exception) {
            listOf(Diagnostic(
                DiagnosticCode.MALFORMED_UNKNOWN_EXTENSION,
                "Unknown extension payload must be a valid JSON object.",
                "unknown:${node.id.value}",
                nodeId = node.id,
                type = node.type,
            ))
        }
        is DocumentNode -> node.content.flatMap(::unknownRawDiagnostics)
        is ParagraphNode -> node.content.flatMap(::unknownRawDiagnostics)
        is HeadingNode -> node.content.flatMap(::unknownRawDiagnostics)
        is CodeBlockNode -> node.content.flatMap(::unknownRawDiagnostics)
        is TodoNode -> node.content.flatMap(::unknownRawDiagnostics)
        is ToggleNode -> node.content.flatMap(::unknownRawDiagnostics) + node.children.flatMap(::unknownRawDiagnostics)
        is QuoteNode -> node.children.flatMap(::unknownRawDiagnostics)
        is TableNode -> node.rows.flatMap(::unknownRawDiagnostics)
        is TableRow -> node.cells.flatMap(::unknownRawDiagnostics)
        is TableCell -> node.blocks.flatMap(::unknownRawDiagnostics)
        is BulletListNode -> node.items.flatMap(::unknownRawDiagnostics)
        is OrderedListNode -> node.items.flatMap(::unknownRawDiagnostics)
        is ListItemNode -> node.content.flatMap(::unknownRawDiagnostics)
        is TextNode -> emptyList()
        is ChipNode -> emptyList()
        else -> emptyList()
    }

    private fun failure(code: DiagnosticCode, message: String, path: String = "$") =
        CanonicalJsonDecodeResult(null, listOf(Diagnostic(code, message, path)))

    private fun JsonObject.required(name: String, path: String): JsonElement = this[name]
        ?: fail(DiagnosticCode.MISSING_FIELD, "Missing field '$name'.", "$path.$name")

    private fun JsonObject.requiredString(name: String, path: String): String = required(name, path)
        .asPrimitive("$path.$name").takeIf { it.isString }?.content
        ?: fail(DiagnosticCode.INVALID_FIELD, "Field '$name' must be a string.", "$path.$name")

    private fun JsonObject.optionalString(name: String, path: String): String? = this[name]?.let {
        it.asPrimitive("$path.$name").takeIf(JsonPrimitive::isString)?.content
            ?: fail(DiagnosticCode.INVALID_FIELD, "Field '$name' must be a string.", "$path.$name")
    }

    private fun JsonObject.requiredInt(name: String, path: String): Int = required(name, path)
        .asPrimitive("$path.$name").takeUnless(JsonPrimitive::isString)?.intOrNull
        ?: fail(DiagnosticCode.INVALID_FIELD, "Field '$name' must be an integer.", "$path.$name")

    private fun JsonObject.optionalInt(name: String, path: String): Int? = this[name]?.let {
        it.asPrimitive("$path.$name").takeUnless(JsonPrimitive::isString)?.intOrNull
            ?: fail(DiagnosticCode.INVALID_FIELD, "Field '$name' must be an integer.", "$path.$name")
    }

    private fun JsonObject.optionalBoolean(name: String, path: String): Boolean? = this[name]?.let {
        val primitive = it.asPrimitive("$path.$name")
        if (primitive.isString) fail(DiagnosticCode.INVALID_FIELD, "Field '$name' must be a boolean.", "$path.$name")
        primitive.content.toBooleanStrictOrNull()
            ?: fail(DiagnosticCode.INVALID_FIELD, "Field '$name' must be a boolean.", "$path.$name")
    }

    private fun JsonObject.requiredArray(name: String, path: String): JsonArray = required(name, path).asArray("$path.$name")

    private fun JsonObject.requiredNodeId(path: String): NodeId = NodeId(
        requiredString("id", path).also { if (it.isBlank()) fail(DiagnosticCode.EMPTY_NODE_ID, "Node IDs must not be blank.", "$path.id") },
    )

    private fun JsonElement.asObject(path: String): JsonObject = this as? JsonObject
        ?: fail(DiagnosticCode.INVALID_FIELD, "Expected an object.", path)

    private fun JsonElement.asArray(path: String): JsonArray = this as? JsonArray
        ?: fail(DiagnosticCode.INVALID_FIELD, "Expected an array.", path)

    private fun JsonElement.asPrimitive(path: String): JsonPrimitive = this as? JsonPrimitive
        ?: fail(DiagnosticCode.INVALID_FIELD, "Expected a primitive value.", path)

    private fun String.asTypeId(path: String): TypeId = TypeId(this).also {
        if (!NAMESPACED_ID.matches(this)) fail(DiagnosticCode.INVALID_TYPE_ID, "Type ID '$this' must use the namespace:name form.", path)
    }

    private fun String.maxNestingDepth(): Int {
        var depth = 0
        var max = 0
        var quoted = false
        var escaped = false
        for (character in this) {
            if (quoted) {
                if (escaped) escaped = false
                else if (character == '\\') escaped = true
                else if (character == '"') quoted = false
                continue
            }
            when (character) {
                '"' -> quoted = true
                '{', '[' -> {
                    depth++
                    if (depth > max) max = depth
                }
                '}', ']' -> depth--
            }
        }
        return max
    }

    private fun JsonFormatLimits.toConstraints() = DocumentConstraints(
        maxCharacters = maxDocumentCharacters,
        maxDepth = maxDocumentDepth,
        allowUnknownExtensions = allowUnknownExtensions,
    )

    private fun fail(code: DiagnosticCode, message: String, path: String): Nothing =
        throw JsonFormatException(code, message, path)

    private class JsonFormatException(
        val code: DiagnosticCode,
        override val message: String,
        val path: String,
    ) : Exception(message)

    private val NAMESPACED_ID = Regex("^[a-z][a-z0-9_.-]*:[a-z][a-z0-9_.-]*$")
}

public data class JsonFormatLimits(
    public val maxInputCharacters: Int = 1_000_000,
    public val maxDocumentCharacters: Int = 100_000,
    public val maxDocumentDepth: Int = 64,
    public val maxJsonDepth: Int = 128,
    public val allowUnknownExtensions: Boolean = true,
)

public data class CanonicalJsonEncodeResult(
    public val source: String?,
    public val diagnostics: List<Diagnostic> = emptyList(),
) {
    public val isSuccess: Boolean get() = source != null && diagnostics.none { it.severity == DiagnosticSeverity.ERROR }

    public fun getOrThrow(): String = source ?: error(diagnostics.joinToString { it.message })
}

public data class CanonicalJsonDecodeResult(
    public val document: RichTextDocument?,
    public val diagnostics: List<Diagnostic> = emptyList(),
) {
    public val isSuccess: Boolean get() = document != null && diagnostics.none { it.severity == DiagnosticSeverity.ERROR }

    public fun getOrThrow(): RichTextDocument = document ?: error(diagnostics.joinToString { it.message })
}
