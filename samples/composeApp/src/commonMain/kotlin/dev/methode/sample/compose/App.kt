@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package dev.methode.sample.compose

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import dev.methode.editor.compose.MethodeBasicTextField
import dev.methode.editor.compose.MethodeEditorClipboardAdapter
import dev.methode.editor.compose.MethodeEditorClipboardContent
import dev.methode.editor.compose.MethodeEditorState
import dev.methode.editor.compose.MethodeTextField
import dev.methode.editor.compose.rememberMethodeBasicTextFieldState
import dev.methode.editor.compose.rememberMethodeTextFieldState
import dev.methode.editor.core.BlockNode
import dev.methode.editor.core.Bold
import dev.methode.editor.core.BulletListNode
import dev.methode.editor.core.ChipDefinition
import dev.methode.editor.core.ChipNode
import dev.methode.editor.core.CodeBlockNode
import dev.methode.editor.core.DocumentId
import dev.methode.editor.core.DocumentNode
import dev.methode.editor.core.DividerNode
import dev.methode.editor.core.EditorCommand
import dev.methode.editor.core.EditorSelection
import dev.methode.editor.core.HeadingNode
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
import dev.methode.editor.core.textHosts
import dev.methode.editor.format.json.CanonicalJsonFormat
import dev.methode.editor.format.text.PlainTextFormat

private enum class SurfaceTab(val title: String) {
    DOCUMENT("MethodeTextField"),
    BASIC("MethodeBasicTextField"),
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

@Composable
fun App() {
    var tab by remember { mutableStateOf(SurfaceTab.DOCUMENT) }
    var displayMode by remember { mutableStateOf(DisplayMode.EDITOR) }
    var generation by remember { mutableStateOf(0) }
    var status by remember { mutableStateOf("Document opened") }
    var clipboard by remember { mutableStateOf<MethodeEditorClipboardContent?>(null) }
    val platformClipboard = remember { SampleClipboardAdapter { clipboard = it } }
    val presetDocument = remember(generation) { sampleDocument() }
    val documentState = key(generation) {
        rememberMethodeTextFieldState(presetDocument, initialSelection(presetDocument))
    }
    val basicState = key(generation) {
        rememberMethodeBasicTextFieldState(
            initialContent = listOf(TextNode("A compact single-surface editor: **bold**, *italic*, `code`.")),
            chips = sampleChips(),
        )
    }
    val activeState = if (tab == SurfaceTab.DOCUMENT) documentState.editor else basicState.editor

    DisposableEffect(documentState.editor, basicState.editor, platformClipboard) {
        documentState.editor.setClipboardAdapter(platformClipboard)
        basicState.editor.setClipboardAdapter(platformClipboard)
        onDispose {
            documentState.editor.setClipboardAdapter(null)
            basicState.editor.setClipboardAdapter(null)
        }
    }

    fun openPresets() {
        generation++
        clipboard = null
        platformClipboard.clear()
        status = "Preset content restored"
    }

    fun selectAll() {
        val hosts = activeState.document.textHosts()
        val first = hosts.firstOrNull() ?: return
        val last = hosts.lastOrNull() ?: return
        activeState.setSelection(EditorSelection.Text(TextPosition(first.id, 0), TextPosition(last.id, last.text.length)))
        status = "Selected ${hosts.size} text hosts"
    }

    fun copy() {
        activeState.copySelection()?.let {
            platformClipboard.write(it)
            status = "Copied ${it.plainText.length} characters"
        } ?: run { status = "Select text before copying" }
    }

    fun paste() {
        val content = clipboard ?: platformClipboard.read()
        if (content == null) status = "Copy something before pasting"
        else {
            activeState.paste(content)
            status = "Pasted content"
        }
    }

    fun toggleList(ordered: Boolean) {
        val selected = selectedTopLevelBlockIds(activeState)
        if (selected.isEmpty()) status = "Place the caret in a text block first"
        else {
            val result = activeState.wrapInList(selected, ordered)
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
        val selection = activeState.selection as? EditorSelection.Text ?: return
        val current = topLevelBlockIndex(activeState.document, selection.head.parentId)
        if (current < 0) {
            status = "Place the caret in a document block first"
            return
        }
        val block = newBlock(type, activeState.snapshot.revision)
        val result = activeState.dispatch(EditorCommand.InsertBlock(block, current + 1))
        status = when (result) {
            is dev.methode.editor.core.DispatchResult.Applied -> "Added ${type.title}"
            is dev.methode.editor.core.DispatchResult.Rejected -> result.reason.message
        }
    }

    fun deleteBlock() {
        val id = (activeState.selection as? EditorSelection.Text)?.head?.parentId
        if (id == null) {
            status = "Place the caret in a block first"
            return
        }
        val result = activeState.deleteBlock(id)
        status = if (result is dev.methode.editor.core.DispatchResult.Applied) "Block deleted" else "Could not delete this block"
    }

    fun indentBlock() {
        val id = (activeState.selection as? EditorSelection.Text)?.head?.parentId ?: return
        status = if (activeState.indentBlock(id) is dev.methode.editor.core.DispatchResult.Applied) {
            "Block indented"
        } else {
            "Block cannot be indented here"
        }
    }

    fun outdentBlock() {
        val id = (activeState.selection as? EditorSelection.Text)?.head?.parentId ?: return
        status = if (activeState.outdentBlock(id) is dev.methode.editor.core.DispatchResult.Applied) {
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
                            DisplayModeMenu(displayMode) { displayMode = it }
                            ToolbarIconButton(Icons.AutoMirrored.Filled.Undo, "Undo", activeState.canUndo) { activeState.undo(); status = "Undo" }
                            ToolbarIconButton(Icons.AutoMirrored.Filled.Redo, "Redo", activeState.canRedo) { activeState.redo(); status = "Redo" }
                        },
                    )
                    TabRow(selectedTabIndex = tab.ordinal) {
                        SurfaceTab.entries.forEach { item ->
                            Tab(selected = item == tab, onClick = { tab = item }, text = { Text(item.title) })
                        }
                    }
                    if (displayMode == DisplayMode.EDITOR) {
                        EditorToolbar(
                            editor = activeState,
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
                    }
                }
            },
        ) { paddingValues ->
            Column(
                modifier = Modifier.fillMaxSize().padding(paddingValues).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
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
                        )
                    } else {
                        MethodeBasicTextField(basicState, Modifier.fillMaxWidth().weight(1f))
                    }
                    DisplayMode.JSON -> PreviewText(CanonicalJsonFormat.encode(activeState.document))
                    DisplayMode.TEXT -> PreviewText(PlainTextFormat.encode(activeState.document))
                }
            }
        }
    }
}

@Composable
private fun EditorToolbar(
    editor: MethodeEditorState,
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
            ToolbarIconButton(Icons.Default.FormatBold, "Bold", selected = Bold.type in editor.snapshot.activeMarks) { editor.toggleMark(Bold); onStatus("Toggled bold") }
            ToolbarIconButton(Icons.Default.FormatItalic, "Italic", selected = Italic.type in editor.snapshot.activeMarks) { editor.toggleMark(Italic); onStatus("Toggled italic") }
            ToolbarIconButton(Icons.Default.Code, "Inline code", selected = InlineCode.type in editor.snapshot.activeMarks) { editor.toggleMark(InlineCode); onStatus("Toggled inline code") }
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

private fun sampleDocument() = RichTextDocument(
    id = DocumentId("stage-8-sample"),
    root = DocumentNode(listOf(
        HeadingNode(NodeId("intro"), 1, listOf(TextNode("Methode Editor sample"))),
        ParagraphNode(NodeId("intro-body"), listOf(TextNode("Open, edit, select, format and export this document."))),
        ParagraphNode(NodeId("body-a"), listOf(TextNode("First block for the list scenario."))),
        ParagraphNode(NodeId("body-b"), listOf(TextNode("Second block for the list scenario."))),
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

private class SampleClipboardAdapter(private val onWrite: (MethodeEditorClipboardContent) -> Unit) : MethodeEditorClipboardAdapter {
    private var value: MethodeEditorClipboardContent? = null
    override fun write(content: MethodeEditorClipboardContent) { value = content; onWrite(content) }
    override fun read(): MethodeEditorClipboardContent? = value
    fun clear() { value = null }
}

private fun initialSelection(document: RichTextDocument): EditorSelection {
    val host = document.textHosts().first()
    val position = TextPosition(host.id, 0)
    return EditorSelection.Text(position, position)
}

private fun selectedTopLevelBlockIds(editor: MethodeEditorState): List<NodeId> {
    val selection = editor.selection as? EditorSelection.Text ?: return emptyList()
    return editor.document.blocks.filter { containsNode(it, selection.head.parentId) }.map { it.id }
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
