@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package dev.methode.editor.compose

import android.text.Editable
import android.text.InputType
import android.text.Selection
import android.text.SpannableStringBuilder
import android.content.Context
import android.content.ClipData
import android.content.ClipDescription
import android.os.Build
import android.os.PersistableBundle
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedText
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyInputModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.platform.PlatformTextInputModifierNode
import androidx.compose.ui.platform.establishTextInputSession
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import dev.methode.editor.core.NodeId
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val MethodeClipboardMime = "application/x-methode+json"

internal fun writeAndroidClipboard(view: View, values: Map<String, String>) {
    val plainText = values["text/plain"] ?: return
    val mimeTypes = buildList {
        add(ClipDescription.MIMETYPE_TEXT_PLAIN)
        if ("text/html" in values) add(ClipDescription.MIMETYPE_TEXT_HTML)
        if (MethodeClipboardMime in values) add(MethodeClipboardMime)
    }.toTypedArray()
    val description = ClipDescription("Methode document", mimeTypes)
    val clip = ClipData(description, ClipData.Item(plainText, values["text/html"], null, null))
    values[MethodeClipboardMime]?.let { internalJson ->
        if (Build.VERSION.SDK_INT >= 24) {
            description.extras = PersistableBundle().apply { putString(MethodeClipboardMime, internalJson) }
        }
    }
    val clipboard = view.context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
        ?: error("Clipboard service unavailable")
    clipboard.setPrimaryClip(clip)
}

internal fun readAndroidClipboardContent(view: View): MethodeEditorClipboardContent? {
    val clipboard = view.context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager ?: return null
    if (!clipboard.hasPrimaryClip()) return null
    val clip = clipboard.primaryClip ?: return null
    val description = clip.description
    val item = clip.getItemAt(0)
    val hasPlainText = description.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) ||
        description.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML)
    val internalJson = if (description.hasMimeType(MethodeClipboardMime) && Build.VERSION.SDK_INT >= 24) {
        description.extras?.getString(MethodeClipboardMime)
    } else null
    if (!hasPlainText && internalJson == null) return null
    val plainText = if (hasPlainText) item.coerceToText(view.context)?.toString().orEmpty() else ""
    return MethodeEditorClipboardContent(internalJson = internalJson, plainText = plainText, html = item.htmlText)
}

private fun readAndroidClipboard(view: View, current: NativeDocumentInputState): Boolean {
    val content = readAndroidClipboardContent(view) ?: return false
    current.onClipboardRead(content.plainText, content.internalJson, content.html)
    return true
}

private class DocumentInputConnection(private val view: View, private val current: () -> NativeDocumentInputState) : BaseInputConnection(view, true) {
    private val buffer = SpannableStringBuilder()
    private var synchronizing = false
    private var lastPublished: Triple<String, TextRange, TextRange?>? = null
    private var composing = false
    private var activeBlockId: NodeId? = null
    private var batchEditDepth = 0
    private var pendingBatchChange = false
    private var monitoredExtractedTextToken: Int? = null
    private var lastExtractedSnapshot: Triple<String, Int, Int>? = null

    private fun compositionRange(): TextRange? {
        val start = android.view.inputmethod.BaseInputConnection.getComposingSpanStart(buffer)
        val end = android.view.inputmethod.BaseInputConnection.getComposingSpanEnd(buffer)
        return if (start >= 0 && end >= start) TextRange(start, end) else null
    }

    override fun getEditable(): Editable = buffer

    fun synchronize(state: NativeDocumentInputState) {
        if (composing && activeBlockId == state.activeBlockId && state.composition != null) return
        if (composing || activeBlockId != state.activeBlockId) {
            BaseInputConnection.removeComposingSpans(buffer)
        }
        activeBlockId = state.activeBlockId
        composing = false
        synchronizing = true
        try {
            if (buffer.toString() != state.text) buffer.replace(0, buffer.length, state.text)
            val start = state.selection.start.coerceIn(0, buffer.length)
            val end = state.selection.end.coerceIn(0, buffer.length)
            if (Selection.getSelectionStart(buffer) != start || Selection.getSelectionEnd(buffer) != end) {
                Selection.setSelection(buffer, start, end)
            }
        } finally {
            synchronizing = false
        }
        updateImeSelection()
        updateMonitoredExtractedText()
    }

    private fun publish(composition: TextRange?) {
        if (synchronizing) return
        if (batchEditDepth > 0) {
            pendingBatchChange = true
            return
        }
        publishNow(composition)
    }

    private fun publishNow(composition: TextRange?) {
        val start = Selection.getSelectionStart(buffer).coerceAtLeast(0)
        val end = Selection.getSelectionEnd(buffer).coerceAtLeast(0)
        val value = Triple(buffer.toString(), TextRange(start, end), composition)
        if (value == lastPublished) {
            updateImeSelection()
            updateMonitoredExtractedText()
            return
        }
        lastPublished = value
        current().onTextChange(value.first, value.second, value.third)
        updateImeSelection()
        updateMonitoredExtractedText()
    }

    private fun updateImeSelection() {
        val selectionStart = Selection.getSelectionStart(buffer).coerceIn(0, buffer.length)
        val selectionEnd = Selection.getSelectionEnd(buffer).coerceIn(0, buffer.length)
        val composingStart = BaseInputConnection.getComposingSpanStart(buffer)
        val composingEnd = BaseInputConnection.getComposingSpanEnd(buffer)
        (view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)
            ?.updateSelection(view, selectionStart, selectionEnd, composingStart, composingEnd)
    }

    override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
        beginBatchEdit()
        return try {
            super.commitText(text, newCursorPosition).also { composing = false; publish(null) }
        } finally {
            endBatchEdit()
        }
    }

    override fun setComposingRegion(start: Int, end: Int): Boolean {
        beginBatchEdit()
        return try {
            super.setComposingRegion(start, end).also { composing = it; publish(compositionRange()) }
        } finally {
            endBatchEdit()
        }
    }

    override fun setComposingText(text: CharSequence?, newCursorPosition: Int): Boolean {
        beginBatchEdit()
        return try {
            super.setComposingText(text, newCursorPosition).also { composing = true; publish(compositionRange()) }
        } finally {
            endBatchEdit()
        }
    }

    override fun finishComposingText(): Boolean {
        beginBatchEdit()
        return try {
            super.finishComposingText().also { composing = false; publish(null) }
        } finally {
            endBatchEdit()
        }
    }

    override fun beginBatchEdit(): Boolean {
        batchEditDepth++
        return true
    }

    override fun endBatchEdit(): Boolean {
        if (batchEditDepth == 0) return false
        batchEditDepth--
        if (batchEditDepth == 0 && pendingBatchChange) {
            pendingBatchChange = false
            publishNow(if (composing) compositionRange() else null)
        }
        return true
    }

    override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
        val atStart = Selection.getSelectionStart(buffer) == 0 && Selection.getSelectionEnd(buffer) == 0
        val atEnd = Selection.getSelectionStart(buffer) == buffer.length && Selection.getSelectionEnd(buffer) == buffer.length
        if (beforeLength > 0 && atStart) {
            current().onKey(NativeDocumentInputKey.Backspace, NativeDocumentInputModifiers())
            return true
        }
        if (afterLength > 0 && atEnd) {
            current().onKey(NativeDocumentInputKey.Delete, NativeDocumentInputModifiers())
            return true
        }
        var safeBefore = beforeLength
        var safeAfter = afterLength
        val start = Selection.getSelectionStart(buffer).coerceIn(0, buffer.length)
        val end = Selection.getSelectionEnd(buffer).coerceIn(0, buffer.length)
        val deleteStart = (start - safeBefore).coerceAtLeast(0)
        if (deleteStart in 1 until buffer.length && buffer[deleteStart - 1].isHighSurrogate() && buffer[deleteStart].isLowSurrogate()) {
            safeBefore = (safeBefore + 1).coerceAtMost(start)
        }
        val deleteEnd = (end + safeAfter).coerceAtMost(buffer.length)
        if (deleteEnd in 1 until buffer.length && buffer[deleteEnd - 1].isHighSurrogate() && buffer[deleteEnd].isLowSurrogate()) {
            safeAfter = (safeAfter + 1).coerceAtMost(buffer.length - end)
        }
        beginBatchEdit()
        return try {
            super.deleteSurroundingText(safeBefore, safeAfter).also { publish(compositionRange()) }
        } finally {
            endBatchEdit()
        }
    }

    override fun deleteSurroundingTextInCodePoints(beforeLength: Int, afterLength: Int): Boolean {
        val atStart = Selection.getSelectionStart(buffer) == 0 && Selection.getSelectionEnd(buffer) == 0
        val atEnd = Selection.getSelectionStart(buffer) == buffer.length && Selection.getSelectionEnd(buffer) == buffer.length
        if (beforeLength > 0 && atStart) { current().onKey(NativeDocumentInputKey.Backspace, NativeDocumentInputModifiers()); return true }
        if (afterLength > 0 && atEnd) { current().onKey(NativeDocumentInputKey.Delete, NativeDocumentInputModifiers()); return true }
        beginBatchEdit()
        return try {
            super.deleteSurroundingTextInCodePoints(beforeLength, afterLength).also { publish(compositionRange()) }
        } finally {
            endBatchEdit()
        }
    }

    override fun setSelection(start: Int, end: Int): Boolean = super.setSelection(start, end).also {
        if (it && !synchronizing) {
            if (batchEditDepth > 0) pendingBatchChange = true
            else {
                current().onSelectionChange(TextRange(start.coerceIn(0, buffer.length), end.coerceIn(0, buffer.length)))
                updateImeSelection()
            }
        }
    }

    private fun createExtractedText(): ExtractedText = ExtractedText().apply {
        text = buffer.toString()
        startOffset = 0
        selectionStart = Selection.getSelectionStart(buffer).coerceAtLeast(0)
        selectionEnd = Selection.getSelectionEnd(buffer).coerceAtLeast(0)
    }

    override fun getExtractedText(request: ExtractedTextRequest?, flags: Int): ExtractedText {
        monitoredExtractedTextToken = request?.takeIf { flags and InputConnection.GET_EXTRACTED_TEXT_MONITOR != 0 }?.token
        return createExtractedText().also {
            lastExtractedSnapshot = Triple(it.text.toString(), it.selectionStart, it.selectionEnd)
        }
    }

    private fun updateMonitoredExtractedText() {
        val token = monitoredExtractedTextToken ?: return
        val selectionStart = Selection.getSelectionStart(buffer).coerceAtLeast(0)
        val selectionEnd = Selection.getSelectionEnd(buffer).coerceAtLeast(0)
        val snapshot = Triple(buffer.toString(), selectionStart, selectionEnd)
        if (snapshot == lastExtractedSnapshot) return
        (view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)
            ?.updateExtractedText(view, token, createExtractedText())
        lastExtractedSnapshot = snapshot
    }

    override fun sendKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            val modifiers = NativeDocumentInputModifiers(
                ctrl = event.isCtrlPressed,
                meta = event.isMetaPressed,
                shift = event.isShiftPressed,
                alt = event.isAltPressed,
            )
            if ((modifiers.ctrl || modifiers.meta) && event.keyCode in setOf(KeyEvent.KEYCODE_B, KeyEvent.KEYCODE_I)) {
                if (composing) finishComposingText()
                if (current().onShortcut(if (event.keyCode == KeyEvent.KEYCODE_B) "b" else "i")) return true
            }
            val shortcut = if (modifiers.ctrl || modifiers.meta) when (event.keyCode) {
                KeyEvent.KEYCODE_A -> NativeDocumentInputAction.SelectAll
                KeyEvent.KEYCODE_C -> NativeDocumentInputAction.Copy
                KeyEvent.KEYCODE_X -> NativeDocumentInputAction.Cut
                KeyEvent.KEYCODE_V -> NativeDocumentInputAction.Paste
                KeyEvent.KEYCODE_Z -> if (modifiers.shift) NativeDocumentInputAction.Redo else NativeDocumentInputAction.Undo
                KeyEvent.KEYCODE_Y -> NativeDocumentInputAction.Redo
                else -> null
            } else null
            if (shortcut != null) {
                if (composing) finishComposingText()
                performAction(shortcut)
                return true
            }
            if (composing && event.keyCode in setOf(
                    KeyEvent.KEYCODE_ENTER,
                    KeyEvent.KEYCODE_DEL,
                    KeyEvent.KEYCODE_FORWARD_DEL,
                    KeyEvent.KEYCODE_DPAD_LEFT,
                    KeyEvent.KEYCODE_DPAD_RIGHT,
                    KeyEvent.KEYCODE_DPAD_UP,
                    KeyEvent.KEYCODE_DPAD_DOWN,
                    KeyEvent.KEYCODE_MOVE_HOME,
                    KeyEvent.KEYCODE_MOVE_END,
                )
            ) return super.sendKeyEvent(event)
            if (event.keyCode == KeyEvent.KEYCODE_DEL || event.keyCode == KeyEvent.KEYCODE_FORWARD_DEL) {
                val hasSelection = Selection.getSelectionStart(buffer) != Selection.getSelectionEnd(buffer)
                if (hasSelection) return commitText("", 1)
                return if (event.keyCode == KeyEvent.KEYCODE_DEL) deleteSurroundingTextInCodePoints(1, 0)
                else deleteSurroundingTextInCodePoints(0, 1)
            }
            val key = when (event.keyCode) {
                KeyEvent.KEYCODE_ENTER -> NativeDocumentInputKey.Enter
                KeyEvent.KEYCODE_TAB -> NativeDocumentInputKey.Tab
                KeyEvent.KEYCODE_DPAD_LEFT -> NativeDocumentInputKey.ArrowLeft
                KeyEvent.KEYCODE_DPAD_RIGHT -> NativeDocumentInputKey.ArrowRight
                KeyEvent.KEYCODE_DPAD_UP -> NativeDocumentInputKey.ArrowUp
                KeyEvent.KEYCODE_DPAD_DOWN -> NativeDocumentInputKey.ArrowDown
                else -> null
            }
            if (key != null) { current().onKey(key, modifiers); return true }
        }
        return super.sendKeyEvent(event)
    }

    override fun performEditorAction(editorAction: Int): Boolean {
        if (current().imeOptions == null) return super.performEditorAction(editorAction)
        if (composing) finishComposingText()
        current().onImeAction(when (editorAction) {
            EditorInfo.IME_ACTION_DONE -> ImeAction.Done
            EditorInfo.IME_ACTION_GO -> ImeAction.Go
            EditorInfo.IME_ACTION_NEXT -> ImeAction.Next
            EditorInfo.IME_ACTION_PREVIOUS -> ImeAction.Previous
            EditorInfo.IME_ACTION_SEARCH -> ImeAction.Search
            EditorInfo.IME_ACTION_SEND -> ImeAction.Send
            else -> ImeAction.Default
        })
        return true
    }

    override fun performContextMenuAction(id: Int): Boolean {
        val action = when (id) {
            android.R.id.copy -> NativeDocumentInputAction.Copy
            android.R.id.cut -> NativeDocumentInputAction.Cut
            android.R.id.paste -> NativeDocumentInputAction.Paste
            android.R.id.selectAll -> NativeDocumentInputAction.SelectAll
            else -> null
        }
        if (action != null) {
            performAction(action)
            return true
        }
        return super.performContextMenuAction(id)
    }

    /** Hardware shortcuts can reach Compose directly instead of InputConnection. */
    fun handleHardwareShortcut(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN || !event.isCtrlPressed && !event.isMetaPressed) return false
        val action = when (event.keyCode) {
            KeyEvent.KEYCODE_A -> NativeDocumentInputAction.SelectAll
            KeyEvent.KEYCODE_C -> NativeDocumentInputAction.Copy
            KeyEvent.KEYCODE_X -> NativeDocumentInputAction.Cut
            KeyEvent.KEYCODE_V -> NativeDocumentInputAction.Paste
            KeyEvent.KEYCODE_Z -> if (event.isShiftPressed) NativeDocumentInputAction.Redo else NativeDocumentInputAction.Undo
            KeyEvent.KEYCODE_Y -> NativeDocumentInputAction.Redo
            else -> return false
        }
        performAction(action)
        return true
    }

    fun performAction(action: NativeDocumentInputAction) {
        if (composing) finishComposingText()
        val state = current()
        when (action) {
            NativeDocumentInputAction.Copy, NativeDocumentInputAction.Cut -> {
                val values = linkedMapOf<String, String>()
                if (state.onClipboardWrite(action == NativeDocumentInputAction.Cut) { mime, value -> values[mime] = value }) {
                    try {
                        writeAndroidClipboard(view, values)
                        if (action == NativeDocumentInputAction.Cut) state.onClipboardCutCommitted()
                    } catch (_: Exception) { /* retain selection if clipboard write fails */ }
                } else state.onAction(action)
            }
            NativeDocumentInputAction.Paste -> if (!readAndroidClipboard(view, state)) state.onAction(action)
            else -> state.onAction(action)
        }
    }
}

private class DocumentInputNode(var state: NativeDocumentInputState, var view: View) :
    Modifier.Node(), FocusEventModifierNode, PlatformTextInputModifierNode, KeyInputModifierNode {
    private var focusJob: Job? = null
    private var connection: DocumentInputConnection? = null
    private var focused = false

    override fun onPreKeyEvent(event: androidx.compose.ui.input.key.KeyEvent): Boolean = false

    override fun onKeyEvent(event: androidx.compose.ui.input.key.KeyEvent): Boolean =
        connection?.handleHardwareShortcut(event.nativeKeyEvent) == true

    fun update(next: NativeDocumentInputState, nextView: View) {
        state = next
        view = nextView
        connection?.synchronize(next)
        bindCommands()
    }

    override fun onAttach() { bindCommands() }

    private fun bindCommands() {
        state.commands.performAction = { action ->
            val input = connection ?: DocumentInputConnection(view) { state }.also { it.synchronize(state) }
            input.performAction(action)
        }
        state.commands.revealKeyboard = {
            // Focus may already be held after Back dismissed the IME. Requesting
            // focus alone does not ask Android to show it again.
            view.post {
                if (isAttached && focused) {
                    (view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)
                        ?.showSoftInput(view, 0)
                }
            }
        }
    }

    override fun onFocusEvent(focusState: FocusState) {
        if (focused == focusState.isFocused) return
        focused = focusState.isFocused
        state.onFocusChange(focused)
        focusJob?.cancel()
        if (!focused) connection = null
        focusJob = if (focused) coroutineScope.launch {
            establishTextInputSession {
                startInputMethod(PlatformTextInputMethodRequest { info ->
                    info.inputType = InputType.TYPE_CLASS_TEXT or
                        InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
                    info.imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI
                    state.imeOptions?.let { options ->
                        info.inputType = when (options.keyboardType) {
                            KeyboardType.Number -> InputType.TYPE_CLASS_NUMBER
                            KeyboardType.Decimal -> InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
                            KeyboardType.Phone -> InputType.TYPE_CLASS_PHONE
                            KeyboardType.Email -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                            KeyboardType.Uri -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
                            KeyboardType.Password -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                            KeyboardType.NumberPassword -> InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
                            else -> InputType.TYPE_CLASS_TEXT
                        }
                        if (info.inputType and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT) {
                            if (!options.singleLine) info.inputType = info.inputType or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                            if (options.autoCorrect) info.inputType = info.inputType or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
                            info.inputType = info.inputType or when (options.capitalization) {
                                KeyboardCapitalization.Characters -> InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                                KeyboardCapitalization.Words -> InputType.TYPE_TEXT_FLAG_CAP_WORDS
                                KeyboardCapitalization.Sentences -> InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                                else -> 0
                            }
                        }
                        info.imeOptions = info.imeOptions or when (options.imeAction) {
                            ImeAction.Done -> EditorInfo.IME_ACTION_DONE
                            ImeAction.Go -> EditorInfo.IME_ACTION_GO
                            ImeAction.Next -> EditorInfo.IME_ACTION_NEXT
                            ImeAction.Previous -> EditorInfo.IME_ACTION_PREVIOUS
                            ImeAction.Search -> EditorInfo.IME_ACTION_SEARCH
                            ImeAction.Send -> EditorInfo.IME_ACTION_SEND
                            ImeAction.None -> EditorInfo.IME_ACTION_NONE
                            else -> if (options.singleLine) EditorInfo.IME_ACTION_DONE else EditorInfo.IME_ACTION_NONE
                        }
                    }
                    info.initialSelStart = state.selection.start
                    info.initialSelEnd = state.selection.end
                    DocumentInputConnection(view) { state }.also {
                        it.synchronize(state)
                        connection = it
                    }
                })
            }
        } else null
    }

    override fun onDetach() {
        state.commands.performAction = {}
        state.commands.revealKeyboard = {}
        focusJob?.cancel()
        connection = null
    }
}

private data class DocumentInputElement(val state: NativeDocumentInputState, val view: View) :
    ModifierNodeElement<DocumentInputNode>() {
    override fun create(): DocumentInputNode = DocumentInputNode(state, view)
    override fun update(node: DocumentInputNode) = node.update(state, view)
}

@Composable
internal actual fun NativeDocumentInputBridge(state: NativeDocumentInputState, modifier: Modifier) {
    val view = LocalView.current
    val requester = remember { FocusRequester() }
    LaunchedEffect(state.focused) { if (state.focused) requester.requestFocus() }
    NativeDocumentInputAnchor(state.caretRectInWindow, modifier) { anchorModifier ->
        Box(anchorModifier.size(1.dp).focusRequester(requester).then(DocumentInputElement(state, view)).focusable())
    }
}
