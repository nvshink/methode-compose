@file:OptIn(ExperimentalWasmJsInterop::class)

package dev.methode.editor.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import kotlin.js.JsAny
import androidx.compose.ui.Modifier

@Composable
internal actual fun rememberBasicClipboardAdapter(): MethodeEditorClipboardAdapter? = null

internal actual fun Modifier.basicClipboardMenu(state: SingleHostTextFieldState): Modifier = this

private fun installBasicClipboard(
    onCopy: ((String, String) -> Unit) -> Boolean,
    onCut: () -> Unit,
    onPaste: (String, String?, String?) -> Unit,
): JsAny = js("""{
    const copy = e => {
        if (!e.clipboardData) return;
        try { if (onCopy((type, value) => e.clipboardData.setData(type, value))) { e.preventDefault(); e.stopImmediatePropagation(); } } catch (_) {}
    };
    const cut = e => {
        e.preventDefault(); e.stopImmediatePropagation();
        if (!e.clipboardData) return;
        try { if (onCopy((type, value) => e.clipboardData.setData(type, value))) onCut(); } catch (_) {}
    };
    const paste = e => {
        if (!e.clipboardData) return;
        const plain = e.clipboardData.getData('text/plain');
        const json = e.clipboardData.getData('application/x-methode+json') || null;
        const html = e.clipboardData.getData('text/html') || null;
        if (plain || json || html) { e.preventDefault(); e.stopImmediatePropagation(); onPaste(plain, json, html); }
    };
    document.addEventListener('copy', copy, true);
    document.addEventListener('cut', cut, true);
    document.addEventListener('paste', paste, true);
    return { copy, cut, paste };
}""")

private fun removeBasicClipboard(handlers: JsAny): Unit = js("""{
    document.removeEventListener('copy', handlers.copy, true);
    document.removeEventListener('cut', handlers.cut, true);
    document.removeEventListener('paste', handlers.paste, true);
}""")

@Composable
internal actual fun BasicClipboardEvents(state: SingleHostTextFieldState, focused: Boolean) {
    DisposableEffect(state, focused) {
        val handlers = if (focused) installBasicClipboard(
            onCopy = { setData ->
                val content = state.copySelection()
                if (content == null) false else {
                    content.clipboardRepresentations().forEach { (type, value) -> setData(type, value) }
                    true
                }
            },
            onCut = { state.deleteClipboardSelection() },
            onPaste = { text, json, html -> state.paste(MethodeEditorClipboardContent(json, text, html = html)) },
        ) else null
        onDispose { if (handlers != null) removeBasicClipboard(handlers) }
    }
}
