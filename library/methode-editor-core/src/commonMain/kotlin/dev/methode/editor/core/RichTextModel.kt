package dev.methode.editor.core

/**
 * A namespaced, portable type identifier.
 * @property value Underlying identifier string.
 */
public data class TypeId(public val value: String) {
    override fun toString(): String = value
}

/** A schema identity and its major version. */
public data class SchemaRef(
    /** Stable identifier of this value. */
    public val id: TypeId,
    /** Schema version. */
    public val version: Int,
) {
    /** Creates a schema reference from a namespaced string ID. */
    public constructor(id: String, version: Int) : this(TypeId(id), version)
}

/** The schema used by the first rich-text model. */
public typealias SchemaId = TypeId

/** Namespaced identifiers for the built-in document nodes and marks. */
public object BuiltInTypes {
    /** Type identifier for the built-in document root. */
    public val document: TypeId = TypeId("core:doc")
    /** Type identifier for the built-in paragraph block. */
    public val paragraph: TypeId = TypeId("core:paragraph")
    /** Type identifier for the built-in heading block. */
    public val heading: TypeId = TypeId("core:heading")
    /** Type identifier for the built-in bullet list. */
    public val bulletList: TypeId = TypeId("core:bullet-list")
    /** Type identifier for the built-in ordered list. */
    public val orderedList: TypeId = TypeId("core:ordered-list")
    /** Type identifier for the built-in list item. */
    public val listItem: TypeId = TypeId("core:list-item")
    /** Type identifier for the built-in code block. */
    public val codeBlock: TypeId = TypeId("core:code-block")
    /** Type identifier for the built-in todo block. */
    public val todo: TypeId = TypeId("core:todo")
    /** Type identifier for the built-in toggle block. */
    public val toggle: TypeId = TypeId("core:toggle")
    /** Type identifier for the built-in quote block. */
    public val quote: TypeId = TypeId("core:quote")
    /** Type identifier for the built-in table block. */
    public val table: TypeId = TypeId("core:table")
    /** Type identifier for the built-in table row. */
    public val tableRow: TypeId = TypeId("core:table-row")
    /** Type identifier for the built-in table cell. */
    public val tableCell: TypeId = TypeId("core:table-cell")
    /** Type identifier for the built-in divider block. */
    public val divider: TypeId = TypeId("core:divider")
    /** Type identifier for the built-in text leaf. */
    public val text: TypeId = TypeId("core:text")
    /** Type identifier for the built-in inline chip. */
    public val chip: TypeId = TypeId("core:chip")

    /** Type identifier for the built-in bold mark. */
    public val bold: TypeId = TypeId("core:bold")
    /** Type identifier for the built-in italic mark. */
    public val italic: TypeId = TypeId("core:italic")
    /** Type identifier for the built-in inline-code mark. */
    public val inlineCode: TypeId = TypeId("core:inline-code")
    /** Type identifier for the built-in link mark. */
    public val link: TypeId = TypeId("core:link")
}

// Short names make the schema DSL readable without hiding the actual IDs.
/** Type identifier for the built-in document root. */
public val document: TypeId get() = BuiltInTypes.document
/** Type identifier for the built-in paragraph block. */
public val paragraph: TypeId get() = BuiltInTypes.paragraph
/** Type identifier for the built-in heading block. */
public val heading: TypeId get() = BuiltInTypes.heading
/** Type identifier for the built-in bullet list. */
public val bulletList: TypeId get() = BuiltInTypes.bulletList
/** Type identifier for the built-in ordered list. */
public val orderedList: TypeId get() = BuiltInTypes.orderedList
/** Type identifier for the built-in list item. */
public val listItem: TypeId get() = BuiltInTypes.listItem
/** Type identifier for the built-in code block. */
public val codeBlock: TypeId get() = BuiltInTypes.codeBlock
/** Type identifier for the built-in todo block. */
public val todo: TypeId get() = BuiltInTypes.todo
/** Type identifier for the built-in toggle block. */
public val toggle: TypeId get() = BuiltInTypes.toggle
/** Type identifier for the built-in quote block. */
public val quote: TypeId get() = BuiltInTypes.quote
/** Type identifier for the built-in table block. */
public val table: TypeId get() = BuiltInTypes.table
/** Type identifier for the built-in table row. */
public val tableRow: TypeId get() = BuiltInTypes.tableRow
/** Type identifier for the built-in table cell. */
public val tableCell: TypeId get() = BuiltInTypes.tableCell
/** Type identifier for the built-in divider block. */
public val divider: TypeId get() = BuiltInTypes.divider
/** Type identifier for the built-in text leaf. */
public val text: TypeId get() = BuiltInTypes.text
/** Type identifier for the built-in inline chip. */
public val chip: TypeId get() = BuiltInTypes.chip
/** Type identifier for the built-in bold mark. */
public val bold: TypeId get() = BuiltInTypes.bold
/** Type identifier for the built-in italic mark. */
public val italic: TypeId get() = BuiltInTypes.italic
/** Type identifier for the built-in inline-code mark. */
public val inlineCode: TypeId get() = BuiltInTypes.inlineCode
/** Type identifier for the built-in link mark. */
public val link: TypeId get() = BuiltInTypes.link

/** The structural role of a node in a document schema. */
public enum class NodeKind {
    /** Document root. */
    DOCUMENT,
    /** Block-level node. */
    BLOCK,
    /** Inline content node. */
    INLINE,
}

/** A node identified by its schema type within the document tree. */
public sealed interface RichTextNode {
    /** Namespaced schema type identifier. */
    public val type: TypeId
}

/** A node with a stable identifier within its document. */
public interface IdentifiedNode : RichTextNode {
    /** Stable identifier of this value. */
    public val id: NodeId
}

/** A document block with a stable node identifier. */
public interface BlockNode : IdentifiedNode

/** An opaque extension node whose original JSON envelope must be preserved. */
public interface OpaqueNode : IdentifiedNode {
    /** Original serialized extension payload. */
    public val rawJson: String
    /** Structural node kind. */
    public val kind: NodeKind
    /** Whether the stored raw payload has the shape of a JSON object. */
    public val rawEnvelopeIsObject: Boolean
        get() = rawJson.trim().let { it.length >= 2 && it.first() == '{' && it.last() == '}' }
}

/** A block whose visible content is made from other blocks. */
public interface WrapperNode : BlockNode

/** Content that can occur within an inline text host. */
public interface InlineNode : RichTextNode

/** Root node containing the document's top-level content. */
public data class DocumentNode(
    /** Child content in document order. */
    public val content: List<RichTextNode> = emptyList(),
) : RichTextNode {
    override val type: TypeId get() = BuiltInTypes.document
}

/** An identified text block containing inline nodes. */
public data class ParagraphNode(
    override val id: NodeId,
    /** Child content in document order. */
    public val content: List<RichTextNode> = emptyList(),
) : BlockNode {
    override val type: TypeId get() = BuiltInTypes.paragraph
}

/** An identified text block with a heading level and inline content. */
public data class HeadingNode(
    override val id: NodeId,
    /** Heading level. */
    public val level: Int,
    /** Child content in document order. */
    public val content: List<RichTextNode> = emptyList(),
) : BlockNode {
    override val type: TypeId get() = BuiltInTypes.heading
}

/** A list of items rendered with bullet markers. */
public data class BulletListNode(
    override val id: NodeId,
    /** List items in document order. */
    public val items: List<ListItemNode> = emptyList(),
) : BlockNode {
    override val type: TypeId get() = BuiltInTypes.bulletList
}

/** A numbered list of items with a configurable starting number. */
public data class OrderedListNode(
    override val id: NodeId,
    /** List items in document order. */
    public val items: List<ListItemNode> = emptyList(),
    /** Starting number for the ordered list. */
    public val start: Int = 1,
) : BlockNode {
    override val type: TypeId get() = BuiltInTypes.orderedList
}

/** An identified list item containing block content. */
public data class ListItemNode(
    override val id: NodeId,
    /** Child content in document order. */
    public val content: List<RichTextNode> = emptyList(),
) : BlockNode {
    override val type: TypeId get() = BuiltInTypes.listItem
}

/** A multiline, mark-free editable code block. */
public data class CodeBlockNode(
    override val id: NodeId,
    /** Child content in document order. */
    public val content: List<RichTextNode> = emptyList(),
    /** Optional language identifier for the code block. */
    public val language: String? = null,
) : BlockNode {
    override val type: TypeId get() = BuiltInTypes.codeBlock
}

/** A native checkbox block with editable inline content. */
public data class TodoNode(
    override val id: NodeId,
    /** Child content in document order. */
    public val content: List<RichTextNode> = emptyList(),
    /** Whether the todo is checked. */
    public val checked: Boolean = false,
) : BlockNode {
    override val type: TypeId get() = BuiltInTypes.todo
}

/** A collapsible block with an editable header and nested child blocks. */
public data class ToggleNode(
    override val id: NodeId,
    /** Child content in document order. */
    public val content: List<RichTextNode> = emptyList(),
    /** Child blocks in document order. */
    public val children: List<RichTextNode> = emptyList(),
    /** Whether the toggle is expanded. */
    public val expanded: Boolean = true,
) : BlockNode {
    override val type: TypeId get() = BuiltInTypes.toggle
}

/** A quote wrapper containing one or more base blocks. */
public data class QuoteNode(
    override val id: NodeId,
    /** Child blocks in document order. */
    public val children: List<BlockNode> = emptyList(),
) : WrapperNode {
    override val type: TypeId get() = BuiltInTypes.quote
}

/** A row in a [TableNode]. Rows and cells are structural, not document blocks. */
public data class TableRow(
    /** Cells in this row, in column order. */
    public val cells: List<TableCell> = emptyList(),
) : RichTextNode {
    override val type: TypeId get() = BuiltInTypes.tableRow
}

/** A table cell containing one or more base blocks. */
public data class TableCell(
    /** Child blocks in document order. */
    public val blocks: List<BlockNode> = emptyList(),
) : RichTextNode {
    override val type: TypeId get() = BuiltInTypes.tableCell
}

/** Horizontal alignment of a table column. */
public enum class TableColumnAlignment { LEFT, CENTER, RIGHT }

/** A non-empty rectangular wrapper made from rows and cells. */
public data class TableNode(
    override val id: NodeId,
    /** Table rows in document order. */
    public val rows: List<TableRow> = emptyList(),
    /** Whether the first row is a semantic header row. Legacy tables default to ordinary rows. */
    public val hasHeader: Boolean = false,
    /** Column alignments in column order; missing entries use [TableColumnAlignment.LEFT]. */
    public val alignments: List<TableColumnAlignment> = emptyList(),
) : WrapperNode {
    override val type: TypeId get() = BuiltInTypes.table
}

/** A non-text horizontal divider block. */
public data class DividerNode(
    override val id: NodeId,
) : BlockNode {
    override val type: TypeId get() = BuiltInTypes.divider
}

/** A text leaf with its inline formatting marks. */
public data class TextNode(
    /** Text stored by this leaf. */
    public val text: String,
    /** Marks applied to this text or declared by this schema. */
    public val marks: List<Mark> = emptyList(),
) : InlineNode {
    override val type: TypeId get() = BuiltInTypes.text
}

/** Defines the result of splitting an editable extension block. */
public enum class ExtensionSplitPolicy {
    /** Create another block of the same extension type. */
    SAME_TYPE,
    /** Create a paragraph for the split-off content. */
    PARAGRAPH,
    /** Reject the split. */
    REJECT,
}
/** Defines whether an editable extension block can be merged. */
public enum class ExtensionMergePolicy {
    /** Allow a merge with a compatible block of the same type. */
    SAME_TYPE,
    /** Reject the merge. */
    REJECT,
}

/** A declared extension block whose inline content remains editable by core. */
public data class ExtensionTextNode(
    override val id: NodeId,
    override val type: TypeId,
    /** Child content in document order. */
    public val content: List<RichTextNode> = emptyList(),
    /** String attributes supplied by the extension. */
    public val attributes: Map<String, String> = emptyMap(),
    /** Policy used when splitting this extension block. */
    public val splitPolicy: ExtensionSplitPolicy = ExtensionSplitPolicy.REJECT,
    /** Policy used when merging this extension block. */
    public val mergePolicy: ExtensionMergePolicy = ExtensionMergePolicy.REJECT,
) : BlockNode

/** An atomic inline entity. Its logical text length is one UTF-16 position. */
public data class ChipNode(
    override val id: NodeId,
    /** Human-readable label for the inline entity. */
    public val label: String,
    /** Application-defined string payload. */
    public val payload: Map<String, String> = emptyMap(),
    /** Application-defined entity type represented by this chip. */
    public val chipType: TypeId = BuiltInTypes.chip,
) : InlineNode, IdentifiedNode {
    /** The schema node stays core:chip; [chipType] identifies the host entity kind. */
    override val type: TypeId get() = BuiltInTypes.chip
}

/** Host-provided metadata used when inserting atomic chips. */
public data class ChipDefinition(
    /** Namespaced schema type identifier. */
    public val type: TypeId,
    /** Stable identifier of this value. */
    public val id: String,
    /** Human-readable label for the inline entity. */
    public val label: String,
    /** Application-defined string payload. */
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

/** Inline formatting or semantics identified by a schema type. */
public sealed interface Mark {
    /** Namespaced schema type identifier. */
    public val type: TypeId
}

/** Built-in bold formatting mark. */
public data object Bold : Mark {
    override val type: TypeId get() = BuiltInTypes.bold
}

/** Built-in italic formatting mark. */
public data object Italic : Mark {
    override val type: TypeId get() = BuiltInTypes.italic
}

/** Built-in inline code formatting mark. */
public data object InlineCode : Mark {
    override val type: TypeId get() = BuiltInTypes.inlineCode
}

/** A link mark with a destination and optional title. */
public data class Link(
    /** Link destination. */
    public val href: String,
    /** Optional link title. */
    public val title: String? = null,
) : Mark {
    override val type: TypeId get() = BuiltInTypes.link
}

/** An extension mark can be preserved by a format adapter without core knowing its fields. */
public data class ExtensionMark(
    override val type: TypeId,
    /** String attributes supplied by the extension. */
    public val attributes: Map<String, String> = emptyMap(),
) : Mark

/** Canonical document value consisting of an ID, schema reference and root node. */
public data class RichTextDocument(
    /** Stable identifier of this value. */
    public val id: DocumentId,
    /** Schema identity and version for this document. */
    public val schema: SchemaRef = RichTextSchemas.richText.ref,
    /** Root node of the canonical document. */
    public val root: DocumentNode = DocumentNode(),
) {
    /** Creates a document with the supplied top-level blocks and default schema. */
    public constructor(id: DocumentId, blocks: List<BlockNode>) : this(
        id = id,
        root = DocumentNode(blocks),
    )

    /** Child blocks in document order. */
    public val blocks: List<BlockNode>
        get() = root.content.filterIsInstance<BlockNode>()
}

/** Built-in rich-text schema and its compiled form. */
public object RichTextSchemas {
    /** Built-in rich-text schema definition. */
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

    /** Compiled form of the built-in rich-text schema. */
    public val compiled: CompiledSchema by lazy {
        SchemaCompiler.compile(richText).getOrThrow()
    }
}

/** Schema definition of a node type, its structural kind and allowed children. */
public data class NodeDefinition(
    /** Namespaced schema type identifier. */
    public val type: TypeId,
    /** Structural node kind. */
    public val kind: NodeKind,
    /** Null means that this node does not impose a child-type restriction. */
    public val allowedChildren: Set<TypeId>? = null,
)

/**
 * Schema definition of an inline mark type.
 * @property type Namespaced mark type.
 */
public data class MarkDefinition(public val type: TypeId)

/** Declarative schema identifying the root, node types and mark types. */
public data class RichTextSchema(
    /** Identity and version of the schema. */
    public val ref: SchemaRef,
    /** Node definitions in this schema. */
    public val nodes: List<NodeDefinition>,
    /** Marks applied to this text or declared by this schema. */
    public val marks: List<MarkDefinition>,
    /** Type identifier required for the root node. */
    public val rootType: TypeId = BuiltInTypes.document,
)

/** Compiles the schema and returns either a compiled schema or diagnostics. */
public fun RichTextSchema.compile(): SchemaCompilationResult = SchemaCompiler.compile(this)

/** Builder for node and mark definitions in a rich-text schema. */
public class SchemaBuilder internal constructor(private val ref: SchemaRef) {
    private val nodeDefinitions = mutableListOf<NodeDefinition>()
    private val markDefinitions = mutableListOf<MarkDefinition>()

    /** Adds node definitions or built-in node types to this schema. */
    public fun nodes(vararg definitions: NodeDefinition) {
        nodeDefinitions += definitions
    }

    /** Adds node definitions or built-in node types to this schema. */
    public fun nodes(vararg types: TypeId) {
        types.map { builtInNodeDefinition(it) ?: NodeDefinition(it, NodeKind.BLOCK) }
            .forEach(nodeDefinitions::add)
    }

    /** Adds a node definition to this schema. */
    public fun node(definition: NodeDefinition) {
        nodeDefinitions += definition
    }

    /** Adds mark definitions or mark type IDs to this schema. */
    public fun marks(vararg definitions: MarkDefinition) {
        markDefinitions += definitions
    }

    /** Adds mark definitions or mark type IDs to this schema. */
    public fun marks(vararg types: TypeId) {
        types.forEach { markDefinitions += MarkDefinition(it) }
    }

    internal fun build(): RichTextSchema = RichTextSchema(ref, nodeDefinitions.toList(), markDefinitions.toList())
}

/** Builds a rich-text schema using the supplied configuration. */
public fun richTextSchema(
    id: SchemaId = SchemaId("methode:rich-text"),
    version: Int = 1,
    configure: SchemaBuilder.() -> Unit,
): RichTextSchema = SchemaBuilder(SchemaRef(id, version)).apply(configure).build()

/** Builds a rich-text schema using the supplied configuration. */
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

/** Severity of a schema, document or editor diagnostic. */
public enum class DiagnosticSeverity {
    /** Informational diagnostic. */
    INFO,
    /** Non-fatal diagnostic. */
    WARNING,
    /** Error that makes validation unsuccessful. */
    ERROR,
}

/** Machine-readable category of a diagnostic. */
public enum class DiagnosticCode {
    /** Input is not valid JSON. */
    MALFORMED_JSON,
    /** Format identifier is unsupported or invalid. */
    INVALID_FORMAT,
    /** A required field is missing. */
    MISSING_FIELD,
    /** A field value has an invalid shape or value. */
    INVALID_FIELD,
    /** A namespaced type ID is invalid. */
    INVALID_TYPE_ID,
    /** A schema reference is invalid. */
    INVALID_SCHEMA_REF,
    /** A format or schema version is invalid or unsupported. */
    INVALID_VERSION,
    /** A type ID is declared more than once. */
    DUPLICATE_TYPE_ID,
    /** A schema references an undeclared type. */
    UNKNOWN_TYPE_REFERENCE,
    /** The required root node or definition is missing. */
    MISSING_ROOT,
    /** The root has an unexpected type. */
    INVALID_ROOT_TYPE,
    /** The document does not match the expected schema. */
    SCHEMA_MISMATCH,
    /** A node type is not declared by the schema. */
    UNKNOWN_NODE_TYPE,
    /** A node has an incompatible structural kind. */
    INVALID_NODE_KIND,
    /** A child node is not permitted in its parent. */
    INVALID_CHILD,
    /** The document ID is blank. */
    EMPTY_DOCUMENT_ID,
    /** A node ID is used more than once. */
    DUPLICATE_NODE_ID,
    /** A node ID is blank. */
    EMPTY_NODE_ID,
    /** A heading level is outside its supported range. */
    INVALID_HEADING_LEVEL,
    /** An ordered list has an invalid starting number. */
    INVALID_LIST_START,
    /** A mark is not supported by the schema. */
    UNSUPPORTED_MARK,
    /** A mark appears more than once where duplicates are disallowed. */
    DUPLICATE_MARK,
    /** A link has an invalid destination or fields. */
    INVALID_LINK,
    /** A text position is invalid or splits a surrogate pair. */
    INVALID_TEXT_BOUNDARY,
    /** Selection mapping used a fallback position. */
    SELECTION_FALLBACK,
    /** A configured character limit was exceeded. */
    MAX_CHARACTERS,
    /** A configured nesting-depth limit was exceeded. */
    MAX_DEPTH,
    /** An extension is not recognized by the current schema. */
    UNKNOWN_EXTENSION,
    /** An opaque extension has an invalid raw envelope. */
    MALFORMED_UNKNOWN_EXTENSION,
    /** A policy or editor state rejected the requested action. */
    POLICY_REJECTED,
}

/** Structured diagnostic with a code, message and optional location. */
public data class Diagnostic(
    /** Machine-readable diagnostic category. */
    public val code: DiagnosticCode,
    /** Human-readable diagnostic message. */
    public val message: String,
    /** Document or schema path associated with the diagnostic. */
    public val path: String = "",
    /** Severity of this diagnostic. */
    public val severity: DiagnosticSeverity = DiagnosticSeverity.ERROR,
    /** Affected node ID, when known. */
    public val nodeId: NodeId? = null,
    /** Namespaced schema type identifier. */
    public val type: TypeId? = null,
)

/** Result of compiling a schema definition. */
public sealed interface SchemaCompilationResult {
    /**
     * A successfully compiled schema.
     * @property schema Compiled schema.
     */
    public data class Success(public val schema: CompiledSchema) : SchemaCompilationResult
    /**
     * Schema compilation diagnostics for an invalid configuration.
     * @property diagnostics Diagnostics explaining the result.
     */
    public data class Failure(public val diagnostics: List<Diagnostic>) : SchemaCompilationResult
}

/** Compiled schema with node and mark definitions indexed by type. */
public data class CompiledSchema(
    /** Declarative schema from which this value was compiled. */
    public val source: RichTextSchema,
    /** Node definitions in this schema. */
    public val nodes: Map<TypeId, NodeDefinition>,
    /** Marks applied to this text or declared by this schema. */
    public val marks: Map<TypeId, MarkDefinition>,
) {
    /** Identity and version of the schema. */
    public val ref: SchemaRef get() = source.ref
}

/** Compiles and validates declarative schema definitions. */
public object SchemaCompiler {
    /** Compiles the schema and returns either a compiled schema or diagnostics. */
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

    /** Compiles the schema or throws if its definition is invalid. */
    public fun compileOrThrow(schema: RichTextSchema): CompiledSchema = compile(schema).getOrThrow()
}

/** Returns the compiled schema or throws for a compilation failure. */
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

/** Limits and unknown-extension policy used when validating a document. */
public data class DocumentConstraints(
    /** Maximum permitted document character count. */
    public val maxCharacters: Int = 100_000,
    /** Maximum permitted nesting depth. */
    public val maxDepth: Int = 64,
    /** Whether unknown extension nodes may be preserved. */
    public val allowUnknownExtensions: Boolean = true,
)

/** Compatibility name for document validation constraints. */
public typealias EditorConstraints = DocumentConstraints

/** Operation for which document policy can grant or deny access. */
public enum class PolicyAction {
    /** Read document content. */
    READ,
    /** Preserve an unknown extension node. */
    PRESERVE_UNKNOWN,
}

/** A policy action and the affected node type. */
public data class PolicyRequest(
    /** Action being evaluated by the policy. */
    public val action: PolicyAction,
    /** Namespaced schema type identifier. */
    public val type: TypeId,
)

/** Whether an action is allowed and an optional diagnostic. */
public data class PolicyDecision(
    /** Whether the requested action is permitted. */
    public val allowed: Boolean,
    /** Optional explanation of the policy decision. */
    public val diagnostic: Diagnostic? = null,
)

/** Evaluates access to document data during validation and format operations. */
public fun interface DocumentPolicy {
    /** Evaluates whether the requested action is allowed. */
    public fun evaluate(request: PolicyRequest): PolicyDecision
}

/** Document policy that permits all policy requests. */
public object AllowAllPolicy : DocumentPolicy {
    override fun evaluate(request: PolicyRequest): PolicyDecision = PolicyDecision(allowed = true)
}

/**
 * Diagnostics produced by document validation.
 * @property diagnostics Diagnostics explaining the result.
 */
public data class ValidationResult(public val diagnostics: List<Diagnostic>) {
    /** Whether validation reported no errors. */
    public val isValid: Boolean get() = diagnostics.none { it.severity == DiagnosticSeverity.ERROR }
}

/** Validates a document against a compiled schema, constraints and policy. */
public object SchemaValidator {
    /** Validates the document and returns diagnostics. */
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

    /** Validates the document and throws when validation fails. */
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

/** Normalized document and diagnostics produced while normalizing. */
public data class NormalizationResult(
    /** Canonical document produced by the operation. */
    public val document: RichTextDocument,
    /** Diagnostics produced by the operation. */
    public val diagnostics: List<Diagnostic> = emptyList(),
)

/** Deterministically normalizes document structure for the selected schema. */
public object DocumentNormalizer {
    /** Normalizes document structure using the supplied schema and options. */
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
        is TableNode -> {
            val rows = normalizeTableRows(node.id, node.rows)
            val width = rows.firstOrNull()?.cells?.size ?: 0
            node.copy(
                rows = rows,
                hasHeader = node.hasHeader && rows.isNotEmpty(),
                alignments = (node.alignments.take(width) + List((width - node.alignments.size).coerceAtLeast(0)) { TableColumnAlignment.LEFT }),
            )
        }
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

/** Normalizes document structure using the supplied schema and options. */
public fun RichTextDocument.normalize(schema: CompiledSchema = RichTextSchemas.compiled): NormalizationResult =
    DocumentNormalizer.normalize(this, schema)

/** Validates the document and returns diagnostics. */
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
