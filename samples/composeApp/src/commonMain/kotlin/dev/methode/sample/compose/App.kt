@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    dev.methode.editor.compose.ExperimentalMethodeRichTextApi::class,
)

package dev.methode.sample.compose

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.filled.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.FormatPaint
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.methode.editor.compose.MethodeBasicTextField
import dev.methode.editor.compose.MethodeEditorClipboardAdapter
import dev.methode.editor.compose.MethodeEditorClipboardContent
import dev.methode.editor.compose.MethodeEditorFragment
import dev.methode.editor.compose.MethodeEditorState
import dev.methode.editor.compose.MethodeTextField
import dev.methode.editor.compose.rememberMethodeBasicTextFieldState
import dev.methode.editor.compose.rememberMethodeClipboardAdapter
import dev.methode.editor.compose.rememberMethodeTextFieldState
import dev.methode.editor.core.BlockNode
import dev.methode.editor.core.BuiltInTypes
import dev.methode.editor.core.Bold
import dev.methode.editor.core.BulletListNode
import dev.methode.editor.core.ChipDefinition
import dev.methode.editor.core.ChipNode
import dev.methode.editor.core.CodeBlockNode
import dev.methode.editor.core.DocumentId
import dev.methode.editor.core.DocumentNode
import dev.methode.editor.core.DividerNode
import dev.methode.editor.core.DispatchResult
import dev.methode.editor.core.EditorCommand
import dev.methode.editor.core.EditorSelection
import dev.methode.editor.core.EditorSyntaxMode
import dev.methode.editor.core.DocumentPoint
import dev.methode.editor.core.DocumentTextIndex
import dev.methode.editor.core.HeadingNode
import dev.methode.editor.core.HeadingTreeNode
import dev.methode.editor.core.InlineCode
import dev.methode.editor.core.Italic
import dev.methode.editor.core.ListItemNode
import dev.methode.editor.core.NodeId
import dev.methode.editor.core.OrderedListNode
import dev.methode.editor.core.ParagraphNode
import dev.methode.editor.core.QuoteNode
import dev.methode.editor.core.RichTextDocument
import dev.methode.editor.core.RichTextNode
import dev.methode.editor.core.TableCell
import dev.methode.editor.core.TableNode
import dev.methode.editor.core.TableRow
import dev.methode.editor.core.TextNode
import dev.methode.editor.core.TextPosition
import dev.methode.editor.core.TodoNode
import dev.methode.editor.core.ToggleNode
import dev.methode.editor.core.TypeId
import dev.methode.editor.core.headingTree
import dev.methode.editor.core.textHosts
import dev.methode.editor.format.json.CanonicalJsonFormat
import dev.methode.editor.format.markdown.MarkdownFormat
import dev.methode.editor.format.text.PlainTextFormat

private enum class SurfaceTab(val title: String) {
    DOCUMENT("MethodeTextField"),
    BASIC("MethodeBasicTextField"),
    RICH("MethodeRichTextField"),
}

private enum class NewBlockType(val title: String) {
    PARAGRAPH("Paragraph"),
    HEADING("Heading"),
    CODE("Code block"),
    TODO("Todo"),
    TOGGLE("Toggle"),
    BULLET_LIST("Bullet list"),
    ORDERED_LIST("Numbered list"),
    QUOTE("Quote"),
    TABLE("Table"),
    DIVIDER("Divider"),
}

private enum class DisplayMode(val title: String) {
    EDITOR("Editor"),
    JSON("JSON"),
    TEXT("Text"),
}

private enum class TurnIntoType(val title: String, val type: TypeId) {
    PARAGRAPH("Paragraph", BuiltInTypes.paragraph),
    HEADING("Heading", BuiltInTypes.heading),
    CODE("Code block", BuiltInTypes.codeBlock),
    TODO("Todo", BuiltInTypes.todo),
    TOGGLE("Toggle", BuiltInTypes.toggle),
    QUOTE("Quote", BuiltInTypes.quote),
    DIVIDER("Divider", BuiltInTypes.divider),
}

@Composable
fun App() {
    var tab by remember { mutableStateOf(SurfaceTab.DOCUMENT) }
    var displayMode by remember { mutableStateOf(DisplayMode.EDITOR) }
    var generation by remember { mutableStateOf(0) }
    var status by remember { mutableStateOf("Document opened") }
    var syntaxMode by remember { mutableStateOf(EditorSyntaxMode.MARKDOWN) }
    val systemClipboard = rememberSampleSystemClipboard()
    val richClipboard = rememberMethodeClipboardAdapter()
    val platformClipboard = remember(systemClipboard, richClipboard) { SampleClipboardAdapter(systemClipboard, richClipboard) }
    val presetDocument = remember(generation) { sampleDocument() }
    val documentState = key(generation) {
        rememberMethodeTextFieldState(
            presetDocument,
            initialSelection(presetDocument),
            clipboardCodec = CanonicalJsonFormat,
        )
    }
    val basicState = key(generation) {
        rememberMethodeBasicTextFieldState(
            initialContent = listOf(TextNode("A compact single-surface editor: **bold**, *italic*, `code`.")),
            chips = sampleChips(),
        )
    }
    val activeDocument = if (tab == SurfaceTab.DOCUMENT) documentState.editor.document else basicState.content
    val activeSnapshot = if (tab == SurfaceTab.DOCUMENT) documentState.editor.snapshot else basicState.snapshot
    val richState = key(generation) {
        dev.methode.editor.compose.rememberMethodeRichTextFieldState(initialContent = richTextSampleContent())
    }
    documentState.syntaxMode = syntaxMode
    basicState.syntaxMode = syntaxMode
    richState.syntaxMode = syntaxMode

    DisposableEffect(documentState.editor, platformClipboard, richClipboard) {
        documentState.editor.setClipboardAdapter(if (richClipboard != null) platformClipboard else null)
        onDispose {
            documentState.editor.setClipboardAdapter(null)
        }
    }

    fun openPresets() {
        generation++
        status = "Preset content restored"
    }

    fun selectAll() {
        if (tab == SurfaceTab.DOCUMENT) {
            val index = DocumentTextIndex(documentState.editor.document)
            val start = index.pointAt(0) ?: return
            val end = index.pointAt(index.length) ?: return
            documentState.editor.dispatch(EditorCommand.SetSelection(EditorSelection.Range(start, end)))
            status = "Selected document"
        } else {
            val hosts = basicState.content.textHosts()
            val first = hosts.firstOrNull() ?: return
            val last = hosts.lastOrNull() ?: return
            basicState.setSelection(EditorSelection.Text(TextPosition(first.id, 0), TextPosition(last.id, last.text.length)))
            status = "Selected ${hosts.size} text hosts"
        }
    }

    fun copy() {
        val copied = if (tab == SurfaceTab.DOCUMENT) documentState.editor.copySelection() else basicState.copySelection()
        copied?.let {
            if (richClipboard == null) {
                writeSampleAsyncClipboard(it) { success ->
                    status = if (success) "Copied ${it.plainText.length} characters" else "System clipboard unavailable"
                }
                return
            }
            status = if (runCatching { platformClipboard.write(it) }.isSuccess) "Copied ${it.plainText.length} characters"
            else "System clipboard unavailable; use the editor's copy shortcut"
        } ?: run { status = "Select text before copying" }
    }

    fun paste() {
        if (richClipboard == null) {
            val target = tab
            val requestedGeneration = generation
            val before = if (target == SurfaceTab.DOCUMENT) documentState.editor.snapshot else basicState.snapshot
            readSampleAsyncClipboard { content ->
                val current = if (target == SurfaceTab.DOCUMENT) documentState.editor.snapshot else basicState.snapshot
                if (content == null) status = "System clipboard unavailable"
                else if (tab != target || generation != requestedGeneration || current.revision != before.revision || current.selection != before.selection) {
                    status = "Paste cancelled because the selection changed"
                } else {
                    val result = if (target == SurfaceTab.DOCUMENT) documentState.editor.paste(content) else basicState.paste(content)
                    status = if (result is dev.methode.editor.core.DispatchResult.Applied) "Pasted content" else "Paste rejected"
                }
            }
            return
        }
        val content = runCatching { platformClipboard.read() }.getOrNull()
        if (content == null) status = "Copy something before pasting"
        else {
            val result = if (tab == SurfaceTab.DOCUMENT) documentState.editor.paste(content) else basicState.paste(content)
            status = if (result is dev.methode.editor.core.DispatchResult.Applied) "Pasted content" else "Paste rejected"
        }
    }

    fun pasteMarkdown() {
        val before = documentState.editor.snapshot
        val requestedGeneration = generation
        val complete: (MethodeEditorClipboardContent?) -> Unit = { content ->
            if (content == null) {
                status = "Clipboard unavailable"
            } else if (tab != SurfaceTab.DOCUMENT || generation != requestedGeneration || documentState.editor.snapshot != before) {
                status = "Paste cancelled because the selection changed"
            } else {
                val result = MarkdownFormat.decode(content.plainText, documentState.editor.document.id, documentState.editor.session.compiledSchema)
                val fragment = result.document
                val inserted = fragment?.let {
                    documentState.editor.paste(MethodeEditorClipboardContent(plainText = content.plainText, fragment = MethodeEditorFragment(it.blocks)))
                }
                status = (if (inserted is DispatchResult.Applied) "Markdown inserted" else "Markdown insertion failed") +
                    result.diagnostics.joinToString(separator = "; ", prefix = if (result.diagnostics.isEmpty()) "" else ": ") { it.message }
            }
        }
        if (richClipboard == null) readSampleAsyncClipboard(complete)
        else complete(runCatching { systemClipboard.readText()?.let { MethodeEditorClipboardContent(plainText = it) } }.getOrNull())
    }

    fun copyMarkdown() {
        val result = MarkdownFormat.encode(documentState.editor.document, documentState.editor.session.compiledSchema)
        val markdown = result.markdown
        val details = result.diagnostics.joinToString(separator = "; ", prefix = if (result.diagnostics.isEmpty()) "" else ": ") { it.message }
        if (markdown == null) status = "Markdown export failed$details"
        else if (richClipboard == null) writeSampleAsyncClipboard(MethodeEditorClipboardContent(plainText = markdown)) { success ->
            status = (if (success) "Document copied as Markdown" else "Clipboard unavailable") + details
        } else {
            val success = runCatching { systemClipboard.writeText(markdown) }.isSuccess
            status = (if (success) "Document copied as Markdown" else "Clipboard unavailable") + details
        }
    }

    fun toggleList(ordered: Boolean) {
        if (tab != SurfaceTab.DOCUMENT) {
            status = "Lists require the document surface"
            return
        }
        val selected = selectedTopLevelBlockIds(documentState.editor)
        if (selected.isEmpty()) status = "Place the caret in a text block first"
        else {
            val result = documentState.editor.wrapInList(selected, ordered)
            status = if (result is dev.methode.editor.core.DispatchResult.Applied) {
                if (ordered) "Numbered list applied" else "Bullet list applied"
            } else {
                "This block cannot be converted to a list"
            }
        }
    }

    fun insertChip() {
        val chip = sampleChips().first()
        val result = if (tab == SurfaceTab.BASIC) basicState.insertChip(chip) else documentState.insertChip(chip)
        status = if (result is dev.methode.editor.core.DispatchResult.Applied) "Chip inserted" else "Chip is not available for this surface"
    }

    fun insertBlock(type: NewBlockType) {
        if (tab != SurfaceTab.DOCUMENT) return
        val currentId = documentState.editor.selection.textHeadId() ?: return
        val current = topLevelBlockIndex(documentState.editor.document, currentId)
        if (current < 0) {
            status = "Place the caret in a document block first"
            return
        }
        val block = newBlock(type, documentState.editor.snapshot.revision)
        val result = documentState.editor.dispatch(EditorCommand.InsertBlock(block, current + 1))
        status = when (result) {
            is dev.methode.editor.core.DispatchResult.Applied -> "Added ${type.title}"
            is dev.methode.editor.core.DispatchResult.Rejected -> result.reason.message
        }
    }

    fun deleteBlock() {
        if (tab != SurfaceTab.DOCUMENT) return
        val id = documentState.editor.selection.textHeadId()
        if (id == null) {
            status = "Place the caret in a block first"
            return
        }
        val result = documentState.editor.deleteBlock(id)
        status = if (result is dev.methode.editor.core.DispatchResult.Applied) "Block deleted" else "Could not delete this block"
    }

    fun indentBlock() {
        if (tab != SurfaceTab.DOCUMENT) return
        val id = documentState.editor.selection.textHeadId() ?: return
        status = if (documentState.editor.indentBlock(id) is dev.methode.editor.core.DispatchResult.Applied) {
            "Block indented"
        } else {
            "Block cannot be indented here"
        }
    }

    fun outdentBlock() {
        if (tab != SurfaceTab.DOCUMENT) return
        val id = documentState.editor.selection.textHeadId() ?: return
        status = if (documentState.editor.outdentBlock(id) is dev.methode.editor.core.DispatchResult.Applied) {
            "Block outdented"
        } else {
            "Block cannot be outdented here"
        }
    }

    MaterialTheme {
        Scaffold(
            topBar = {
                Column {
                    TopAppBar(
                        title = { Text("Methode Editor sample") },
                        actions = {
                            if (tab != SurfaceTab.RICH) {
                                DisplayModeMenu(displayMode) { displayMode = it }
                                ToolbarIconButton(
                                    Icons.AutoMirrored.Filled.Undo,
                                    "Undo",
                                    if (tab == SurfaceTab.DOCUMENT) documentState.editor.canUndo else basicState.canUndo,
                                ) {
                                    if (tab == SurfaceTab.DOCUMENT) documentState.editor.undo() else basicState.undo()
                                    status = "Undo"
                                }
                                ToolbarIconButton(
                                    Icons.AutoMirrored.Filled.Redo,
                                    "Redo",
                                    if (tab == SurfaceTab.DOCUMENT) documentState.editor.canRedo else basicState.canRedo,
                                ) {
                                    if (tab == SurfaceTab.DOCUMENT) documentState.editor.redo() else basicState.redo()
                                    status = "Redo"
                                }
                            }
                        },
                    )
                    PrimaryTabRow(selectedTabIndex = tab.ordinal) {
                        SurfaceTab.entries.forEach { item ->
                            Tab(selected = item == tab, onClick = { tab = item }, text = { Text(item.title) })
                        }
                    }
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                        TextButton(onClick = {
                            syntaxMode = if (syntaxMode == EditorSyntaxMode.MARKDOWN) EditorSyntaxMode.DISABLED else EditorSyntaxMode.MARKDOWN
                        }) { Text("Syntax: ${syntaxMode.name}") }
                        if (tab == SurfaceTab.DOCUMENT) {
                            TextButton(onClick = ::pasteMarkdown) { Text("Paste Markdown") }
                            TextButton(onClick = ::copyMarkdown) { Text("Copy document as Markdown") }
                        }
                    }
                    if (displayMode == DisplayMode.EDITOR && tab != SurfaceTab.RICH) {
                        EditorToolbar(
                            activeMarks = activeSnapshot.activeMarks,
                            onToggleMark = { mark ->
                                if (tab == SurfaceTab.DOCUMENT) documentState.editor.toggleMark(mark) else basicState.toggleMark(mark)
                            },
                            documentSurface = tab == SurfaceTab.DOCUMENT,
                            onOpen = ::openPresets,
                            onStatus = { status = it },
                            onSelectAll = ::selectAll,
                            onCopy = ::copy,
                            onPaste = ::paste,
                            onInsertChip = ::insertChip,
                            onCreateList = ::toggleList,
                            onInsertBlock = ::insertBlock,
                            onDeleteBlock = ::deleteBlock,
                            onIndentBlock = ::indentBlock,
                            onOutdentBlock = ::outdentBlock,
                        )
                        if (tab == SurfaceTab.DOCUMENT) {
                            HeadingOutlineBar(documentState.editor, onStatus = { status = it })
                        }
                    }
                }
            },
        ) { paddingValues ->
            Column(
                modifier = Modifier.fillMaxSize().padding(paddingValues)
                    .consumeWindowInsets(paddingValues).imePadding().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (tab == SurfaceTab.RICH) {
                    RichTextFieldDemo(richState, Modifier.fillMaxWidth().weight(1f))
                } else {
                    if (displayMode == DisplayMode.EDITOR) {
                        Text(
                            if (tab == SurfaceTab.DOCUMENT)
                                "Document surface: Enter splits the current block like Notion; Backspace joins compatible blocks."
                            else
                                "Basic surface: one compact editing surface with marks, chips and lists; no independent document blocks.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Text(status, color = MaterialTheme.colorScheme.primary)
                    when (displayMode) {
                        DisplayMode.EDITOR -> if (tab == SurfaceTab.DOCUMENT) {
                            MethodeTextField(
                                documentState,
                                Modifier.fillMaxWidth().weight(1f),
                                quoteBackgroundColor = MaterialTheme.colorScheme.tertiaryContainer,
                                blockMenu = { block, dismiss ->
                                    BlockContextMenu(documentState.editor, block, dismiss) { status = it }
                                },
                                onBlockMove = { result ->
                                    status = when (result) {
                                        is dev.methode.editor.core.DispatchResult.Applied -> "Block moved"
                                        is dev.methode.editor.core.DispatchResult.Rejected -> result.reason.message
                                    }
                                },
                            )
                        } else {
                            MethodeBasicTextField(basicState, Modifier.fillMaxWidth().weight(1f))
                        }
                        DisplayMode.JSON -> PreviewText(CanonicalJsonFormat.encode(activeDocument))
                        DisplayMode.TEXT -> PreviewText(PlainTextFormat.encode(activeDocument))
                    }
                }
            }
        }
    }
}

@Composable
private fun HeadingOutlineBar(editor: MethodeEditorState, onStatus: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val headings = editor.document.headingTree()

    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        androidx.compose.foundation.layout.Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        ) {
            TextButton(onClick = { expanded = true }) {
                Icon(Icons.AutoMirrored.Filled.FormatListBulleted, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Оглавление")
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.widthIn(min = 240.dp, max = 380.dp),
            ) {
                if (headings.isEmpty()) {
                    DropdownMenuItem(
                        text = { Text("В документе нет заголовков") },
                        onClick = { expanded = false },
                        enabled = false,
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .heightIn(max = 420.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        HeadingOutlineItems(headings, onClick = { heading ->
                            expanded = false
                            val result = editor.focusBlock(heading.id)
                            onStatus(
                                if (result is DispatchResult.Applied) {
                                    "Переход к ${heading.title.ifBlank { "Без названия" }}"
                                } else {
                                    "Не удалось найти заголовок"
                                },
                            )
                        })
                    }
                }
            }
        }
    }
}

@Composable
private fun HeadingOutlineItems(
    headings: List<HeadingTreeNode>,
    depth: Int = 0,
    onClick: (HeadingTreeNode) -> Unit,
) {
    headings.forEach { heading ->
        DropdownMenuItem(
            modifier = Modifier.padding(start = (depth * 16).dp),
            text = {
                Text(
                    heading.title.ifBlank { "Без названия" },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = if (heading.level == 1) {
                        MaterialTheme.typography.titleSmall
                    } else {
                        MaterialTheme.typography.bodyMedium
                    },
                )
            },
            onClick = { onClick(heading) },
        )
        HeadingOutlineItems(heading.children, depth + 1, onClick)
    }
}

@Composable
private fun EditorToolbar(
    activeMarks: Set<TypeId>,
    onToggleMark: (dev.methode.editor.core.Mark) -> Unit,
    documentSurface: Boolean,
    onOpen: () -> Unit,
    onStatus: (String) -> Unit,
    onSelectAll: () -> Unit,
    onCopy: () -> Unit,
    onPaste: () -> Unit,
    onInsertChip: () -> Unit,
    onCreateList: (Boolean) -> Unit,
    onInsertBlock: (NewBlockType) -> Unit,
    onDeleteBlock: () -> Unit,
    onIndentBlock: () -> Unit,
    onOutdentBlock: () -> Unit,
) {
    var blockMenuOpen by remember { mutableStateOf(false) }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 2.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ToolbarIconButton(Icons.Default.FileOpen, "Restore preset", onClick = onOpen)
            ToolbarGap()
            ToolbarIconButton(Icons.Default.FormatBold, "Bold", selected = Bold.type in activeMarks) { onToggleMark(Bold); onStatus("Toggled bold") }
            ToolbarIconButton(Icons.Default.FormatItalic, "Italic", selected = Italic.type in activeMarks) { onToggleMark(Italic); onStatus("Toggled italic") }
            ToolbarIconButton(Icons.Default.Code, "Inline code", selected = InlineCode.type in activeMarks) { onToggleMark(InlineCode); onStatus("Toggled inline code") }
            ToolbarIconButton(Icons.Default.FormatPaint, "Insert chip", onClick = onInsertChip)
            ToolbarGap()
            ToolbarIconButton(Icons.AutoMirrored.Filled.FormatListBulleted, "Bulleted list") { onCreateList(false) }
            ToolbarIconButton(Icons.Default.FormatListNumbered, "Numbered list") { onCreateList(true) }
            if (documentSurface) {
                ToolbarIconButton(Icons.AutoMirrored.Filled.FormatIndentIncrease, "Indent block", onClick = onIndentBlock)
                ToolbarIconButton(Icons.AutoMirrored.Filled.FormatIndentDecrease, "Outdent block", onClick = onOutdentBlock)
            }
            if (documentSurface) BoxWithBlockMenu(onInsertBlock, blockMenuOpen) { blockMenuOpen = it }
            if (documentSurface) ToolbarIconButton(Icons.Default.Delete, "Delete block", onClick = onDeleteBlock)
            ToolbarGap()
            ToolbarIconButton(Icons.Default.SelectAll, "Select all", onClick = onSelectAll)
            ToolbarIconButton(Icons.Default.ContentCopy, "Copy selection", onClick = onCopy)
            ToolbarIconButton(Icons.Default.ContentPaste, "Paste", onClick = onPaste)
        }
    }
}

@Composable
private fun DisplayModeMenu(selected: DisplayMode, onSelected: (DisplayMode) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    androidx.compose.foundation.layout.Box {
        ToolbarIconButton(Icons.Default.Visibility, "Display mode") { expanded = true }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DisplayMode.entries.forEach { mode ->
                DropdownMenuItem(
                    text = { Text(if (mode == selected) "✓ ${mode.title}" else mode.title) },
                    onClick = { expanded = false; onSelected(mode) },
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.PreviewText(value: String) {
    Text(
        value,
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun BoxWithBlockMenu(onInsertBlock: (NewBlockType) -> Unit, expanded: Boolean, onExpandedChange: (Boolean) -> Unit) {
    androidx.compose.foundation.layout.Box {
        ToolbarIconButton(Icons.Default.Add, "Add block") { onExpandedChange(true) }
        DropdownMenu(expanded = expanded, onDismissRequest = { onExpandedChange(false) }) {
            NewBlockType.entries.forEach { type ->
                DropdownMenuItem(text = { Text(type.title) }, onClick = { onExpandedChange(false); onInsertBlock(type) })
            }
        }
    }
}

@Composable
private fun ToolbarIconButton(icon: ImageVector, label: String, enabled: Boolean = true, selected: Boolean = false, onClick: () -> Unit) {
    Surface(color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent, shape = MaterialTheme.shapes.small) {
        IconButton(enabled = enabled, onClick = onClick, modifier = Modifier.semantics { contentDescription = label }) {
            Icon(icon, contentDescription = label)
        }
    }
}

@Composable
private fun ToolbarGap() { Spacer(Modifier.width(8.dp).height(32.dp)) }

@Composable
private fun BlockContextMenu(
    editor: MethodeEditorState,
    block: BlockNode,
    onDismiss: () -> Unit,
    onStatus: (String) -> Unit,
) {
    var turnIntoOpen by remember(block.id) { mutableStateOf(false) }
    Surface(
        tonalElevation = 4.dp,
        shadowElevation = 3.dp,
        shape = MaterialTheme.shapes.small,
    ) {
        Column(modifier = Modifier.width(190.dp)) {
            DropdownMenuItem(
                text = { Text(if (turnIntoOpen) "Turn into ·" else "Turn into") },
                onClick = { turnIntoOpen = !turnIntoOpen },
            )
            if (turnIntoOpen) {
                TurnIntoType.entries.forEach { target ->
                    DropdownMenuItem(
                        text = { Text("  ${target.title}") },
                        onClick = {
                            val result = editor.dispatch(EditorCommand.SetBlockType(block.id, target.type))
                            onStatus(if (result is dev.methode.editor.core.DispatchResult.Applied) {
                                "Turned into ${target.title}"
                            } else {
                                (result as dev.methode.editor.core.DispatchResult.Rejected).reason.message
                            })
                            onDismiss()
                        },
                    )
                }
            }
            DropdownMenuItem(
                text = { Text("Duplicate") },
                onClick = {
                    val result = editor.dispatch(EditorCommand.DuplicateBlock(block.id))
                    onStatus(if (result is dev.methode.editor.core.DispatchResult.Applied) "Block duplicated" else {
                        (result as dev.methode.editor.core.DispatchResult.Rejected).reason.message
                    })
                    onDismiss()
                },
            )
            DropdownMenuItem(
                text = { Text("Delete") },
                onClick = {
                    val result = editor.deleteBlock(block.id)
                    onStatus(if (result is dev.methode.editor.core.DispatchResult.Applied) "Block deleted" else {
                        (result as dev.methode.editor.core.DispatchResult.Rejected).reason.message
                    })
                    onDismiss()
                },
            )
        }
    }
}

private fun sampleDocument() = RichTextDocument(
    id = DocumentId("stage-8-sample"),
    root = DocumentNode(listOf(
        HeadingNode(NodeId("intro"), 1, listOf(TextNode("Methode Editor sample"))),
        ParagraphNode(NodeId("intro-body"), listOf(TextNode("Open, edit, select, format and export this document."))),
        ParagraphNode(NodeId("body-a"), listOf(TextNode("First block for the list scenario."))),
        ParagraphNode(NodeId("body-b"), listOf(TextNode("Second block for the list scenario."))),
        QuoteNode(NodeId("quote"), listOf(ParagraphNode(NodeId("quote-body"), listOf(TextNode("Drop a paragraph here to test wrapper validation."))))),
        TableNode(NodeId("selection-table"), listOf(
            TableRow(listOf(
                TableCell(listOf(ParagraphNode(NodeId("cell-a"), listOf(TextNode("North"))))),
                TableCell(listOf(ParagraphNode(NodeId("cell-b"), listOf(TextNode("East"))))),
            )),
            TableRow(listOf(
                TableCell(listOf(ParagraphNode(NodeId("cell-c"), listOf(TextNode("South"))))),
                TableCell(listOf(ParagraphNode(NodeId("cell-d"), listOf(TextNode("West"))))),
            )),
        )),
        DividerNode(NodeId("selection-divider")),
        CodeBlockNode(NodeId("code"), listOf(TextNode("val greeting = \"hello\"\nprintln(greeting)")), "kotlin"),
        ParagraphNode(NodeId("tail"), listOf(TextNode("Try CJK 日本語, emoji 👋 and autocorrection here."))),
    )),
)

private fun sampleChips() = listOf(ChipDefinition(TypeId("app:user"), "mila", "@Mila", mapOf("role" to "editor")))

private fun newBlock(type: NewBlockType, revision: Long): BlockNode {
    val id = NodeId("sample-${type.name.lowercase()}-$revision")
    val text = listOf(TextNode("New ${type.title.lowercase()}"))
    return when (type) {
        NewBlockType.PARAGRAPH -> ParagraphNode(id, text)
        NewBlockType.HEADING -> HeadingNode(id, 2, text)
        NewBlockType.CODE -> CodeBlockNode(id, listOf(TextNode("// new code block")), "kotlin")
        NewBlockType.TODO -> TodoNode(id, text)
        NewBlockType.TOGGLE -> ToggleNode(id, text)
        NewBlockType.BULLET_LIST -> BulletListNode(id, listOf(ListItemNode(NodeId("${id.value}-item"), listOf(ParagraphNode(NodeId("${id.value}-text"), text)))))
        NewBlockType.ORDERED_LIST -> OrderedListNode(id, listOf(ListItemNode(NodeId("${id.value}-item"), listOf(ParagraphNode(NodeId("${id.value}-text"), text)))))
        NewBlockType.QUOTE -> QuoteNode(id, listOf(ParagraphNode(NodeId("${id.value}-paragraph"), text)))
        NewBlockType.TABLE -> TableNode(id, listOf(TableRow(listOf(TableCell(listOf(ParagraphNode(NodeId("${id.value}-cell"), text)))))))
        NewBlockType.DIVIDER -> DividerNode(id)
    }
}

private class SampleClipboardAdapter(
    private val systemClipboard: SampleSystemClipboard,
    private val richClipboard: MethodeEditorClipboardAdapter?,
) : MethodeEditorClipboardAdapter {
    override fun write(content: MethodeEditorClipboardContent) {
        if (richClipboard != null) richClipboard.write(content) else systemClipboard.writeText(content.plainText)
    }
    override fun read(): MethodeEditorClipboardContent? {
        if (richClipboard != null) return richClipboard.read()
        val plainText = systemClipboard.readText() ?: return null
        return MethodeEditorClipboardContent(plainText = plainText)
    }
}

private fun initialSelection(document: RichTextDocument): EditorSelection {
    val host = document.textHosts().first()
    val position = DocumentPoint.Text(host.id, 0)
    return EditorSelection.Range(position, position)
}

private fun selectedTopLevelBlockIds(editor: MethodeEditorState): List<NodeId> {
    val id = editor.selection.textHeadId() ?: return emptyList()
    return editor.document.blocks.filter { containsNode(it, id) }.map { it.id }
}

private fun EditorSelection.textHeadId(): NodeId? = when (this) {
    is EditorSelection.Text -> head.parentId
    is EditorSelection.Range -> (head as? DocumentPoint.Text)?.blockId
    else -> null
}

private fun topLevelBlockIndex(document: RichTextDocument, id: NodeId): Int = document.blocks.indexOfFirst { containsNode(it, id) }

private fun containsNode(node: RichTextNode, id: NodeId): Boolean {
    if (node is BlockNode && node.id == id) return true
    return when (node) {
        is DocumentNode -> node.content.any { containsNode(it, id) }
        is BulletListNode -> node.items.any { containsNode(it, id) }
        is OrderedListNode -> node.items.any { containsNode(it, id) }
        is ListItemNode -> node.content.any { containsNode(it, id) }
        is ToggleNode -> node.children.any { containsNode(it, id) }
        is QuoteNode -> node.children.any { containsNode(it, id) }
        is TableNode -> node.rows.any { containsNode(it, id) }
        is TableRow -> node.cells.any { containsNode(it, id) }
        is TableCell -> node.blocks.any { containsNode(it, id) }
        else -> false
    }
}
