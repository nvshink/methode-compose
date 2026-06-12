package dev.methode.sample.android.feature.markdown

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.methode.document.compose.DocumentTextField
import dev.methode.document.core.DocumentEditorMode
import dev.methode.document.core.DocumentEditorState
import dev.methode.document.core.DocumentId
import dev.methode.document.core.EditorDocument
import dev.methode.document.core.FieldKey
import dev.methode.document.core.RichTextDocument
import dev.methode.document.core.RichTextField
import dev.methode.document.markdown.MarkdownDocumentAdapter

private val MarkdownBodyFieldKey = FieldKey("body")

@Composable
fun MarkdownFileEditorTab() {
    val initialMarkdown = remember {
        "# Markdown adapter\n\nThis tab keeps raw markdown as the source and converts it through MarkdownDocumentAdapter.\n"
    }
    var markdownSource by remember { mutableStateOf(initialMarkdown) }
    var editorState by remember {
        mutableStateOf(DocumentEditorState.fromDocument(MarkdownDocumentAdapter.fromMarkdown(initialMarkdown)))
    }
    var status by remember {
        mutableStateOf("Raw source owns the tab. The adapter materializes the canonical RichTextDocument for the editor.")
    }
    var diagnostics by remember { mutableStateOf<List<String>>(emptyList()) }

    fun syncFromRaw(nextSource: String) {
        val decoded = MarkdownDocumentAdapter.decode(
            source = nextSource,
            previousDocument = editorState.document.asMarkdownEditorDocument(),
        )
        val document = requireNotNull(decoded.document?.markdownBody())
        markdownSource = nextSource
        editorState = DocumentEditorState.fromDocument(document)
        diagnostics = decoded.diagnostics.map { "${it.severity}: ${it.message}" }
        status = "Decoded markdown into the canonical document with status ${decoded.status}."
    }

    fun syncFromStructured(nextState: DocumentEditorState) {
        editorState = nextState
        markdownSource = MarkdownDocumentAdapter.toMarkdown(nextState.document)
        diagnostics = emptyList()
        status = "Structured edits were materialized back into markdown through MarkdownDocumentAdapter."
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Markdown Adapter", style = MaterialTheme.typography.headlineSmall)
        Text(
            "The markdown sample owns a raw String, while the visual editor receives a canonical RichTextDocument decoded by MarkdownDocumentAdapter. Saving is the reverse adapter step.",
            style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedTextField(
            value = markdownSource,
            onValueChange = ::syncFromRaw,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            label = { Text("Raw markdown source") },
            minLines = 8,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = {
                    markdownSource = MarkdownDocumentAdapter.toMarkdown(editorState.document)
                    status = "Normalized the raw source using the markdown adapter materializer."
                },
            ) {
                Text("Normalize")
            }
            Button(
                onClick = {
                    syncFromRaw(initialMarkdown)
                    status = "Reset the sample and decoded it again through the markdown adapter."
                },
            ) {
                Text("Reset")
            }
        }
        Text(status, style = MaterialTheme.typography.bodySmall)
        Text(
            if (diagnostics.isEmpty()) "Diagnostics: none"
            else "Diagnostics: ${diagnostics.joinToString()}",
            style = MaterialTheme.typography.bodySmall,
        )
        HorizontalDivider()
        Text("Canonical document editor", style = MaterialTheme.typography.titleMedium)
        DocumentTextField(
            state = editorState,
            mode = DocumentEditorMode.Raw,
            modifier = Modifier.fillMaxWidth(),
            onStateChange = ::syncFromStructured,
        )
    }
}

private fun RichTextDocument.asMarkdownEditorDocument(): EditorDocument =
    EditorDocument(
        id = DocumentId("${id.value}:editor"),
        schemaId = MarkdownDocumentAdapter.SchemaId,
        schemaVersion = MarkdownDocumentAdapter.SchemaVersion,
        fields = mapOf(MarkdownBodyFieldKey to RichTextField(MarkdownBodyFieldKey, this)),
    )

private fun EditorDocument.markdownBody(): RichTextDocument? =
    (fields[MarkdownBodyFieldKey] as? RichTextField)?.document

