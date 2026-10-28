package dev.methode.sample.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import dev.methode.editor.compose.MethodeEditorClipboardContent

private class DesktopSampleSystemClipboard : SampleSystemClipboard {
    private val clipboard get() = Toolkit.getDefaultToolkit().systemClipboard

    override fun writeText(text: String) {
        clipboard.setContents(StringSelection(text), null)
    }

    override fun readText(): String? = runCatching {
        clipboard.getData(DataFlavor.stringFlavor) as? String
    }.getOrNull()
}

@Composable
internal actual fun rememberSampleSystemClipboard(): SampleSystemClipboard =
    remember { DesktopSampleSystemClipboard() }

internal actual fun writeSampleAsyncClipboard(content: MethodeEditorClipboardContent, complete: (Boolean) -> Unit) = complete(false)
internal actual fun readSampleAsyncClipboard(complete: (MethodeEditorClipboardContent?) -> Unit) = complete(null)
