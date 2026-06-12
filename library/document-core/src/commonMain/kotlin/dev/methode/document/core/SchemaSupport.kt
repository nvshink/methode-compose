package dev.methode.document.core

class InMemoryDocumentSchemaRegistry(
    schemas: List<DocumentSchema> = emptyList(),
) : DocumentSchemaRegistry {
    private val schemasById = linkedMapOf<String, DocumentSchema>()

    init {
        schemas.forEach(::register)
    }

    override fun register(schema: DocumentSchema) {
        schemasById[schema.schemaId] = schema
    }

    override fun resolve(schemaId: String): DocumentSchema? = schemasById[schemaId]

    override fun all(): List<DocumentSchema> = schemasById.values.toList()
}

class RichTextDocumentSchema(
    override val schemaId: String,
    override val currentVersion: Int = 1,
    private val rootField: FieldKey = FieldKey("body"),
    private val allowedBlockTypes: Set<String> = setOf(
        "paragraph",
        "heading",
        "quote-block",
        "divider",
        "code-block",
        "image",
        "file",
        "custom-block",
    ),
    private val availableCommands: List<EditorCommand> = listOf(
        EditorCommands.InsertParagraph,
        EditorCommands.InsertHeading,
        EditorCommands.InsertQuoteBlock,
        EditorCommands.InsertDivider,
        EditorCommands.InsertCodeBlock,
        EditorCommands.InsertImageBlock,
        EditorCommands.InsertFileBlock,
        EditorCommands.UpdateText,
        EditorCommands.ToggleBold,
        EditorCommands.ToggleItalic,
        EditorCommands.ToggleUnderline,
        EditorCommands.ToggleStrike,
        EditorCommands.ToggleLink,
        EditorCommands.ToggleCode,
        EditorCommands.ToggleInlineQuote,
        EditorCommands.DeleteBlock,
    ),
) : DocumentSchema {
    override fun validate(document: EditorDocument): List<DocumentDiagnostic> {
        val diagnostics = mutableListOf<DocumentDiagnostic>()
        if (document.schemaId != schemaId) {
            diagnostics += DocumentDiagnostic(
                severity = DiagnosticSeverity.Error,
                message = "Document schemaId '${document.schemaId}' does not match schema '$schemaId'.",
            )
        }
        if (document.schemaVersion > currentVersion) {
            diagnostics += DocumentDiagnostic(
                severity = DiagnosticSeverity.Warning,
                message = "Document schemaVersion ${document.schemaVersion} is newer than supported version $currentVersion.",
            )
        }
        val richTextField = document.fields[rootField] as? RichTextField
        if (richTextField == null) {
            diagnostics += DocumentDiagnostic(
                severity = DiagnosticSeverity.Error,
                message = "Schema '$schemaId' requires a rich-text field '${rootField.value}'.",
                fieldKey = rootField,
            )
        } else {
            richTextField.document.blocks.forEach { block ->
                if (!isAllowed(parent = null, child = block)) {
                    diagnostics += DocumentDiagnostic(
                        severity = DiagnosticSeverity.Error,
                        message = "Block type '${block.nodeType()}' is not allowed by schema '$schemaId'.",
                        nodeId = block.id,
                        fieldKey = rootField,
                    )
                }
            }
        }
        return diagnostics
    }

    override fun normalize(document: EditorDocument): EditorDocument {
        val normalizedFields = if (document.fields.containsKey(rootField)) {
            document.fields
        } else {
            document.fields + (rootField to RichTextField(rootField, RichTextDocument.empty(DocumentId("${document.id.value}:body"))))
        }
        return document.copy(
            schemaId = schemaId,
            schemaVersion = minOf(document.schemaVersion, currentVersion).coerceAtLeast(1),
            fields = normalizedFields,
        )
    }

    override fun isAllowed(parent: DocumentNode?, child: DocumentNode): Boolean =
        when (child) {
            is ParagraphNode -> "paragraph" in allowedBlockTypes
            is HeadingNode -> "heading" in allowedBlockTypes
            is QuoteBlockNode -> "quote-block" in allowedBlockTypes
            is DividerBlockNode -> "divider" in allowedBlockTypes
            is CodeBlockNode -> "code-block" in allowedBlockTypes
            is ImageBlockNode -> "image" in allowedBlockTypes
            is FileBlockNode -> "file" in allowedBlockTypes
            is CustomBlockNode -> "custom-block" in allowedBlockTypes
            is UnknownBlockNode -> false
            is TextRunNode,
            is InlineTokenNode,
            is InlineEmbedNode,
            is UnknownInlineNode,
            -> parent is BlockNode
        }

    override fun availableCommands(context: EditorContext): List<EditorCommand> =
        availableCommands.filter { command ->
            (!command.requiresStructuredEditing || context.formatCapabilities.supportsStructuredEditing) &&
                command.requiredNodeTypes.all { it in context.formatCapabilities.supportedNodeTypes } &&
                command.requiredNodeTypes.all {
                    it in allowedBlockTypes || it !in setOf("paragraph", "heading", "quote-block", "divider", "code-block", "image", "file", "custom-block")
                }
        }
}

fun DocumentSchema.availableCommands(
    document: EditorDocument,
    selection: DocumentSelection,
    formatCapabilities: DocumentFormatCapabilities,
): List<EditorCommand> = availableCommands(
    EditorContext(
        document = document,
        selection = selection,
        formatCapabilities = formatCapabilities,
    ),
)

private fun BlockNode.nodeType(): String =
    when (this) {
        is ParagraphNode -> "paragraph"
        is HeadingNode -> "heading"
        is QuoteBlockNode -> "quote-block"
        is DividerBlockNode -> "divider"
        is CodeBlockNode -> "code-block"
        is ImageBlockNode -> "image"
        is FileBlockNode -> "file"
        is CustomBlockNode -> "custom-block"
        is UnknownBlockNode -> "unknown:${originalType}"
    }
