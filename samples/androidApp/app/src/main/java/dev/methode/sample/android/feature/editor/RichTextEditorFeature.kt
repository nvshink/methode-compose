package dev.methode.sample.android.feature.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.methode.document.compose.MethodeEditor
import dev.methode.document.core.DocumentEditorState
import dev.methode.document.core.DocumentId
import dev.methode.document.core.FileBlockNode
import dev.methode.document.core.HeadingNode
import dev.methode.document.core.ImageBlockNode
import dev.methode.document.core.NodeId
import dev.methode.document.core.ParagraphNode
import dev.methode.document.core.QuoteBlockNode
import dev.methode.document.core.Revision
import dev.methode.document.core.RichTextDocument
import dev.methode.document.core.CodeBlockNode
import dev.methode.document.core.DividerBlockNode
import dev.methode.document.core.SaveResult
import dev.methode.document.core.textContent
import kotlinx.coroutines.delay

private const val DocumentKey = "sample-document"
private const val AutoSaveDelayMs = 300L

private enum class SaveStatus(val label: String) {
    Saved("Saved to database"),
    Saving("Saving..."),
    Dirty("Not saved"),
    Error("Save failed"),
}

@Composable
fun RichTextEditorTab() {
    val emptyPayload = remember { SampleRichTextJsonCodec.emptySerializedValue() }
    val roomAdapter = remember { RoomJsonStorageAdapter(missingValue = emptyPayload) }
    val initialState = remember {
        DocumentEditorState.fromDocument(
            RichTextDocument(
                id = DocumentId(DocumentKey),
                blocks = listOf(
                    HeadingNode(
                        id = NodeId("title"),
                        level = 1,
                        content = textContent(
                            "Unified Rich Text Editor",
                            NodeId("title:text"),
                        ),
                    ),
                    ParagraphNode(
                        id = NodeId("intro"),
                        content = textContent(
                            "This sample should feel like one continuous editor even though the document is still block-based under the hood.",
                            NodeId("intro:text"),
                        ),
                    ),
                    DividerBlockNode(id = NodeId("divider")),
                    QuoteBlockNode(
                        id = NodeId("quote"),
                        content = textContent(
                            "Backspace near divider should remove the divider block from the text flow.",
                            NodeId("quote:text"),
                        ),
                    ),
                    ImageBlockNode(
                        id = NodeId("image"),
                        source = "https://example.com/cover.png",
                        caption = "Image block inside the same text flow",
                    ),
                    FileBlockNode(
                        id = NodeId("file"),
                        source = "https://example.com/spec.pdf",
                        fileName = "spec.pdf",
                        caption = "File block stays in the text flow but edits metadata below",
                    ),
                    CodeBlockNode(
                        id = NodeId("code"),
                        language = "kotlin",
                        text = "println(\"Unified editor\")",
                    ),
                ),
            ),
        )
    }
    var state by remember { mutableStateOf(initialState) }
    var roomRevision by remember { mutableStateOf<Revision?>(null) }
    var lastSavedJson by rememberSaveable { mutableStateOf<String?>(null) }
    var saveStatus by rememberSaveable { mutableStateOf(SaveStatus.Saving) }
    var statusMessage by rememberSaveable { mutableStateOf("Loading document from database...") }

    LaunchedEffect(Unit) {
        val stored = roomAdapter.load(DocumentKey)
        roomRevision = stored.revision
        if (stored.metadata["exists"] == "true") {
            val loadedState = DocumentEditorState.fromDocument(SampleRichTextJsonCodec.deserialize(stored.value))
            state = loadedState
            lastSavedJson = SampleRichTextJsonCodec.serialize(loadedState.document)
            saveStatus = SaveStatus.Saved
            statusMessage = "Document loaded from database."
        } else {
            lastSavedJson = SampleRichTextJsonCodec.serialize(state.document)
            saveStatus = SaveStatus.Dirty
            statusMessage = "Database is empty. The editor will autosave changes."
        }
    }

    val currentJson = remember(state.document) { SampleRichTextJsonCodec.serialize(state.document) }

    LaunchedEffect(currentJson, lastSavedJson) {
        if (lastSavedJson == null || currentJson == lastSavedJson) return@LaunchedEffect
        saveStatus = SaveStatus.Dirty
        delay(AutoSaveDelayMs)
        if (currentJson != SampleRichTextJsonCodec.serialize(state.document)) return@LaunchedEffect
        saveStatus = SaveStatus.Saving
        when (val result = roomAdapter.save(DocumentKey, roomRevision, currentJson)) {
            is SaveResult.Saved -> {
                roomRevision = result.revision
                lastSavedJson = currentJson
                saveStatus = SaveStatus.Saved
                statusMessage = "Autosaved to database."
            }
            is SaveResult.Conflict -> {
                roomRevision = result.actualRevision
                saveStatus = SaveStatus.Error
                statusMessage = "Database revision conflict. Reload the sample tab."
            }
            is SaveResult.Failed -> {
                saveStatus = SaveStatus.Error
                statusMessage = result.message
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Custom Editor", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Paragraph marks: bold, italic, underline, strike, link, code, quote. Line types: paragraph, h1-h6, divider, code block, quote block, image, file.",
            style = MaterialTheme.typography.bodyMedium,
        )
        SaveStatusRow(
            saveStatus = saveStatus,
            revision = roomRevision?.value,
            statusMessage = statusMessage,
        )
        MethodeEditor(
            state = state,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            onStateChange = { nextState ->
                state = nextState
                if (lastSavedJson != null) {
                    saveStatus = SaveStatus.Dirty
                    statusMessage = "Unsaved changes."
                }
            },
        )
        Text("Serialized snapshot", style = MaterialTheme.typography.titleMedium)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 140.dp),
            tonalElevation = 1.dp,
        ) {
            Text(
                text = currentJson,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
            )
        }
    }
}

@Composable
private fun SaveStatusRow(
    saveStatus: SaveStatus,
    revision: String?,
    statusMessage: String,
) {
    androidx.compose.foundation.layout.Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(saveStatus.label, style = MaterialTheme.typography.titleSmall)
            Text(statusMessage, style = MaterialTheme.typography.bodySmall)
        }
        Text(
            text = "Revision: ${revision ?: "none"}",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
