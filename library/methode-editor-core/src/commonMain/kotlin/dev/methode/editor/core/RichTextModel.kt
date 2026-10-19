package dev.methode.editor.core

/** A namespaced, portable type identifier. */
public data class TypeId(public val value: String) {
    override fun toString(): String = value
}

/** A schema identity and its major version. */
public data class SchemaRef(
    public val id: TypeId,
    public val version: Int,
) {
    public constructor(id: String, version: Int) : this(TypeId(id), version)
}

/** The schema used by the first rich-text model. */
public typealias SchemaId = TypeId

public object BuiltInTypes {
    public val document: TypeId = TypeId("core:doc")
    public val paragraph: TypeId = TypeId("core:paragraph")
    public val heading: TypeId = TypeId("core:heading")
    public val bulletList: TypeId = TypeId("core:bullet-list")
    public val orderedList: TypeId = TypeId("core:ordered-list")
    public val listItem: TypeId = TypeId("core:list-item")
    public val codeBlock: TypeId = TypeId("core:code-block")
    public val todo: TypeId = TypeId("core:todo")
    public val toggle: TypeId = TypeId("core:toggle")
    public val quote: TypeId = TypeId("core:quote")
    public val table: TypeId = TypeId("core:table")
    public val tableRow: TypeId = TypeId("core:table-row")
    public val tableCell: TypeId = TypeId("core:table-cell")
    public val divider: TypeId = TypeId("core:divider")
    public val text: TypeId = TypeId("core:text")
    public val chip: TypeId = TypeId("core:chip")

    public val bold: TypeId = TypeId("core:bold")
    public val italic: TypeId = TypeId("core:italic")
    public val inlineCode: TypeId = TypeId("core:inline-code")
    public val link: TypeId = TypeId("core:link")
}

// Short names make the schema DSL readable without hiding the actual IDs.
public val document: TypeId get() = BuiltInTypes.document
public val paragraph: TypeId get() = BuiltInTypes.paragraph
public val heading: TypeId get() = BuiltInTypes.heading
public val bulletList: TypeId get() = BuiltInTypes.bulletList
public val orderedList: TypeId get() = BuiltInTypes.orderedList
public val listItem: TypeId get() = BuiltInTypes.listItem
public val codeBlock: TypeId get() = BuiltInTypes.codeBlock
public val todo: TypeId get() = BuiltInTypes.todo
public val toggle: TypeId get() = BuiltInTypes.toggle
public val quote: TypeId get() = BuiltInTypes.quote
public val table: TypeId get() = BuiltInTypes.table
public val tableRow: TypeId get() = BuiltInTypes.tableRow
public val tableCell: TypeId get() = BuiltInTypes.tableCell
public val divider: TypeId get() = BuiltInTypes.divider
public val text: TypeId get() = BuiltInTypes.text
public val chip: TypeId get() = BuiltInTypes.chip
public val bold: TypeId get() = BuiltInTypes.bold
public val italic: TypeId get() = BuiltInTypes.italic
public val inlineCode: TypeId get() = BuiltInTypes.inlineCode
public val link: TypeId get() = BuiltInTypes.link

public enum class NodeKind {
    DOCUMENT,
    BLOCK,
    INLINE,
}

public sealed interface RichTextNode {
    public val type: TypeId
}

public interface IdentifiedNode : RichTextNode {
    public val id: NodeId
}

public interface BlockNode : IdentifiedNode

/** An opaque extension node whose original JSON envelope must be preserved. */
public interface OpaqueNode : IdentifiedNode {
    public val rawJson: String
    public val kind: NodeKind
    public val rawEnvelopeIsObject: Boolean
        get() = rawJson.trim().let { it.length >= 2 && it.first() == '{' && it.last() == '}' }
}

/** A block whose visible content is made from other blocks. */
public interface WrapperNode : BlockNode

public interface InlineNode : RichTextNode

public data class DocumentNode(
    public val content: List<RichTextNode> = emptyList(),
) : RichTextNode {
    override val type: TypeId get() = BuiltInTypes.document
}

public data class ParagraphNode(
    override val id: NodeId,
    public val content: List<RichTextNode> = emptyList(),
) : BlockNode {
    override val type: TypeId get() = BuiltInTypes.paragraph
}

public data class HeadingNode(
    override val id: NodeId,
    public val level: Int,
    public val content: List<RichTextNode> = emptyList(),
) : BlockNode {
    override val type: TypeId get() = BuiltInTypes.heading
}

public data class BulletListNode(
    override val id: NodeId,
    public val items: List<ListItemNode> = emptyList(),
) : BlockNode {
    override val type: TypeId get() = BuiltInTypes.bulletList
}

public data class OrderedListNode(
    override val id: NodeId,
    public val items: List<ListItemNode> = emptyList(),
    public val start: Int = 1,
) : BlockNode {
    override val type: TypeId get() = BuiltInTypes.orderedList
}

public data class ListItemNode(
    override val id: NodeId,
    public val content: List<RichTextNode> = emptyList(),
) : BlockNode {
    override val type: TypeId get() = BuiltInTypes.listItem
}

/** A multiline, mark-free editable code block. */
public data class CodeBlockNode(
    override val id: NodeId,
    public val content: List<RichTextNode> = emptyList(),
    public val language: String? = null,
) : BlockNode {
    override val type: TypeId get() = BuiltInTypes.codeBlock
}

/** A native checkbox block with editable inline content. */
public data class TodoNode(
    override val id: NodeId,
    public val content: List<RichTextNode> = emptyList(),
    public val checked: Boolean = false,
) : BlockNode {
    override val type: TypeId get() = BuiltInTypes.todo
}

/** A collapsible block with an editable header and nested child blocks. */
public data class ToggleNode(
    override val id: NodeId,
    public val content: List<RichTextNode> = emptyList(),
    public val children: List<RichTextNode> = emptyList(),
    public val expanded: Boolean = true,
) : BlockNode {
    override val type: TypeId get() = BuiltInTypes.toggle
}

/** A quote wrapper containing one or more base blocks. */
public data class QuoteNode(
    override val id: NodeId,
    public val children: List<BlockNode> = emptyList(),
) : WrapperNode {
    override val type: TypeId get() = BuiltInTypes.quote
}

/** A row in a [TableNode]. Rows and cells are structural, not document blocks. */
public data class TableRow(
    public val cells: List<TableCell> = emptyList(),
) : RichTextNode {
    override val type: TypeId get() = BuiltInTypes.tableRow
}

/** A table cell containing one or more base blocks. */
public data class TableCell(
    public val blocks: List<BlockNode> = emptyList(),
) : RichTextNode {
    override val type: TypeId get() = BuiltInTypes.tableCell
}

/** A non-empty rectangular wrapper made from rows and cells. */
public data class TableNode(
    override val id: NodeId,
    public val rows: List<TableRow> = emptyList(),
) : WrapperNode {
    override val type: TypeId get() = BuiltInTypes.table
}

/** A non-text horizontal divider block. */
public data class DividerNode(
    override val id: NodeId,
) : BlockNode {
    override val type: TypeId get() = BuiltInTypes.divider
}

public data class TextNode(
    public val text: String,
    public val marks: List<Mark> = emptyList(),
) : InlineNode {
    override val type: TypeId get() = BuiltInTypes.text
}

public enum class ExtensionSplitPolicy { SAME_TYPE, PARAGRAPH, REJECT }
public enum class ExtensionMergePolicy { SAME_TYPE, REJECT }

/** A declared extension block whose inline content remains editable by core. */
public data class ExtensionTextNode(
    override val id: NodeId,
    override val type: TypeId,
    public val content: List<RichTextNode> = emptyList(),
    public val attributes: Map<String, String> = emptyMap(),
    public val splitPolicy: ExtensionSplitPolicy = ExtensionSplitPolicy.REJECT,
    public val mergePolicy: ExtensionMergePolicy = ExtensionMergePolicy.REJECT,
) : BlockNode

/** An atomic inline entity. Its logical text length is one UTF-16 position. */
public data class ChipNode(
    override val id: NodeId,
    public val label: String,
    public val payload: Map<String, String> = emptyMap(),
    public val chipType: TypeId = BuiltInTypes.chip,
) : InlineNode, IdentifiedNode {
    /** The schema node stays core:chip; [chipType] identifies the host entity kind. */
    override val type: TypeId get() = BuiltInTypes.chip
}

/** Host-provided metadata used when inserting atomic chips. */
public data class ChipDefinition(
    public val type: TypeId,
    public val id: String,
    public val label: String,
    public val payload: Map<String, String> = emptyMap(),
)

/**
 * An extension node whose original envelope is retained byte-for-byte.
 * It is intentionally opaque to the core and therefore cannot gain children
 * or editable text accidentally.
 */
public data class UnknownNode(
    override val id: NodeId,
    override val type: TypeId,
    override val rawJson: String,
    override val kind: NodeKind = NodeKind.BLOCK,
) : OpaqueNode

/** An opaque extension block. Keeping it a [BlockNode] preserves atom selection and placement. */
public data class UnknownBlockNode(
    override val id: NodeId,
    override val type: TypeId,
    override val rawJson: String,
) : BlockNode, OpaqueNode {
    override val kind: NodeKind get() = NodeKind.BLOCK
}

public sealed interface Mark {
    public val type: TypeId
}

public data object Bold : Mark {
    override val type: TypeId get() = BuiltInTypes.bold
}

public data object Italic : Mark {
    override val type: TypeId get() = BuiltInTypes.italic
}

public data object InlineCode : Mark {
    override val type: TypeId get() = BuiltInTypes.inlineCode
}

public data class Link(
    public val href: String,
    public val title: String? = null,
) : Mark {
    override val type: TypeId get() = BuiltInTypes.link
}

/** An extension mark can be preserved by a format adapter without core knowing its fields. */
public data class ExtensionMark(
    override val type: TypeId,
    public val attributes: Map<String, String> = emptyMap(),
) : Mark

public data class RichTextDocument(
    public val id: DocumentId,
    public val schema: SchemaRef = RichTextSchemas.richText.ref,
    public val root: DocumentNode = DocumentNode(),
) {
    public constructor(id: DocumentId, blocks: List<BlockNode>) : this(
        id = id,
        root = DocumentNode(blocks),
    )

    public val blocks: List<BlockNode>
        get() = root.content.filterIsInstance<BlockNode>()
}

public object RichTextSchemas {
    public val richText: RichTextSchema = RichTextSchema(
        ref = SchemaRef("methode:rich-text", 2),
        nodes = listOf(
            NodeDefinition(BuiltInTypes.document, NodeKind.DOCUMENT, setOf(
                BuiltInTypes.paragraph, BuiltInTypes.heading,
                BuiltInTypes.bulletList, BuiltInTypes.orderedList, BuiltInTypes.codeBlock,
                BuiltInTypes.todo, BuiltInTypes.toggle, BuiltInTypes.quote, BuiltInTypes.table,
                BuiltInTypes.divider,
            )),
            NodeDefinition(BuiltInTypes.paragraph, NodeKind.BLOCK, setOf(BuiltInTypes.text, BuiltInTypes.chip)),
            NodeDefinition(BuiltInTypes.heading, NodeKind.BLOCK, setOf(BuiltInTypes.text, BuiltInTypes.chip)),
            NodeDefinition(BuiltInTypes.codeBlock, NodeKind.BLOCK, setOf(BuiltInTypes.text)),
            NodeDefinition(BuiltInTypes.todo, NodeKind.BLOCK, setOf(BuiltInTypes.text, BuiltInTypes.chip)),
            NodeDefinition(BuiltInTypes.toggle, NodeKind.BLOCK, setOf(
                BuiltInTypes.text, BuiltInTypes.chip,
                BuiltInTypes.paragraph, BuiltInTypes.heading, BuiltInTypes.codeBlock,
                BuiltInTypes.todo, BuiltInTypes.toggle,
                BuiltInTypes.bulletList, BuiltInTypes.orderedList, BuiltInTypes.divider,
            )),
            NodeDefinition(BuiltInTypes.quote, NodeKind.BLOCK, quoteBlockTypes),
            NodeDefinition(BuiltInTypes.table, NodeKind.BLOCK, setOf(BuiltInTypes.tableRow)),
            NodeDefinition(BuiltInTypes.tableRow, NodeKind.BLOCK, setOf(BuiltInTypes.tableCell)),
            NodeDefinition(BuiltInTypes.tableCell, NodeKind.BLOCK, tableCellBlockTypes),
            NodeDefinition(BuiltInTypes.divider, NodeKind.BLOCK),
            NodeDefinition(BuiltInTypes.bulletList, NodeKind.BLOCK, setOf(BuiltInTypes.listItem)),
            NodeDefinition(BuiltInTypes.orderedList, NodeKind.BLOCK, setOf(BuiltInTypes.listItem)),
            NodeDefinition(BuiltInTypes.listItem, NodeKind.BLOCK, setOf(
                BuiltInTypes.paragraph, BuiltInTypes.heading,
                BuiltInTypes.bulletList, BuiltInTypes.orderedList, BuiltInTypes.codeBlock,
                BuiltInTypes.todo, BuiltInTypes.toggle, BuiltInTypes.quote, BuiltInTypes.divider,
            )),
            NodeDefinition(BuiltInTypes.text, NodeKind.INLINE),
            NodeDefinition(BuiltInTypes.chip, NodeKind.INLINE),
        ),
        marks = listOf(
            MarkDefinition(BuiltInTypes.bold),
            MarkDefinition(BuiltInTypes.italic),
            MarkDefinition(BuiltInTypes.inlineCode),
            MarkDefinition(BuiltInTypes.link),
        ),
    )

    public val compiled: CompiledSchema by lazy {
        SchemaCompiler.compile(richText).getOrThrow()
    }
}

public data class NodeDefinition(
    public val type: TypeId,
    public val kind: NodeKind,
    /** Null means that this node does not impose a child-type restriction. */
    public val allowedChildren: Set<TypeId>? = null,
)

public data class MarkDefinition(public val type: TypeId)

public data class RichTextSchema(
    public val ref: SchemaRef,
    public val nodes: List<NodeDefinition>,
    public val marks: List<MarkDefinition>,
    public val rootType: TypeId = BuiltInTypes.document,
)

public fun RichTextSchema.compile(): SchemaCompilationResult = SchemaCompiler.compile(this)

public class SchemaBuilder internal constructor(private val ref: SchemaRef) {
    private val nodeDefinitions = mutableListOf<NodeDefinition>()
    private val markDefinitions = mutableListOf<MarkDefinition>()

    public fun nodes(vararg definitions: NodeDefinition) {
        nodeDefinitions += definitions
    }

    public fun nodes(vararg types: TypeId) {
        types.map { builtInNodeDefinition(it) ?: NodeDefinition(it, NodeKind.BLOCK) }
            .forEach(nodeDefinitions::add)
    }

    public fun node(definition: NodeDefinition) {
        nodeDefinitions += definition
    }

    public fun marks(vararg definitions: MarkDefinition) {
        markDefinitions += definitions
    }

    public fun marks(vararg types: TypeId) {
        types.forEach { markDefinitions += MarkDefinition(it) }
    }

    internal fun build(): RichTextSchema = RichTextSchema(ref, nodeDefinitions.toList(), markDefinitions.toList())
}

public fun richTextSchema(
    id: SchemaId = SchemaId("methode:rich-text"),
    version: Int = 1,
    configure: SchemaBuilder.() -> Unit,
): RichTextSchema = SchemaBuilder(SchemaRef(id, version)).apply(configure).build()

public fun richTextSchema(ref: SchemaRef, configure: SchemaBuilder.() -> Unit): RichTextSchema =
    SchemaBuilder(ref).apply(configure).build()

private fun builtInNodeDefinition(type: TypeId): NodeDefinition? = when (type) {
    BuiltInTypes.document -> NodeDefinition(type, NodeKind.DOCUMENT, setOf(
        BuiltInTypes.paragraph, BuiltInTypes.heading,
        BuiltInTypes.bulletList, BuiltInTypes.orderedList, BuiltInTypes.codeBlock,
    ))
    BuiltInTypes.paragraph, BuiltInTypes.heading -> NodeDefinition(type, NodeKind.BLOCK, setOf(BuiltInTypes.text, BuiltInTypes.chip))
    BuiltInTypes.codeBlock -> NodeDefinition(type, NodeKind.BLOCK, setOf(BuiltInTypes.text))
    BuiltInTypes.todo -> NodeDefinition(type, NodeKind.BLOCK, setOf(BuiltInTypes.text, BuiltInTypes.chip))
    BuiltInTypes.toggle -> NodeDefinition(type, NodeKind.BLOCK, setOf(
        BuiltInTypes.text, BuiltInTypes.chip,
        BuiltInTypes.paragraph, BuiltInTypes.heading, BuiltInTypes.codeBlock,
        BuiltInTypes.todo, BuiltInTypes.toggle,
        BuiltInTypes.bulletList, BuiltInTypes.orderedList, BuiltInTypes.divider,
    ))
    BuiltInTypes.quote -> NodeDefinition(type, NodeKind.BLOCK, quoteBlockTypes)
    BuiltInTypes.table -> NodeDefinition(type, NodeKind.BLOCK, setOf(BuiltInTypes.tableRow))
    BuiltInTypes.tableRow -> NodeDefinition(type, NodeKind.BLOCK, setOf(BuiltInTypes.tableCell))
    BuiltInTypes.tableCell -> NodeDefinition(type, NodeKind.BLOCK, tableCellBlockTypes)
    BuiltInTypes.divider -> NodeDefinition(type, NodeKind.BLOCK)
    BuiltInTypes.bulletList, BuiltInTypes.orderedList -> NodeDefinition(type, NodeKind.BLOCK, setOf(BuiltInTypes.listItem))
    BuiltInTypes.listItem -> NodeDefinition(type, NodeKind.BLOCK, setOf(
        BuiltInTypes.paragraph, BuiltInTypes.heading,
        BuiltInTypes.bulletList, BuiltInTypes.orderedList, BuiltInTypes.codeBlock,
        BuiltInTypes.todo, BuiltInTypes.toggle, BuiltInTypes.quote, BuiltInTypes.divider,
    ))
    BuiltInTypes.text -> NodeDefinition(type, NodeKind.INLINE)
    BuiltInTypes.chip -> NodeDefinition(type, NodeKind.INLINE)
    else -> null
}

private val quoteBlockTypes: Set<TypeId> = setOf(
    BuiltInTypes.paragraph,
    BuiltInTypes.bulletList,
    BuiltInTypes.orderedList,
)

private val tableCellBlockTypes: Set<TypeId> = setOf(
    BuiltInTypes.paragraph,
    BuiltInTypes.bulletList,
    BuiltInTypes.orderedList,
    BuiltInTypes.toggle,
    BuiltInTypes.todo,
)

public enum class DiagnosticSeverity { INFO, WARNING, ERROR }

public enum class DiagnosticCode {
    MALFORMED_JSON,
    INVALID_FORMAT,
    MISSING_FIELD,
    INVALID_FIELD,
    INVALID_TYPE_ID,
    INVALID_SCHEMA_REF,
    INVALID_VERSION,
    DUPLICATE_TYPE_ID,
    UNKNOWN_TYPE_REFERENCE,
    MISSING_ROOT,
    INVALID_ROOT_TYPE,
    SCHEMA_MISMATCH,
    UNKNOWN_NODE_TYPE,
    INVALID_NODE_KIND,
    INVALID_CHILD,
    EMPTY_DOCUMENT_ID,
    DUPLICATE_NODE_ID,
    EMPTY_NODE_ID,
    INVALID_HEADING_LEVEL,
    INVALID_LIST_START,
    UNSUPPORTED_MARK,
    DUPLICATE_MARK,
    INVALID_LINK,
    INVALID_TEXT_BOUNDARY,
    SELECTION_FALLBACK,
    MAX_CHARACTERS,
    MAX_DEPTH,
    UNKNOWN_EXTENSION,
    MALFORMED_UNKNOWN_EXTENSION,
    POLICY_REJECTED,
}

public data class Diagnostic(
    public val code: DiagnosticCode,
    public val message: String,
    public val path: String = "",
    public val severity: DiagnosticSeverity = DiagnosticSeverity.ERROR,
    public val nodeId: NodeId? = null,
    public val type: TypeId? = null,
)

public sealed interface SchemaCompilationResult {
    public data class Success(public val schema: CompiledSchema) : SchemaCompilationResult
    public data class Failure(public val diagnostics: List<Diagnostic>) : SchemaCompilationResult
}

public data class CompiledSchema(
    public val source: RichTextSchema,
    public val nodes: Map<TypeId, NodeDefinition>,
    public val marks: Map<TypeId, MarkDefinition>,
) {
    public val ref: SchemaRef get() = source.ref
}

public object SchemaCompiler {
    public fun compile(schema: RichTextSchema): SchemaCompilationResult {
        val diagnostics = mutableListOf<Diagnostic>()
        validateSchemaId(schema.ref, diagnostics)
        if (schema.ref.version <= 0) diagnostics += Diagnostic(
            DiagnosticCode.INVALID_VERSION,
            "Schema version must be positive.",
            "schema.version",
        )
        if (schema.nodes.isEmpty()) diagnostics += Diagnostic(
            DiagnosticCode.MISSING_ROOT,
            "Schema must declare at least its root node.",
            "schema.nodes",
        )

        val nodes = linkedMapOf<TypeId, NodeDefinition>()
        schema.nodes.forEach { definition ->
            validateTypeId(definition.type, "schema.nodes", diagnostics)
            if (nodes.put(definition.type, definition) != null) diagnostics += Diagnostic(
                DiagnosticCode.DUPLICATE_TYPE_ID,
                "Node type '${definition.type}' is declared more than once.",
                "schema.nodes.${definition.type}",
                type = definition.type,
            )
        }
        val marks = linkedMapOf<TypeId, MarkDefinition>()
        schema.marks.forEach { definition ->
            validateTypeId(definition.type, "schema.marks", diagnostics)
            if (marks.put(definition.type, definition) != null) diagnostics += Diagnostic(
                DiagnosticCode.DUPLICATE_TYPE_ID,
                "Mark type '${definition.type}' is declared more than once.",
                "schema.marks.${definition.type}",
                type = definition.type,
            )
        }
        val root = nodes[schema.rootType]
        if (root == null) diagnostics += Diagnostic(
            DiagnosticCode.MISSING_ROOT,
            "Root type '${schema.rootType}' is not declared.",
            "schema.rootType",
            type = schema.rootType,
        ) else if (root.kind != NodeKind.DOCUMENT) diagnostics += Diagnostic(
            DiagnosticCode.INVALID_ROOT_TYPE,
            "Root type must be a document node.",
            "schema.rootType",
            type = schema.rootType,
        )
        nodes.values.forEach { definition ->
            definition.allowedChildren.orEmpty().forEach { child ->
                if (child !in nodes) diagnostics += Diagnostic(
                    DiagnosticCode.UNKNOWN_TYPE_REFERENCE,
                    "Node '${definition.type}' references undeclared child '$child'.",
                    "schema.nodes.${definition.type}.allowedChildren",
                    type = child,
                )
            }
        }
        return if (diagnostics.any { it.severity == DiagnosticSeverity.ERROR }) {
            SchemaCompilationResult.Failure(diagnostics.toList())
        } else {
            SchemaCompilationResult.Success(CompiledSchema(schema, nodes.toMap(), marks.toMap()))
        }
    }

    public fun compileOrThrow(schema: RichTextSchema): CompiledSchema = compile(schema).getOrThrow()
}

public fun SchemaCompilationResult.getOrThrow(): CompiledSchema = when (this) {
    is SchemaCompilationResult.Success -> schema
    is SchemaCompilationResult.Failure -> error(diagnostics.joinToString { it.message })
}

private fun validateSchemaId(ref: SchemaRef, diagnostics: MutableList<Diagnostic>) {
    validateTypeId(ref.id, "schema.id", diagnostics)
}

private fun validateTypeId(type: TypeId, path: String, diagnostics: MutableList<Diagnostic>) {
    if (!NAMESPACED_ID.matches(type.value)) diagnostics += Diagnostic(
        DiagnosticCode.INVALID_TYPE_ID,
        "Type ID '${type.value}' must use the namespace:name form.",
        path,
        type = type,
    )
}

private val NAMESPACED_ID = Regex("^[a-z][a-z0-9_.-]*:[a-z][a-z0-9_.-]*$")

public data class DocumentConstraints(
    public val maxCharacters: Int = 100_000,
    public val maxDepth: Int = 64,
    public val allowUnknownExtensions: Boolean = true,
)

public typealias EditorConstraints = DocumentConstraints

public enum class PolicyAction { READ, PRESERVE_UNKNOWN }

public data class PolicyRequest(
    public val action: PolicyAction,
    public val type: TypeId,
)

public data class PolicyDecision(
    public val allowed: Boolean,
    public val diagnostic: Diagnostic? = null,
)

public fun interface DocumentPolicy {
    public fun evaluate(request: PolicyRequest): PolicyDecision
}

public object AllowAllPolicy : DocumentPolicy {
    override fun evaluate(request: PolicyRequest): PolicyDecision = PolicyDecision(allowed = true)
}

public data class ValidationResult(public val diagnostics: List<Diagnostic>) {
    public val isValid: Boolean get() = diagnostics.none { it.severity == DiagnosticSeverity.ERROR }
}

public object SchemaValidator {
    public fun validate(
        document: RichTextDocument,
        schema: CompiledSchema = RichTextSchemas.compiled,
        constraints: DocumentConstraints = DocumentConstraints(),
        policy: DocumentPolicy = AllowAllPolicy,
    ): ValidationResult {
        val diagnostics = mutableListOf<Diagnostic>()
        val ids = mutableSetOf<NodeId>()
        if (document.id.value.isBlank()) diagnostics += Diagnostic(
            DiagnosticCode.EMPTY_DOCUMENT_ID,
            "Document IDs must not be blank.",
            "documentId",
        )
        if (document.schema != schema.ref) diagnostics += Diagnostic(
            DiagnosticCode.SCHEMA_MISMATCH,
            "Document schema does not match the compiled schema.",
            "schema",
        )
        validateNode(
            node = document.root,
            parent = null,
            path = "root",
            depth = 0,
            schema = schema,
            constraints = constraints,
            policy = policy,
            ids = ids,
            diagnostics = diagnostics,
        )
        val characters = document.root.content.sumOf(::textLength)
        if (characters > constraints.maxCharacters) diagnostics += Diagnostic(
            DiagnosticCode.MAX_CHARACTERS,
            "Document exceeds the maximum character count.",
            "root",
        )
        return ValidationResult(diagnostics.toList())
    }

    public fun validateOrThrow(
        document: RichTextDocument,
        schema: CompiledSchema = RichTextSchemas.compiled,
        constraints: DocumentConstraints = DocumentConstraints(),
        policy: DocumentPolicy = AllowAllPolicy,
    ): RichTextDocument {
        val result = validate(document, schema, constraints, policy)
        check(result.isValid) { result.diagnostics.joinToString { it.message } }
        return document
    }

    private fun validateNode(
        node: RichTextNode,
        parent: TypeId?,
        path: String,
        depth: Int,
        schema: CompiledSchema,
        constraints: DocumentConstraints,
        policy: DocumentPolicy,
        ids: MutableSet<NodeId>,
        diagnostics: MutableList<Diagnostic>,
    ) {
        if (depth > constraints.maxDepth) diagnostics += Diagnostic(
            DiagnosticCode.MAX_DEPTH,
            "Document exceeds the maximum nesting depth.",
            path,
        )
        if (node is IdentifiedNode) {
            if (node.id.value.isBlank()) diagnostics += Diagnostic(
                DiagnosticCode.EMPTY_NODE_ID,
                "Node IDs must not be blank.",
                path,
                nodeId = node.id,
            )
            if (!ids.add(node.id)) diagnostics += Diagnostic(
                DiagnosticCode.DUPLICATE_NODE_ID,
                "Node ID '${node.id.value}' is used more than once.",
                path,
                nodeId = node.id,
            )
        }
        val decision = policy.evaluate(PolicyRequest(PolicyAction.READ, node.type))
        if (!decision.allowed) diagnostics += decision.diagnostic ?: Diagnostic(
            DiagnosticCode.POLICY_REJECTED,
            "Policy rejected node '${node.type}'.",
            path,
            nodeId = (node as? IdentifiedNode)?.id,
            type = node.type,
        )
        if (node is OpaqueNode) {
            if (!NAMESPACED_ID.matches(node.type.value)) diagnostics += Diagnostic(
                DiagnosticCode.INVALID_TYPE_ID,
                "Unknown extension type '${node.type}' must use the namespace:name form.",
                path,
                nodeId = node.id,
                type = node.type,
            )
            val expectedKind = when (parent) {
                BuiltInTypes.paragraph, BuiltInTypes.heading, BuiltInTypes.codeBlock -> NodeKind.INLINE
                null -> NodeKind.BLOCK
                else -> NodeKind.BLOCK
            }
            if (node.kind != expectedKind) diagnostics += Diagnostic(
                DiagnosticCode.INVALID_CHILD,
                "Unknown node '${node.type}' has kind ${node.kind.name}, expected ${expectedKind.name} here.",
                path,
                nodeId = node.id,
                type = node.type,
            )
            if (!constraints.allowUnknownExtensions) diagnostics += Diagnostic(
                DiagnosticCode.UNKNOWN_EXTENSION,
                "Unknown extension nodes are not allowed by the constraints.",
                path,
                nodeId = node.id,
                type = node.type,
            )
            if (node.type.value.startsWith("core:")) diagnostics += Diagnostic(
                DiagnosticCode.UNKNOWN_NODE_TYPE,
                "Built-in nodes must be represented by their typed model.",
                path,
                nodeId = node.id,
                type = node.type,
            )
            if (!node.rawEnvelopeIsObject) diagnostics += Diagnostic(
                DiagnosticCode.MALFORMED_UNKNOWN_EXTENSION,
                "Unknown extension payload must be a JSON object envelope.",
                path,
                nodeId = node.id,
                type = node.type,
            )
            if (!policy.evaluate(PolicyRequest(PolicyAction.PRESERVE_UNKNOWN, node.type)).allowed) diagnostics += Diagnostic(
                DiagnosticCode.POLICY_REJECTED,
                "Policy rejected preservation of unknown node '${node.type}'.",
                path,
                nodeId = node.id,
                type = node.type,
            )
            return
        }
        val definition = schema.nodes[node.type]
        if (definition == null) diagnostics += Diagnostic(
            DiagnosticCode.UNKNOWN_NODE_TYPE,
            "Node type '${node.type}' is not declared by the schema.",
            path,
            nodeId = (node as? IdentifiedNode)?.id,
            type = node.type,
        ) else {
            val actualKind = when (node) {
                is DocumentNode -> NodeKind.DOCUMENT
                is InlineNode -> NodeKind.INLINE
                else -> NodeKind.BLOCK
            }
            if (definition.kind != actualKind) diagnostics += Diagnostic(
                DiagnosticCode.INVALID_NODE_KIND,
                "Node '${node.type}' has kind ${actualKind.name}, expected ${definition.kind.name}.",
                path,
                nodeId = (node as? IdentifiedNode)?.id,
                type = node.type,
            )
        }
        val parentDefinition = parent?.let(schema.nodes::get)
        if (node !is OpaqueNode && parent != null &&
            (parentDefinition == null || parentDefinition.allowedChildren?.contains(node.type) == false)
        ) diagnostics += Diagnostic(
            DiagnosticCode.INVALID_CHILD,
            "Node '${node.type}' is not allowed inside '$parent'.",
            path,
            nodeId = (node as? IdentifiedNode)?.id,
            type = node.type,
        )
        when (node) {
            is DocumentNode -> node.content.forEachIndexed { index, child ->
                validateNode(child, node.type, "$path.content[$index]", depth + 1, schema, constraints, policy, ids, diagnostics)
            }
            is ParagraphNode -> validateInlineContent(node.content, node, path, depth, schema, constraints, policy, ids, diagnostics)
            is ExtensionTextNode -> validateInlineContent(node.content, node, path, depth, schema, constraints, policy, ids, diagnostics)
            is HeadingNode -> {
                if (node.level !in 1..6) diagnostics += Diagnostic(
                    DiagnosticCode.INVALID_HEADING_LEVEL,
                    "Heading level must be between 1 and 6.",
                    path,
                    nodeId = node.id,
                )
                validateInlineContent(node.content, node, path, depth, schema, constraints, policy, ids, diagnostics)
            }
            is CodeBlockNode -> validateInlineContent(node.content, node, path, depth, schema, constraints, policy, ids, diagnostics)
            is TodoNode -> {
                validateInlineContent(node.content, node, path, depth, schema, constraints, policy, ids, diagnostics)
            }
            is ToggleNode -> {
                validateInlineContent(node.content, node, path, depth, schema, constraints, policy, ids, diagnostics)
                node.children.forEachIndexed { index, child ->
                    validateNode(child, node.type, "$path.children[$index]", depth + 1, schema, constraints, policy, ids, diagnostics)
                }
            }
            is QuoteNode -> validateBlockChildren(
                children = node.children,
                ownerType = node.type,
                path = path,
                depth = depth,
                schema = schema,
                constraints = constraints,
                policy = policy,
                ids = ids,
                diagnostics = diagnostics,
            )
            is TableNode -> {
                if (node.rows.isEmpty()) diagnostics += Diagnostic(
                    DiagnosticCode.INVALID_CHILD,
                    "Tables must contain at least one row.",
                    path,
                    nodeId = node.id,
                )
                val width = node.rows.firstOrNull()?.cells?.size
                node.rows.forEachIndexed { index, row ->
                    if (width != null && row.cells.size != width) diagnostics += Diagnostic(
                        DiagnosticCode.INVALID_CHILD,
                        "All table rows must contain the same number of cells.",
                        "$path.rows[$index].cells",
                        nodeId = node.id,
                    )
                    validateNode(row, node.type, "$path.rows[$index]", depth + 1, schema, constraints, policy, ids, diagnostics)
                }
            }
            is TableRow -> {
                if (node.cells.isEmpty()) diagnostics += Diagnostic(
                    DiagnosticCode.INVALID_CHILD,
                    "Table rows must contain at least one cell.",
                    path,
                )
                node.cells.forEachIndexed { index, cell ->
                    validateNode(cell, node.type, "$path.cells[$index]", depth + 1, schema, constraints, policy, ids, diagnostics)
                }
            }
            is TableCell -> {
                if (node.blocks.isEmpty()) diagnostics += Diagnostic(
                    DiagnosticCode.INVALID_CHILD,
                    "Table cells must contain at least one block.",
                    path,
                )
                validateBlockChildren(
                    children = node.blocks,
                    ownerType = node.type,
                    path = path,
                    depth = depth,
                    schema = schema,
                    constraints = constraints,
                    policy = policy,
                    ids = ids,
                    diagnostics = diagnostics,
                )
            }
            is DividerNode -> Unit
            is BulletListNode -> node.items.forEachIndexed { index, item ->
                validateNode(item, node.type, "$path.items[$index]", depth + 1, schema, constraints, policy, ids, diagnostics)
            }
            is OrderedListNode -> {
                if (node.start < 1) diagnostics += Diagnostic(
                    DiagnosticCode.INVALID_LIST_START,
                    "Ordered list start must be positive.",
                    path,
                    nodeId = node.id,
                )
                node.items.forEachIndexed { index, item ->
                    validateNode(item, node.type, "$path.items[$index]", depth + 1, schema, constraints, policy, ids, diagnostics)
                }
            }
            is ListItemNode -> node.content.forEachIndexed { index, child ->
                validateNode(child, node.type, "$path.content[$index]", depth + 1, schema, constraints, policy, ids, diagnostics)
            }
            is TextNode -> validateMarks(node, path, schema, diagnostics)
            is ChipNode -> if (node.label.isEmpty()) diagnostics += Diagnostic(
                DiagnosticCode.INVALID_FIELD,
                "Chip labels must not be empty.",
                path,
                nodeId = node.id,
            )
            is OpaqueNode -> Unit
            else -> Unit
        }
    }

    private fun validateInlineContent(
        content: List<RichTextNode>,
        owner: IdentifiedNode,
        path: String,
        depth: Int,
        schema: CompiledSchema,
        constraints: DocumentConstraints,
        policy: DocumentPolicy,
        ids: MutableSet<NodeId>,
        diagnostics: MutableList<Diagnostic>,
    ) {
        content.forEachIndexed { index, child ->
            if (child !is InlineNode && !(child is OpaqueNode && child.kind == NodeKind.INLINE)) diagnostics += Diagnostic(
                DiagnosticCode.INVALID_CHILD,
                "Text containers may only contain inline nodes.",
                "$path.content[$index]",
                nodeId = owner.id,
            )
            validateNode(child, owner.type, "$path.content[$index]", depth + 1, schema, constraints, policy, ids, diagnostics)
        }
    }

    private fun validateBlockChildren(
        children: List<BlockNode>,
        ownerType: TypeId,
        path: String,
        depth: Int,
        schema: CompiledSchema,
        constraints: DocumentConstraints,
        policy: DocumentPolicy,
        ids: MutableSet<NodeId>,
        diagnostics: MutableList<Diagnostic>,
    ) {
        if (children.isEmpty()) diagnostics += Diagnostic(
            DiagnosticCode.INVALID_CHILD,
            "Wrapper blocks must contain at least one block.",
            path,
            type = ownerType,
        )
        children.forEachIndexed { index, child ->
            validateNode(child, ownerType, "$path.children[$index]", depth + 1, schema, constraints, policy, ids, diagnostics)
        }
    }

    private fun validateMarks(
        node: TextNode,
        path: String,
        schema: CompiledSchema,
        diagnostics: MutableList<Diagnostic>,
    ) {
        val seen = mutableSetOf<TypeId>()
        node.marks.forEach { mark ->
            if (schema.marks[mark.type] == null) diagnostics += Diagnostic(
                DiagnosticCode.UNSUPPORTED_MARK,
                "Mark '${mark.type}' is not declared by the schema.",
                path,
                type = mark.type,
            )
            if (!seen.add(mark.type)) diagnostics += Diagnostic(
                DiagnosticCode.DUPLICATE_MARK,
                "Mark '${mark.type}' occurs more than once on a text leaf.",
                path,
                type = mark.type,
            )
            if (mark is Link && (mark.href.isBlank() || mark.href.any { it.code < 0x20 })) diagnostics += Diagnostic(
                DiagnosticCode.INVALID_LINK,
                "Link href must be non-blank and contain no control characters.",
                path,
                type = mark.type,
            )
        }
    }
}

public data class NormalizationResult(
    public val document: RichTextDocument,
    public val diagnostics: List<Diagnostic> = emptyList(),
)

public object DocumentNormalizer {
    public fun normalize(
        document: RichTextDocument,
        schema: CompiledSchema = RichTextSchemas.compiled,
        ensureTrailingParagraph: Boolean = true,
    ): NormalizationResult {
        val normalizedRoot = normalizeDocumentNode(document.root, document.id, schema, ensureTrailingParagraph)
        return NormalizationResult(document.copy(root = normalizedRoot))
    }

    private fun normalizeDocumentNode(
        node: DocumentNode,
        documentId: DocumentId?,
        schema: CompiledSchema,
        ensureTrailingParagraph: Boolean,
    ): DocumentNode {
        val content = node.content.map(::normalizeNode).toMutableList()
        val lastBlock = content.lastOrNull() as? BlockNode
        val rootAllowsParagraph = schema.nodes[BuiltInTypes.paragraph] != null &&
            schema.nodes[schema.source.rootType]?.allowedChildren?.let { BuiltInTypes.paragraph in it } != false
        if (rootAllowsParagraph && (content.isEmpty() ||
                ensureTrailingParagraph && (lastBlock !is ParagraphNode || lastBlock.content.isNotEmpty()))) {
            val usedIds = content.flatMapTo(mutableSetOf(), ::nodeIds)
            val baseId = NodeId("${documentId?.value ?: "document"}-paragraph")
            var paragraphId = baseId
            var suffix = 1
            while (!usedIds.add(paragraphId)) {
                paragraphId = NodeId("${baseId.value}-$suffix")
                suffix++
            }
            content += ParagraphNode(paragraphId)
        }
        return DocumentNode(content)
    }

    private fun nodeIds(node: RichTextNode): Set<NodeId> = when (node) {
        is DocumentNode -> node.content.flatMapTo(mutableSetOf(), ::nodeIds)
        is BulletListNode -> buildSet { add(node.id); node.items.forEach { addAll(nodeIds(it)) } }
        is OrderedListNode -> buildSet { add(node.id); node.items.forEach { addAll(nodeIds(it)) } }
        is ListItemNode -> buildSet { add(node.id); node.content.forEach { addAll(nodeIds(it)) } }
        is ToggleNode -> buildSet {
            add(node.id)
            node.content.forEach { addAll(nodeIds(it)) }
            node.children.forEach { addAll(nodeIds(it)) }
        }
        is QuoteNode -> buildSet { add(node.id); node.children.forEach { addAll(nodeIds(it)) } }
        is TableNode -> buildSet { add(node.id); node.rows.forEach { addAll(nodeIds(it)) } }
        is TableRow -> buildSet { node.cells.forEach { addAll(nodeIds(it)) } }
        is TableCell -> buildSet { node.blocks.forEach { addAll(nodeIds(it)) } }
        is IdentifiedNode -> setOf(node.id)
        else -> emptySet()
    }

    private fun normalizeNode(node: RichTextNode): RichTextNode = when (node) {
        is DocumentNode -> DocumentNode(node.content.map(::normalizeNode))
        is ParagraphNode -> node.copy(content = normalizeInlineContent(node.content))
        is ExtensionTextNode -> node.copy(content = normalizeInlineContent(node.content))
        is HeadingNode -> node.copy(
            level = node.level.coerceIn(1, 6),
            content = normalizeInlineContent(node.content),
        )
        is CodeBlockNode -> node.copy(content = normalizeInlineContent(node.content, allowMarks = false))
        is TodoNode -> node.copy(content = normalizeInlineContent(node.content))
        is ToggleNode -> node.copy(
            content = normalizeInlineContent(node.content),
            children = node.children.map(::normalizeNode),
        )
        is QuoteNode -> node.copy(children = normalizeBlockChildren(node.id, node.children))
        is TableNode -> node.copy(rows = normalizeTableRows(node.id, node.rows))
        is TableRow -> node.copy(cells = normalizeTableCells(node, node.cells))
        is TableCell -> node.copy(blocks = normalizeBlockChildren(NodeId("table-cell"), node.blocks))
        is DividerNode -> node
        is BulletListNode -> node.copy(items = node.items.map { normalizeNode(it) as ListItemNode })
        is OrderedListNode -> node.copy(
            items = node.items.map { normalizeNode(it) as ListItemNode },
            start = node.start.coerceAtLeast(1),
        )
        is ListItemNode -> node.copy(content = node.content.map(::normalizeNode))
        is TextNode -> normalizeText(node)
        is UnknownNode -> if (node.kind == NodeKind.BLOCK) {
            UnknownBlockNode(node.id, node.type, node.rawJson)
        } else {
            node
        }
        is OpaqueNode -> node
        else -> node
    }

    private fun normalizeInlineContent(content: List<RichTextNode>, allowMarks: Boolean = true): List<RichTextNode> {
        val result = mutableListOf<RichTextNode>()
        content.map(::normalizeNode).forEach { node ->
            if (node is TextNode && node.text.isEmpty()) return@forEach
            val previous = result.lastOrNull()
            val normalizedNode = if (!allowMarks && node is TextNode && node.marks.isNotEmpty()) node.copy(marks = emptyList()) else node
            if (previous is TextNode && normalizedNode is TextNode && previous.marks == normalizedNode.marks) {
                result[result.lastIndex] = previous.copy(text = previous.text + normalizedNode.text)
            } else {
                result += normalizedNode
            }
        }
        return result.toList()
    }

    private fun normalizeBlockChildren(ownerId: NodeId, children: List<BlockNode>): List<BlockNode> {
        val normalized = children.map { normalizeNode(it) as BlockNode }
        return normalized.ifEmpty { listOf(ParagraphNode(NodeId("${ownerId.value}-paragraph"))) }
    }

    private fun normalizeTableRows(tableId: NodeId, rows: List<TableRow>): List<TableRow> {
        val width = rows.maxOfOrNull { it.cells.size }?.coerceAtLeast(1) ?: 1
        val normalized = rows.mapIndexed { rowIndex, row ->
            TableRow((row.cells + List((width - row.cells.size).coerceAtLeast(0)) { TableCell() })
                .mapIndexed { columnIndex, cell ->
                normalizeTableCell(tableId, rowIndex, columnIndex, cell)
            })
        }
        return normalized.ifEmpty {
            listOf(TableRow(listOf(TableCell(listOf(ParagraphNode(NodeId("${tableId.value}-r0-c0")))))))
        }
    }

    private fun normalizeTableCells(row: TableRow, cells: List<TableCell>): List<TableCell> =
        cells.ifEmpty { listOf(TableCell(listOf(ParagraphNode(NodeId("table-row-${row.hashCode()}-c0"))))) }

    private fun normalizeTableCell(tableId: NodeId, rowIndex: Int, columnIndex: Int, cell: TableCell): TableCell =
        cell.copy(blocks = normalizeBlockChildren(NodeId("${tableId.value}-r$rowIndex-c$columnIndex"), cell.blocks))

    private fun normalizeText(node: TextNode): TextNode {
        val marks = node.marks
            .distinctBy(Mark::type)
            .sortedWith(compareBy({ markOrder(it.type) }, { it.type.value }))
        return node.copy(marks = marks)
    }

    private fun markOrder(type: TypeId): Int = when (type) {
        BuiltInTypes.bold -> 0
        BuiltInTypes.italic -> 1
        BuiltInTypes.inlineCode -> 2
        BuiltInTypes.link -> 3
        else -> 4
    }
}

public fun RichTextDocument.normalize(schema: CompiledSchema = RichTextSchemas.compiled): NormalizationResult =
    DocumentNormalizer.normalize(this, schema)

public fun RichTextDocument.validate(
    schema: CompiledSchema = RichTextSchemas.compiled,
    constraints: DocumentConstraints = DocumentConstraints(),
    policy: DocumentPolicy = AllowAllPolicy,
): ValidationResult = SchemaValidator.validate(this, schema, constraints, policy)

internal fun textLength(node: RichTextNode): Int = when (node) {
    is TextNode -> node.text.length
    is ExtensionTextNode -> node.content.sumOf(::textLength)
    is ChipNode -> 1
    is DocumentNode -> node.content.sumOf(::textLength)
    is ParagraphNode -> node.content.sumOf(::textLength)
    is HeadingNode -> node.content.sumOf(::textLength)
    is CodeBlockNode -> node.content.sumOf(::textLength)
    is TodoNode -> node.content.sumOf(::textLength)
    is ToggleNode -> node.content.sumOf(::textLength) + node.children.sumOf(::textLength)
    is QuoteNode -> node.children.sumOf(::textLength)
    is TableNode -> node.rows.sumOf(::textLength)
    is TableRow -> node.cells.sumOf(::textLength)
    is TableCell -> node.blocks.sumOf(::textLength)
    is DividerNode -> 0
    is BulletListNode -> node.items.sumOf(::textLength)
    is OrderedListNode -> node.items.sumOf(::textLength)
    is ListItemNode -> node.content.sumOf(::textLength)
    is OpaqueNode -> 0
    else -> 0
}
