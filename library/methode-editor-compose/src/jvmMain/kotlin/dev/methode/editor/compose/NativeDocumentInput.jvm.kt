package dev.methode.editor.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.TextRange
import dev.methode.editor.core.NodeId
import java.awt.event.FocusAdapter
import java.awt.event.FocusEvent
import java.awt.event.KeyAdapter
import java.awt.event.KeyEvent
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import javax.swing.JTextArea
import javax.swing.SwingUtilities
import javax.swing.event.CaretListener
import javax.swing.event.DocumentEvent
import javax.swing.event.DocumentListener

private const val MethodeClipboardMime = "application/x-methode+json"
private val MethodeClipboardFlavor = DataFlavor("$MethodeClipboardMime;class=java.lang.String")
private val HtmlClipboardFlavor = DataFlavor("text/html;class=java.lang.String")

private class MethodeTransferable(private val values: Map<String, String>) : Transferable {
    private val flavors = buildList {
        if ("text/plain" in values) add(DataFlavor.stringFlavor)
        if (MethodeClipboardMime in values) add(MethodeClipboardFlavor)
        if ("text/html" in values) add(HtmlClipboardFlavor)
    }.toTypedArray()

    override fun getTransferDataFlavors(): Array<DataFlavor> = flavors
    override fun isDataFlavorSupported(flavor: DataFlavor): Boolean = flavors.any { it == flavor }
    override fun getTransferData(flavor: DataFlavor): Any = when (flavor) {
        DataFlavor.stringFlavor -> values["text/plain"] ?: throw java.awt.datatransfer.UnsupportedFlavorException(flavor)
        MethodeClipboardFlavor -> values[MethodeClipboardMime] ?: throw java.awt.datatransfer.UnsupportedFlavorException(flavor)
        HtmlClipboardFlavor -> values["text/html"] ?: throw java.awt.datatransfer.UnsupportedFlavorException(flavor)
        else -> throw java.awt.datatransfer.UnsupportedFlavorException(flavor)
    }
}

internal fun writeJvmClipboard(values: Map<String, String>) {
    if (values.isEmpty()) return
    Toolkit.getDefaultToolkit().systemClipboard.setContents(MethodeTransferable(values), null)
}

internal fun readJvmClipboardContent(): MethodeEditorClipboardContent? {
    val contents = Toolkit.getDefaultToolkit().systemClipboard.getContents(null) ?: return null
    val hasPlain = contents.isDataFlavorSupported(DataFlavor.stringFlavor)
    val hasInternal = contents.isDataFlavorSupported(MethodeClipboardFlavor)
    val htmlFlavor = contents.transferDataFlavors.firstOrNull { it.isMimeTypeEqual("text/html") && it.isFlavorTextType }
    if (!hasPlain && !hasInternal && htmlFlavor == null) return null
    val text = if (hasPlain) contents.getTransferData(DataFlavor.stringFlavor) as? String ?: "" else ""
    val internal = if (hasInternal) contents.getTransferData(MethodeClipboardFlavor) as? String else null
    val html = htmlFlavor?.let { runCatching { it.getReaderForText(contents).use { reader -> reader.readText() } }.getOrNull() }
    return MethodeEditorClipboardContent(internalJson = internal, plainText = text, html = html)
}

private fun readJvmClipboard(state: NativeDocumentInputState): Boolean {
    val content = readJvmClipboardContent() ?: return false
    state.onClipboardRead(content.plainText, content.internalJson, content.html)
    return true
}

private class DocumentInputClient : JTextArea() {
    private var editMenu: javax.swing.JPopupMenu? = null
    var bridge: NativeDocumentInputState? = null
    private var synchronizing = false
    private var composition: TextRange? = null
    private var pendingTextUpdate = false
    private var activeBlockId: NodeId? = null

    init {
        isOpaque = false
        addInputMethodListener(object : java.awt.event.InputMethodListener {
            override fun inputMethodTextChanged(event: java.awt.event.InputMethodEvent) {
                val iterator = event.text
                val composedCount = iterator?.let { it.endIndex - it.beginIndex - event.committedCharacterCount } ?: 0
                composition = if (composedCount > 0) {
                    val end = caretPosition.coerceIn(0, text.length)
                    TextRange((end - composedCount).coerceAtLeast(0), end)
                } else null
            }
            override fun caretPositionChanged(event: java.awt.event.InputMethodEvent) = Unit
        })
        document.addDocumentListener(object : DocumentListener {
            override fun insertUpdate(event: DocumentEvent) = changed()
            override fun removeUpdate(event: DocumentEvent) = changed()
            override fun changedUpdate(event: DocumentEvent) = changed()
        })
        addCaretListener(CaretListener {
            if (!synchronizing && !pendingTextUpdate) bridge?.onSelectionChange(TextRange(caret.mark, caret.dot))
        })
        addFocusListener(object : FocusAdapter() {
            override fun focusGained(event: FocusEvent) { bridge?.onFocusChange(true) }
            override fun focusLost(event: FocusEvent) { bridge?.onFocusChange(false) }
        })
        addKeyListener(object : KeyAdapter() {
            override fun keyPressed(event: KeyEvent) {
                if (composition != null && event.keyCode in setOf(
                        KeyEvent.VK_ENTER,
                        KeyEvent.VK_BACK_SPACE,
                        KeyEvent.VK_DELETE,
                        KeyEvent.VK_LEFT,
                        KeyEvent.VK_RIGHT,
                        KeyEvent.VK_UP,
                        KeyEvent.VK_DOWN,
                        KeyEvent.VK_HOME,
                        KeyEvent.VK_END,
                        KeyEvent.VK_PAGE_UP,
                        KeyEvent.VK_PAGE_DOWN,
                    )
                ) return
                val modifiers = NativeDocumentInputModifiers(
                    ctrl = event.isControlDown,
                    meta = event.isMetaDown,
                    shift = event.isShiftDown,
                    alt = event.isAltDown,
                )
                if ((modifiers.ctrl || modifiers.meta) && event.keyCode in setOf(KeyEvent.VK_B, KeyEvent.VK_I)) {
                    if (composition != null) { inputContext?.endComposition(); composition = null }
                    flushPendingTextUpdate()
                    if (bridge?.onShortcut?.invoke(if (event.keyCode == KeyEvent.VK_B) "b" else "i") == true) {
                        event.consume()
                        return
                    }
                }
                if (event.keyCode == KeyEvent.VK_CONTEXT_MENU || event.keyCode == KeyEvent.VK_F10 && event.isShiftDown) {
                    bridge?.commands?.showContextMenu?.invoke()
                    event.consume()
                    return
                }
                val shortcut = if (modifiers.ctrl || modifiers.meta) when (event.keyCode) {
                    KeyEvent.VK_A -> NativeDocumentInputAction.SelectAll
                    KeyEvent.VK_C -> NativeDocumentInputAction.Copy
                    KeyEvent.VK_X -> NativeDocumentInputAction.Cut
                    KeyEvent.VK_V -> NativeDocumentInputAction.Paste
                    KeyEvent.VK_Z -> if (modifiers.shift) NativeDocumentInputAction.Redo else NativeDocumentInputAction.Undo
                    KeyEvent.VK_Y -> NativeDocumentInputAction.Redo
                    else -> null
                } else null
                if (shortcut != null) {
                    if (composition != null) {
                        inputContext?.endComposition()
                        composition = null
                    }
                    flushPendingTextUpdate()
                    performAction(shortcut)
                    event.consume()
                    return
                }
                if (bridge?.documentSelection != true && selectionStart == selectionEnd) {
                    val caret = selectionStart
                    when (event.keyCode) {
                        KeyEvent.VK_BACK_SPACE -> if (caret > 1 &&
                            text[caret - 2].isHighSurrogate() && text[caret - 1].isLowSurrogate()
                        ) {
                            select(caret - 2, caret)
                            replaceSelection("")
                            event.consume()
                            return
                        }
                        KeyEvent.VK_DELETE -> if (caret + 1 < text.length &&
                            text[caret].isHighSurrogate() && text[caret + 1].isLowSurrogate()
                        ) {
                            select(caret, caret + 2)
                            replaceSelection("")
                            event.consume()
                            return
                        }
                        KeyEvent.VK_LEFT -> if (caret > 1 &&
                            text[caret - 2].isHighSurrogate() && text[caret - 1].isLowSurrogate()
                        ) {
                            caretPosition = caret - 2
                            event.consume()
                            return
                        }
                        KeyEvent.VK_RIGHT -> if (caret + 1 < text.length &&
                            text[caret].isHighSurrogate() && text[caret + 1].isLowSurrogate()
                        ) {
                            caretPosition = caret + 2
                            event.consume()
                            return
                        }
                    }
                }
                val key = when (event.keyCode) {
                    KeyEvent.VK_ENTER -> NativeDocumentInputKey.Enter
                    KeyEvent.VK_TAB -> NativeDocumentInputKey.Tab
                    KeyEvent.VK_BACK_SPACE -> if (bridge?.documentSelection == true || selectionStart == 0 && selectionEnd == 0) NativeDocumentInputKey.Backspace else null
                    KeyEvent.VK_DELETE -> if (bridge?.documentSelection == true || selectionStart == text.length && selectionEnd == text.length) NativeDocumentInputKey.Delete else null
                    KeyEvent.VK_LEFT -> if (modifiers.shift || bridge?.documentSelection == true || selectionStart == 0 && selectionEnd == 0) NativeDocumentInputKey.ArrowLeft else null
                    KeyEvent.VK_RIGHT -> if (modifiers.shift || bridge?.documentSelection == true || selectionStart == text.length && selectionEnd == text.length) NativeDocumentInputKey.ArrowRight else null
                    KeyEvent.VK_UP -> NativeDocumentInputKey.ArrowUp
                    KeyEvent.VK_DOWN -> NativeDocumentInputKey.ArrowDown
                    else -> null
                }
                if (key != null) {
                    bridge?.onKey(key, modifiers)
                    event.consume()
                }
            }
        })
    }

    override fun copy() = performAction(NativeDocumentInputAction.Copy)
    override fun cut() = performAction(NativeDocumentInputAction.Cut)
    override fun paste() = performAction(NativeDocumentInputAction.Paste)

    private fun performAction(action: NativeDocumentInputAction) {
        val state = bridge ?: return
        if (composition != null) {
            inputContext?.endComposition()
            composition = null
            flushPendingTextUpdate()
        }
        when (action) {
            NativeDocumentInputAction.Copy, NativeDocumentInputAction.Cut -> {
                val values = linkedMapOf<String, String>()
                if (state.onClipboardWrite(action == NativeDocumentInputAction.Cut) { mime, value -> values[mime] = value }) {
                    try {
                        writeJvmClipboard(values)
                        if (action == NativeDocumentInputAction.Cut) state.onClipboardCutCommitted()
                    } catch (_: Exception) { /* headless or denied clipboard: retain selection */ }
                } else state.onAction(action)
            }
            NativeDocumentInputAction.Paste -> {
                val read = try { readJvmClipboard(state) } catch (_: Exception) { false }
                if (!read) state.onAction(action)
            }
            else -> state.onAction(action)
        }
    }

    private fun changed() {
        if (synchronizing || pendingTextUpdate) return
        pendingTextUpdate = true
        SwingUtilities.invokeLater {
            flushPendingTextUpdate()
        }
    }

    /** Flushes a queued document event before shared commands inspect canonical editor state. */
    private fun flushPendingTextUpdate() {
        if (!pendingTextUpdate) return
        pendingTextUpdate = false
        bridge?.onTextChange(text, TextRange(caret.mark, caret.dot), composition)
    }

    fun synchronize(state: NativeDocumentInputState, density: Float) {
        bridge = state
        state.commands.performAction = ::performAction
        state.commands.showNativeMenu = { rect, hasSelection, dismiss ->
            SwingUtilities.invokeLater {
                val menu = javax.swing.JPopupMenu()
                editMenu = menu
                fun item(key: String, fallback: String, action: NativeDocumentInputAction) {
                    menu.add(javax.swing.UIManager.getString(key) ?: fallback).addActionListener {
                        performAction(action)
                        SwingUtilities.invokeLater { requestFocusInWindow() }
                    }
                }
                if (hasSelection) {
                    item("TextComponent.cut", "Cut", NativeDocumentInputAction.Cut)
                    item("TextComponent.copy", "Copy", NativeDocumentInputAction.Copy)
                }
                item("TextComponent.paste", "Paste", NativeDocumentInputAction.Paste)
                item("TextComponent.selectAll", "Select all", NativeDocumentInputAction.SelectAll)
                menu.addPopupMenuListener(object : javax.swing.event.PopupMenuListener {
                    override fun popupMenuWillBecomeVisible(event: javax.swing.event.PopupMenuEvent) = Unit
                    override fun popupMenuWillBecomeInvisible(event: javax.swing.event.PopupMenuEvent) { dismiss() }
                    override fun popupMenuCanceled(event: javax.swing.event.PopupMenuEvent) { dismiss() }
                })
                val caret = bridge?.caretRectInWindow
                if (isShowing) menu.show(this, ((rect.left - (caret?.left ?: 0f)) / density).toInt(),
                    ((rect.bottom - (caret?.top ?: 0f)) / density).toInt())
            }
        }
        state.commands.hideNativeMenu = { SwingUtilities.invokeLater { editMenu?.isVisible = false; editMenu = null } }
        if (composition != null && activeBlockId == state.activeBlockId && state.composition != null) return
        if (state.composition == null || activeBlockId != state.activeBlockId) composition = null
        activeBlockId = state.activeBlockId
        synchronizing = true
        try {
            if (text != state.text) text = state.text
            val anchor = state.selection.start.coerceIn(0, text.length)
            val head = state.selection.end.coerceIn(0, text.length)
            if (caret.mark != anchor || caret.dot != head) {
                caret.setDot(anchor)
                caret.moveDot(head)
            }
        } finally {
            synchronizing = false
        }
        if (state.focused && !isFocusOwner) requestFocusInWindow()
        if (!state.focused && isFocusOwner) transferFocus()
    }
}

@Composable
internal actual fun NativeDocumentInputBridge(state: NativeDocumentInputState, modifier: Modifier) {
    val client = remember { DocumentInputClient() }
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    DisposableEffect(client) { onDispose { client.bridge?.commands?.performAction = {}; client.bridge = null } }
    NativeDocumentInputAnchor(state.caretRectInWindow, modifier) { anchorModifier ->
        Box(anchorModifier.size(1.dp)) {
            SwingPanel(
                factory = { client },
                update = { it.synchronize(state, density) },
                modifier = Modifier.size(1.dp),
            )
        }
    }
}
