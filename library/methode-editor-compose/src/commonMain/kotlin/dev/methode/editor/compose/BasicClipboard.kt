package dev.methode.editor.compose

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
internal expect fun rememberBasicClipboardAdapter(): MethodeEditorClipboardAdapter?

/** System clipboard adapter for synchronous host actions, or null where unavailable. */
@Composable
public fun rememberMethodeClipboardAdapter(): MethodeEditorClipboardAdapter? = rememberBasicClipboardAdapter()

@Composable
internal expect fun BasicClipboardEvents(state: SingleHostTextFieldState, focused: Boolean)

internal expect fun Modifier.basicClipboardMenu(state: SingleHostTextFieldState): Modifier

internal fun MethodeEditorClipboardContent.clipboardRepresentations(): Map<String, String> = buildMap {
    put("text/plain", plainText)
    internalJson?.let { put("application/x-methode+json", it) }
    html?.let { put("text/html", it) }
}
