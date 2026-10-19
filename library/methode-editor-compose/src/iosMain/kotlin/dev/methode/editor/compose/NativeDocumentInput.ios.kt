@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package dev.methode.editor.compose

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import platform.CoreGraphics.CGRectMake
import kotlinx.cinterop.CValue
import kotlinx.cinterop.useContents
import platform.Foundation.NSMakeRange
import platform.Foundation.NSRange
import platform.Foundation.NSStringFromSelector
import platform.UIKit.UIMenuController
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CPointed
import platform.UIKit.UIKeyInputDownArrow
import platform.UIKit.UIKeyInputLeftArrow
import platform.UIKit.UIKeyInputRightArrow
import platform.UIKit.UIKeyInputUpArrow
import platform.UIKit.UIKeyModifierCommand
import platform.UIKit.UIKeyModifierShift
import platform.UIKit.UIPasteboard
import platform.UIKit.UIPress
import platform.UIKit.UIPressesEvent
import platform.UIKit.UITextView
import platform.UIKit.UITextViewDelegateProtocol
import platform.darwin.NSObject

private const val MethodeClipboardMime = "application/x-methode+json"

private class DocumentInputTextView : UITextView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0), textContainer = null) {
    var onBoundaryBackspace: (() -> Unit)? = null
    var bridge: NativeDocumentInputState? = null
    var menuHasSelection = false
    var dismissMenu: (() -> Unit)? = null

    override fun canPerformAction(action: CPointer<out CPointed>?, withSender: Any?): Boolean = when (NSStringFromSelector(action)) {
        "copy:", "cut:" -> menuHasSelection
        "paste:", "selectAll:" -> true
        else -> false
    }

    override fun deleteBackward() {
        if (markedTextRange != null) {
            super.deleteBackward()
            return
        }
        if (bridge?.documentSelection == true) {
            bridge?.onKey(NativeDocumentInputKey.Backspace, NativeDocumentInputModifiers())
            return
        }
        val range = selectedRange
        val atStart = range.useContents { location == 0uL && length == 0uL }
        if (atStart) onBoundaryBackspace?.invoke() else super.deleteBackward()
    }

    fun dispatchDocumentAction(action: NativeDocumentInputAction) {
        if (markedTextRange != null) {
            unmarkText()
            (delegate as? DocumentTextViewDelegate)?.publishCurrentText(this)
        }
        val state = bridge ?: return
        when (action) {
            NativeDocumentInputAction.Copy, NativeDocumentInputAction.Cut -> {
                val values = linkedMapOf<String, String>()
                if (state.onClipboardWrite(action == NativeDocumentInputAction.Cut) { mime, value -> values[mime] = value }) {
                    val pasteboard = UIPasteboard.generalPasteboard
                    values["text/plain"]?.let { pasteboard.string = it }
                    values[MethodeClipboardMime]?.let { pasteboard.setValue(it, forPasteboardType = MethodeClipboardMime) }
                } else state.onAction(action)
            }
            NativeDocumentInputAction.Paste -> {
                val pasteboard = UIPasteboard.generalPasteboard
                val plain = pasteboard.string
                val internal = pasteboard.valueForPasteboardType(MethodeClipboardMime) as? String
                if (plain != null || internal != null) state.onClipboardRead(plain.orEmpty(), internal)
                else state.onAction(action)
            }
            else -> state.onAction(action)
        }
        dismissMenu?.invoke()
    }

    override fun copy(sender: Any?) { dispatchDocumentAction(NativeDocumentInputAction.Copy) }
    override fun cut(sender: Any?) { dispatchDocumentAction(NativeDocumentInputAction.Cut) }
    override fun paste(sender: Any?) { dispatchDocumentAction(NativeDocumentInputAction.Paste) }
    override fun selectAll(sender: Any?) { dispatchDocumentAction(NativeDocumentInputAction.SelectAll) }

    override fun pressesBegan(presses: Set<*>, withEvent: UIPressesEvent?) {
        val keys = presses.mapNotNull { (it as? UIPress)?.key }
        val commandKey = keys.firstOrNull { it.modifierFlags and UIKeyModifierCommand != 0L }
        if (markedTextRange != null && commandKey == null) {
            super.pressesBegan(presses, withEvent)
            return
        }
        if (commandKey != null) {
            val input = commandKey.charactersIgnoringModifiers.orEmpty().lowercase()
            val action = when (input) {
                "a" -> NativeDocumentInputAction.SelectAll
                "c" -> NativeDocumentInputAction.Copy
                "x" -> NativeDocumentInputAction.Cut
                "v" -> NativeDocumentInputAction.Paste
                "z" -> if (commandKey.modifierFlags and UIKeyModifierShift != 0L) NativeDocumentInputAction.Redo else NativeDocumentInputAction.Undo
                "y" -> NativeDocumentInputAction.Redo
                else -> null
            }
            if (action != null) {
                dispatchDocumentAction(action)
                return
            }
        }

        val state = bridge
        if (state == null) {
            super.pressesBegan(presses, withEvent)
            return
        }
        val keyPress = keys.firstOrNull() ?: run {
            super.pressesBegan(presses, withEvent)
            return
        }
        val input = keyPress.charactersIgnoringModifiers.orEmpty()
        val shift = keyPress.modifierFlags and UIKeyModifierShift != 0L
        val modifiers = NativeDocumentInputModifiers(
            meta = keyPress.modifierFlags and UIKeyModifierCommand != 0L,
            shift = shift,
        )
        val key = when (input) {
            UIKeyInputLeftArrow -> NativeDocumentInputKey.ArrowLeft
            UIKeyInputRightArrow -> NativeDocumentInputKey.ArrowRight
            UIKeyInputUpArrow -> NativeDocumentInputKey.ArrowUp
            UIKeyInputDownArrow -> NativeDocumentInputKey.ArrowDown
            "\t" -> NativeDocumentInputKey.Tab
            else -> null
        }
        if (key != null) {
            state.onKey(key, modifiers)
            return
        }
        super.pressesBegan(presses, withEvent)
    }
}

private class DocumentTextViewDelegate : NSObject(), UITextViewDelegateProtocol {
    var bridge: NativeDocumentInputState? = null
    var synchronizing = false
    var activeBlockId: dev.methode.editor.core.NodeId? = null
    private var lastPublishedTextState: Triple<String, TextRange, TextRange?>? = null

    override fun textViewDidChange(textView: UITextView) {
        publishCurrentText(textView)
    }

    fun publishCurrentText(textView: UITextView) {
        if (synchronizing) return
        val range = textView.selectedRange
        val start = range.useContents { location.toInt() }
        val end = range.useContents { (location + length).toInt() }
        val marked = textView.markedTextRange?.let { markedRange ->
            val base = textView.beginningOfDocument
            val from = textView.offsetFromPosition(base, markedRange.start).toInt()
            val to = textView.offsetFromPosition(base, markedRange.end).toInt()
            TextRange(from, to)
        }
        val value = Triple(textView.text.orEmpty(), TextRange(start, end), marked)
        if (value == lastPublishedTextState) return
        lastPublishedTextState = value
        bridge?.onTextChange(value.first, value.second, value.third)
    }

    override fun textViewDidChangeSelection(textView: UITextView) {
        if (synchronizing) return
        val range = textView.selectedRange
        val start = range.useContents { location.toInt() }
        val end = range.useContents { (location + length).toInt() }
        bridge?.onSelectionChange(TextRange(start, end))
    }

    override fun textViewDidBeginEditing(textView: UITextView) { bridge?.onFocusChange(true) }
    override fun textViewDidEndEditing(textView: UITextView) { bridge?.onFocusChange(false) }

    override fun textView(textView: UITextView, shouldChangeTextInRange: CValue<NSRange>, replacementText: String): Boolean {
        if (textView.markedTextRange != null) return true
        val start = shouldChangeTextInRange.useContents { location.toInt() }
        val length = shouldChangeTextInRange.useContents { length.toInt() }
        if (replacementText == "\n") {
            bridge?.onKey(NativeDocumentInputKey.Enter, NativeDocumentInputModifiers())
            return false
        }
        if (replacementText.isEmpty() && length == 0 && start == 0) {
            bridge?.onKey(NativeDocumentInputKey.Backspace, NativeDocumentInputModifiers())
            return false
        }
        return true
    }
}

@Composable
internal actual fun NativeDocumentInputBridge(state: NativeDocumentInputState, modifier: Modifier) {
    val delegate = remember { DocumentTextViewDelegate() }
    val density = LocalDensity.current.density
    NativeDocumentInputAnchor(state.caretRectInWindow, modifier) { anchorModifier ->
        UIKitView(
            factory = {
                DocumentInputTextView().apply {
                    this.delegate = delegate
                    bridge = state
                    onBoundaryBackspace = { delegate.bridge?.onKey(NativeDocumentInputKey.Backspace, NativeDocumentInputModifiers()) }
                    alpha = 0.01
                }
            },
            update = { view ->
                val blockChanged = delegate.activeBlockId != state.activeBlockId
                delegate.activeBlockId = state.activeBlockId
                delegate.bridge = state
                (view as? DocumentInputTextView)?.bridge = state
                state.commands.performAction = { (view as? DocumentInputTextView)?.dispatchDocumentAction(it) }
                state.commands.showNativeMenu = { rect, hasSelection, dismiss ->
                    view.menuHasSelection = hasSelection
                    view.dismissMenu = dismiss
                    view.becomeFirstResponder()
                    val windowRect = CGRectMake((rect.left / density).toDouble(), (rect.top / density).toDouble(),
                        ((rect.width.coerceAtLeast(1f)) / density).toDouble(), ((rect.height.coerceAtLeast(1f)) / density).toDouble())
                    UIMenuController.sharedMenuController.showMenuFromView(view, rect = view.convertRect(windowRect, fromView = view.window))
                }
                state.commands.hideNativeMenu = {
                    view.dismissMenu = null
                    UIMenuController.sharedMenuController.hideMenuFromView(view)
                }
                delegate.synchronizing = true
                try {
                    if (view.markedTextRange != null && (state.composition == null || blockChanged)) view.unmarkText()
                    if (view.markedTextRange == null && view.text != state.text) view.text = state.text
                    if (view.markedTextRange == null) {
                        val start = state.selection.min.coerceIn(0, view.text.length)
                        val end = state.selection.max.coerceIn(0, view.text.length)
                        val range = view.selectedRange
                        val currentStart = range.useContents { location.toInt() }
                        val currentEnd = range.useContents { (location + length).toInt() }
                        if (start != currentStart || end != currentEnd) view.selectedRange = NSMakeRange(start.toULong(), (end - start).toULong())
                    }
                } finally {
                    delegate.synchronizing = false
                }
                if (state.focused && !view.isFirstResponder()) view.becomeFirstResponder()
                if (!state.focused && view.isFirstResponder()) view.resignFirstResponder()
            },
            onRelease = { view ->
                (view as? DocumentInputTextView)?.bridge?.commands?.performAction = {}
                (view as? DocumentInputTextView)?.onBoundaryBackspace = null
                (view as? DocumentInputTextView)?.bridge = null
                view.delegate = null
                delegate.bridge = null
                delegate.activeBlockId = null
            },
            modifier = anchorModifier.size(1.dp),
        )
    }
}
