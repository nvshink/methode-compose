package dev.methode.sample.compose

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import dev.methode.editor.compose.MethodeEditorClipboardContent

private class AndroidSampleSystemClipboard(private val context: Context) : SampleSystemClipboard {
    private val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

    override fun writeText(text: String) {
        clipboard.setPrimaryClip(ClipData.newPlainText("Methode Editor", text))
    }

    override fun readText(): String? = clipboard.primaryClip
        ?.takeIf { it.itemCount > 0 }
        ?.getItemAt(0)
        ?.coerceToText(context)
        ?.toString()
}

internal actual fun writeSampleAsyncClipboard(content: MethodeEditorClipboardContent, complete: (Boolean) -> Unit) = complete(false)
internal actual fun readSampleAsyncClipboard(complete: (MethodeEditorClipboardContent?) -> Unit) = complete(null)

@Composable
internal actual fun rememberSampleSystemClipboard(): SampleSystemClipboard {
    val context = LocalContext.current
    return androidx.compose.runtime.remember(context) { AndroidSampleSystemClipboard(context) }
}
