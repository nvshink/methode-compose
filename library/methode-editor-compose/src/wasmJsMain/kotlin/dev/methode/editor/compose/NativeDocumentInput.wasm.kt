@file:OptIn(ExperimentalWasmJsInterop::class)

package dev.methode.editor.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.ImeAction
import kotlin.js.JsAny

private fun createTextarea(
    onInput: () -> Unit,
    onSelection: () -> Unit,
    onKey: (String, Int, Int, Int, Boolean, Boolean, Boolean, Boolean) -> Boolean,
    onBeforeInput: (String, Boolean) -> Boolean,
    onClipboardWrite: (Boolean, (String, String) -> Unit) -> Boolean,
    onClipboardCutCommitted: () -> Unit,
    onClipboardRead: (String, String?, String?) -> Unit,
    onFocus: (Boolean) -> Unit,
): JsAny = js("""{
    const el = document.createElement('textarea');
    el.setAttribute('role', 'textbox');
    el.setAttribute('aria-label', 'Document editor');
    el.setAttribute('aria-multiline', 'true');
    el.style.cssText = 'position:fixed;left:0;top:0;width:1px;height:1px;opacity:0;pointer-events:none;z-index:1';
    const publishSelection = () => {
        if (!el.__suppressSelectionUntilSync) onSelection();
    };
    el.addEventListener('select', publishSelection);
    el.addEventListener('keyup', publishSelection);
    el.addEventListener('compositionstart', () => { el.__composing = true; el.__compositionBase = el.value; });
    el.addEventListener('compositionend', () => { el.__composing = false; el.__compositionStart = -1; el.__compositionEnd = -1; onInput(); });
    el.addEventListener('keydown', e => {
        if (e.isComposing) return;
        const wasSuppressed = el.__suppressSelectionUntilSync;
        el.__suppressSelectionUntilSync = true;
        const handled = onKey(e.key, el.selectionStart, el.selectionEnd, el.value.length, e.ctrlKey, e.metaKey, e.shiftKey, e.altKey);
        if (handled) {
            e.preventDefault();
            if (el.__suppressSelectionUntilSync && el.__selectionSuppressTimer == null) el.__selectionSuppressTimer = setTimeout(() => {
                el.__suppressSelectionUntilSync = false;
                el.__selectionSuppressTimer = null;
            }, 500);
        }
        else el.__suppressSelectionUntilSync = wasSuppressed;
    });
    el.addEventListener('beforeinput', e => {
        const wasSuppressed = el.__suppressSelectionUntilSync;
        el.__suppressSelectionUntilSync = true;
        const handled = onBeforeInput(e.inputType, e.isComposing);
        if (handled) {
            e.preventDefault();
            if (el.__suppressSelectionUntilSync && el.__selectionSuppressTimer == null) el.__selectionSuppressTimer = setTimeout(() => {
                el.__suppressSelectionUntilSync = false;
                el.__selectionSuppressTimer = null;
            }, 500);
        }
        else el.__suppressSelectionUntilSync = wasSuppressed;
    });
    el.addEventListener('copy', e => {
        if (onClipboardWrite(false, (mime, value) => e.clipboardData.setData(mime, value))) e.preventDefault();
    });
    el.addEventListener('cut', e => {
        // Never let the hidden textarea perform a native cut on failure.
        e.preventDefault();
        if (!e.clipboardData) return;
        try {
            if (onClipboardWrite(true, (mime, value) => e.clipboardData.setData(mime, value))) {
                onClipboardCutCommitted();
            }
        } catch (_) { /* keep the document unchanged */ }
    });
    el.addEventListener('paste', e => {
        const internalJson = e.clipboardData.getData('application/x-methode+json') || null;
        const plainText = e.clipboardData.getData('text/plain');
        const html = e.clipboardData.getData('text/html') || null;
        onClipboardRead(plainText, internalJson, html);
        e.preventDefault();
    });
    el.addEventListener('input', () => {
        if (!el.__composing) return;
        const before = el.__compositionBase || '';
        let prefix = 0;
        while (prefix < before.length && prefix < el.value.length && before[prefix] === el.value[prefix]) prefix++;
        let oldEnd = before.length, newEnd = el.value.length;
        while (oldEnd > prefix && newEnd > prefix && before[oldEnd - 1] === el.value[newEnd - 1]) { oldEnd--; newEnd--; }
        el.__compositionStart = prefix;
        el.__compositionEnd = newEnd;
    });
    el.addEventListener('input', onInput);
    el.addEventListener('focus', () => onFocus(true));
    el.addEventListener('blur', () => onFocus(false));
    document.body.appendChild(el);
    return el;
}""")

private fun removeTextarea(el: JsAny): Unit = js("{ if (el.__selectionSuppressTimer != null) clearTimeout(el.__selectionSuppressTimer); el.__selectionSuppressTimer = null; el.remove(); }")
private fun configureTextarea(el: JsAny, mode: String, action: String, capitalization: String, autoCorrect: Boolean, multiline: Boolean): Unit = js("{ el.inputMode = mode; el.enterKeyHint = action; el.autocapitalize = capitalization; el.spellcheck = autoCorrect; el.setAttribute('autocorrect', autoCorrect ? 'on' : 'off'); el.setAttribute('aria-multiline', String(multiline)); }")
private fun textareaValue(el: JsAny): String = js("el.value")
private fun textareaStart(el: JsAny): Int = js("el.selectionStart")
private fun textareaEnd(el: JsAny): Int = js("el.selectionEnd")
private fun textareaSelectionAnchor(el: JsAny): Int = js("el.selectionDirection === 'backward' ? el.selectionEnd : el.selectionStart")
private fun textareaSelectionHead(el: JsAny): Int = js("el.selectionDirection === 'backward' ? el.selectionStart : el.selectionEnd")
private fun textareaComposing(el: JsAny): Boolean = js("el.__composing === true")
private fun textareaCompositionStart(el: JsAny): Int = js("el.__compositionStart ?? -1")
private fun textareaCompositionEnd(el: JsAny): Int = js("el.__compositionEnd ?? -1")
private fun cancelTextareaComposition(el: JsAny): Unit = js("{ el.__composing = false; el.__compositionStart = -1; el.__compositionEnd = -1; el.__compositionBase = null; }")
private fun copyTextarea(el: JsAny, cut: Boolean): Unit = js("{ el.focus({preventScroll:true}); document.execCommand(cut ? 'cut' : 'copy'); }")
private fun readMenuClipboard(onRead: (String, String?, String?) -> Unit, onFailure: () -> Unit): Unit = js("""{
    navigator.clipboard.read().then(async items => {
        let text = '', json = null, html = null;
        for (const item of items) {
            if (item.types.includes('text/plain')) text = await (await item.getType('text/plain')).text();
            if (item.types.includes('text/html')) html = await (await item.getType('text/html')).text();
            const internalType = ['web application/x-methode+json', 'application/x-methode+json']
                .find(type => item.types.includes(type));
            if (internalType) json = await (await item.getType(internalType)).text();
        }
        onRead(text, json, html);
    }).catch(() => onFailure());
}""")
private fun synchronizeTextarea(el: JsAny, value: String, start: Int, end: Int, focused: Boolean, left: Float, top: Float): Unit = js("""{
    if (!el.__composing && el.value !== value) el.value = value;
    const lo = Math.min(start, end), hi = Math.max(start, end);
    const direction = start > end ? 'backward' : 'forward';
    if (!el.__composing && (el.selectionStart !== lo || el.selectionEnd !== hi || el.selectionDirection !== direction)) el.setSelectionRange(lo, hi, direction);
    if (el.__selectionSuppressTimer !== null && el.__selectionSuppressTimer !== undefined) {
        clearTimeout(el.__selectionSuppressTimer);
        el.__selectionSuppressTimer = null;
    }
    el.__suppressSelectionUntilSync = false;
    el.style.left = left + 'px';
    el.style.top = top + 'px';
    if (focused && document.activeElement !== el) el.focus({preventScroll:true});
    if (!focused && document.activeElement === el) el.blur();
}""")

private class DocumentDomInput {
    var bridge: NativeDocumentInputState? = null
    private var synchronizing = false
    private var synchronizedActiveBlockId: String? = null
    val element: JsAny

    init { element = createTextarea(
        onInput = {
            val current = bridge
            if (!synchronizing && current != null && current.activeBlockId?.value == synchronizedActiveBlockId) {
                current.onTextChange(
                    textareaValue(element),
                    TextRange(textareaSelectionAnchor(element), textareaSelectionHead(element)),
                    if (textareaComposing(element) && textareaCompositionStart(element) >= 0) {
                        TextRange(textareaCompositionStart(element), textareaCompositionEnd(element))
                    } else null,
                )
            }
        },
        onSelection = {
            val current = bridge
            if (!synchronizing && current != null && current.activeBlockId?.value == synchronizedActiveBlockId) {
                current.onSelectionChange(TextRange(textareaSelectionAnchor(element), textareaSelectionHead(element)))
            }
        },
        onKey = { key, start, end, length, ctrl, meta, shift, alt ->
            if ((ctrl || meta) && bridge?.onShortcut?.invoke(key.lowercase()) == true) return@createTextarea true
            if (key == "ContextMenu" || key == "F10" && shift) {
                bridge?.commands?.showContextMenu?.invoke()
                return@createTextarea true
            }
            val shortcut = if (ctrl || meta) when (key.lowercase()) {
                "a" -> NativeDocumentInputAction.SelectAll
                "z" -> if (shift) NativeDocumentInputAction.Redo else NativeDocumentInputAction.Undo
                "y" -> NativeDocumentInputAction.Redo
                else -> null
            } else null
            if (shortcut != null) {
                bridge?.onAction(shortcut)
                return@createTextarea true
            }
            val mapped = when {
                key == "Enter" -> NativeDocumentInputKey.Enter
                key == "Tab" -> NativeDocumentInputKey.Tab
                key == "Backspace" && start == 0 && end == 0 -> NativeDocumentInputKey.Backspace
                key == "Delete" && start == length && end == length -> NativeDocumentInputKey.Delete
                key == "Backspace" && bridge?.documentSelection == true -> NativeDocumentInputKey.Backspace
                key == "Delete" && bridge?.documentSelection == true -> NativeDocumentInputKey.Delete
                key == "ArrowLeft" && (shift || bridge?.documentSelection == true || start == 0 && end == 0) -> NativeDocumentInputKey.ArrowLeft
                key == "ArrowRight" && (shift || bridge?.documentSelection == true || start == length && end == length) -> NativeDocumentInputKey.ArrowRight
                key == "ArrowUp" -> NativeDocumentInputKey.ArrowUp
                key == "ArrowDown" -> NativeDocumentInputKey.ArrowDown
                else -> null
            }
            if (mapped != null) bridge?.onKey(mapped, NativeDocumentInputModifiers(ctrl, meta, shift, alt))
            mapped != null
        },
        onBeforeInput = { inputType, isComposing ->
            if (isComposing) false else when (inputType) {
                "historyUndo" -> { bridge?.onAction(NativeDocumentInputAction.Undo); true }
                "historyRedo" -> { bridge?.onAction(NativeDocumentInputAction.Redo); true }
                "insertParagraph", "insertLineBreak" -> { bridge?.onKey(NativeDocumentInputKey.Enter, NativeDocumentInputModifiers()); true }
                "deleteContentBackward" -> if (bridge?.documentSelection == true || textareaStart(element) == 0 && textareaEnd(element) == 0) {
                    bridge?.onKey(NativeDocumentInputKey.Backspace, NativeDocumentInputModifiers()); true
                } else false
                "deleteContentForward" -> if (bridge?.documentSelection == true || textareaStart(element) == textareaValue(element).length && textareaEnd(element) == textareaValue(element).length) {
                    bridge?.onKey(NativeDocumentInputKey.Delete, NativeDocumentInputModifiers()); true
                } else false
                else -> false
            }
        },
        onClipboardWrite = { cut, setData -> bridge?.onClipboardWrite(cut, setData) ?: false },
        onClipboardCutCommitted = { bridge?.onClipboardCutCommitted() },
        onClipboardRead = { plainText, internalJson, html -> bridge?.onClipboardRead(plainText, internalJson, html) },
        onFocus = { bridge?.onFocusChange(it) },
    ) }

    fun synchronize(state: NativeDocumentInputState) {
        bridge = state
        state.imeOptions?.let { options ->
            configureTextarea(element, when (options.keyboardType) {
                KeyboardType.Number, KeyboardType.NumberPassword -> "numeric"
                KeyboardType.Decimal -> "decimal"
                KeyboardType.Phone -> "tel"
                KeyboardType.Email -> "email"
                KeyboardType.Uri -> "url"
                else -> "text"
            }, when (options.imeAction) {
                ImeAction.Done -> "done"
                ImeAction.Go -> "go"
                ImeAction.Next -> "next"
                ImeAction.Previous -> "previous"
                ImeAction.Search -> "search"
                ImeAction.Send -> "send"
                else -> "enter"
            }, when (options.capitalization) {
                KeyboardCapitalization.Characters -> "characters"
                KeyboardCapitalization.Words -> "words"
                KeyboardCapitalization.Sentences -> "sentences"
                else -> "off"
            }, options.autoCorrect, !options.singleLine)
        }
        state.commands.performAction = { action ->
            when (action) {
                NativeDocumentInputAction.Copy -> copyTextarea(element, false)
                NativeDocumentInputAction.Cut -> copyTextarea(element, true)
                NativeDocumentInputAction.Paste -> readMenuClipboard(
                    { text, json, html -> bridge?.onClipboardRead(text, json, html) },
                    { bridge?.onAction(action) })
                else -> bridge?.onAction(action)
            }
        }
        if (textareaComposing(element) && state.composition == null) cancelTextareaComposition(element)
        synchronizing = true
        try {
            synchronizeTextarea(
                element,
                state.text,
                state.selection.start.coerceIn(0, state.text.length),
                state.selection.end.coerceIn(0, state.text.length),
                state.focused,
                state.caretRectInWindow?.left ?: 0f,
                state.caretRectInWindow?.top ?: 0f,
            )
        } finally {
            synchronizing = false
        }
        synchronizedActiveBlockId = state.activeBlockId?.value
    }

    fun dispose() { bridge?.commands?.performAction = {}; bridge = null; removeTextarea(element) }
}

@Composable
internal actual fun NativeDocumentInputBridge(state: NativeDocumentInputState, modifier: Modifier) {
    val input = remember { DocumentDomInput() }
    DisposableEffect(input) { onDispose { input.dispose() } }
    SideEffect { input.synchronize(state) }
}
