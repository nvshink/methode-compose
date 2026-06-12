package dev.methode.document.markdown

import dev.methode.document.core.CodeBlockNode
import dev.methode.document.core.DecodeResult
import dev.methode.document.core.DecodeStatus
import dev.methode.document.core.DiagnosticSeverity
import dev.methode.document.core.DocumentDiagnostic
import dev.methode.document.core.DocumentFormatAdapter
import dev.methode.document.core.DocumentFormatCapabilities
import dev.methode.document.core.DocumentId
import dev.methode.document.core.DocumentSourceMap
import dev.methode.document.core.EditorDocument
import dev.methode.document.core.EncodeOptions
import dev.methode.document.core.EncodeResult
import dev.methode.document.core.EncodeStatus
import dev.methode.document.core.FieldKey
import dev.methode.document.core.HeadingNode
import dev.methode.document.core.NodeId
import dev.methode.document.core.ParagraphNode
import dev.methode.document.core.RichTextDocument
import dev.methode.document.core.RichTextField
import dev.methode.document.core.SourceRange
import dev.methode.document.core.TextRunNode
import dev.methode.document.core.plainText

enum class MarkdownLineEnding(val value: String) {
    Lf("\n"),
    CrLf("\r\n"),
}

data class MarkdownMaterializationPolicy(
    val lineEnding: MarkdownLineEnding = MarkdownLineEnding.Lf,
    val ensureTrailingNewline: Boolean = true,
) {
    companion object {
        fun default(): MarkdownMaterializationPolicy = MarkdownMaterializationPolicy()
    }
}

object MarkdownNormalizer {
    fun normalize(
        markdown: String,
        policy: MarkdownMaterializationPolicy = MarkdownMaterializationPolicy.default(),
    ): String {
        val unified = markdown
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .trimEnd('\n')

        if (unified.isEmpty()) {
            return if (policy.ensureTrailingNewline) policy.lineEnding.value else ""
        }

        val withLineEndings = unified.replace("\n", policy.lineEnding.value)
        return if (policy.ensureTrailingNewline) {
            withLineEndings + policy.lineEnding.value
        } else {
            withLineEndings
        }
    }
}

object MarkdownDocumentAdapter : DocumentFormatAdapter<String> {
    const val SchemaId: String = "markdown-document"
    const val SchemaVersion: Int = 1
    val BodyFieldKey: FieldKey = FieldKey("body")

    override val formatId: String = "markdown"

    override val capabilities: DocumentFormatCapabilities = DocumentFormatCapabilities(
        hasRawSource = true,
        supportsSourceMap = true,
        supportsLosslessRoundTrip = false,
        supportsIncrementalDecode = false,
        supportsStructuredEditing = true,
        supportedNodeTypes = setOf("paragraph", "heading", "code-block"),
    )

    override fun decode(source: String, previousDocument: EditorDocument?): DecodeResult {
        val normalized = MarkdownNormalizer.normalize(
            source,
            MarkdownMaterializationPolicy(ensureTrailingNewline = false),
        )
        val previousRichText = previousDocument?.body()
        val parsed = parseBlocks(normalized, previousRichText)
        val richText = RichTextDocument(
            id = previousRichText?.id ?: DocumentId("markdown-body"),
            blocks = parsed.blocks,
        )
        return DecodeResult(
            document = EditorDocument(
                id = previousDocument?.id ?: DocumentId("markdown-document"),
                schemaId = SchemaId,
                schemaVersion = SchemaVersion,
                fields = mapOf(BodyFieldKey to RichTextField(BodyFieldKey, richText)),
                metadata = previousDocument?.metadata.orEmpty(),
            ),
            diagnostics = parsed.diagnostics,
            sourceMap = DocumentSourceMap(parsed.ranges),
            status = if (parsed.diagnostics.any { it.severity == DiagnosticSeverity.Error }) {
                DecodeStatus.PartiallyDecoded
            } else {
                DecodeStatus.Success
            },
        )
    }

    override fun encode(document: EditorDocument, options: EncodeOptions): EncodeResult<String> {
        val body = document.body()
            ?: return EncodeResult(
                source = null,
                diagnostics = listOf(
                    DocumentDiagnostic(
                        severity = DiagnosticSeverity.Error,
                        message = "Markdown document requires a rich-text 'body' field.",
                        fieldKey = BodyFieldKey,
                    ),
                ),
                status = EncodeStatus.InvalidDocument,
            )

        val unsupported = body.blocks.filterNot {
            it is ParagraphNode || it is HeadingNode || it is CodeBlockNode
        }
        if (unsupported.isNotEmpty()) {
            return EncodeResult(
                source = null,
                diagnostics = unsupported.map {
                    DocumentDiagnostic(
                        severity = DiagnosticSeverity.Error,
                        message = "Markdown adapter cannot encode ${it::class.simpleName}.",
                        nodeId = it.id,
                    )
                },
                status = EncodeStatus.UnsupportedContent,
            )
        }

        val source = body.blocks.joinToString(separator = "\n\n") { block ->
            when (block) {
                is ParagraphNode -> block.plainText().trimEnd('\n')
                is HeadingNode -> "${"#".repeat(block.level)} ${block.plainText().trimEnd('\n')}"
                is CodeBlockNode -> buildString {
                    append("```")
                    append(block.language.orEmpty())
                    append('\n')
                    append(block.text.trimEnd('\n'))
                    append("\n```")
                }
                else -> error("unsupported block was checked above")
            }
        }
        return EncodeResult(source = MarkdownNormalizer.normalize(source))
    }

    fun fromMarkdown(
        markdown: String,
        policy: MarkdownMaterializationPolicy = MarkdownMaterializationPolicy.default(),
        previousDocument: RichTextDocument? = null,
    ): RichTextDocument {
        val previousEditorDocument = previousDocument?.asEditorDocument()
        val decoded = decode(MarkdownNormalizer.normalize(markdown, policy), previousEditorDocument)
        return requireNotNull(decoded.document?.body())
    }

    fun toMarkdown(
        document: RichTextDocument,
        policy: MarkdownMaterializationPolicy = MarkdownMaterializationPolicy.default(),
    ): String {
        val encoded = encode(document.asEditorDocument())
        return MarkdownNormalizer.normalize(requireNotNull(encoded.source), policy)
    }

    private fun parseBlocks(source: String, previous: RichTextDocument?): ParsedMarkdown {
        if (source.isBlank()) return ParsedMarkdown()
        val blocks = mutableListOf<dev.methode.document.core.BlockNode>()
        val ranges = mutableMapOf<NodeId, SourceRange>()
        val diagnostics = mutableListOf<DocumentDiagnostic>()
        var cursor = 0

        source.split("\n\n").forEachIndexed { index, rawBlock ->
            val start = source.indexOf(rawBlock, cursor)
            val end = start + rawBlock.length
            cursor = end
            val previousBlock = previous?.blocks?.getOrNull(index)
            val blockId = previousBlock
                ?.takeIf { it.plainText() == rawBlock.removeHeadingPrefix().second }
                ?.id
                ?: NodeId("markdown-block-$index")
            val textId = NodeId("${blockId.value}:text")
            val (headingLevel, content) = rawBlock.removeHeadingPrefix()
            val block = if (headingLevel != null) {
                HeadingNode(
                    id = blockId,
                    level = headingLevel,
                    content = listOf(TextRunNode(textId, content)),
                )
            } else {
                ParagraphNode(
                    id = blockId,
                    content = listOf(TextRunNode(textId, content)),
                )
            }
            blocks += block
            ranges[blockId] = SourceRange(start, end)
        }

        return ParsedMarkdown(blocks, ranges, diagnostics)
    }

    private fun String.removeHeadingPrefix(): Pair<Int?, String> {
        val markerLength = takeWhile { it == '#' }.length
        return if (markerLength in 1..6 && getOrNull(markerLength) == ' ') {
            markerLength to substring(markerLength + 1)
        } else {
            null to this
        }
    }

    private fun EditorDocument.body(): RichTextDocument? =
        (fields[BodyFieldKey] as? RichTextField)?.document

    private fun RichTextDocument.asEditorDocument(): EditorDocument =
        EditorDocument(
            id = DocumentId("${id.value}:editor"),
            schemaId = SchemaId,
            schemaVersion = SchemaVersion,
            fields = mapOf(BodyFieldKey to RichTextField(BodyFieldKey, this)),
        )

    private data class ParsedMarkdown(
        val blocks: List<dev.methode.document.core.BlockNode> = emptyList(),
        val ranges: Map<NodeId, SourceRange> = emptyMap(),
        val diagnostics: List<DocumentDiagnostic> = emptyList(),
    )
}

object MarkdownMaterializer {
    fun materialize(
        document: RichTextDocument,
        policy: MarkdownMaterializationPolicy = MarkdownMaterializationPolicy.default(),
    ): String = MarkdownDocumentAdapter.toMarkdown(document, policy)

    fun import(
        markdown: String,
        policy: MarkdownMaterializationPolicy = MarkdownMaterializationPolicy.default(),
        previousDocument: RichTextDocument? = null,
    ): RichTextDocument = MarkdownDocumentAdapter.fromMarkdown(markdown, policy, previousDocument)

    fun roundTripEquivalent(
        markdown: String,
        policy: MarkdownMaterializationPolicy = MarkdownMaterializationPolicy.default(),
    ): Boolean {
        val document = import(markdown, policy)
        val rematerialized = materialize(document, policy)
        return MarkdownNormalizer.normalize(markdown, policy) == rematerialized
    }
}
