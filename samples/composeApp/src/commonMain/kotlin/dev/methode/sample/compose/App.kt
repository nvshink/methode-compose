@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dev.methode.sample.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.methode.editor.compose.MethodeEditor
import dev.methode.editor.compose.MethodeEditorClipboardAdapter
import dev.methode.editor.compose.MethodeEditorClipboardContent
import dev.methode.editor.compose.rememberMethodeEditorState
import dev.methode.editor.core.BlockNode
import dev.methode.editor.core.Bold
import dev.methode.editor.core.BulletListNode
import dev.methode.editor.core.DocumentId
import dev.methode.editor.core.DocumentNode
import dev.methode.editor.core.EditorCommand
import dev.methode.editor.core.EditorSelection
import dev.methode.editor.core.HeadingNode
import dev.methode.editor.core.Italic
import dev.methode.editor.core.ListItemNode
import dev.methode.editor.core.NodeId
import dev.methode.editor.core.OrderedListNode
import dev.methode.editor.core.ParagraphNode
import dev.methode.editor.core.RichTextDocument
import dev.methode.editor.core.RichTextNode
import dev.methode.editor.core.TextNode
import dev.methode.editor.core.TextPosition
import dev.methode.editor.format.json.CanonicalJsonFormat
import dev.methode.editor.format.text.PlainTextFormat

@Composable
fun App() {
    var document by remember { mutableStateOf(sampleDocument()) }
    var documentGeneration by remember { mutableStateOf(0) }
    var output by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("Document opened") }
    var clipboard by remember { mutableStateOf<MethodeEditorClipboardContent?>(null) }
    val platformClipboard = remember { SampleClipboardAdapter { clipboard = it } }
    val editor = key(documentGeneration) {
        rememberMethodeEditorState(
            initialDocument = document,
            selection = initialSelection(document),
        )
    }

    DisposableEffect(editor, platformClipboard) {
        editor.setClipboardAdapter(platformClipboard)
        onDispose { editor.setClipboardAdapter(null) }
    }

    fun openDocument() {
        documentGeneration++
        document = sampleDocument()
        output = null
        clipboard = null
        platformClipboard.clear()
        status = "Document opened"
    }

    fun selectAllText() {
        val hosts = textHosts(editor.document)
        val first = hosts.firstOrNull() ?: return
        val last = hosts.lastOrNull() ?: return
        editor.dispatch(
            EditorCommand.SetSelection(
                EditorSelection.Text(
                    TextPosition(first.id, 0),
                    TextPosition(last.id, last.text.length),
                ),
            ),
        )
        status = "Selected ${hosts.size} text blocks"
    }

    fun copy() {
        editor.copySelection()?.let {
            platformClipboard.write(it)
            status = "Copied ${it.plainText.length} characters"
        } ?: run { status = "Select text before copying" }
    }

    fun pasteAtEnd() {
        val content = clipboard ?: platformClipboard.read()
        val end = textHosts(editor.document).lastOrNull() ?: return
        editor.setSelection(EditorSelection.Text(TextPosition(end.id, end.text.length), TextPosition(end.id, end.text.length)))
        if (content == null) {
            status = "Copy something before pasting"
        } else {
            editor.paste(content)
            status = "Pasted plain text and rich fragment"
        }
    }

    fun createList(ordered: Boolean) {
        val candidates = editor.document.blocks.filter { it.id in setOf(NodeId("body-a"), NodeId("body-b")) }
        if (candidates.size == 2) {
            editor.wrapInList(candidates.map { it.id }, ordered)
            status = if (ordered) "Created ordered list" else "Created bullet list"
        } else {
            status = "The sample list is already created"
        }
    }

    fun changeListStyle() {
        val list = editor.document.blocks.firstOrNull { it is BulletListNode || it is OrderedListNode } ?: run {
            status = "Create a list first"
            return
        }
        val items = when (list) {
            is BulletListNode -> list.items
            is OrderedListNode -> list.items
            else -> emptyList()
        }
        val blocks = items.flatMap { it.content }.filterIsInstance<BlockNode>()
        items.forEach { editor.liftListItem(it.id) }
        if (blocks.isNotEmpty()) {
            editor.dispatch(
                EditorCommand.WrapList(
                    blockIds = blocks.map { it.id },
                    ordered = list is BulletListNode,
                    listId = NodeId("${list.id.value}-changed"),
                ),
            )
            status = if (list is BulletListNode) "Changed bullet list to ordered list" else "Changed ordered list to bullet list"
        }
    }

    MaterialTheme {
        Scaffold { paddingValues ->
            Column(
                modifier = Modifier.fillMaxSize().padding(paddingValues).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Methode Compose Editor", style = MaterialTheme.typography.headlineSmall)
                Text("One shared editing scenario for Android, iOS, Desktop and Web/Wasm")

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = ::openDocument) { Text("Open") }
                    OutlinedButton(onClick = { editor.toggleMark(Bold); status = "Toggled bold" }) { Text("Bold") }
                    OutlinedButton(onClick = { editor.toggleMark(Italic); status = "Toggled italic" }) { Text("Italic") }
                    OutlinedButton(onClick = { editor.undo(); status = "Undo" }) { Text("Undo") }
                    OutlinedButton(onClick = { editor.redo(); status = "Redo" }) { Text("Redo") }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { createList(false) }) { Text("Bullet list") }
                    OutlinedButton(onClick = { createList(true) }) { Text("Ordered list") }
                    OutlinedButton(onClick = ::changeListStyle) { Text("Change list") }
                    OutlinedButton(onClick = ::selectAllText) { Text("Select blocks") }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = ::copy) { Text("Copy") }
                    OutlinedButton(onClick = ::pasteAtEnd) { Text("Paste") }
                    OutlinedButton(onClick = {
                        output = CanonicalJsonFormat.encode(editor.document)
                        status = "Exported canonical JSON"
                    }) { Text("Export JSON") }
                    OutlinedButton(onClick = {
                        output = PlainTextFormat.encode(editor.document)
                        status = "Exported plain text"
                    }) { Text("Export text") }
                }
                Text(status, color = MaterialTheme.colorScheme.primary)
                HorizontalDivider()
                MethodeEditor(
                    state = editor,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp),
                )
                output?.let { exported ->
                    Text(
                        exported,
                        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(8.dp),
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

private fun sampleDocument(): RichTextDocument = RichTextDocument(
    id = DocumentId("stage-8-sample"),
    root = DocumentNode(
        listOf(
            HeadingNode(NodeId("intro"), 1, listOf(TextNode("Methode Editor sample"))),
            ParagraphNode(NodeId("intro-body"), listOf(TextNode("Open, edit, select, format and export this document."))),
            ParagraphNode(NodeId("body-a"), listOf(TextNode("First block for the list scenario."))),
            ParagraphNode(NodeId("body-b"), listOf(TextNode("Second block for the list scenario."))),
            ParagraphNode(NodeId("tail"), listOf(TextNode("Try CJK 日本語, emoji 👋 and autocorrection here."))),
        ),
    ),
)

private data class TextHost(val id: NodeId, val text: String)

private class SampleClipboardAdapter(
    private val onWrite: (MethodeEditorClipboardContent) -> Unit,
) : MethodeEditorClipboardAdapter {
    private var value: MethodeEditorClipboardContent? = null

    override fun write(content: MethodeEditorClipboardContent) {
        value = content
        onWrite(content)
    }

    override fun read(): MethodeEditorClipboardContent? = value

    fun clear() {
        value = null
    }
}

private fun initialSelection(document: RichTextDocument): EditorSelection {
    val host = textHosts(document).first()
    val position = TextPosition(host.id, 0)
    return EditorSelection.Text(position, position)
}

private fun textHosts(document: RichTextDocument): List<TextHost> = buildList {
    fun visit(node: RichTextNode) {
        when (node) {
            is ParagraphNode -> add(TextHost(node.id, node.content.filterIsInstance<TextNode>().joinToString("") { it.text }))
            is HeadingNode -> add(TextHost(node.id, node.content.filterIsInstance<TextNode>().joinToString("") { it.text }))
            is BulletListNode -> node.items.forEach(::visit)
            is OrderedListNode -> node.items.forEach(::visit)
            is ListItemNode -> node.content.forEach(::visit)
            is DocumentNode -> node.content.forEach(::visit)
            else -> Unit
        }
    }
    visit(document.root)
}
