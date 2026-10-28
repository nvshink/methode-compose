package dev.methode.editor.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.text.contextmenu.builder.item
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuKeys
import androidx.compose.foundation.text.contextmenu.modifier.appendTextContextMenuComponents
import androidx.compose.foundation.text.contextmenu.modifier.filterTextContextMenuComponents
import androidx.compose.ui.Modifier
import dev.methode.editor.core.EditorSelection

@Composable
internal actual fun rememberBasicClipboardAdapter(): MethodeEditorClipboardAdapter? {
    val view = LocalView.current
    return remember(view) {
        object : MethodeEditorClipboardAdapter {
            override fun write(content: MethodeEditorClipboardContent) = writeAndroidClipboard(view, content.clipboardRepresentations())
            override fun read(): MethodeEditorClipboardContent? = readAndroidClipboardContent(view)
        }
    }
}

@Composable
internal actual fun BasicClipboardEvents(state: SingleHostTextFieldState, focused: Boolean) = Unit

@OptIn(ExperimentalFoundationApi::class)
internal actual fun Modifier.basicClipboardMenu(state: SingleHostTextFieldState): Modifier =
    filterTextContextMenuComponents { it.key != TextContextMenuKeys.CopyKey && it.key != TextContextMenuKeys.CutKey && it.key != TextContextMenuKeys.PasteKey }
        .appendTextContextMenuComponents {
            val selected = (state.selection as? EditorSelection.Text)?.let { it.anchor != it.head } == true
            if (selected) item("methode-copy", "Copy") { state.performClipboardAction(NativeDocumentInputAction.Copy); close() }
            if (selected && state.editable) item("methode-cut", "Cut") { state.performClipboardAction(NativeDocumentInputAction.Cut); close() }
            if (state.editable) item("methode-paste", "Paste") { state.performClipboardAction(NativeDocumentInputAction.Paste); close() }
        }
