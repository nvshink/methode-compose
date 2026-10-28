package dev.methode.editor.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.methode.editor.core.NodeId
import kotlin.math.roundToInt

/** The single native input window for a document, projected onto its active text host. */
internal data class NativeDocumentInputState(
    val commands: NativeDocumentInputCommands,
    val activeBlockId: NodeId?,
    val text: String,
    val selection: TextRange,
    val composition: TextRange?,
    /** True when arrows and deletion must remain under document-range handling. */
    val documentSelection: Boolean,
    /** Caret bounds in Compose window coordinates, for native IME anchoring. */
    val caretRectInWindow: Rect?,
    val focused: Boolean,
    val onTextChange: (text: String, selection: TextRange, composition: TextRange?) -> Unit,
    val onSelectionChange: (TextRange) -> Unit,
    val onKey: (NativeDocumentInputKey, NativeDocumentInputModifiers) -> Unit,
    val onAction: (NativeDocumentInputAction) -> Unit,
    val onClipboardWrite: (cut: Boolean, setData: (mime: String, value: String) -> Unit) -> Boolean,
    val onClipboardCutCommitted: () -> Unit,
    val onClipboardRead: (text: String, internalJson: String?, html: String?) -> Unit,
    val onFocusChange: (Boolean) -> Unit,
    /** Null preserves the document backend's existing configuration. */
    val imeOptions: ImeOptions? = null,
    val onImeAction: (ImeAction) -> Unit = {},
    val onShortcut: (String) -> Boolean = { false },
)

/** UI requests use the live backend, including its platform clipboard and IME. */
internal class NativeDocumentInputCommands {
    var performAction: (NativeDocumentInputAction) -> Unit = {}
    var revealKeyboard: () -> Unit = {}
    var showContextMenu: () -> Unit = {}
    var showNativeMenu: (Rect, Boolean, () -> Unit) -> Unit = { _, _, _ -> }
    var hideNativeMenu: () -> Unit = {}
}

@Composable
internal expect fun DocumentEditMenu(
    commands: NativeDocumentInputCommands,
    rect: Rect?,
    hasSelection: Boolean,
    onDismiss: () -> Unit,
    onAction: (NativeDocumentInputAction) -> Unit,
)

/** The tip of an endpoint handle is at its upper inside corner. */
@Composable
internal expect fun DocumentSelectionHandleIcon(isLeft: Boolean, modifier: Modifier)

/** Modifier state preserved when the native input client forwards a key event. */
internal data class NativeDocumentInputModifiers(
    val ctrl: Boolean = false,
    val meta: Boolean = false,
    val shift: Boolean = false,
    val alt: Boolean = false,
)

/** Keyboard editing commands routed through shared editor behavior. */
internal enum class NativeDocumentInputAction { Copy, Cut, Paste, SelectAll, Undo, Redo }

internal enum class NativeDocumentInputKey {
    Enter,
    Backspace,
    Delete,
    ArrowLeft,
    ArrowRight,
    ArrowUp,
    ArrowDown,
    Tab,
}

/** Places a native input client at the visible caret without feeding its offset back into geometry. */
@Composable
internal fun NativeDocumentInputAnchor(
    rect: Rect?,
    modifier: Modifier = Modifier,
    content: @Composable (Modifier) -> Unit,
) {
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var origin by remember { mutableStateOf<Offset?>(null) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    Box(
        modifier.size(1.dp).onGloballyPositioned { next ->
            val nextOrigin = next.localToWindow(Offset.Zero)
            if (origin != nextOrigin || size != next.size) {
                coordinates = next
                origin = nextOrigin
                size = next.size
            }
        },
    ) {
        val anchored = Modifier.offset {
            val target = rect?.let { bounds -> coordinates?.windowToLocal(Offset(bounds.left, bounds.top)) }
            if (target == null) IntOffset.Zero else IntOffset(target.x.roundToInt(), target.y.roundToInt())
        }
        content(anchored)
    }
}

/** Render exactly once per editor, independently of the number of visible blocks. */
@Composable
internal expect fun NativeDocumentInputBridge(state: NativeDocumentInputState, modifier: Modifier = Modifier)
