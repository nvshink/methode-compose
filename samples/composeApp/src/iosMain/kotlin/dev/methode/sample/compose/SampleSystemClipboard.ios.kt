package dev.methode.sample.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import platform.UIKit.UIPasteboard
import dev.methode.editor.compose.MethodeEditorClipboardContent

private class IosSampleSystemClipboard : SampleSystemClipboard {
    override fun writeText(text: String) {
        UIPasteboard.generalPasteboard.string = text
    }

    override fun readText(): String? = UIPasteboard.generalPasteboard.string
}

@Composable
internal actual fun rememberSampleSystemClipboard(): SampleSystemClipboard =
    remember { IosSampleSystemClipboard() }

internal actual fun writeSampleAsyncClipboard(content: MethodeEditorClipboardContent, complete: (Boolean) -> Unit) = complete(false)
internal actual fun readSampleAsyncClipboard(complete: (MethodeEditorClipboardContent?) -> Unit) = complete(null)
