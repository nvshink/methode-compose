package dev.methode.document.core

data class DocumentFormatCapabilities(
    val hasRawSource: Boolean,
    val supportsSourceMap: Boolean,
    val supportsLosslessRoundTrip: Boolean,
    val supportsIncrementalDecode: Boolean,
    val supportsStructuredEditing: Boolean,
    val supportedNodeTypes: Set<String>,
)

interface DocumentFormatAdapter<Source> {
    val formatId: String
    val capabilities: DocumentFormatCapabilities

    fun decode(
        source: Source,
        previousDocument: EditorDocument? = null,
    ): DecodeResult

    fun encode(
        document: EditorDocument,
        options: EncodeOptions = EncodeOptions.Default,
    ): EncodeResult<Source>
}

data class EncodeOptions(
    val preserveUnknownContent: Boolean = true,
) {
    companion object {
        val Default = EncodeOptions()
    }
}

data class DecodeResult(
    val document: EditorDocument?,
    val diagnostics: List<DocumentDiagnostic>,
    val sourceMap: DocumentSourceMap? = null,
    val status: DecodeStatus,
)

enum class DecodeStatus {
    Success,
    PartiallyDecoded,
    InvalidSource,
}

data class EncodeResult<Source>(
    val source: Source?,
    val diagnostics: List<DocumentDiagnostic> = emptyList(),
    val status: EncodeStatus = EncodeStatus.Success,
)

enum class EncodeStatus {
    Success,
    UnsupportedContent,
    InvalidDocument,
}

data class DocumentDiagnostic(
    val severity: DiagnosticSeverity,
    val message: String,
    val nodeId: NodeId? = null,
    val fieldKey: FieldKey? = null,
    val sourceRange: SourceRange? = null,
)

enum class DiagnosticSeverity {
    Info,
    Warning,
    Error,
}

data class SourceRange(
    val start: Int,
    val endExclusive: Int,
) {
    init {
        require(start >= 0)
        require(endExclusive >= start)
    }
}

data class DocumentSourceMap(
    val nodeRanges: Map<NodeId, SourceRange>,
)

interface DocumentStorageAdapter<Key, Stored> {
    suspend fun load(key: Key): StoredDocument<Stored>

    suspend fun save(
        key: Key,
        expectedRevision: Revision?,
        value: Stored,
    ): SaveResult
}

@JvmInline
value class Revision(val value: String)

data class StoredDocument<T>(
    val value: T,
    val revision: Revision?,
    val metadata: Map<String, String> = emptyMap(),
)

sealed interface SaveResult {
    data class Saved(val revision: Revision?) : SaveResult
    data class Conflict(val actualRevision: Revision?) : SaveResult
    data class Failed(val message: String) : SaveResult
}

interface DocumentSchema {
    val schemaId: String
    val currentVersion: Int

    fun validate(document: EditorDocument): List<DocumentDiagnostic>

    fun normalize(document: EditorDocument): EditorDocument

    fun isAllowed(parent: DocumentNode?, child: DocumentNode): Boolean

    fun availableCommands(context: EditorContext): List<EditorCommand>
}

interface DocumentSchemaRegistry {
    fun register(schema: DocumentSchema)

    fun resolve(schemaId: String): DocumentSchema?

    fun require(schemaId: String): DocumentSchema =
        requireNotNull(resolve(schemaId)) { "Unknown schema '$schemaId'" }

    fun all(): List<DocumentSchema>
}

data class EditorContext(
    val document: EditorDocument,
    val selection: DocumentSelection,
    val formatCapabilities: DocumentFormatCapabilities,
)

data class EditorCommand(
    val id: String,
    val label: String,
    val requiredNodeTypes: Set<String> = emptySet(),
    val requiresStructuredEditing: Boolean = true,
)

object EditorCommands {
    val InsertParagraph = EditorCommand(
        id = "insert-paragraph",
        label = "Insert paragraph",
        requiredNodeTypes = setOf("paragraph"),
    )
    val InsertHeading = EditorCommand(
        id = "insert-heading",
        label = "Insert heading",
        requiredNodeTypes = setOf("heading"),
    )
    val InsertCodeBlock = EditorCommand(
        id = "insert-code-block",
        label = "Insert code block",
        requiredNodeTypes = setOf("code-block"),
    )
    val InsertQuoteBlock = EditorCommand(
        id = "insert-quote-block",
        label = "Insert quote block",
        requiredNodeTypes = setOf("quote-block"),
    )
    val InsertDivider = EditorCommand(
        id = "insert-divider",
        label = "Insert divider",
        requiredNodeTypes = setOf("divider"),
    )
    val InsertImageBlock = EditorCommand(
        id = "insert-image-block",
        label = "Insert image",
        requiredNodeTypes = setOf("image"),
    )
    val InsertFileBlock = EditorCommand(
        id = "insert-file-block",
        label = "Insert file",
        requiredNodeTypes = setOf("file"),
    )
    val DeleteBlock = EditorCommand(
        id = "delete-block",
        label = "Delete block",
    )
    val UpdateText = EditorCommand(
        id = "update-text",
        label = "Update text",
    )
    val ToggleBold = EditorCommand(
        id = "toggle-bold",
        label = "Bold",
        requiredNodeTypes = setOf("paragraph", "heading", "quote-block"),
    )
    val ToggleItalic = EditorCommand(
        id = "toggle-italic",
        label = "Italic",
        requiredNodeTypes = setOf("paragraph", "heading", "quote-block"),
    )
    val ToggleUnderline = EditorCommand(
        id = "toggle-underline",
        label = "Underline",
        requiredNodeTypes = setOf("paragraph", "heading", "quote-block"),
    )
    val ToggleStrike = EditorCommand(
        id = "toggle-strike",
        label = "Strike",
        requiredNodeTypes = setOf("paragraph", "heading", "quote-block"),
    )
    val ToggleLink = EditorCommand(
        id = "toggle-link",
        label = "Link",
        requiredNodeTypes = setOf("paragraph", "heading", "quote-block"),
    )
    val ToggleCode = EditorCommand(
        id = "toggle-code",
        label = "Code",
        requiredNodeTypes = setOf("paragraph", "heading", "quote-block"),
    )
    val ToggleInlineQuote = EditorCommand(
        id = "toggle-inline-quote",
        label = "Quote",
        requiredNodeTypes = setOf("paragraph", "heading", "quote-block"),
    )
}
