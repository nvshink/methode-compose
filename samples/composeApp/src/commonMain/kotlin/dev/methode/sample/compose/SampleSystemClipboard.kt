package dev.methode.sample.compose

import androidx.compose.runtime.Composable
import dev.methode.editor.compose.MethodeEditorClipboardContent

internal interface SampleSystemClipboard {
    fun writeText(text: String)
    fun readText(): String?
}

@Composable
internal expect fun rememberSampleSystemClipboard(): SampleSystemClipboard

internal expect fun writeSampleAsyncClipboard(content: MethodeEditorClipboardContent, complete: (Boolean) -> Unit)
internal expect fun readSampleAsyncClipboard(complete: (MethodeEditorClipboardContent?) -> Unit)
