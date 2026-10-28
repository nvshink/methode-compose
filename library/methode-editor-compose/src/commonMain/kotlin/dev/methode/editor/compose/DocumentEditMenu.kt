package dev.methode.editor.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import dev.methode.editor.core.*

/** Actions available to a custom document context menu. */
public enum class MethodeEditorContextMenuAction {
    /** Cut the current selection to the clipboard. */
    Cut,
    /** Copy the current selection to the clipboard. */
    Copy,
    /** Paste clipboard content into the document. */
    Paste,
    /** Select the entire document. */
    SelectAll,
}

/** State and callbacks supplied to [MethodeEditor]'s custom context menu slot. */
public class MethodeEditorContextMenuScope internal constructor(
    /** Menu anchor bounds in Compose window coordinates. */
    public val anchorBounds: Rect,
    /** Whether the current document selection contains text. */
    public val hasSelection: Boolean,
    private val onAction: (MethodeEditorContextMenuAction) -> Unit,
    private val onDismiss: () -> Unit,
) {
    /** Runs an editing action and dismisses the menu. */
    public fun performAction(action: MethodeEditorContextMenuAction): Unit = onAction(action)

    /** Dismisses the menu without performing an action. */
    public fun dismiss(): Unit = onDismiss()
}

/** A secondary click inside a directed range preserves that range. */
internal fun MethodeEditorState.prepareContextMenuSelection(position: TextPosition) {
    val point = DocumentPoint.Text(position.parentId, position.offset)
    val range = selection as? EditorSelection.Range
    val index = DocumentTextIndex(document)
    val offset = index.globalOffset(point)
    val from = range?.let { index.globalOffset(it.anchor) }
    val to = range?.let { index.globalOffset(it.head) }
    if (offset != null && from != null && to != null && from != to && offset in minOf(from, to)..maxOf(from, to)) return
    setDocumentSelection(point, point)
}

/** Desktop/browser menu with keyboard navigation and document-level actions. */
@Composable
internal fun PopupDocumentEditMenu(rect: Rect?, hasSelection: Boolean, onDismiss: () -> Unit, onAction: (NativeDocumentInputAction) -> Unit) {
    if (rect == null) return
    val entries = buildList {
        if (hasSelection) { add("Cut" to NativeDocumentInputAction.Cut); add("Copy" to NativeDocumentInputAction.Copy) }
        add("Paste" to NativeDocumentInputAction.Paste)
        add("Select all" to NativeDocumentInputAction.SelectAll)
    }
    var selected by remember(rect, hasSelection) { mutableStateOf(0) }
    Popup(
        popupPositionProvider = remember(rect) { object : PopupPositionProvider {
            override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset =
                IntOffset(rect.left.toInt().coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0)),
                    rect.bottom.toInt().coerceIn(0, (windowSize.height - popupContentSize.height).coerceAtLeast(0)))
        } },
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        Column(Modifier.shadow(6.dp).background(Color.White).widthIn(min = 180.dp)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) false else when (event.key) {
                    Key.DirectionDown -> { selected = (selected + 1) % entries.size; true }
                    Key.DirectionUp -> { selected = (selected + entries.size - 1) % entries.size; true }
                    Key.Enter -> { onAction(entries[selected].second); true }
                    Key.Escape -> { onDismiss(); true }
                    else -> false
                }
            }) {
            entries.forEachIndexed { index, (label, action) ->
                BasicText(label, style = TextStyle(color = Color.Black, fontSize = 14.sp),
                    modifier = Modifier.widthIn(min = 180.dp)
                        .background(if (index == selected) Color(0xFFE8EEF5) else Color.Transparent)
                        .clickable { onAction(action) }.padding(horizontal = 16.dp, vertical = 10.dp))
            }
        }
    }
}

@Composable
internal fun StandardSelectionHandleIcon(isLeft: Boolean, modifier: Modifier) {
    val color = androidx.compose.foundation.text.selection.LocalTextSelectionColors.current.handleColor
    androidx.compose.foundation.Canvas(modifier) {
        val radius = size.width / 2
        drawCircle(color, radius, androidx.compose.ui.geometry.Offset(radius, radius))
        drawRect(color, androidx.compose.ui.geometry.Offset(if (isLeft) radius else 0f, 0f), androidx.compose.ui.geometry.Size(radius, radius))
    }
}
