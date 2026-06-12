package dev.methode.document.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.methode.document.core.BlockNode
import dev.methode.document.core.CodeBlockNode
import dev.methode.document.core.CustomBlockNode
import dev.methode.document.core.DividerBlockNode
import dev.methode.document.core.DocumentEditorMode
import dev.methode.document.core.DocumentEditorState
import dev.methode.document.core.DocumentSelection
import dev.methode.document.core.DocumentSelectionKind
import dev.methode.document.core.FileBlockNode
import dev.methode.document.core.HeadingNode
import dev.methode.document.core.ImageBlockNode
import dev.methode.document.core.InlineNode
import dev.methode.document.core.InlineTokenNode
import dev.methode.document.core.NodeId
import dev.methode.document.core.ParagraphNode
import dev.methode.document.core.QuoteBlockNode
import dev.methode.document.core.TextMark
import dev.methode.document.core.TextRunNode
import dev.methode.document.core.UnknownBlockNode
import dev.methode.document.core.UnknownInlineNode
import dev.methode.document.core.plainText
import dev.methode.document.core.textContent

@Stable
data class MethodeEditorTheme(
    val blockSpacing: Dp,
    val blockPadding: PaddingValues,
    val containerShape: RoundedCornerShape,
    val focusedBorderColor: Color,
    val unfocusedBorderColor: Color,
    val codeBackgroundColor: Color,
    val quoteBackgroundColor: Color,
    val inlineCodeBackgroundColor: Color,
    val inlineQuoteBackgroundColor: Color,
    val linkColor: Color,
    val tokenBackgroundColor: Color,
    val paragraphTextStyle: TextStyle,
    val headingStyles: Map<Int, TextStyle>,
    val quoteTextStyle: TextStyle,
    val codeTextStyle: TextStyle,
    val metaTextStyle: TextStyle,
) {
    fun headingStyle(level: Int): TextStyle = headingStyles[level] ?: paragraphTextStyle
}

object MethodeEditorDefaults {
    @Composable
    fun theme(): MethodeEditorTheme = MethodeEditorTheme(
        blockSpacing = 12.dp,
        blockPadding = PaddingValues(12.dp),
        containerShape = RoundedCornerShape(12.dp),
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        codeBackgroundColor = MaterialTheme.colorScheme.surfaceVariant,
        quoteBackgroundColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
        inlineCodeBackgroundColor = MaterialTheme.colorScheme.surfaceVariant,
        inlineQuoteBackgroundColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
        linkColor = MaterialTheme.colorScheme.primary,
        tokenBackgroundColor = MaterialTheme.colorScheme.tertiaryContainer,
        paragraphTextStyle = MaterialTheme.typography.bodyLarge,
        headingStyles = mapOf(
            1 to MaterialTheme.typography.headlineLarge,
            2 to MaterialTheme.typography.headlineMedium,
            3 to MaterialTheme.typography.headlineSmall,
            4 to MaterialTheme.typography.titleLarge,
            5 to MaterialTheme.typography.titleMedium,
            6 to MaterialTheme.typography.titleSmall,
        ),
        quoteTextStyle = MaterialTheme.typography.bodyLarge,
        codeTextStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
        metaTextStyle = MaterialTheme.typography.bodySmall,
    )

    fun registry(): MethodeEditorRegistry = MethodeEditorRegistry(
        blockSpecs = listOf(
            ParagraphBlockSpec,
            HeadingBlockSpec,
            QuoteBlockSpec,
            DividerBlockSpecRenderer,
            CodeBlockSpecRenderer,
            ImageBlockSpecRenderer,
            FileBlockSpecRenderer,
        ),
        inlineMarkSpecs = listOf(
            BoldMarkSpec,
            ItalicMarkSpec,
            UnderlineMarkSpec,
            StrikeMarkSpec,
            LinkMarkSpec,
            InlineCodeMarkSpec,
            InlineQuoteMarkSpec,
        ),
        toolbarActions = defaultToolbarActions(),
    )
}

interface EditorBlockSpec<T : BlockNode> {
    val type: String

    fun matches(block: BlockNode): Boolean

    @Composable
    fun Editor(scope: EditorBlockScope, block: T)

    @Composable
    fun Viewer(scope: EditorBlockScope, block: T)
}

interface InlineMarkSpec<T : TextMark> {
    val type: String

    fun matches(mark: TextMark): Boolean

    fun spanStyle(mark: T, theme: MethodeEditorTheme): SpanStyle
}

data class EditorToolbarAction(
    val id: String,
    val label: String,
    val isSelected: (DocumentEditorState, BlockNode?) -> Boolean = { _, _ -> false },
    val isEnabled: (DocumentEditorState, BlockNode?) -> Boolean = { state, block -> state.document.blocks.isNotEmpty() && block != null },
    val perform: (DocumentEditorState, BlockNode?) -> DocumentEditorState,
)

class MethodeEditorRegistry(
    val blockSpecs: List<EditorBlockSpec<out BlockNode>>,
    val inlineMarkSpecs: List<InlineMarkSpec<out TextMark>>,
    val toolbarActions: List<EditorToolbarAction>,
) {
    @Suppress("UNCHECKED_CAST")
    fun <T : BlockNode> blockSpec(block: T): EditorBlockSpec<T>? =
        blockSpecs.firstOrNull { it.matches(block) } as? EditorBlockSpec<T>

    @Suppress("UNCHECKED_CAST")
    fun spanStyle(mark: TextMark, theme: MethodeEditorTheme): SpanStyle? =
        (inlineMarkSpecs.firstOrNull { it.matches(mark) } as? InlineMarkSpec<TextMark>)
            ?.spanStyle(mark, theme)
}

class EditorBlockScope internal constructor(
    val state: DocumentEditorState,
    val onStateChange: (DocumentEditorState) -> Unit,
    val registry: MethodeEditorRegistry,
    val theme: MethodeEditorTheme,
    val readOnly: Boolean,
) {
    fun updateBlock(block: BlockNode) {
        if (!readOnly) onStateChange(state.updateBlock(block))
    }

    fun removeBlock(blockId: NodeId) {
        if (!readOnly) onStateChange(state.removeBlock(blockId))
    }

    fun selectText(blockId: NodeId, start: Int, endExclusive: Int = start) {
        onStateChange(state.select(blockId, start, endExclusive))
    }

    fun selectBlock(blockId: NodeId) {
        onStateChange(state.selectBlock(blockId))
    }

    fun selectNode(blockId: NodeId, nodeId: NodeId) {
        onStateChange(state.selectNode(blockId, nodeId))
    }

    fun editText(blockId: NodeId, value: TextFieldValue) {
        if (readOnly) {
            onStateChange(state.select(blockId, value.selection.start, value.selection.end))
        } else {
            onStateChange(
                state.editBlockText(
                    blockId = blockId,
                    text = value.text,
                    selectionStart = value.selection.start,
                    selectionEndExclusive = value.selection.end,
                ),
            )
        }
    }
}

@Composable
fun MethodeEditor(
    state: DocumentEditorState,
    modifier: Modifier = Modifier,
    registry: MethodeEditorRegistry = remember { MethodeEditorDefaults.registry() },
    theme: MethodeEditorTheme = MethodeEditorDefaults.theme(),
    readOnly: Boolean = false,
    showToolbar: Boolean = true,
    onStateChange: (DocumentEditorState) -> Unit = {},
) {
    val scope = remember(state, onStateChange, registry, theme, readOnly) {
        EditorBlockScope(
            state = state,
            onStateChange = onStateChange,
            registry = registry,
            theme = theme,
            readOnly = readOnly,
        )
    }
    val selectedBlock = state.currentBlock()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(theme.blockSpacing),
    ) {
        if (showToolbar && !readOnly) {
            EditorToolbar(
                state = state,
                selectedBlock = selectedBlock,
                registry = registry,
                onStateChange = onStateChange,
            )
        }

        if (state.document.blocks.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = theme.containerShape,
                tonalElevation = 1.dp,
            ) {
                Text(
                    text = "Document is empty. Use the toolbar to insert a block.",
                    modifier = Modifier.padding(16.dp),
                    style = theme.metaTextStyle,
                )
            }
            return@Column
        }

        if (state.document.blocks.all { it.supportsUnifiedCanvas() }) {
            UnifiedDocumentBlock(
                scope = scope,
                state = state,
                theme = theme,
                registry = registry,
            )
        } else {
            state.document.blocks.forEach { block ->
                key(block.id) {
                    BlockContainer(
                        block = block,
                        state = state,
                        theme = theme,
                    ) {
                        val spec = registry.blockSpec(block)
                        if (spec == null) {
                            UnsupportedBlock(block)
                        } else if (readOnly) {
                            spec.Viewer(scope, block)
                        } else {
                            spec.Editor(scope, block)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DocumentTextField(
    state: DocumentEditorState,
    mode: DocumentEditorMode,
    modifier: Modifier = Modifier,
    onStateChange: (DocumentEditorState) -> Unit = {},
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Document editor", style = MaterialTheme.typography.titleMedium)
            Text(state.selectionDescription, style = MaterialTheme.typography.bodySmall)
            MethodeEditor(
                state = state,
                readOnly = mode == DocumentEditorMode.Rendered,
                onStateChange = onStateChange,
            )
        }
    }
}

@Composable
private fun BlockContainer(
    block: BlockNode,
    state: DocumentEditorState,
    theme: MethodeEditorTheme,
    content: @Composable () -> Unit,
) {
    val selected = state.selection.blockId == block.id
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(theme.containerShape)
            .border(
                width = 1.dp,
                color = if (selected) theme.focusedBorderColor else theme.unfocusedBorderColor,
                shape = theme.containerShape,
            )
            .padding(theme.blockPadding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        content()
    }
}

@Composable
private fun UnifiedDocumentBlock(
    scope: EditorBlockScope,
    state: DocumentEditorState,
    theme: MethodeEditorTheme,
    registry: MethodeEditorRegistry,
) {
    val projection = remember(state.document.blocks) { UnifiedTextProjection.fromBlocks(state.document.blocks, theme) }
    val selection = projection.selectionRange(state.selection)
    val fieldValue = remember(projection.text, selection) {
        TextFieldValue(
            text = projection.text,
            selection = selection,
        )
    }

    BlockContainer(
        block = state.currentBlock() ?: state.document.blocks.first(),
        state = state,
        theme = theme,
    ) {
        if (scope.readOnly) {
            Text(
                text = projection.annotatedString(registry, theme),
                style = theme.paragraphTextStyle,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            BasicTextField(
                value = fieldValue,
                onValueChange = { value ->
                    scope.onStateChange(state.applyUnifiedTextEdit(value, projection))
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        val nextState = when (event.key) {
                            Key.Enter, Key.NumPadEnter -> state.handleUnifiedEnter(projection)
                            Key.Backspace -> state.handleUnifiedBackspace(projection)
                            Key.Delete -> state.handleUnifiedDelete(projection)
                            else -> null
                        }
                        if (nextState != null) {
                            scope.onStateChange(nextState)
                            true
                        } else {
                            false
                        }
                    }
                    .onFocusChanged {
                        if (it.isFocused) {
                            scope.onStateChange(state.selectFromUnifiedOffset(selection.start, selection.end, projection))
                        }
                    },
                textStyle = theme.paragraphTextStyle,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                visualTransformation = remember(projection, registry, theme) {
                    UnifiedVisualTransformation(projection, registry, theme)
                },
                decorationBox = { innerTextField ->
                    Box(modifier = Modifier.fillMaxWidth()) {
                        if (projection.text.isEmpty()) {
                            Text(
                                text = "Start writing",
                                style = theme.paragraphTextStyle.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                            )
                        }
                        innerTextField()
                    }
                },
            )
            UnifiedBlockInspector(
                scope = scope,
                selectedBlock = state.currentBlock(),
            )
        }
    }
}

@Composable
private fun UnifiedBlockInspector(
    scope: EditorBlockScope,
    selectedBlock: BlockNode?,
) {
    when (selectedBlock) {
        is CodeBlockNode -> {
            OutlinedTextField(
                value = selectedBlock.language.orEmpty(),
                onValueChange = { scope.updateBlock(selectedBlock.copy(language = it.ifBlank { null })) },
                label = { Text("Language") },
                modifier = Modifier.fillMaxWidth(),
                enabled = !scope.readOnly,
            )
        }
        is ImageBlockNode -> {
            MediaBlockShell("Image", selectedBlock.source, scope.theme) {
                OutlinedTextField(
                    value = selectedBlock.source,
                    onValueChange = { scope.updateBlock(selectedBlock.copy(source = it)) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Source") },
                )
                OutlinedTextField(
                    value = selectedBlock.altText.orEmpty(),
                    onValueChange = { scope.updateBlock(selectedBlock.copy(altText = it.ifBlank { null })) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Alt text") },
                )
                OutlinedTextField(
                    value = selectedBlock.caption.orEmpty(),
                    onValueChange = { scope.updateBlock(selectedBlock.copy(caption = it.ifBlank { null })) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Caption") },
                )
            }
        }
        is FileBlockNode -> {
            MediaBlockShell("File", selectedBlock.source, scope.theme) {
                OutlinedTextField(
                    value = selectedBlock.fileName,
                    onValueChange = { scope.updateBlock(selectedBlock.copy(fileName = it)) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("File name") },
                )
                OutlinedTextField(
                    value = selectedBlock.source,
                    onValueChange = { scope.updateBlock(selectedBlock.copy(source = it)) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Source") },
                )
                OutlinedTextField(
                    value = selectedBlock.mimeType.orEmpty(),
                    onValueChange = { scope.updateBlock(selectedBlock.copy(mimeType = it.ifBlank { null })) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("MIME type") },
                )
                OutlinedTextField(
                    value = selectedBlock.caption.orEmpty(),
                    onValueChange = { scope.updateBlock(selectedBlock.copy(caption = it.ifBlank { null })) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Caption") },
                )
            }
        }
        else -> Unit
    }
}

@Composable
private fun EditorToolbar(
    state: DocumentEditorState,
    selectedBlock: BlockNode?,
    registry: MethodeEditorRegistry,
    onStateChange: (DocumentEditorState) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        registry.toolbarActions.forEach { action ->
            FilterChip(
                selected = action.isSelected(state, selectedBlock),
                enabled = action.isEnabled(state, selectedBlock),
                onClick = { onStateChange(action.perform(state, selectedBlock)) },
                label = { Text(action.label) },
            )
        }
    }
}

private object ParagraphBlockSpec : EditorBlockSpec<ParagraphNode> {
    override val type: String = "paragraph"

    override fun matches(block: BlockNode): Boolean = block is ParagraphNode

    @Composable
    override fun Editor(scope: EditorBlockScope, block: ParagraphNode) {
        RichTextBlockEditor(
            scope = scope,
            blockId = block.id,
            content = block.content,
            textStyle = scope.theme.paragraphTextStyle,
            placeholder = "Paragraph",
        )
    }

    @Composable
    override fun Viewer(scope: EditorBlockScope, block: ParagraphNode) {
        StyledText(block.content, scope.registry, scope.theme, scope.theme.paragraphTextStyle)
    }
}

private object HeadingBlockSpec : EditorBlockSpec<HeadingNode> {
    override val type: String = "heading"

    override fun matches(block: BlockNode): Boolean = block is HeadingNode

    @Composable
    override fun Editor(scope: EditorBlockScope, block: HeadingNode) {
        RichTextBlockEditor(
            scope = scope,
            blockId = block.id,
            content = block.content,
            textStyle = scope.theme.headingStyle(block.level),
            placeholder = "Heading ${block.level}",
        )
    }

    @Composable
    override fun Viewer(scope: EditorBlockScope, block: HeadingNode) {
        StyledText(block.content, scope.registry, scope.theme, scope.theme.headingStyle(block.level))
    }
}

private object QuoteBlockSpec : EditorBlockSpec<QuoteBlockNode> {
    override val type: String = "quote-block"

    override fun matches(block: BlockNode): Boolean = block is QuoteBlockNode

    @Composable
    override fun Editor(scope: EditorBlockScope, block: QuoteBlockNode) {
        QuoteBlockShell(scope.theme) {
            RichTextBlockEditor(
                scope = scope,
                blockId = block.id,
                content = block.content,
                textStyle = scope.theme.quoteTextStyle,
                placeholder = "Quote block",
            )
        }
    }

    @Composable
    override fun Viewer(scope: EditorBlockScope, block: QuoteBlockNode) {
        QuoteBlockShell(scope.theme) {
            StyledText(block.content, scope.registry, scope.theme, scope.theme.quoteTextStyle)
        }
    }
}

private object DividerBlockSpecRenderer : EditorBlockSpec<DividerBlockNode> {
    override val type: String = "divider"

    override fun matches(block: BlockNode): Boolean = block is DividerBlockNode

    @Composable
    override fun Editor(scope: EditorBlockScope, block: DividerBlockNode) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { scope.selectBlock(block.id) },
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Divider", style = scope.theme.metaTextStyle)
            HorizontalDivider()
        }
    }

    @Composable
    override fun Viewer(scope: EditorBlockScope, block: DividerBlockNode) {
        HorizontalDivider()
    }
}

private object CodeBlockSpecRenderer : EditorBlockSpec<CodeBlockNode> {
    override val type: String = "code-block"

    override fun matches(block: BlockNode): Boolean = block is CodeBlockNode

    @Composable
    override fun Editor(scope: EditorBlockScope, block: CodeBlockNode) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = block.language.orEmpty(),
                onValueChange = { scope.updateBlock(block.copy(language = it.ifBlank { null })) },
                label = { Text("Language") },
                modifier = Modifier.fillMaxWidth(),
                enabled = !scope.readOnly,
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(scope.theme.containerShape)
                    .background(scope.theme.codeBackgroundColor)
                    .padding(12.dp),
            ) {
                val selection = if (scope.state.selection.blockId == block.id && scope.state.selection.kind == DocumentSelectionKind.Text) {
                    TextRange(scope.state.selection.start, scope.state.selection.endExclusive)
                } else {
                    TextRange(block.text.length)
                }
                BasicTextField(
                    value = TextFieldValue(block.text, selection),
                    onValueChange = { scope.editText(block.id, it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged {
                            if (it.isFocused) scope.selectText(block.id, selection.start, selection.end)
                        },
                    textStyle = scope.theme.codeTextStyle,
                )
            }
        }
    }

    @Composable
    override fun Viewer(scope: EditorBlockScope, block: CodeBlockNode) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(block.language ?: "plain text", style = scope.theme.metaTextStyle)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(scope.theme.containerShape)
                    .background(scope.theme.codeBackgroundColor)
                    .padding(12.dp),
            ) {
                Text(block.text.ifBlank { " " }, style = scope.theme.codeTextStyle)
            }
        }
    }
}

private object ImageBlockSpecRenderer : EditorBlockSpec<ImageBlockNode> {
    override val type: String = "image"

    override fun matches(block: BlockNode): Boolean = block is ImageBlockNode

    @Composable
    override fun Editor(scope: EditorBlockScope, block: ImageBlockNode) {
        MediaBlockShell("Image", block.source, scope.theme) {
            OutlinedTextField(
                value = block.source,
                onValueChange = { scope.updateBlock(block.copy(source = it)) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Source") },
            )
            OutlinedTextField(
                value = block.altText.orEmpty(),
                onValueChange = { scope.updateBlock(block.copy(altText = it.ifBlank { null })) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Alt text") },
            )
            OutlinedTextField(
                value = block.caption.orEmpty(),
                onValueChange = { scope.updateBlock(block.copy(caption = it.ifBlank { null })) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Caption") },
            )
        }
    }

    @Composable
    override fun Viewer(scope: EditorBlockScope, block: ImageBlockNode) {
        MediaBlockShell("Image", block.source, scope.theme) {
            val caption = block.caption
            if (!caption.isNullOrBlank()) {
                Text(caption, style = scope.theme.paragraphTextStyle)
            }
        }
    }
}

private object FileBlockSpecRenderer : EditorBlockSpec<FileBlockNode> {
    override val type: String = "file"

    override fun matches(block: BlockNode): Boolean = block is FileBlockNode

    @Composable
    override fun Editor(scope: EditorBlockScope, block: FileBlockNode) {
        MediaBlockShell("File", block.source, scope.theme) {
            OutlinedTextField(
                value = block.fileName,
                onValueChange = { scope.updateBlock(block.copy(fileName = it)) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("File name") },
            )
            OutlinedTextField(
                value = block.source,
                onValueChange = { scope.updateBlock(block.copy(source = it)) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Source") },
            )
            OutlinedTextField(
                value = block.mimeType.orEmpty(),
                onValueChange = { scope.updateBlock(block.copy(mimeType = it.ifBlank { null })) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("MIME type") },
            )
            OutlinedTextField(
                value = block.caption.orEmpty(),
                onValueChange = { scope.updateBlock(block.copy(caption = it.ifBlank { null })) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Caption") },
            )
        }
    }

    @Composable
    override fun Viewer(scope: EditorBlockScope, block: FileBlockNode) {
        MediaBlockShell("File", block.source, scope.theme) {
            Text(block.fileName, style = scope.theme.paragraphTextStyle)
            val caption = block.caption
            if (!caption.isNullOrBlank()) {
                Text(caption, style = scope.theme.metaTextStyle)
            }
        }
    }
}

private object BoldMarkSpec : InlineMarkSpec<TextMark.Bold> {
    override val type: String = "bold"
    override fun matches(mark: TextMark): Boolean = mark is TextMark.Bold
    override fun spanStyle(mark: TextMark.Bold, theme: MethodeEditorTheme): SpanStyle = SpanStyle(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
}

private object ItalicMarkSpec : InlineMarkSpec<TextMark.Italic> {
    override val type: String = "italic"
    override fun matches(mark: TextMark): Boolean = mark is TextMark.Italic
    override fun spanStyle(mark: TextMark.Italic, theme: MethodeEditorTheme): SpanStyle = SpanStyle(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
}

private object UnderlineMarkSpec : InlineMarkSpec<TextMark.Underline> {
    override val type: String = "underline"
    override fun matches(mark: TextMark): Boolean = mark is TextMark.Underline
    override fun spanStyle(mark: TextMark.Underline, theme: MethodeEditorTheme): SpanStyle = SpanStyle(textDecoration = TextDecoration.Underline)
}

private object StrikeMarkSpec : InlineMarkSpec<TextMark.StrikeThrough> {
    override val type: String = "strike"
    override fun matches(mark: TextMark): Boolean = mark is TextMark.StrikeThrough
    override fun spanStyle(mark: TextMark.StrikeThrough, theme: MethodeEditorTheme): SpanStyle = SpanStyle(textDecoration = TextDecoration.LineThrough)
}

private object LinkMarkSpec : InlineMarkSpec<TextMark.Link> {
    override val type: String = "link"
    override fun matches(mark: TextMark): Boolean = mark is TextMark.Link
    override fun spanStyle(mark: TextMark.Link, theme: MethodeEditorTheme): SpanStyle =
        SpanStyle(color = theme.linkColor, textDecoration = TextDecoration.Underline)
}

private object InlineCodeMarkSpec : InlineMarkSpec<TextMark.Code> {
    override val type: String = "code"
    override fun matches(mark: TextMark): Boolean = mark is TextMark.Code
    override fun spanStyle(mark: TextMark.Code, theme: MethodeEditorTheme): SpanStyle =
        SpanStyle(background = theme.inlineCodeBackgroundColor, fontFamily = FontFamily.Monospace)
}

private object InlineQuoteMarkSpec : InlineMarkSpec<TextMark.Quote> {
    override val type: String = "quote"
    override fun matches(mark: TextMark): Boolean = mark is TextMark.Quote
    override fun spanStyle(mark: TextMark.Quote, theme: MethodeEditorTheme): SpanStyle =
        SpanStyle(background = theme.inlineQuoteBackgroundColor, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
}

@Composable
private fun RichTextBlockEditor(
    scope: EditorBlockScope,
    blockId: NodeId,
    content: List<InlineNode>,
    textStyle: TextStyle,
    placeholder: String,
) {
    val text = content.plainText()
    val selection = if (scope.state.selection.blockId == blockId && scope.state.selection.kind == DocumentSelectionKind.Text) {
        TextRange(scope.state.selection.start, scope.state.selection.endExclusive)
    } else {
        TextRange(text.length)
    }
    BasicTextField(
        value = TextFieldValue(text = text, selection = selection),
        onValueChange = { scope.editText(blockId, it) },
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged {
                if (it.isFocused) {
                    scope.selectText(blockId, selection.start, selection.end)
                }
            },
        textStyle = textStyle,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        visualTransformation = remember(content, scope.registry, scope.theme) {
            InlineVisualTransformation(content, scope.registry, scope.theme)
        },
        decorationBox = { innerTextField ->
            Box(modifier = Modifier.fillMaxWidth()) {
                if (text.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = textStyle.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                    )
                }
                innerTextField()
            }
        },
    )
}

@Composable
private fun StyledText(
    content: List<InlineNode>,
    registry: MethodeEditorRegistry,
    theme: MethodeEditorTheme,
    textStyle: TextStyle,
) {
    Text(
        text = buildStyledText(content, registry, theme),
        style = textStyle,
    )
}

private class InlineVisualTransformation(
    private val content: List<InlineNode>,
    private val registry: MethodeEditorRegistry,
    private val theme: MethodeEditorTheme,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText =
        TransformedText(buildStyledText(content, registry, theme), OffsetMapping.Identity)
}

private class UnifiedVisualTransformation(
    private val projection: UnifiedTextProjection,
    private val registry: MethodeEditorRegistry,
    private val theme: MethodeEditorTheme,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText =
        TransformedText(projection.annotatedString(registry, theme), OffsetMapping.Identity)
}

private fun buildStyledText(
    content: List<InlineNode>,
    registry: MethodeEditorRegistry,
    theme: MethodeEditorTheme,
): AnnotatedString =
    buildAnnotatedString {
        content.forEach { node ->
            when (node) {
                is TextRunNode -> {
                    val start = length
                    append(node.text)
                    val end = length
                    node.marks.forEach { mark ->
                        registry.spanStyle(mark, theme)?.let { addStyle(it, start, end) }
                    }
                }
                is InlineTokenNode -> {
                    val start = length
                    append(node.label)
                    addStyle(
                        SpanStyle(
                            background = theme.tokenBackgroundColor,
                            fontFamily = FontFamily.Monospace,
                        ),
                        start,
                        length,
                    )
                }
                is dev.methode.document.core.InlineEmbedNode -> append("[embed]")
                is UnknownInlineNode -> append("[unknown]")
            }
        }
    }

internal data class UnifiedTextProjection(
    val text: String,
    val segments: List<UnifiedTextSegment>,
) {
    fun selectionRange(selection: DocumentSelection): TextRange {
        val segment = selection.blockId?.let(::segmentForBlockId) ?: segments.firstOrNull()
        if (segment == null) return TextRange(0)
        val blockLength = segment.text.length
        val start = (segment.start + selection.start.coerceIn(0, blockLength)).coerceIn(0, text.length)
        val end = (segment.start + selection.endExclusive.coerceIn(0, blockLength)).coerceIn(start, text.length)
        return TextRange(start, end)
    }

    fun segmentForBlockId(blockId: NodeId): UnifiedTextSegment? =
        segments.firstOrNull { it.block.id == blockId }

    fun segmentAtOffset(offset: Int): UnifiedTextSegment? {
        if (segments.isEmpty()) return null
        val safeOffset = offset.coerceIn(0, text.length)
        return segments.firstOrNull { segment ->
            safeOffset in segment.start..segment.endInclusiveWithSeparator
        } ?: segments.last()
    }

    fun annotatedString(
        registry: MethodeEditorRegistry,
        theme: MethodeEditorTheme,
    ): AnnotatedString = buildAnnotatedString {
        segments.forEachIndexed { index, segment ->
            val lineStart = length
            append(segment.text)
            val lineEnd = length
            addStyle(segment.blockLineSpanStyle(theme), lineStart, lineEnd)
            segment.inlineStyleRanges(registry, theme).forEach { range ->
                addStyle(range.style, lineStart + range.start, lineStart + range.endExclusive)
            }
            if (index != segments.lastIndex) append('\n')
        }
    }

    fun previousSegment(segment: UnifiedTextSegment): UnifiedTextSegment? =
        segments.getOrNull(segments.indexOf(segment) - 1)

    fun nextSegment(segment: UnifiedTextSegment): UnifiedTextSegment? =
        segments.getOrNull(segments.indexOf(segment) + 1)

    companion object {
        fun fromBlocks(
            blocks: List<BlockNode>,
            theme: MethodeEditorTheme? = null,
        ): UnifiedTextProjection {
            val segments = mutableListOf<UnifiedTextSegment>()
            val text = buildString {
                var cursor = 0
                blocks.forEachIndexed { index, block ->
                    val lineText = block.unifiedDisplayText(theme)
                    append(lineText)
                    val end = cursor + lineText.length
                    segments += UnifiedTextSegment(
                        block = block,
                        text = lineText,
                        start = cursor,
                        endExclusive = end,
                        hasTrailingSeparator = index != blocks.lastIndex,
                    )
                    cursor = end
                    if (index != blocks.lastIndex) {
                        append('\n')
                        cursor += 1
                    }
                }
            }
            return UnifiedTextProjection(text = text, segments = segments)
        }
    }
}

internal data class UnifiedTextSegment(
    val block: BlockNode,
    val text: String,
    val start: Int,
    val endExclusive: Int,
    val hasTrailingSeparator: Boolean,
) {
    val endInclusiveWithSeparator: Int
        get() = if (hasTrailingSeparator) endExclusive else endExclusive.coerceAtLeast(start)

    val isTextLike: Boolean
        get() = block is ParagraphNode || block is HeadingNode || block is QuoteBlockNode || block is CodeBlockNode

    val isAtomic: Boolean
        get() = !isTextLike
}

private data class StyledRange(
    val start: Int,
    val endExclusive: Int,
    val style: SpanStyle,
)

@Composable
private fun QuoteBlockShell(
    theme: MethodeEditorTheme,
    content: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(theme.containerShape)
            .background(theme.quoteBackgroundColor)
            .padding(12.dp),
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(56.dp)
                .background(theme.focusedBorderColor),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
private fun MediaBlockShell(
    title: String,
    source: String,
    theme: MethodeEditorTheme,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = theme.metaTextStyle)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(theme.containerShape)
                .background(theme.codeBackgroundColor)
                .padding(12.dp),
        ) {
            Text(
                text = if (source.isBlank()) "No source selected" else source,
                style = theme.metaTextStyle,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
private fun UnsupportedBlock(block: BlockNode) {
    val label = when (block) {
        is CustomBlockNode -> block.type
        is UnknownBlockNode -> block.originalType
        else -> block::class.simpleName ?: "unknown"
    }
    Text("[ Unsupported block: $label ]")
}

private fun DocumentEditorState.currentBlock(): BlockNode? =
    selection.blockId?.let { blockId -> document.blocks.firstOrNull { it.id == blockId } }
        ?: document.blocks.firstOrNull()

private fun DocumentEditorState.selectFromUnifiedOffset(
    start: Int,
    endExclusive: Int,
    projection: UnifiedTextProjection,
): DocumentEditorState {
    val segment = projection.segmentAtOffset(start) ?: return this
    val localStart = (start - segment.start).coerceIn(0, segment.text.length)
    val localEnd = (endExclusive - segment.start).coerceIn(localStart, segment.text.length)
    return select(segment.block.id, localStart, localEnd)
}

internal fun DocumentEditorState.applyUnifiedTextEdit(
    value: TextFieldValue,
    projection: UnifiedTextProjection,
): DocumentEditorState {
    val oldText = projection.text
    if (value.text == oldText) {
        return selectFromUnifiedOffset(value.selection.start, value.selection.end, projection)
    }
    val patch = computeUnifiedTextPatch(oldText, value.text)
    val oldSelection = projection.selectionRange(selection)

    if (patch.insertedText == "\n" && oldSelection.start == oldSelection.end) {
        handleUnifiedEnter(projection, offset = patch.oldStart)?.let { return it }
    }

    if (patch.removedText == "\n" && oldSelection.start == oldSelection.end) {
        val offset = patch.oldStart
        if (oldSelection.start == offset + 1) {
            handleUnifiedBackspace(projection)?.let { return it }
        }
        if (oldSelection.start == offset) {
            handleUnifiedDelete(projection)?.let { return it }
        }
    }

    val changedSegments = projection.segments.filter { segment ->
        patch.oldStart <= segment.endExclusive && patch.oldEndExclusive >= segment.start
    }
    if (changedSegments.size == 1) {
        val segment = changedSegments.single()
        val newLineText = value.text.substring(segment.start, (segment.start + segment.text.length).coerceAtMost(value.text.length))
        if (segment.isTextLike) {
            val next = editBlockText(
                blockId = segment.block.id,
                text = newLineText,
                selectionStart = (value.selection.start - segment.start).coerceIn(0, newLineText.length),
                selectionEndExclusive = (value.selection.end - segment.start).coerceIn(0, newLineText.length),
            )
            return next.selectFromUnifiedOffset(
                value.selection.start.coerceIn(0, value.text.length),
                value.selection.end.coerceIn(0, value.text.length),
                UnifiedTextProjection.fromBlocks(next.document.blocks),
            )
        }
        if (patch.insertedText.isEmpty() || patch.removedText.isNotEmpty()) {
            return removeBlockAndPlaceCursor(segment.block.id)
        }
        return this
    }

    return rebuildDocumentFromUnifiedText(value, projection)
}

internal fun DocumentEditorState.handleUnifiedEnter(
    projection: UnifiedTextProjection,
    offset: Int = projection.selectionRange(selection).start,
): DocumentEditorState? {
    val segment = projection.segmentAtOffset(offset) ?: return null
    val insertAfter = document.blocks.indexOfFirst { it.id == segment.block.id }
    if (insertAfter < 0) return null
    if (segment.isAtomic) {
        val newBlockId = generateSiblingBlockId(segment.block.id, "paragraph")
        return insertParagraph(insertAfter + 1, newBlockId, "").select(newBlockId, 0, 0)
    }

    val localOffset = (offset - segment.start).coerceIn(0, segment.block.plainText().length)
    val newBlockId = generateSiblingBlockId(segment.block.id, "split")
    var next = splitBlock(segment.block.id, localOffset, newBlockId)
    val replacement = when (segment.block) {
        is HeadingNode -> ParagraphNode(id = newBlockId, content = textContent(next.document.blocks[insertAfter + 1].plainText(), NodeId("${newBlockId.value}:text")))
        is QuoteBlockNode -> null
        is CodeBlockNode -> null
        is ParagraphNode -> null
        else -> null
    }
    if (replacement != null) {
        next = next.replaceBlock(newBlockId, replacement)
    }
    return next.select(newBlockId, 0, 0)
}

internal fun DocumentEditorState.handleUnifiedBackspace(
    projection: UnifiedTextProjection,
): DocumentEditorState? {
    val cursor = projection.selectionRange(selection)
    if (!cursor.collapsed) return null
    val segment = selection.blockId?.let(projection::segmentForBlockId) ?: projection.segmentAtOffset(cursor.start) ?: return null
    val localOffset = (cursor.start - segment.start).coerceIn(0, segment.text.length)

    if (segment.isAtomic) {
        return removeBlockAndPlaceCursor(segment.block.id)
    }
    if (segment.block.plainText().isEmpty() && document.blocks.size > 1) {
        return removeBlockAndPlaceCursor(segment.block.id)
    }
    if (localOffset > 0) return null

    val previous = projection.previousSegment(segment) ?: return null
    return if (previous.isAtomic) {
        removeBlock(previous.block.id).select(segment.block.id, 0, 0)
    } else if (canMergeBoundary(previous.block, segment.block)) {
        val targetOffset = previous.block.plainText().length
        mergeBlocks(previous.block.id, segment.block.id).select(previous.block.id, targetOffset, targetOffset)
    } else {
        null
    }
}

internal fun DocumentEditorState.handleUnifiedDelete(
    projection: UnifiedTextProjection,
): DocumentEditorState? {
    val cursor = projection.selectionRange(selection)
    if (!cursor.collapsed) return null
    val segment = selection.blockId?.let(projection::segmentForBlockId) ?: projection.segmentAtOffset(cursor.start) ?: return null
    val localOffset = (cursor.start - segment.start).coerceIn(0, segment.text.length)

    if (segment.isAtomic) {
        return removeBlockAndPlaceCursor(segment.block.id)
    }
    if (localOffset < segment.text.length) return null

    val next = projection.nextSegment(segment) ?: return null
    return if (next.isAtomic) {
        removeBlock(next.block.id).select(segment.block.id, localOffset, localOffset)
    } else if (canMergeBoundary(segment.block, next.block)) {
        mergeBlocks(segment.block.id, next.block.id).select(segment.block.id, localOffset, localOffset)
    } else {
        null
    }
}

private fun DocumentEditorState.rebuildDocumentFromUnifiedText(
    value: TextFieldValue,
    projection: UnifiedTextProjection,
): DocumentEditorState {
    val newLines = value.text.split('\n')
    val oldSegments = projection.segments
    val nextBlocks = buildList {
        newLines.forEachIndexed { index, line ->
            val previous = oldSegments.getOrNull(index)?.block
            when {
                previous == null -> add(ParagraphNode(id = generateSiblingBlockId(NodeId("block"), "paragraph"), content = textContent(line, NodeId("generated:$index"))))
                previous is DividerBlockNode -> add(previous)
                previous is ImageBlockNode -> add(previous)
                previous is FileBlockNode -> add(previous)
                previous is CodeBlockNode -> add(previous.copy(text = line))
                previous is HeadingNode -> add(previous.copy(content = textContent(line, previous.content.firstOrNull()?.id ?: NodeId("${previous.id.value}:text"))))
                previous is QuoteBlockNode -> add(previous.copy(content = textContent(line, previous.content.firstOrNull()?.id ?: NodeId("${previous.id.value}:text"))))
                previous is ParagraphNode -> add(previous.copy(content = textContent(line, previous.content.firstOrNull()?.id ?: NodeId("${previous.id.value}:text"))))
                else -> add(previous)
            }
        }
    }
    val nextState = copy(
        document = document.copy(blocks = nextBlocks),
        history = history.copy(undoStack = history.undoStack + document, redoStack = emptyList()),
    )
    return nextState.selectFromUnifiedOffset(
        value.selection.start.coerceIn(0, value.text.length),
        value.selection.end.coerceIn(0, value.text.length),
        UnifiedTextProjection.fromBlocks(nextBlocks),
    )
}

private fun defaultToolbarActions(): List<EditorToolbarAction> = listOf(
    inlineMarkAction("bold", "Bold", TextMark.Bold),
    inlineMarkAction("italic", "Italic", TextMark.Italic),
    inlineMarkAction("underline", "Underline", TextMark.Underline),
    inlineMarkAction("strike", "Strike", TextMark.StrikeThrough),
    inlineMarkAction("link", "Link", TextMark.Link("https://example.com")),
    inlineMarkAction("code", "Code", TextMark.Code),
    inlineMarkAction("quote", "Quote", TextMark.Quote),
    blockTypeAction("paragraph", "P", convert = { it.asParagraph() }, isSelected = { it is ParagraphNode }),
    blockTypeAction("h1", "H1", convert = { it.asHeading(1) }, isSelected = { it is HeadingNode && it.level == 1 }),
    blockTypeAction("h2", "H2", convert = { it.asHeading(2) }, isSelected = { it is HeadingNode && it.level == 2 }),
    blockTypeAction("h3", "H3", convert = { it.asHeading(3) }, isSelected = { it is HeadingNode && it.level == 3 }),
    blockTypeAction("h4", "H4", convert = { it.asHeading(4) }, isSelected = { it is HeadingNode && it.level == 4 }),
    blockTypeAction("h5", "H5", convert = { it.asHeading(5) }, isSelected = { it is HeadingNode && it.level == 5 }),
    blockTypeAction("h6", "H6", convert = { it.asHeading(6) }, isSelected = { it is HeadingNode && it.level == 6 }),
    blockTypeAction("quote-block", "Quote block", convert = { it.asQuoteBlock() }, isSelected = { it is QuoteBlockNode }),
    blockTypeAction("code-block", "Code block", convert = { it.asCodeBlock() }, isSelected = { it is CodeBlockNode }),
    EditorToolbarAction(
        id = "divider",
        label = "Divider",
        isSelected = { _, block -> block is DividerBlockNode },
        perform = { state, block -> state.transformSelectedBlock(block) { DividerBlockNode(it.id) } },
    ),
    EditorToolbarAction(
        id = "image",
        label = "Image",
        isSelected = { _, block -> block is ImageBlockNode },
        perform = { state, block ->
            state.transformSelectedBlock(block) {
                ImageBlockNode(
                    id = it.id,
                    source = "",
                    caption = it.plainText().ifBlank { null },
                )
            }
        },
    ),
    EditorToolbarAction(
        id = "file",
        label = "File",
        isSelected = { _, block -> block is FileBlockNode },
        perform = { state, block ->
            state.transformSelectedBlock(block) {
                FileBlockNode(
                    id = it.id,
                    source = "",
                    fileName = "attachment",
                    caption = it.plainText().ifBlank { null },
                )
            }
        },
    ),
)

private fun inlineMarkAction(
    id: String,
    label: String,
    mark: TextMark,
): EditorToolbarAction =
    EditorToolbarAction(
        id = id,
        label = label,
        isSelected = { state, block -> block?.hasMark(state.selection, mark) == true },
        isEnabled = { state, block -> block?.supportsInlineMarks() == true && state.selection.kind == DocumentSelectionKind.Text },
        perform = { state, block -> state.toggleMark(block, mark) },
    )

private fun blockTypeAction(
    id: String,
    label: String,
    convert: (BlockNode) -> BlockNode,
    isSelected: (BlockNode) -> Boolean,
): EditorToolbarAction =
    EditorToolbarAction(
        id = id,
        label = label,
        isSelected = { _, block -> block?.let(isSelected) == true },
        perform = { state, block -> state.transformSelectedBlock(block, convert) },
    )

private fun DocumentEditorState.toggleMark(
    block: BlockNode?,
    mark: TextMark,
): DocumentEditorState {
    block ?: return this
    if (!block.supportsInlineMarks()) return this
    val range = effectiveInlineSelection(block)
    return if (block.hasMark(range, mark)) {
        removeMark(block.id, range.start, range.endExclusive, mark)
    } else {
        addMark(block.id, range.start, range.endExclusive, mark)
    }
}

private fun DocumentEditorState.transformSelectedBlock(
    selectedBlock: BlockNode?,
    transform: (BlockNode) -> BlockNode,
): DocumentEditorState {
    val block = selectedBlock ?: return if (document.blocks.isEmpty()) {
        insertParagraph(index = 0, blockId = NodeId("block-0"), text = "")
    } else {
        this
    }
    return replaceBlock(block.id, transform(block))
}

private fun BlockNode.supportsInlineMarks(): Boolean =
    this is ParagraphNode || this is HeadingNode || this is QuoteBlockNode

private fun BlockNode.supportsUnifiedCanvas(): Boolean =
    this is ParagraphNode ||
        this is HeadingNode ||
        this is QuoteBlockNode ||
        this is CodeBlockNode ||
        this is DividerBlockNode ||
        this is ImageBlockNode ||
        this is FileBlockNode

private fun BlockNode.withUnifiedText(text: String): BlockNode =
    when (this) {
        is ParagraphNode -> copy(content = textContent(text, content.firstOrNull()?.id ?: NodeId("${id.value}:text")))
        is HeadingNode -> copy(content = textContent(text, content.firstOrNull()?.id ?: NodeId("${id.value}:text")))
        is QuoteBlockNode -> copy(content = textContent(text, content.firstOrNull()?.id ?: NodeId("${id.value}:text")))
        is CodeBlockNode -> copy(text = text)
        else -> this
    }

private fun BlockNode.unifiedDisplayText(theme: MethodeEditorTheme? = null): String =
    when (this) {
        is DividerBlockNode -> "\u2500\u2500\u2500 divider \u2500\u2500\u2500"
        is ImageBlockNode -> "[Image] " + (caption ?: altText ?: source.ifBlank { "No source selected" })
        is FileBlockNode -> "[File] " + (caption ?: fileName)
        else -> plainText()
    }

private data class UnifiedTextPatch(
    val oldStart: Int,
    val oldEndExclusive: Int,
    val newEndExclusive: Int,
    val insertedText: String,
    val removedText: String,
)

private fun computeUnifiedTextPatch(oldText: String, newText: String): UnifiedTextPatch {
    var prefix = 0
    val prefixLimit = minOf(oldText.length, newText.length)
    while (prefix < prefixLimit && oldText[prefix] == newText[prefix]) {
        prefix += 1
    }
    var suffix = 0
    val oldRemaining = oldText.length - prefix
    val newRemaining = newText.length - prefix
    while (
        suffix < oldRemaining &&
        suffix < newRemaining &&
        oldText[oldText.length - 1 - suffix] == newText[newText.length - 1 - suffix]
    ) {
        suffix += 1
    }
    val oldEnd = oldText.length - suffix
    val newEnd = newText.length - suffix
    return UnifiedTextPatch(
        oldStart = prefix,
        oldEndExclusive = oldEnd,
        newEndExclusive = newEnd,
        insertedText = newText.substring(prefix, newEnd),
        removedText = oldText.substring(prefix, oldEnd),
    )
}

private fun DocumentEditorState.generateSiblingBlockId(anchorId: NodeId, role: String): NodeId {
    var index = 1
    while (true) {
        val candidate = NodeId("${anchorId.value}:$role:$index")
        if (document.blocks.none { it.id == candidate }) return candidate
        index += 1
    }
}

private fun DocumentEditorState.removeBlockAndPlaceCursor(blockId: NodeId): DocumentEditorState {
    val index = document.blocks.indexOfFirst { it.id == blockId }
    if (index < 0) return this
    val previous = document.blocks.getOrNull(index - 1)
    val next = document.blocks.getOrNull(index + 1)
    val removed = removeBlock(blockId)
    return when {
        previous != null -> removed.select(previous.id, previous.plainText().length, previous.plainText().length)
        next != null -> removed.select(next.id, 0, 0)
        else -> removed
    }
}

private fun canMergeBoundary(first: BlockNode, second: BlockNode): Boolean =
    (first is ParagraphNode && second is ParagraphNode) ||
        (first is QuoteBlockNode && second is QuoteBlockNode) ||
        (first is HeadingNode && second is HeadingNode && first.level == second.level) ||
        (first is CodeBlockNode && second is CodeBlockNode && first.language == second.language)

private fun UnifiedTextSegment.blockLineSpanStyle(theme: MethodeEditorTheme): SpanStyle =
    when (val block = block) {
        is ParagraphNode -> theme.paragraphTextStyle.asEditorSpanStyle()
        is HeadingNode -> theme.headingStyle(block.level).asEditorSpanStyle()
        is QuoteBlockNode -> theme.quoteTextStyle.asEditorSpanStyle().copy(background = theme.quoteBackgroundColor)
        is CodeBlockNode -> theme.codeTextStyle.asEditorSpanStyle().copy(background = theme.codeBackgroundColor)
        is DividerBlockNode -> theme.metaTextStyle.asEditorSpanStyle()
        is ImageBlockNode -> theme.metaTextStyle.asEditorSpanStyle().copy(background = theme.codeBackgroundColor)
        is FileBlockNode -> theme.metaTextStyle.asEditorSpanStyle().copy(background = theme.codeBackgroundColor)
        else -> theme.paragraphTextStyle.asEditorSpanStyle()
    }

private fun UnifiedTextSegment.inlineStyleRanges(
    registry: MethodeEditorRegistry,
    theme: MethodeEditorTheme,
): List<StyledRange> {
    val inline = block.inlineContent()
    if (inline.isEmpty()) return emptyList()
    val ranges = mutableListOf<StyledRange>()
    var cursor = 0
    inline.forEach { node ->
        when (node) {
            is TextRunNode -> {
                val end = cursor + node.text.length
                node.marks.forEach { mark ->
                    registry.spanStyle(mark, theme)?.let { style ->
                        ranges += StyledRange(cursor, end, style)
                    }
                }
                cursor = end
            }
            is InlineTokenNode -> {
                val end = cursor + node.label.length
                ranges += StyledRange(
                    start = cursor,
                    endExclusive = end,
                    style = SpanStyle(
                        background = theme.tokenBackgroundColor,
                        fontFamily = FontFamily.Monospace,
                    ),
                )
                cursor = end
            }
            is dev.methode.document.core.InlineEmbedNode -> cursor += 1
            is UnknownInlineNode -> cursor += 1
        }
    }
    return ranges
}

private fun TextStyle.asEditorSpanStyle(): SpanStyle = SpanStyle(
    color = color,
    fontSize = fontSize,
    fontWeight = fontWeight,
    fontStyle = fontStyle,
    fontSynthesis = fontSynthesis,
    fontFamily = fontFamily,
    fontFeatureSettings = fontFeatureSettings,
    letterSpacing = letterSpacing,
    baselineShift = baselineShift,
    textGeometricTransform = textGeometricTransform,
    localeList = localeList,
    background = background,
    textDecoration = textDecoration,
    shadow = shadow,
)

private fun BlockNode.hasMark(selection: DocumentSelection, mark: TextMark): Boolean {
    if (!supportsInlineMarks()) return false
    val range = selection.normalizeFor(plainText().length)
    if (range.isCollapsed) return false
    return inlineContent().marksInRange(range.start, range.endExclusive).contains(mark)
}

private fun DocumentEditorState.effectiveInlineSelection(block: BlockNode): DocumentSelection {
    val normalized = selection.normalizeFor(block.plainText().length)
    return if (normalized.isCollapsed && block.plainText().isNotEmpty()) {
        normalized.copy(start = 0, endExclusive = block.plainText().length)
    } else {
        normalized
    }
}

private fun DocumentSelection.normalizeFor(textLength: Int): DocumentSelection {
    val safeStart = start.coerceIn(0, textLength)
    val safeEnd = endExclusive.coerceIn(safeStart, textLength)
    return copy(start = safeStart, endExclusive = safeEnd)
}

private fun BlockNode.inlineContent(): List<InlineNode> =
    when (this) {
        is ParagraphNode -> content
        is HeadingNode -> content
        is QuoteBlockNode -> content
        else -> emptyList()
    }

private fun List<InlineNode>.marksInRange(start: Int, endExclusive: Int): Set<TextMark> {
    if (start >= endExclusive) return emptySet()
    val marks = linkedSetOf<TextMark>()
    var cursor = 0
    forEach { node ->
        val length = when (node) {
            is TextRunNode -> node.text.length
            is InlineTokenNode -> node.label.length
            is dev.methode.document.core.InlineEmbedNode -> 1
            is UnknownInlineNode -> 1
        }
        val overlapStart = maxOf(start, cursor)
        val overlapEnd = minOf(endExclusive, cursor + length)
        if (overlapStart < overlapEnd && node is TextRunNode) {
            marks += node.marks
        }
        cursor += length
    }
    return marks
}

private fun BlockNode.asParagraph(): BlockNode =
    if (this is ParagraphNode) this else ParagraphNode(id = id, content = inlineContentOrFallback())

private fun BlockNode.asHeading(level: Int): BlockNode =
    if (this is HeadingNode && this.level == level) this else HeadingNode(id = id, level = level, content = inlineContentOrFallback())

private fun BlockNode.asQuoteBlock(): BlockNode =
    if (this is QuoteBlockNode) this else QuoteBlockNode(id = id, content = inlineContentOrFallback())

private fun BlockNode.asCodeBlock(): BlockNode =
    if (this is CodeBlockNode) this else CodeBlockNode(id = id, language = null, text = plainText())

private fun BlockNode.inlineContentOrFallback(): List<InlineNode> =
    when (this) {
        is ParagraphNode -> content
        is HeadingNode -> content
        is QuoteBlockNode -> content
        else -> listOf(TextRunNode(NodeId("${id.value}:text"), plainText()))
    }
