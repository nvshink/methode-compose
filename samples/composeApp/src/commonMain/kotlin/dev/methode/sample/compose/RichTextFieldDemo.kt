@file:OptIn(dev.methode.editor.compose.ExperimentalMethodeRichTextApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dev.methode.sample.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.methode.editor.compose.*
import dev.methode.editor.core.*

internal fun richTextSampleContent(): List<RichTextNode> = listOf(
    TextNode("A real Compose chip: "),
    ChipNode(NodeId("rich-person"), "Mila", mapOf("user" to "42"), chipType = TypeId("sample:person")),
    TextNode(" wraps with this text. Try typing Chinese or emoji next to it.\n"),
    TextNode("Bold text", listOf(Bold)), TextNode(" and "), TextNode("italic text", listOf(Italic)),
    TextNode(".\nRTL: שלום עולם.\nNewlines remain in the same stream."),
)

@Composable
internal fun RichTextFieldDemo(state: MethodeRichTextFieldState, modifier: Modifier = Modifier) {
    var singleLine by remember { mutableStateOf(false) }
    val clipboard = rememberMethodeClipboardAdapter()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Experimental inline editing", style = MaterialTheme.typography.titleLarge)
        Text("Chips reserve 96 × 30 sp in the text layout. Click either half, select across a chip, or delete it and undo.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { state.undo() }, enabled = state.canUndo) { Text("Undo") }
            TextButton(onClick = { state.redo() }, enabled = state.canRedo) { Text("Redo") }
            TextButton(onClick = { state.toggleMark(Bold) }) { Text("Bold") }
            TextButton(onClick = { state.toggleMark(Italic) }) { Text("Italic") }
            TextButton(onClick = { state.insertChip(ChipDefinition(type = TypeId("sample:person"), id = "mila", label = "Mila", payload = mapOf("user" to "42"))) }) { Text("Insert chip") }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { state.setSelection(TextRange(0, state.content.sumOf { if (it is TextNode) it.text.length else 1 })) }) { Text("Select all") }
            TextButton(onClick = { state.copySelection()?.let { clipboard?.write(it) } }, enabled = clipboard != null) { Text("Copy") }
            TextButton(onClick = { clipboard?.read()?.let(state::paste) }, enabled = clipboard != null) { Text("Paste") }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = singleLine, onCheckedChange = { singleLine = it })
                Text("Single line")
            }
        }
        MethodeRichTextField(
            state, Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp)).padding(12.dp),
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            minLines = 3, maxLines = 8, singleLine = singleLine,
            placeholder = { Text("Type text or insert a chip") },
            inlineContent = richTextInlineContent {
                chip(MethodeInlineElementSize(96.sp, 30.sp), chipType = TypeId("sample:person")) { chip, context ->
                    Row(Modifier.fillMaxSize().background(
                        if (context.selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                        RoundedCornerShape(15.dp),
                    ).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(chip.label, maxLines = 1)
                    }
                }
            },
        )
        Text("Selection: ${state.selection.start} → ${state.selection.end}", style = MaterialTheme.typography.labelMedium)
        Text("Device IME, touch selection handles and screen-reader validation remain pending.", style = MaterialTheme.typography.bodySmall)
    }
}
