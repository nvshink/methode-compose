package dev.methode.editor.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import platform.UIKit.UIPasteboard
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.text.contextmenu.builder.item
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuKeys
import androidx.compose.foundation.text.contextmenu.modifier.appendTextContextMenuComponents
import androidx.compose.foundation.text.contextmenu.modifier.filterTextContextMenuComponents
import androidx.compose.ui.Modifier
import dev.methode.editor.core.EditorSelection

@Composable
internal actual fun rememberBasicClipboardAdapter(): MethodeEditorClipboardAdapter? = remember {
    object : MethodeEditorClipboardAdapter {
        override fun write(content: MethodeEditorClipboardContent) {
            val item = mutableMapOf<Any?, Any>("public.utf8-plain-text" to content.plainText)
            content.internalJson?.let { item["application/x-methode+json"] = it }
            content.html?.let { item["public.html"] = it }
            UIPasteboard.generalPasteboard.items = listOf(item)
        }
        override fun read(): MethodeEditorClipboardContent? {
            val pasteboard = UIPasteboard.generalPasteboard
            val plain = pasteboard.string
            val json = pasteboard.valueForPasteboardType("application/x-methode+json") as? String
            val html = pasteboard.valueForPasteboardType("public.html") as? String
            if (plain == null && json == null && html == null) return null
            return MethodeEditorClipboardContent(json, plain.orEmpty(), html = html)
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
